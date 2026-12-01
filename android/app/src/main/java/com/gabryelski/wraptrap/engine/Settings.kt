package com.gabryelski.wraptrap.engine

/** A choice shown in the options screen. */
interface Labeled {
    val label: String
}

enum class EdgeBehavior(override val label: String) : Labeled {
    CRASH("Crash"),
    WRAP("Wrap around"),
}

enum class GrowthMode(override val label: String) : Labeled {
    PERIODIC("Periodic"),
    CONTINUOUS("Continuous"),
}

enum class PlayerMode(override val label: String) : Labeled {
    VS_AI("Human vs AI"),
    TWO_PLAYER("2-Player"),
    THREE_PLAYER("3-Player"),
    FOUR_PLAYER("4-Player"),
}

/** Which snake the TV remote's D-pad (and a keyboard's arrow keys) steers in multiplayer games. */
enum class RemoteControl(override val label: String, val player: Int?) : Labeled {
    GREEN("Green", 0),
    RED("Red", 1),
    BLUE("Blue", 2),
    PINK("Pink", 3),
    OFF("Off", null),
}

/**
 * Ten start speeds on a geometric scale. Level 1 runs at 1/4 the speed of the old "Slow"
 * (140 ms/tick -> 560 ms) and level 10 at 4x the old "Fast" (70 ms -> 17.5 ms), so each
 * step is about 1.47x faster than the last.
 */
/** Tick period for start-speed level 1..10: geometric from 560 ms down to 17.5 ms. */
private fun level(n: Int): Double = 560.0 * Math.pow(17.5 / 560.0, (n - 1) / 9.0)

enum class StartSpeed(override val label: String, val tickMs: Double) : Labeled {
    LEVEL_1("1 (slowest)", level(1)),
    LEVEL_2("2", level(2)),
    LEVEL_3("3", level(3)),
    LEVEL_4("4", level(4)),
    LEVEL_5("5", level(5)),
    LEVEL_6("6", level(6)),
    LEVEL_7("7", level(7)),
    LEVEL_8("8", level(8)),
    LEVEL_9("9", level(9)),
    LEVEL_10("10 (fastest)", level(10)),
}

/** Milliseconds shaved off the tick period for every frame played. */
enum class SpeedIncrease(override val label: String, val msPerFrame: Double) : Labeled {
    OFF("Off", 0.0),
    GRADUAL("Gradual", 0.05),
    RAPID("Rapid", 0.2),
}

/**
 * AI skill levels, weakest first (the order is the promotion ladder for [DifficultyIncrease]).
 * [searchDepth]: how many open cells the AI counts when judging a move.
 * [tier]: which evaluation features are on (0 = basic, 3 = full opponent modelling).
 * [blunder]: chance per decision of picking a random safe move instead of the best one.
 * [lookahead]: plies of "my move, your reply" searched past the immediate move (tier 2+ only).
 */
enum class Difficulty(
    override val label: String,
    val searchDepth: Int,
    val tier: Int,
    val blunder: Double = 0.0,
    val lookahead: Int = 1,
) : Labeled {
    CLUELESS("Clueless", 20, 0, blunder = 0.35),
    BEGINNER("Beginner", 40, 0, blunder = 0.15),
    NOVICE("Novice", 60, 0),
    SKILLED("Skilled", 100, 1),
    EXPERT("Expert", 150, 2),
    MASTER("Master", 200, 3),
    GRANDMASTER("Grandmaster", 300, 3, lookahead = 2),
    LEGEND("Legend", 600, 3, lookahead = 3),
}

/** How often the AI is promoted to the next [Difficulty]. */
enum class DifficultyIncrease(override val label: String, val periodMs: Double) : Labeled {
    OFF("Off", Double.POSITIVE_INFINITY),
    GRADUAL("Every 30s", 30_000.0),
    RAPID("Every 15s", 15_000.0),
}

data class Settings(
    val edges: EdgeBehavior = EdgeBehavior.WRAP,
    val growth: GrowthMode = GrowthMode.PERIODIC,
    val players: PlayerMode = PlayerMode.VS_AI,
    val remote: RemoteControl = RemoteControl.RED,
    val startSpeed: StartSpeed = StartSpeed.LEVEL_5,
    val speedIncrease: SpeedIncrease = SpeedIncrease.GRADUAL,
    val startDifficulty: Difficulty = Difficulty.SKILLED,
    val difficultyIncrease: DifficultyIncrease = DifficultyIncrease.GRADUAL,
    val showDetails: Boolean = false,
    /** Which items may appear. Empty means a plain round with no items at all. */
    val items: Set<ItemType> = emptySet(),
    val itemFrequency: ItemFrequency = ItemFrequency.NORMAL,
    val hazardMode: HazardMode = HazardMode.LETHAL,
    val itemLifetime: ItemLifetime = ItemLifetime.SECONDS_20,
    val cashValue: CashValue = CashValue.P100,
    val sound: Boolean = true,
) {
    val wrapEdges get() = edges == EdgeBehavior.WRAP
    /** True when every snake is steered by a person (no AI). */
    val multiplayer get() = players != PlayerMode.VS_AI
    val playerCount get() = when (players) {
        PlayerMode.FOUR_PLAYER -> 4
        PlayerMode.THREE_PLAYER -> 3
        else -> 2
    }
    /** True when a third (blue) snake is in the round. */
    val hasPlayer3 get() = players == PlayerMode.THREE_PLAYER || players == PlayerMode.FOUR_PLAYER
    /** True when a fourth (pink) snake is in the round. */
    val hasPlayer4 get() = players == PlayerMode.FOUR_PLAYER
}
