package com.gabryelski.wraptrap.profile

import org.junit.Assert.assertEquals
import org.junit.Test

class StatsTest {
    @Test
    fun recordsEachOutcomeAndCoins() {
        val s = Stats()
            .record(Outcome.WIN, 3)
            .record(Outcome.DRAW, 0)
            .record(Outcome.LOSS, 2)
            .record(Outcome.LOSS, 1)
        assertEquals(Stats(games = 4, wins = 1, draws = 1, losses = 2, coins = 6), s)
    }
}
