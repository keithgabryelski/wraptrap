package com.gabryelski.wraptrap.engine

enum class ItemCategory(val label: String) {
    BONUS("Bonuses"),
    PENALTY("Penalties"),
    HAZARD("Hazards"),
    NEUTRAL("Portals"),
}

/** Everything that can appear on the board during a round. */
enum class ItemType(
    override val label: String,
    val category: ItemCategory,
    /** Short symbol drawn on the item. */
    val glyph: String,
    val help: String,
) : Labeled {
    TRIM("Trim", ItemCategory.BONUS, "✂", "Cuts your tail in half."),
    SHIELD("Shield", ItemCategory.BONUS, "◈", "Survive one crash."),
    GHOST("Ghost", ItemCategory.BONUS, "◌", "Pass through snakes and walls for 5 seconds."),
    FREEZE("Freeze", ItemCategory.BONUS, "❄", "Every other snake is frozen in place for 2.5 seconds."),
    SLOWMO("Slow-mo", ItemCategory.BONUS, "◔", "Your snake moves at half speed for 6 seconds."),
    CASH("Cash", ItemCategory.BONUS, "\$", "Adds points to your score."),

    BLOAT("Bloat", ItemCategory.PENALTY, "+5", "You grow 5 segments."),
    REVERSE("Reverse", ItemCategory.PENALTY, "⇄", "Your controls are inverted for 5 seconds."),
    TURBO("Turbo", ItemCategory.PENALTY, "↯", "Your snake moves at double speed for 4 seconds."),
    FOG("Fog", ItemCategory.PENALTY, "☁", "Your tail fades from view for 6 seconds."),
    SWAP("Swap", ItemCategory.PENALTY, "⇆", "You trade places with another snake."),
    CRAMP("Cramp", ItemCategory.PENALTY, "≋", "You can only turn every other move for 5 seconds."),

    ROCK("Rock", ItemCategory.HAZARD, "■", "A solid block. Don't touch it."),
    SPIKES("Spikes", ItemCategory.HAZARD, "▲", "Pop up and retract. Only dangerous while raised."),
    BOMB("Bomb", ItemCategory.HAZARD, "●", "Explodes after 3 seconds, hitting a 3×3 area."),
    METEOR("Meteor", ItemCategory.HAZARD, "✛", "Crashes down on a marked 3×3 area."),
    LASER("Laser", ItemCategory.HAZARD, "↔", "Sweeps a marked row or column."),
    ROAMER("Roamer", ItemCategory.HAZARD, "☻", "A creature that wanders the board."),

    PORTAL("Portal", ItemCategory.NEUTRAL, "◎", "Enter one portal and come out of its twin.");

    /** Hazards that resolve on their own after a warning instead of sitting on the board. */
    val isArea get() = this == BOMB || this == METEOR || this == LASER
}

/** Snapshot of one item for the UI. */
class ItemView(
    val type: ItemType,
    val pos: Pos,
    /** Not active yet (about to appear, or an area hazard still counting down). */
    val pending: Boolean,
    /** Spikes that are currently raised. */
    val armed: Boolean,
    /** Whole seconds until an area hazard fires. */
    val countdown: Int,
    /** Cells an area hazard will hit. */
    val zone: List<Pos>,
)

/** A status effect on a snake; [secondsLeft] is null for effects that last until used (shield). */
class ActiveEffect(val type: ItemType, val secondsLeft: Int?)

enum class ItemFrequency(override val label: String, val target: Int) : Labeled {
    FEW("Few", 2),
    NORMAL("Normal", 4),
    MANY("Many", 7),
}

enum class HazardMode(override val label: String) : Labeled {
    LETHAL("Lethal"),
    PENALTY("Lose half your length"),
}

enum class ItemLifetime(override val label: String, val ms: Double?) : Labeled {
    NEVER("Until touched", null),
    SECONDS_10("10 sec", 10_000.0),
    SECONDS_20("20 sec", 20_000.0),
    SECONDS_40("40 sec", 40_000.0),
}

enum class CashValue(override val label: String, val points: Int) : Labeled {
    P50("\$50", 50),
    P100("\$100", 100),
    P250("\$250", 250),
    P500("\$500", 500),
}
