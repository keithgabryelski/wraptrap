package com.gabryelski.wraptrap.engine

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

data class Pos(val x: Int, val y: Int)

enum class Dir(val dx: Int, val dy: Int) {
    UP(0, -1),
    DOWN(0, 1),
    LEFT(-1, 0),
    RIGHT(1, 0);

    fun isReverseOf(other: Dir) = dx == -other.dx && dy == -other.dy

    val opposite: Dir
        get() = when (this) {
            UP -> DOWN
            DOWN -> UP
            LEFT -> RIGHT
            RIGHT -> LEFT
        }
}

enum class Winner { NONE, PLAYER1, PLAYER2, PLAYER3, PLAYER4, DRAW }

data class Crash(val player: Int, val pos: Pos)

class Snake(start: Pos, var direction: Dir) {
    /** Head is at index 0. */
    var body: MutableList<Pos> = mutableListOf(start)
    var alive = true
    val head get() = body[0]

    var score = 0.0
    /** Cash items picked up this round (for profile stats). */
    var coins = 0
    var shield = false
    /** Segments still to be added by a Bloat. */
    var pendingGrowth = 0
    var hazardImmuneUntil = 0.0
    /** Timed effects: type -> play time (ms) when it wears off. */
    val until = ConcurrentHashMap<ItemType, Double>()

    fun has(type: ItemType, now: Double) = (until[type] ?: 0.0) > now
}

/** Something lying on the board. Mutable: hazards change state as time passes. */
/** Things worth a sound; the engine records them and the app plays them. */
enum class SfxEvent { GOOD, BAD, PORTAL, HAZARD, BLAST, CRASH, WIN, LOSE, DRAW, PAUSE, START }

class Item(val type: ItemType, var pos: Pos, val activeAt: Double, val expiresAt: Double?) {
    var armed = false
    var nextToggle = 0.0
    var dir = Dir.RIGHT
    var zone: List<Pos> = emptyList()
    var pair: Item? = null
}

/**
 * Pure game logic for WrapTrap, ported from the original web version (game.js).
 * No Android dependencies, so it can be unit tested on the JVM.
 *
 * Threading: [queueTurn] may be called from any thread; everything else must be
 * called from the single thread that drives [tick].
 */
class GameEngine(
    val settings: Settings,
    val gridWidth: Int,
    val gridHeight: Int,
    private val random: Random = Random.Default,
) {
    companion object {
        const val GROWTH_RATE = 3
        const val MIN_TICK_MS = 40.0
        const val BORDER_THICKNESS = 2
        const val SCORE_PER_SEGMENT = 0.1
        private val ALL_DIRS = arrayOf(Dir.UP, Dir.DOWN, Dir.LEFT, Dir.RIGHT)

        const val TELEGRAPH_MS = 900.0
        const val GHOST_MS = 5000.0
        const val FREEZE_MS = 2500.0
        const val SLOWMO_MS = 6000.0
        const val REVERSE_MS = 5000.0
        const val TURBO_MS = 4000.0
        const val FOG_MS = 6000.0
        const val CRAMP_MS = 5000.0
        const val BOMB_FUSE_MS = 3000.0
        const val METEOR_WARN_MS = 1200.0
        const val LASER_WARN_MS = 1500.0
        const val SPIKE_PERIOD_MS = 1500.0
        const val BLOAT_SEGMENTS = 5
        private const val SPAWN_CHANCE = 0.12
        private const val MIN_SPAWN_DISTANCE = 5
    }

    private val border = if (settings.wrapEdges) 1 else BORDER_THICKNESS
    val xMin = border
    val xMax = gridWidth - border - 1
    val yMin = border
    val yMax = gridHeight - border - 1
    private val playableWidth = gridWidth - border * 2
    private val playableHeight = gridHeight - border * 2

    val player1: Snake
    val player2: Snake
    /** Only present in 3- and 4-player games. */
    val player3: Snake?
    /** Only present in 4-player games. */
    val player4: Snake?

    /** Every snake in the round, in player order. */
    val snakes: List<Snake>

    var frameCount = 0
        private set
    @Volatile
    var activePlayTime = 0.0
        private set
    var gameOver = false
        private set
    var winner = Winner.NONE
        private set
    var crashes: List<Crash> = emptyList()
        private set

    private val aiMoveHistory = ArrayDeque<Dir>()
    private val pendingTurns = Array(4) { ArrayDeque<Dir>() }

    private val itemList = mutableListOf<Item>()
    val items: List<Item> get() = itemList
    /** Snakes a hazard has doomed this tick (resolved in [checkCollisions]). */
    private val doomed = mutableSetOf<Snake>()
    /** Cells the AI treats as deadly, refreshed each AI move. */
    private var danger: Set<Pos> = emptySet()

    init {
        if (settings.hasPlayer4) {
            // Two snakes race toward each other along the upper third; the other two climb from the bottom.
            val rowY = playableHeight / 3 + yMin
            player1 = Snake(Pos(xMin + 3, rowY), Dir.RIGHT)
            player2 = Snake(Pos(xMax - 3, rowY), Dir.LEFT)
            player3 = Snake(Pos(xMin + playableWidth / 3, yMax - 3), Dir.UP)
            player4 = Snake(Pos(xMax - playableWidth / 3, yMax - 3), Dir.UP)
        } else if (settings.hasPlayer3) {
            // Two snakes race toward each other along the upper third; the third climbs from the bottom centre.
            val rowY = playableHeight / 3 + yMin
            player1 = Snake(Pos(xMin + 3, rowY), Dir.RIGHT)
            player2 = Snake(Pos(xMax - 3, rowY), Dir.LEFT)
            player3 = Snake(Pos(playableWidth / 2 + xMin, yMax - 3), Dir.UP)
            player4 = null
        } else {
            val centerY = playableHeight / 2 + yMin
            player1 = Snake(Pos(xMin + 3, centerY), Dir.RIGHT)
            player2 = Snake(Pos(xMax - 3, centerY), Dir.LEFT)
            player3 = null
            player4 = null
        }
        snakes = listOfNotNull(player1, player2, player3, player4)
    }

    // ---- Input -------------------------------------------------------------

    /**
     * Queue a turn for [player] (0..3; 2 and 3 only exist in 3- and 4-player games). Turns are applied one per tick, so two quick
     * presses ("up" then "left") become two consecutive turns instead of the second
     * one silently reversing the snake into itself. A snake under Reverse turns the opposite way.
     */
    /** Sound cues raised by the latest [tick]; cleared at the start of each tick. */
    val events = ArrayList<SfxEvent>()

    fun queueTurn(player: Int, requested: Dir) {
        val snake = snakes.getOrNull(player) ?: return
        if (!snake.alive) return
        val dir = if (snake.has(ItemType.REVERSE, activePlayTime)) requested.opposite else requested
        val q = pendingTurns[player]
        synchronized(q) {
            val last = q.lastOrNull() ?: snake.direction
            if (dir == last || dir.isReverseOf(last)) return
            if (q.size < 3) q.addLast(dir)
        }
    }

    private fun applyPendingTurns(now: Double) {
        for ((i, snake) in snakes.withIndex()) {
            // Cramp: turns are only accepted on every other tick; they wait in the queue.
            if (snake.has(ItemType.CRAMP, now) && frameCount % 2 == 1) continue
            val q = pendingTurns[i]
            val next = synchronized(q) { q.removeFirstOrNull() } ?: continue
            if (snake.alive) changeDirection(snake, next)
        }
    }

    private fun clearTurns(snake: Snake) {
        val q = pendingTurns[snakes.indexOf(snake)]
        synchronized(q) { q.clear() }
    }

    private fun changeDirection(player: Snake, dir: Dir) {
        if (dir.isReverseOf(player.direction)) return
        player.direction = dir
    }

    // ---- Simulation --------------------------------------------------------

    fun tickPeriodMs(): Double {
        val start = settings.startSpeed.tickMs
        // Speed-up never pushes a round below the floor, but a start speed already faster than it is left alone.
        return max(min(MIN_TICK_MS, start), start - frameCount * settings.speedIncrease.msPerFrame)
    }

    fun currentDifficulty(): Difficulty {
        val all = Difficulty.entries
        val start = settings.startDifficulty.ordinal
        val increase = floor(activePlayTime / settings.difficultyIncrease.periodMs).toInt()
        return all[min(all.size - 1, start + increase)]
    }

    fun tick() {
        if (gameOver) return
        events.clear()

        activePlayTime += tickPeriodMs()
        frameCount++
        val now = activePlayTime
        val shouldGrow = settings.growth == GrowthMode.CONTINUOUS ||
            (settings.growth == GrowthMode.PERIODIC && frameCount % GROWTH_RATE == 0)

        applyPendingTurns(now)

        if (!settings.multiplayer) {
            changeDirection(player2, aiMove(shouldGrow))
            aiMoveHistory.addLast(player1.direction)
            if (aiMoveHistory.size > 20) aiMoveHistory.removeFirst()
        }

        val movers = snakes.filter { it.alive && canMove(it, now) }
        step(movers, shouldGrow)
        if (!gameOver) {
            // Turbo snakes take a second step in the same tick.
            val fast = movers.filter { it.alive && it.has(ItemType.TURBO, now) }
            if (fast.isNotEmpty()) step(fast, false)
        }
        if (!gameOver) {
            updateWorld(now)
            for (s in snakes) if (s.alive) itemAt(s.head)?.let { touchHazard(s, it, now) }
            checkCollisions()
        }

        for (s in snakes) if (s.alive) s.score += s.body.size * SCORE_PER_SEGMENT
        if (!gameOver) maybeSpawn(now)
    }

    private fun canMove(s: Snake, now: Double) =
        !s.has(ItemType.FREEZE, now) && !(s.has(ItemType.SLOWMO, now) && frameCount % 2 == 1)

    private fun step(movers: List<Snake>, grow: Boolean) {
        val now = activePlayTime
        for (s in movers) moveSnake(s, grow, now)
        for (s in movers) if (s.alive) pickUp(s, now)
        checkCollisions()
    }

    private fun moveSnake(player: Snake, grow: Boolean, now: Double) {
        var newHead = nextPosition(player.head, player.direction)
        // A ghost drifts through walls as if the edges wrapped.
        if (!inBounds(newHead) && player.has(ItemType.GHOST, now)) newHead = wrap(newHead)
        player.body.add(0, newHead)
        val keepTail = grow || player.pendingGrowth > 0
        if (!grow && player.pendingGrowth > 0) player.pendingGrowth--
        if (!keepTail) player.body.removeAt(player.body.lastIndex)
    }

    fun inBounds(p: Pos) = p.x in xMin..xMax && p.y in yMin..yMax

    private fun wrap(p: Pos) = Pos(
        xMin + (p.x - xMin + playableWidth) % playableWidth,
        yMin + (p.y - yMin + playableHeight) % playableHeight,
    )

    internal fun nextPosition(head: Pos, dir: Dir): Pos {
        val p = Pos(head.x + dir.dx, head.y + dir.dy)
        return if (settings.wrapEdges) wrap(p) else p
    }

    /**
     * A snake crashes if its head leaves a solid board, runs into its own body, or touches any
     * other snake (a fallen snake's body stays on the board as a wall), or if a lethal hazard
     * got it. Heads meeting in one cell crash everyone involved. A shield absorbs one crash and
     * a ghost ignores walls and bodies. The round ends when at most one snake is left standing.
     */
    private fun checkCollisions() {
        val now = activePlayTime
        val crashed = ArrayList<Snake>()
        for (s in snakes) {
            if (!s.alive) continue
            val ghost = s.has(ItemType.GHOST, now)
            val outOfBounds = !ghost && !settings.wrapEdges && !inBounds(s.head)
            val hitsBody = !ghost && (hitsSelf(s) || snakes.any { o -> o !== s && o.body.contains(s.head) })
            val hazard = s in doomed
            if (!outOfBounds && !hitsBody && !hazard) continue
            if (s.shield && !hazard) {
                s.shield = false
                if (outOfBounds) s.body[0] = wrap(s.head)
                continue
            }
            crashed.add(s)
        }
        doomed.clear()
        if (crashed.isEmpty()) return

        for (s in crashed) s.alive = false
        events.add(SfxEvent.CRASH)
        crashes = crashes + crashed.map { Crash(snakes.indexOf(it) + 1, it.head) }

        val alive = snakes.filter { it.alive }
        if (alive.size <= 1) {
            gameOver = true
            events.add(if (alive.isEmpty()) SfxEvent.DRAW else SfxEvent.WIN)
            winner = when (alive.firstOrNull()) {
                null -> Winner.DRAW
                player1 -> Winner.PLAYER1
                player2 -> Winner.PLAYER2
                player3 -> Winner.PLAYER3
                else -> Winner.PLAYER4
            }
        }
    }

    private fun hitsSelf(player: Snake): Boolean {
        val head = player.head
        for (i in 1 until player.body.size) if (player.body[i] == head) return true
        return false
    }

    // ---- Items -------------------------------------------------------------

    private fun itemAt(p: Pos): Item? = itemList.firstOrNull { it.pos == p && !it.type.isArea }

    /** Called when [s]'s head has just stepped onto a cell. */
    private fun pickUp(s: Snake, now: Double) {
        val item = itemAt(s.head) ?: return
        if (now < item.activeAt) return
        when (item.type) {
            ItemType.PORTAL -> item.pair?.let { s.body[0] = it.pos; events.add(SfxEvent.PORTAL) }
            ItemType.ROCK, ItemType.SPIKES, ItemType.ROAMER -> touchHazard(s, item, now)
            else -> {
                collect(s, item, now)
                events.add(if (item.type.category == ItemCategory.PENALTY) SfxEvent.BAD else SfxEvent.GOOD)
                itemList.remove(item)
            }
        }
    }

    private fun touchHazard(s: Snake, item: Item, now: Double) {
        if (now < item.activeAt) return
        when (item.type) {
            ItemType.ROCK, ItemType.ROAMER -> hazardHit(s, now)
            ItemType.SPIKES -> if (item.armed) hazardHit(s, now)
            else -> Unit
        }
    }

    /** A hazard got [s]: lethal (unless protected) or it costs half the snake's length. */
    private fun hazardHit(s: Snake, now: Double) {
        if (now < s.hazardImmuneUntil || s.has(ItemType.GHOST, now)) return
        if (s.shield) {
            s.shield = false
            s.hazardImmuneUntil = now + 500
            events.add(SfxEvent.GOOD)
            return
        }
        when (settings.hazardMode) {
            HazardMode.LETHAL -> doomed.add(s)
            HazardMode.PENALTY -> {
                repeat(s.body.size / 2) { s.body.removeAt(s.body.lastIndex) }
                s.hazardImmuneUntil = now + 1000
                events.add(SfxEvent.HAZARD)
            }
        }
    }

    private fun collect(s: Snake, item: Item, now: Double) {
        when (item.type) {
            ItemType.TRIM -> repeat(s.body.size / 2) { s.body.removeAt(s.body.lastIndex) }
            ItemType.SHIELD -> s.shield = true
            ItemType.GHOST -> s.until[ItemType.GHOST] = now + GHOST_MS
            ItemType.FREEZE -> for (o in snakes) if (o !== s && o.alive) o.until[ItemType.FREEZE] = now + FREEZE_MS
            ItemType.SLOWMO -> s.until[ItemType.SLOWMO] = now + SLOWMO_MS
            ItemType.CASH -> {
                s.score += settings.cashValue.points
                s.coins++
            }
            ItemType.BLOAT -> s.pendingGrowth += BLOAT_SEGMENTS
            ItemType.REVERSE -> {
                s.until[ItemType.REVERSE] = now + REVERSE_MS
                clearTurns(s)
            }
            ItemType.TURBO -> s.until[ItemType.TURBO] = now + TURBO_MS
            ItemType.FOG -> s.until[ItemType.FOG] = now + FOG_MS
            ItemType.CRAMP -> s.until[ItemType.CRAMP] = now + CRAMP_MS
            ItemType.SWAP -> {
                val others = snakes.filter { it !== s && it.alive }
                if (others.isNotEmpty()) {
                    val o = others[random.nextInt(others.size)]
                    val body = s.body; s.body = o.body; o.body = body
                    val dir = s.direction; s.direction = o.direction; o.direction = dir
                    clearTurns(s); clearTurns(o)
                }
            }
            else -> Unit
        }
    }

    private fun removeItem(item: Item) {
        itemList.remove(item)
        item.pair?.let { itemList.remove(it) }
    }

    private fun updateWorld(now: Double) {
        for (item in itemList.toList()) {
            if (item !in itemList) continue
            if (item.expiresAt != null && now >= item.expiresAt) {
                removeItem(item)
                continue
            }
            when (item.type) {
                ItemType.BOMB, ItemType.METEOR, ItemType.LASER -> if (now >= item.activeAt) {
                    detonate(item, now)
                    removeItem(item)
                }
                ItemType.SPIKES -> if (now >= item.activeAt && now >= item.nextToggle) {
                    item.armed = !item.armed
                    item.nextToggle = now + SPIKE_PERIOD_MS
                }
                ItemType.ROAMER -> if (now >= item.activeAt && frameCount % 2 == 0) moveRoamer(item)
                else -> Unit
            }
        }
    }

    /** A head in the blast is a hazard hit; any other segment in the blast gets cut off along with the tail behind it. */
    private fun detonate(item: Item, now: Double) {
        val zone = item.zone.toHashSet()
        events.add(SfxEvent.BLAST)
        for (s in snakes) {
            if (!s.alive || s.has(ItemType.GHOST, now)) continue
            if (s.head in zone) {
                hazardHit(s, now)
            } else {
                val cut = (1 until s.body.size).firstOrNull { s.body[it] in zone }
                if (cut != null) while (s.body.size > cut) s.body.removeAt(s.body.lastIndex)
            }
        }
    }

    private fun moveRoamer(item: Item) {
        val occupied = snakes.flatMap { s -> s.body.drop(1) }.toHashSet()
        fun free(d: Dir): Pos? {
            val n = nextPosition(item.pos, d)
            if (!inBounds(n) || n in occupied) return null
            val blocker = itemList.firstOrNull { it !== item && it.pos == n && !it.type.isArea }
            return if (blocker != null && blocker.type == ItemType.ROCK) null else n
        }
        free(item.dir)?.let { item.pos = it; return }
        val options = ALL_DIRS.filter { free(it) != null }
        if (options.isEmpty()) return
        item.dir = options[random.nextInt(options.size)]
        item.pos = free(item.dir)!!
    }

    // ---- Spawning ----------------------------------------------------------

    private fun cap(type: ItemType) = if (type == ItemType.ROCK) 3 else 2

    private fun logicalCount() = itemList.size - itemList.count { it.type == ItemType.PORTAL } / 2

    private fun maybeSpawn(now: Double) {
        val enabled = settings.items
        if (enabled.isEmpty()) return
        if (logicalCount() >= settings.itemFrequency.target) return
        if (random.nextDouble() > SPAWN_CHANCE) return
        val candidates = ItemType.entries.filter { it in enabled && itemList.count { i -> i.type == it } < cap(it) }
        if (candidates.isEmpty()) return
        spawn(candidates[random.nextInt(candidates.size)], now)
    }

    private fun spawn(type: ItemType, now: Double) {
        val activeAt = now + TELEGRAPH_MS
        val expires = if (type.isArea) null else settings.itemLifetime.ms?.let { activeAt + it }
        when (type) {
            ItemType.PORTAL -> {
                val a = freeCell(emptyList()) ?: return
                val b = freeCell(listOf(a), minGap = 6) ?: return
                val ia = Item(type, a, activeAt, expires)
                val ib = Item(type, b, activeAt, expires)
                ia.pair = ib; ib.pair = ia
                itemList.add(ia); itemList.add(ib)
            }
            ItemType.BOMB, ItemType.METEOR -> {
                val c = freeCell(emptyList(), minHeadDistance = 3) ?: return
                val fuse = if (type == ItemType.BOMB) BOMB_FUSE_MS else METEOR_WARN_MS
                itemList.add(Item(type, c, now + fuse, null).also { it.zone = square(c) })
            }
            ItemType.LASER -> {
                val horizontal = random.nextBoolean()
                val zone: List<Pos>
                val pos: Pos
                if (horizontal) {
                    val y = yMin + random.nextInt(playableHeight)
                    zone = (xMin..xMax).map { Pos(it, y) }
                    pos = Pos(xMin, y)
                } else {
                    val x = xMin + random.nextInt(playableWidth)
                    zone = (yMin..yMax).map { Pos(x, it) }
                    pos = Pos(x, yMin)
                }
                if (itemList.any { it.type == ItemType.LASER && it.pos == pos }) return
                itemList.add(Item(type, pos, now + LASER_WARN_MS, null).also { it.zone = zone })
            }
            else -> {
                val c = freeCell(emptyList()) ?: return
                val item = Item(type, c, activeAt, expires)
                if (type == ItemType.SPIKES) item.nextToggle = activeAt + SPIKE_PERIOD_MS
                if (type == ItemType.ROAMER) item.dir = ALL_DIRS[random.nextInt(4)]
                itemList.add(item)
            }
        }
    }

    private fun square(c: Pos): List<Pos> =
        (-1..1).flatMap { dy -> (-1..1).map { dx -> Pos(c.x + dx, c.y + dy) } }.filter(::inBounds)

    private fun freeCell(avoid: List<Pos>, minGap: Int = 0, minHeadDistance: Int = MIN_SPAWN_DISTANCE): Pos? {
        repeat(40) {
            val p = Pos(xMin + random.nextInt(playableWidth), yMin + random.nextInt(playableHeight))
            if (snakes.any { s -> s.body.contains(p) }) return@repeat
            if (itemList.any { i -> i.pos == p || p in i.zone }) return@repeat
            if (snakes.any { s -> s.alive && distance(s.head, p) < minHeadDistance }) return@repeat
            if (avoid.any { a -> distance(a, p) < minGap }) return@repeat
            return p
        }
        return null
    }

    /** Put an item on the board right now (used by tests). */
    internal fun placeItem(type: ItemType, pos: Pos, active: Boolean = true): Item {
        val at = if (active) activePlayTime else activePlayTime + TELEGRAPH_MS
        val item = Item(type, pos, at, null)
        when (type) {
            ItemType.BOMB -> { item.zone = square(pos); }
            ItemType.METEOR -> item.zone = square(pos)
            else -> Unit
        }
        itemList.add(item)
        return item
    }

    // ---- Views for the UI --------------------------------------------------

    fun itemViews(): List<ItemView> {
        val now = activePlayTime
        return itemList.map {
            ItemView(
                type = it.type,
                pos = it.pos,
                pending = now < it.activeAt,
                armed = it.armed,
                countdown = if (it.type.isArea) max(0.0, ceil((it.activeAt - now) / 1000.0)).toInt() else 0,
                zone = it.zone,
            )
        }
    }

    fun effectsOf(snake: Snake): List<ActiveEffect> {
        val now = activePlayTime
        val list = ArrayList<ActiveEffect>()
        if (snake.shield) list.add(ActiveEffect(ItemType.SHIELD, null))
        for ((type, end) in snake.until) {
            if (end > now) list.add(ActiveEffect(type, ceil((end - now) / 1000.0).toInt()))
        }
        return list.sortedBy { it.type.ordinal }
    }

    internal fun dangerCells(): Set<Pos> {
        if (itemList.isEmpty()) return emptySet()
        val cells = HashSet<Pos>()
        for (i in itemList) {
            when (i.type) {
                ItemType.ROCK, ItemType.SPIKES -> cells.add(i.pos)
                ItemType.ROAMER -> { cells.add(i.pos); cells.add(nextPosition(i.pos, i.dir)) }
                ItemType.BOMB, ItemType.METEOR, ItemType.LASER -> cells.addAll(i.zone)
                else -> Unit
            }
        }
        return cells
    }

    /** Rough worth of stepping on a cell, for the AI. */
    private fun itemValue(p: Pos): Double {
        val item = itemAt(p) ?: return 0.0
        return when (item.type) {
            ItemType.CASH -> 500.0
            ItemType.SHIELD -> 400.0
            ItemType.TRIM -> 250.0
            ItemType.GHOST, ItemType.FREEZE -> 200.0
            ItemType.SLOWMO -> 100.0
            ItemType.BLOAT, ItemType.REVERSE, ItemType.TURBO, ItemType.SWAP, ItemType.CRAMP -> -400.0
            ItemType.FOG -> -100.0
            else -> 0.0
        }
    }

    // ---- AI ----------------------------------------------------------------

    private class Projection(
        val aiBody: List<Pos>,
        val humanBody: List<Pos>,
        val aiDirection: Dir,
        val humanDirection: Dir,
        val aiCrashed: Boolean,
        val humanCrashed: Boolean,
    )

    private fun aiMove(shouldGrow: Boolean): Dir {
        danger = dangerCells()
        val difficulty = currentDifficulty()
        val index = difficulty.tier
        val validMoves = validMoves(player2.direction, player2.body, player1.body)
        if (validMoves.isEmpty()) return player2.direction
        if (difficulty.blunder > 0 && random.nextDouble() < difficulty.blunder) {
            return validMoves[random.nextInt(validMoves.size)]
        }

        var best = validMoves[0]
        var bestScore = Double.NEGATIVE_INFINITY
        for (move in validMoves) {
            val state = projectTurn(player2.body, player1.body, move, player1.direction, shouldGrow)
            var score = scoreProjectedState(state, index, difficulty)
            if (index >= 2 && !state.aiCrashed && !state.humanCrashed) {
                score += scoreFutureTurn(state, index, difficulty, difficulty.lookahead)
            }
            if (score > bestScore) {
                bestScore = score
                best = move
            }
        }
        return best
    }

    private fun validMoves(direction: Dir, body: List<Pos>, otherBody: List<Pos>): List<Dir> =
        ALL_DIRS.filter { dir ->
            if (dir.isReverseOf(direction)) return@filter false
            val next = nextPosition(body[0], dir)
            inBounds(next) && !body.contains(next) && !otherBody.contains(next) && next !in danger
        }

    private fun projectTurn(
        aiBody: List<Pos>,
        humanBody: List<Pos>,
        aiDirection: Dir,
        humanDirection: Dir,
        grow: Boolean,
    ): Projection {
        val aiHead = nextPosition(aiBody[0], aiDirection)
        val humanHead = nextPosition(humanBody[0], humanDirection)
        val nextAi = ArrayList<Pos>(aiBody.size + 1).apply { add(aiHead); addAll(aiBody) }
        val nextHuman = ArrayList<Pos>(humanBody.size + 1).apply { add(humanHead); addAll(humanBody) }
        if (!grow) {
            nextAi.removeAt(nextAi.lastIndex)
            nextHuman.removeAt(nextHuman.lastIndex)
        }

        val sameHead = aiHead == humanHead
        val aiCrashed = !inBounds(aiHead) || sameHead || aiHead in danger ||
            nextAi.containsFrom(aiHead, 1) || nextHuman.contains(aiHead)
        val humanCrashed = !inBounds(humanHead) || sameHead ||
            nextHuman.containsFrom(humanHead, 1) || nextAi.contains(humanHead)

        return Projection(nextAi, nextHuman, aiDirection, humanDirection, aiCrashed, humanCrashed)
    }

    /** True if [p] occurs in the list at or after index [from]. */
    private fun List<Pos>.containsFrom(p: Pos, from: Int): Boolean {
        for (i in from until size) if (this[i] == p) return true
        return false
    }

    private fun scoreProjectedState(state: Projection, difficultyIndex: Int, difficulty: Difficulty): Double {
        if (state.aiCrashed && state.humanCrashed) return -2500.0
        if (state.aiCrashed) return -10000.0
        if (state.humanCrashed) return 10000.0

        val aiMoves = validMoves(state.aiDirection, state.aiBody, state.humanBody)
        val humanMoves = validMoves(state.humanDirection, state.humanBody, state.aiBody)
        val aiArea = floodFill(state.aiBody[0], state.aiBody, state.humanBody, difficulty.searchDepth)
        var score = aiArea * 10.0 + aiMoves.size * 25.0 + itemValue(state.aiBody[0])

        if (difficultyIndex >= 1) {
            score -= distance(state.aiBody[0], state.humanBody[0])
        }
        if (difficultyIndex >= 2) {
            val humanArea = floodFill(state.humanBody[0], state.humanBody, state.aiBody, difficulty.searchDepth)
            score += (aiArea - humanArea) * 4.0
            score += (3 - humanMoves.size) * 100.0
            if (aiMoves.size >= 2 && humanMoves.size <= 2) score += 75.0
        }
        return score
    }

    /**
     * Best-of-my-moves, worst-case-of-their-replies value of the next [plies] turns. Below tier 3 only the
     * single most likely reply is considered. The min loop stops early once a reply is no better than the
     * best move already found (it can no longer win), which keeps the deep levels fast.
     */
    private fun scoreFutureTurn(state: Projection, difficultyIndex: Int, difficulty: Difficulty, plies: Int): Double {
        val aiMoves = validMoves(state.aiDirection, state.aiBody, state.humanBody)
        val humanMoves = predictedHumanMoves(state, difficultyIndex)
        if (aiMoves.isEmpty() || humanMoves.isEmpty()) return 0.0

        var bestFuture = Double.NEGATIVE_INFINITY
        for (aiMove in aiMoves) {
            var worst = Double.POSITIVE_INFINITY
            for (humanMove in humanMoves) {
                val future = projectTurn(state.aiBody, state.humanBody, aiMove, humanMove, false)
                var s = scoreProjectedState(future, difficultyIndex, difficulty)
                if (plies > 1 && !future.aiCrashed && !future.humanCrashed) {
                    s += scoreFutureTurn(future, difficultyIndex, difficulty, plies - 1)
                }
                if (difficultyIndex < 3) { worst = s; break }
                worst = min(worst, s)
                if (worst <= bestFuture) break
            }
            bestFuture = max(bestFuture, worst)
        }
        return bestFuture * (if (difficultyIndex >= 3) 0.65 else 0.35)
    }

    private fun predictedHumanMoves(state: Projection, difficultyIndex: Int): List<Dir> {
        val moves = validMoves(state.humanDirection, state.humanBody, state.aiBody)
        if (difficultyIndex >= 3 || moves.size < 2) return moves

        val current = state.humanDirection
        val transitions = HashMap<Dir, Int>()
        for (i in 0 until aiMoveHistory.size - 1) {
            if (aiMoveHistory[i] == current) {
                transitions.merge(aiMoveHistory[i + 1], 1, Int::plus)
            }
        }
        fun score(move: Dir) = (transitions[move] ?: 0) + (if (move == current) 1 else 0)
        // Stable sort, highest first, keep only the most likely reply.
        return moves.sortedByDescending { score(it) }.take(1)
    }

    private fun distance(a: Pos, b: Pos): Double {
        var dx = abs(a.x - b.x)
        var dy = abs(a.y - b.y)
        if (settings.wrapEdges) {
            dx = min(dx, playableWidth - dx)
            dy = min(dy, playableHeight - dy)
        }
        return (dx + dy).toDouble()
    }

    private fun floodFill(start: Pos, own: List<Pos>, other: List<Pos>, maxDepth: Int): Int {
        val blocked = HashSet<Pos>(own.size + other.size).apply { addAll(own); addAll(other) }
        val visited = HashSet<Pos>().apply { add(start) }
        val queue = ArrayList<Pos>().apply { add(start) }
        var index = 0
        var count = 0
        while (index < queue.size && count < maxDepth) {
            val pos = queue[index++]
            count++
            for (dir in ALL_DIRS) {
                val n = nextPosition(pos, dir)
                if (n !in visited && inBounds(n) && n !in blocked && n !in danger) {
                    visited.add(n)
                    queue.add(n)
                }
            }
        }
        return count
    }
}
