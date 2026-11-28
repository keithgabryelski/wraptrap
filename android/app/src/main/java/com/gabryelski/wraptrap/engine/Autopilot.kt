package com.gabryelski.wraptrap.engine

import kotlin.random.Random

/**
 * A simple steering brain for the home-screen demo: every living snake heads for the open space
 * with the most room, dodges hazards and other snakes, and nudges toward bonuses. It is
 * deliberately imperfect, so rounds end with a winner after a while.
 */
fun GameEngine.autopilot(rnd: Random) {
    val danger = dangerCells()
    val occupied = HashSet<Pos>()
    for (s in snakes) occupied.addAll(s.body)
    val living = snakes.filter { it.alive }

    for ((index, s) in snakes.withIndex()) {
        if (!s.alive) continue
        val rivalSteps = HashSet<Pos>()
        for (o in living) if (o !== s) for (d in Dir.entries) rivalSteps.add(nextPosition(o.head, d))

        var best = s.direction
        var bestScore = Double.NEGATIVE_INFINITY
        for (d in Dir.entries) {
            if (d.isReverseOf(s.direction)) continue
            val p = nextPosition(s.head, d)
            if (!inBounds(p) || p in occupied || p in danger) continue
            var score = roomFrom(p, occupied, danger).toDouble()
            if (d == s.direction) score += 3
            if (p in rivalSteps) score -= 40
            score += rnd.nextDouble() * 2
            items.firstOrNull { it.pos == p }?.let { item ->
                score += when {
                    item.type == ItemType.CASH -> 60
                    item.type.category == ItemCategory.BONUS -> 30
                    item.type.category == ItemCategory.PENALTY -> -25
                    else -> 0
                }
            }
            if (score > bestScore) { bestScore = score; best = d }
        }
        // A rare slip keeps the rounds from lasting forever.
        if (rnd.nextDouble() < 0.01) best = Dir.entries.filter { !it.isReverseOf(s.direction) }.random(rnd)
        if (best != s.direction) {
            val steer = if (s.has(ItemType.REVERSE, activePlayTime)) best.opposite else best
            queueTurn(index, steer)
        }
    }
}

private fun GameEngine.roomFrom(start: Pos, occupied: Set<Pos>, danger: Set<Pos>, limit: Int = 120): Int {
    val seen = HashSet<Pos>()
    val queue = ArrayDeque<Pos>()
    seen.add(start); queue.addLast(start)
    while (queue.isNotEmpty() && seen.size < limit) {
        val c = queue.removeFirst()
        for (d in Dir.entries) {
            val n = nextPosition(c, d)
            if (inBounds(n) && n !in occupied && n !in danger && seen.add(n)) queue.addLast(n)
        }
    }
    return seen.size
}
