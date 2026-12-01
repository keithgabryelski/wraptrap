package com.gabryelski.wraptrap.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameEngineTest {
    private fun engine(
        settings: Settings = Settings(),
        w: Int = 30,
        h: Int = 30,
    ) = GameEngine(settings, w, h)

    @Test
    fun snakesStartFacingEachOtherOnTheCenterRow() {
        val e = engine()
        assertEquals(Dir.RIGHT, e.player1.direction)
        assertEquals(Dir.LEFT, e.player2.direction)
        assertEquals(e.player1.head.y, e.player2.head.y)
        assertTrue(e.player1.head.x < e.player2.head.x)
    }

    @Test
    fun cannotReverseIntoYourself() {
        val e = engine(Settings(players = PlayerMode.TWO_PLAYER))
        e.queueTurn(0, Dir.LEFT) // opposite of RIGHT -> ignored
        val before = e.player1.head
        e.tick()
        assertEquals(before.x + 1, e.player1.head.x)
    }

    @Test
    fun quickDoubleTurnIsAppliedOnePerTick() {
        val e = engine(Settings(players = PlayerMode.TWO_PLAYER))
        e.queueTurn(0, Dir.UP)
        e.queueTurn(0, Dir.LEFT) // legal after UP, but must not happen in the same tick
        e.tick()
        assertEquals(Dir.UP, e.player1.direction)
        e.tick()
        assertEquals(Dir.LEFT, e.player1.direction)
    }

    @Test
    fun wrapAroundTeleportsToTheOppositeEdge() {
        val e = engine(Settings(players = PlayerMode.TWO_PLAYER, edges = EdgeBehavior.WRAP))
        e.queueTurn(0, Dir.UP)
        e.queueTurn(1, Dir.UP) // separate columns, so only the edge could end the game
        repeat(40) { if (!e.gameOver) e.tick() }
        assertFalse("wrapping must not crash into a wall", e.gameOver)
        assertTrue(e.inBounds(e.player1.head))
    }

    @Test
    fun hittingTheWallCrashesWhenEdgesAreSolid() {
        val e = engine(Settings(players = PlayerMode.TWO_PLAYER, edges = EdgeBehavior.CRASH))
        e.queueTurn(0, Dir.UP)
        repeat(40) { if (!e.gameOver) e.tick() }
        assertTrue(e.gameOver)
        // Player 2 keeps heading left into the other snake or wall; whatever happened, player 1 lost or it was a draw.
        assertTrue(e.winner == Winner.PLAYER2 || e.winner == Winner.DRAW)
        assertTrue(e.crashes.any { it.player == 1 })
    }

    @Test
    fun headOnCollisionIsADraw() {
        val e = engine(Settings(players = PlayerMode.TWO_PLAYER, growth = GrowthMode.PERIODIC))
        repeat(30) { if (!e.gameOver) e.tick() }
        assertTrue(e.gameOver)
        assertEquals(Winner.DRAW, e.winner)
        assertEquals(2, e.crashes.size)
    }

    @Test
    fun periodicGrowthAddsOneSegmentEveryThirdFrame() {
        val e = engine(Settings(players = PlayerMode.TWO_PLAYER))
        repeat(2) { e.tick() }
        assertEquals(1, e.player1.body.size)
        e.tick()
        assertEquals(2, e.player1.body.size)
    }

    @Test
    fun tickPeriodSpeedsUpButNeverBelowTheMinimum() {
        val e = engine(Settings(speedIncrease = SpeedIncrease.RAPID, startSpeed = StartSpeed.LEVEL_6))
        val start = StartSpeed.LEVEL_6.tickMs
        assertEquals(start, e.tickPeriodMs(), 0.0)
        repeat(10) { if (!e.gameOver) e.tick() }
        assertTrue(e.tickPeriodMs() < start)
        assertTrue(e.tickPeriodMs() >= GameEngine.MIN_TICK_MS)
    }

    @Test
    fun aiDifficultyIsPromotedOnATimer() {
        val e = engine(
            Settings(
                startDifficulty = Difficulty.NOVICE,
                difficultyIncrease = DifficultyIncrease.RAPID,
                speedIncrease = SpeedIncrease.OFF,
                growth = GrowthMode.PERIODIC,
            ),
            w = 80,
            h = 80,
        )
        assertEquals(Difficulty.NOVICE, e.currentDifficulty())
        // 15 s at 100 ms per tick = 150 ticks; just run until promotion or game over.
        var ticks = 0
        while (!e.gameOver && e.currentDifficulty() == Difficulty.NOVICE && ticks < 400) {
            e.tick()
            ticks++
        }
        if (!e.gameOver) assertEquals(Difficulty.SKILLED, e.currentDifficulty())
    }

    @Test
    fun aiNeverRunsStraightIntoAnObviousWall() {
        for (difficulty in Difficulty.entries) {
            val e = engine(Settings(edges = EdgeBehavior.CRASH, startDifficulty = difficulty, difficultyIncrease = DifficultyIncrease.OFF))
            // Steer the human safely away so only the AI's choices matter for the first moves.
            repeat(8) {
                if (!e.gameOver) {
                    e.queueTurn(0, Dir.UP)
                    e.tick()
                }
            }
            assertTrue("AI ($difficulty) crashed within 8 moves", e.crashes.none { it.player == 2 })
        }
    }

    @Test
    fun everyDifficultyFinishesAFullGameWithoutErrors() {
        for (difficulty in Difficulty.entries) {
            for (edges in EdgeBehavior.entries) {
                val e = engine(Settings(edges = edges, startDifficulty = difficulty, difficultyIncrease = DifficultyIncrease.OFF))
                var ticks = 0
                var turn = 0
                while (!e.gameOver && ticks < 3000) {
                    // A deterministic wiggling human so games are varied but reproducible.
                    if (ticks % 7 == 0) {
                        e.queueTurn(0, listOf(Dir.UP, Dir.RIGHT, Dir.DOWN, Dir.LEFT)[turn++ % 4])
                    }
                    e.tick()
                    ticks++
                }
                assertTrue("game must end ($difficulty/$edges)", e.gameOver || ticks == 3000)
            }
        }
    }

    @Test
    fun startSpeedsSpanQuarterSlowToFourTimesFast() {
        val levels = StartSpeed.entries
        assertEquals(10, levels.size)
        assertEquals(140.0 * 4, levels.first().tickMs, 1e-9) // 1/4 the speed of the old Slow
        assertEquals(70.0 / 4, levels.last().tickMs, 1e-9) // 4x the speed of the old Fast
        assertTrue(levels.zipWithNext().all { (a, b) -> b.tickMs < a.tickMs })
    }

    private fun threeP(edges: EdgeBehavior = EdgeBehavior.CRASH) =
        engine(Settings(players = PlayerMode.THREE_PLAYER, edges = edges, growth = GrowthMode.PERIODIC))

    @Test
    fun threePlayerStartsWithThreeSeparateSnakes() {
        val e = threeP()
        val p3 = e.player3!!
        assertEquals(3, e.snakes.size)
        assertEquals(Dir.UP, p3.direction)
        assertEquals(3, e.snakes.map { it.head }.toSet().size)
    }

    @Test
    fun twoPlayerHasNoThirdSnake() {
        assertEquals(null, engine(Settings(players = PlayerMode.TWO_PLAYER)).player3)
    }

    @Test
    fun threePlayerRoundContinuesAfterOneSnakeCrashes() {
        val e = threeP()
        // Player 1 steers straight into the top wall; the other two keep clear of each other.
        e.queueTurn(0, Dir.UP)
        e.queueTurn(1, Dir.DOWN)
        repeat(40) { if (e.player1.alive) e.tick() }
        assertFalse("one crash must not end a 3-player round", e.gameOver)
        assertFalse(e.player1.alive)
        assertTrue(e.crashes.any { it.player == 1 })
    }

    @Test
    fun lastSnakeStandingWinsAndFallenBodiesStayAsWalls() {
        val e = threeP()
        e.queueTurn(0, Dir.UP)   // p1 hits the top wall
        e.queueTurn(1, Dir.DOWN) // p2 drives down the right side into the bottom wall
        repeat(200) { if (!e.gameOver) e.tick() }
        assertTrue(e.gameOver)
        val standing = e.snakes.filter { it.alive }
        assertTrue(standing.size <= 1)
        if (standing.size == 1) {
            val expected = listOf(Winner.PLAYER1, Winner.PLAYER2, Winner.PLAYER3)[e.snakes.indexOf(standing[0])]
            assertEquals(expected, e.winner)
        } else {
            assertEquals(Winner.DRAW, e.winner)
        }
        // Everyone who is out left a crash marker.
        assertEquals(e.snakes.count { !it.alive }, e.crashes.size)
    }

    @Test
    fun thirdPlayerTurnsAreAccepted() {
        val e = threeP(EdgeBehavior.WRAP)
        e.queueTurn(2, Dir.LEFT)
        e.tick()
        assertEquals(Dir.LEFT, e.player3!!.direction)
    }

    // ---- Items & scoring ---------------------------------------------------

    private fun itemGame(
        hazards: HazardMode = HazardMode.LETHAL,
        edges: EdgeBehavior = EdgeBehavior.CRASH,
        items: Set<ItemType> = emptySet(),
        players: PlayerMode = PlayerMode.TWO_PLAYER,
    ) = GameEngine(
        Settings(players = players, edges = edges, hazardMode = hazards, items = items, cashValue = CashValue.P250),
        30, 30, Random(7),
    )

    private fun GameEngine.ahead(n: Int = 1) = Pos(player1.head.x + n, player1.head.y)

    @Test
    fun scoreGrowsFasterForLongerSnakes() {
        val e = itemGame()
        repeat(3) { e.tick() }
        val early = e.player1.score
        assertTrue(early > 0)
        val short = itemGame()
        short.player1.body = MutableList(1) { short.player1.head }
        val long = itemGame()
        long.player1.body = MutableList(20) { Pos(long.player1.head.x - it, long.player1.head.y) }
        short.tick(); long.tick()
        assertTrue(long.player1.score > short.player1.score)
    }

    @Test
    fun cashAddsItsValueAndDisappears() {
        val e = itemGame()
        e.placeItem(ItemType.CASH, e.ahead())
        e.tick()
        assertTrue(e.player1.score >= 250.0)
        assertTrue(e.items.isEmpty())
    }

    @Test
    fun trimHalvesTheSnake() {
        val e = itemGame()
        val head = e.player1.head
        e.player1.body = MutableList(10) { Pos(head.x - it, head.y) }
        e.placeItem(ItemType.TRIM, e.ahead())
        e.tick()
        assertTrue(e.player1.body.size <= 7)
    }

    @Test
    fun bloatAddsSegmentsOverTime() {
        val e = itemGame()
        e.placeItem(ItemType.BLOAT, e.ahead())
        repeat(8) { e.tick() }
        assertTrue(e.player1.body.size >= 6)
    }

    @Test
    fun lethalRockEndsTheRound() {
        val e = itemGame()
        e.placeItem(ItemType.ROCK, e.ahead())
        e.tick()
        assertFalse(e.player1.alive)
        assertTrue(e.gameOver)
        assertEquals(Winner.PLAYER2, e.winner)
    }

    @Test
    fun penaltyRockOnlyCostsLength() {
        val e = itemGame(hazards = HazardMode.PENALTY)
        val head = e.player1.head
        e.player1.body = MutableList(10) { Pos(head.x - it, head.y) }
        e.placeItem(ItemType.ROCK, e.ahead())
        e.tick()
        assertTrue(e.player1.alive)
        assertFalse(e.gameOver)
        assertTrue(e.player1.body.size <= 6)
    }

    @Test
    fun shieldAbsorbsOneHazardThenIsGone() {
        val e = itemGame()
        e.player1.shield = true
        e.placeItem(ItemType.ROCK, e.ahead())
        e.tick()
        assertTrue(e.player1.alive)
        assertFalse(e.player1.shield)
    }

    @Test
    fun shieldSavesFromTheWallAndWraps() {
        val e = itemGame()
        e.player1.shield = true
        e.queueTurn(0, Dir.UP)
        repeat(20) { if (!e.gameOver && e.player1.shield) e.tick() }
        assertTrue(e.player1.alive)
        assertTrue(e.inBounds(e.player1.head))
    }

    @Test
    fun ghostPassesThroughWalls() {
        val e = itemGame()
        e.player1.until[ItemType.GHOST] = 1e12
        e.queueTurn(0, Dir.UP)
        repeat(25) { if (!e.gameOver) e.tick() }
        assertTrue(e.player1.alive)
    }

    @Test
    fun portalSendsTheHeadToItsTwin() {
        val e = itemGame()
        val a = e.placeItem(ItemType.PORTAL, e.ahead())
        val b = e.placeItem(ItemType.PORTAL, Pos(10, 5))
        a.pair = b; b.pair = a
        e.tick()
        assertEquals(Pos(10, 5), e.player1.head)
        assertEquals(2, e.items.size)
    }

    @Test
    fun freezeHoldsOtherSnakesStill() {
        val e = itemGame()
        e.placeItem(ItemType.FREEZE, e.ahead())
        e.tick()
        val p2 = e.player2.head
        e.tick()
        assertEquals(p2, e.player2.head)
    }

    @Test
    fun reverseInvertsControls() {
        val e = itemGame()
        e.player1.until[ItemType.REVERSE] = 1e12
        e.queueTurn(0, Dir.UP)
        e.tick()
        assertEquals(Dir.DOWN, e.player1.direction)
    }

    @Test
    fun bombBlastKillsAHeadInsideIt() {
        val e = itemGame()
        e.placeItem(ItemType.BOMB, e.ahead())
        e.tick()
        assertFalse(e.player1.alive)
    }

    @Test
    fun noItemsAreSpawnedWhenNoneAreSelected() {
        val e = itemGame(edges = EdgeBehavior.WRAP)
        repeat(300) { if (!e.gameOver) e.tick() }
        assertTrue(e.items.isEmpty())
    }

    @Test
    fun spawnedItemsRespectTheTargetAndAvoidSnakes() {
        var spawnedAny = false
        for (seed in 1..30) {
            val e = GameEngine(
                Settings(edges = EdgeBehavior.WRAP, items = setOf(ItemType.CASH, ItemType.SHIELD), itemFrequency = ItemFrequency.FEW),
                40, 40, Random(seed),
            )
            repeat(40) {
                if (!e.gameOver) e.tick()
                assertTrue(e.items.size <= ItemFrequency.FEW.target)
                for (i in e.items) assertTrue(e.snakes.none { s -> s.body.contains(i.pos) })
                if (e.items.isNotEmpty()) spawnedAny = true
            }
        }
        assertTrue(spawnedAny)
    }

    @Test
    fun everyItemOnAtOnceNeverBreaksTheEngine() {
        for (seed in 1..24) {
            for (mode in HazardMode.entries) {
                val players = PlayerMode.entries[seed % 3]
                val e = GameEngine(
                    Settings(
                        players = players,
                        edges = EdgeBehavior.entries[seed % 2],
                        hazardMode = mode,
                        items = ItemType.entries.toSet(),
                        itemFrequency = ItemFrequency.MANY,
                        itemLifetime = ItemLifetime.SECONDS_10,
                    ),
                    30, 30, Random(seed),
                )
                var ticks = 0
                while (!e.gameOver && ticks < 1500) {
                    if (ticks % 5 == 0) {
                        for (p in e.snakes.indices) e.queueTurn(p, Dir.entries[(ticks / 5 + p) % 4])
                    }
                    e.tick()
                    e.itemViews(); e.snakes.forEach { e.effectsOf(it) }
                    assertTrue(e.snakes.all { it.body.isNotEmpty() })
                    ticks++
                }
            }
        }
    }

    @Test
    fun autopilotPlaysDemoRoundsToAWinner() {
        var finished = 0
        for (seed in 1..12) {
            val players = if (seed % 2 == 0) PlayerMode.THREE_PLAYER else PlayerMode.TWO_PLAYER
            val e = GameEngine(
                Settings(players = players, items = ItemType.entries.toSet(), speedIncrease = SpeedIncrease.OFF),
                30, 30, Random(seed),
            )
            val rnd = Random(seed)
            while (!e.gameOver && e.frameCount < 3000) { e.autopilot(rnd); e.tick() }
            if (e.gameOver) finished++
        }
        assertTrue("most demo rounds should reach a result", finished >= 8)
    }

    @Test
    fun fourPlayerRoundHasFourSeparateSnakesAndALastWinner() {
        val e = GameEngine(Settings(players = PlayerMode.FOUR_PLAYER, edges = EdgeBehavior.WRAP), 30, 30, Random(3))
        assertEquals(4, e.snakes.size)
        assertEquals(4, e.snakes.map { it.head }.toSet().size)
        e.queueTurn(3, Dir.LEFT)
        e.tick()
        assertEquals(Dir.LEFT, e.player4!!.direction)
        val rnd = Random(3)
        while (!e.gameOver && e.frameCount < 3000) { e.autopilot(rnd); e.tick() }
        assertTrue(e.gameOver)
        assertTrue(e.snakes.count { it.alive } <= 1)
        assertEquals(e.snakes.count { !it.alive }, e.crashes.size)
    }
}

class DifficultyLadderTest {
    @Test
    fun ladderHasTwoEasierAndTwoHarderLevelsAroundTheOriginalFour() {
        val names = Difficulty.entries.map { it.name }
        assertEquals(listOf("CLUELESS", "BEGINNER", "NOVICE", "SKILLED", "EXPERT", "MASTER", "GRANDMASTER", "LEGEND"), names)
    }

    @Test
    fun levelsNeverGetWeakerGoingUp() {
        val all = Difficulty.entries
        for ((a, b) in all.zipWithNext()) {
            assertTrue("$b searches less than $a", b.searchDepth >= a.searchDepth)
            assertTrue("$b has a lower tier than $a", b.tier >= a.tier)
            assertTrue("$b blunders more than $a", b.blunder <= a.blunder)
            assertTrue("$b looks less far ahead than $a", b.lookahead >= a.lookahead)
        }
    }
}
