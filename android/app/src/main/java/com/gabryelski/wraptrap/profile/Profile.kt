package com.gabryelski.wraptrap.profile

/** How one round ended for one player. */
enum class Outcome { WIN, DRAW, LOSS }

/** Lifetime counters for a profile. Only completed games count (not quit / restarted ones). */
data class Stats(
    val games: Int = 0,
    val wins: Int = 0,
    val draws: Int = 0,
    val losses: Int = 0,
    val coins: Int = 0,
) {
    fun record(outcome: Outcome, coinsCollected: Int) = copy(
        games = games + 1,
        wins = wins + if (outcome == Outcome.WIN) 1 else 0,
        draws = draws + if (outcome == Outcome.DRAW) 1 else 0,
        losses = losses + if (outcome == Outcome.LOSS) 1 else 0,
        coins = coins + coinsCollected,
    )
}

/**
 * A local profile: a name plus lifetime stats, stored on this device only. The four built-in
 * guest profiles (ids starting with "guest-") are permanent and can't be renamed or deleted.
 */
data class Profile(
    val id: String,
    val name: String,
    val stats: Stats = Stats(),
) {
    val isGuest get() = id.startsWith("guest-")
}
