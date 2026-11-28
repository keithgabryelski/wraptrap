package com.gabryelski.wraptrap.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.gabryelski.wraptrap.engine.ItemCategory
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gabryelski.wraptrap.GameViewModel
import com.gabryelski.wraptrap.OptionsPage
import com.gabryelski.wraptrap.Screen
import com.gabryelski.wraptrap.engine.CashValue
import com.gabryelski.wraptrap.engine.HazardMode
import com.gabryelski.wraptrap.engine.ItemFrequency
import com.gabryelski.wraptrap.engine.ItemLifetime
import com.gabryelski.wraptrap.engine.ItemType
import com.gabryelski.wraptrap.engine.Difficulty
import com.gabryelski.wraptrap.engine.DifficultyIncrease
import com.gabryelski.wraptrap.engine.EdgeBehavior
import com.gabryelski.wraptrap.engine.GrowthMode
import com.gabryelski.wraptrap.engine.Labeled
import com.gabryelski.wraptrap.engine.PlayerMode
import com.gabryelski.wraptrap.engine.RemoteControl
import com.gabryelski.wraptrap.engine.Settings
import com.gabryelski.wraptrap.engine.SpeedIncrease
import com.gabryelski.wraptrap.engine.StartSpeed

/** One row on an options page. Rows can hide themselves or grey out when they do not apply. */
private sealed interface OptionRow {
    data class Header(val title: String) : OptionRow
    /** One focusable icon per item; OK toggles it on or off. */
    object Icons : OptionRow
    /** Read-only line of text. */
    class Info(val title: String, val text: (Settings) -> String, val visible: (Settings) -> Boolean = { true }) : OptionRow
    class Choice<T : Labeled>(
        val title: String,
        val help: String,
        val choices: List<T>,
        val selected: (Settings) -> T,
        val apply: (Settings, T) -> Settings,
        /** For long ordered scales: labels for the low and high end, shown instead of one chip per value. */
        val scaleEnds: Pair<String, String>? = null,
        val visible: (Settings) -> Boolean = { true },
        val enabled: (Settings) -> Boolean = { true },
    ) : OptionRow
    /** Runs [open] when chosen; [summary] is shown on the right. */
    class Link(
        val title: String,
        val help: String,
        val summary: (Settings) -> String,
        val open: (GameViewModel) -> Unit,
        val danger: Boolean = false,
    ) : OptionRow
}

private val remoteRow = OptionRow.Choice("TV remote steers", "Which snake the TV remote's D-pad (and keyboard arrow keys) controls in multiplayer games. Against the AI the remote always steers you.",
    RemoteControl.entries, { it.remote }, { s, v -> s.copy(remote = v) }, visible = { it.multiplayer })
private val itemsOn = { s: Settings -> s.items.isNotEmpty() }

private val playersRow = OptionRow.Choice("Players", "Human vs AI: you play the computer. 2-Player: keyboard (WASD for green) or two gamepads. 3-Player adds a blue snake (IJKL or a third gamepad) and 4-Player a pink one (TFGH or a fourth gamepad). The last snake alive wins.",
    PlayerMode.entries, { it.players }, { s, v -> s.copy(players = v) })
private val speedRow = OptionRow.Choice("Start speed", "How fast the snakes move when a round starts, from 1 (slowest) to 10 (fastest). Press left or right to change it.",
    StartSpeed.entries, { it.startSpeed }, { s, v -> s.copy(startSpeed = v) }, scaleEnds = "Slow" to "Fast")

private enum class ItemsMaster(override val label: String) : Labeled { OFF("None"), ON("On") }

/** Top level: the options people change most, then one row per category with its current state. */
private val HubRows: List<OptionRow> = listOf(
    playersRow,
    speedRow,
    OptionRow.Choice("Items", "Turn items on or off. On enables every item; fine-tune which ones under Items below.",
        ItemsMaster.entries,
        { if (it.items.isEmpty()) ItemsMaster.OFF else ItemsMaster.ON },
        { s, v -> if (v == ItemsMaster.OFF) s.copy(items = emptySet()) else if (s.items.isEmpty()) s.copy(items = ItemType.entries.toSet()) else s }),
    OptionRow.Choice("Sound", "Game sound effects. Off mutes everything. You can also mute from the pause menu.",
        OnOff.entries,
        { if (it.sound) OnOff.ON else OnOff.OFF },
        { s, v -> s.copy(sound = v == OnOff.ON) }),
    OptionRow.Header("More options"),
    OptionRow.Link("Game", "Edges, growth and the detailed-stats display.",
        { "${it.edges.label} · ${it.growth.label}" }, { it.openOptions(OptionsPage.GAME) }),
    OptionRow.Link("Items", "Which items appear, how many, hazards, timeouts and cash value.",
        { if (it.items.isEmpty()) "None" else "${it.items.size} of ${ItemType.entries.size} on · ${it.itemFrequency.label}" }, { it.openOptions(OptionsPage.ITEMS) }),
    OptionRow.Link("Speed and AI", "How the game speeds up, and how smart the computer opponent is.",
        { s -> "Speed ${StartSpeed.entries.indexOf(s.startSpeed) + 1}" + if (s.multiplayer) "" else " · AI ${s.startDifficulty.label}" }, { it.openOptions(OptionsPage.SPEED) }),
    OptionRow.Link("Controls", "Which snake the TV remote steers, and the keys and gamepads for each snake.",
        { if (it.multiplayer) "Remote: ${it.remote.label}" else "D-pad / stick" }, { it.openOptions(OptionsPage.CONTROLS) }),
    OptionRow.Link("Reset to defaults", "Put every option back to its original value.",
        { "" }, { vm -> vm.updateSettings { Settings() } }, danger = true),
)

private val GameRows: List<OptionRow> = listOf(
    OptionRow.Choice("Edges", "Wrap around lets snakes cross the edge and come out the other side. Crash turns the edge into a wall.",
        EdgeBehavior.entries, { it.edges }, { s, v -> s.copy(edges = v) }),
    OptionRow.Choice("Growth", "Periodic: snakes grow every third move. Continuous: they grow on every move.",
        GrowthMode.entries, { it.growth }, { s, v -> s.copy(growth = v) }),
    OptionRow.Choice("Detailed stats", "Show the frame counter and the AI's current level during play.",
        listOf(Toggle.OFF, Toggle.ON),
        { if (it.showDetails) Toggle.ON else Toggle.OFF },
        { s, v -> s.copy(showDetails = v == Toggle.ON) }),
)

private val ItemRows: List<OptionRow> = listOf(
    OptionRow.Header("Items in play: click an icon to turn it on or off"),
    OptionRow.Icons,
    OptionRow.Choice("How many", "How many items are on the board at once.",
        ItemFrequency.entries, { it.itemFrequency }, { s, v -> s.copy(itemFrequency = v) }, enabled = itemsOn),
    OptionRow.Choice("Hazards are", "Lethal: touching a hazard knocks you out. Penalty: it only costs you half your length.",
        HazardMode.entries, { it.hazardMode }, { s, v -> s.copy(hazardMode = v) }, enabled = itemsOn),
    OptionRow.Choice("Items disappear", "How long an item waits on the board before vanishing, or until somebody touches it.",
        ItemLifetime.entries, { it.itemLifetime }, { s, v -> s.copy(itemLifetime = v) }, enabled = itemsOn),
    OptionRow.Choice("Cash is worth", "Points a \$ pickup adds to your score. Your score also climbs every move, faster the longer your snake is.",
        CashValue.entries, { it.cashValue }, { s, v -> s.copy(cashValue = v) }, enabled = itemsOn),
)

private val SpeedRows: List<OptionRow> = listOf(
    OptionRow.Header("Speed"),
    speedRow,
    OptionRow.Choice("Speed increase", "How quickly the game speeds up as it goes on.",
        SpeedIncrease.entries, { it.speedIncrease }, { s, v -> s.copy(speedIncrease = v) }),
    OptionRow.Header("Computer opponent (Human vs AI only)"),
    OptionRow.Choice("Starting difficulty", "How smart the AI is at the start of a round.",
        Difficulty.entries, { it.startDifficulty }, { s, v -> s.copy(startDifficulty = v) }, visible = { !it.multiplayer }),
    OptionRow.Choice("Difficulty increase", "Promote the AI to the next level on a timer.",
        DifficultyIncrease.entries, { it.difficultyIncrease }, { s, v -> s.copy(difficultyIncrease = v) }, visible = { !it.multiplayer }),
    OptionRow.Info("", { "The computer opponent only plays in Human vs AI. Pick it under Players." }, visible = { it.multiplayer }),
)

private val ControlRows: List<OptionRow> = listOf(
    remoteRow,
    OptionRow.Header("Keys and gamepads"),
    OptionRow.Info("You", { "D-pad, left stick or arrow keys. OK pauses." }, visible = { !it.multiplayer }),
    OptionRow.Info("Green", { "WASD  ·  first gamepad" }, visible = { it.multiplayer }),
    OptionRow.Info("Red", { "Arrow keys / TV remote  ·  second gamepad" }, visible = { it.multiplayer }),
    OptionRow.Info("Blue", { "IJKL  ·  third gamepad" }, visible = { it.playerCount >= 3 }),
    OptionRow.Info("Pink", { "TFGH  ·  fourth gamepad" }, visible = { it.playerCount >= 4 }),
    OptionRow.Info("", { "Gamepads are assigned in the order they were connected. The TV remote steers the snake chosen above." }, visible = { it.multiplayer }),
)

private fun OptionsPage.rows() = when (this) {
    OptionsPage.HUB -> HubRows
    OptionsPage.GAME -> GameRows
    OptionsPage.ITEMS -> ItemRows
    OptionsPage.SPEED -> SpeedRows
    OptionsPage.CONTROLS -> ControlRows
}

private enum class OnOff(override val label: String) : Labeled { ON("On"), OFF("Off") }
private enum class Toggle(override val label: String) : Labeled { OFF("Hidden"), ON("Shown") }

private fun OptionRow.shown(s: Settings) = when (this) {
    is OptionRow.Choice<*> -> visible(s)
    is OptionRow.Info -> visible(s)
    else -> true
}

@Composable
fun OptionsScreen(vm: GameViewModel) {
    val page = vm.optionsPage
    var help by remember(page) { mutableStateOf("") }
    val first = remember(page) { FocusRequester() }
    LaunchedEffect(page) { runCatching { first.requestFocus() } }
    val rows = page.rows().filter { it.shown(vm.settings) }
    val firstFocusable = rows.firstOrNull { it is OptionRow.Choice<*> || it is OptionRow.Link || it is OptionRow.Icons }

    Column(Modifier.fillMaxSize().tvSafe()) {
        Text(if (page == OptionsPage.HUB) "Options" else "Options · ${page.title}", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(rows) { row ->
                val focusMod = if (row === firstFocusable) Modifier.focusRequester(first) else Modifier
                when (row) {
                    is OptionRow.Header -> Text(
                        row.title.uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = WrapColors.Green,
                        modifier = Modifier.padding(top = 14.dp, bottom = 2.dp),
                    )
                    is OptionRow.Icons -> ItemIconStrip(
                        enabled = vm.settings.items,
                        onSet = { items -> vm.updateSettings { it.copy(items = items) } },
                        onHelp = { help = it },
                        firstCell = focusMod,
                    )
                    is OptionRow.Info -> Row(Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
                        if (row.title.isNotEmpty()) Text(row.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(280.dp))
                        Text(row.text(vm.settings), style = MaterialTheme.typography.bodyMedium, color = WrapColors.OnSurfaceDim)
                    }
                    is OptionRow.Link -> LinkRow(
                        row = row,
                        summary = row.summary(vm.settings),
                        onOpen = { row.open(vm) },
                        onFocus = { help = row.help },
                        modifier = focusMod,
                    )
                    is OptionRow.Choice<*> -> ChoiceRow(
                        row = row,
                        settings = vm.settings,
                        onChange = { next -> vm.updateSettings { next } },
                        onFocus = { help = row.help + if (!row.enabled(vm.settings)) "  (Turn items on to change this.)" else "" },
                        modifier = focusMod,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(help, style = MaterialTheme.typography.bodyMedium, color = WrapColors.OnSurfaceDim, minLines = 2)
        Text(
            "◀ ▶  change    OK  open    ▲ ▼  select    BACK  return",
            style = MaterialTheme.typography.bodyMedium,
            color = WrapColors.OnSurfaceDim,
        )
    }
}

@Suppress("UNCHECKED_CAST")
@Composable
private fun ChoiceRow(
    row: OptionRow.Choice<*>,
    settings: Settings,
    onChange: (Settings) -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val r = row as OptionRow.Choice<Labeled>
    val current = r.selected(settings)
    val enabled = r.enabled(settings)
    var focused by remember { mutableStateOf(false) }
    val fill by animateColorAsState(if (focused) WrapColors.SurfaceFocused else WrapColors.Surface, label = "row")
    val shape = RoundedCornerShape(12.dp)

    fun step(delta: Int, wrap: Boolean = true) {
        if (!enabled) return
        val i = r.choices.indexOf(current)
        val n = r.choices.size
        val j = if (wrap) (i + delta + n) % n else (i + delta).coerceIn(0, n - 1)
        onChange(r.apply(settings, r.choices[j]))
    }
    val isScale = r.scaleEnds != null

    Row(
        modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.4f)
            .background(fill, shape)
            .border(
                BorderStroke(if (focused) 3.dp else 1.dp, if (focused) WrapColors.Focus else WrapColors.Outline),
                shape,
            )
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    // Scales stop at their ends instead of wrapping, so 10 -> 1 never happens by accident.
                    Key.DirectionLeft -> { step(-1, wrap = !isScale); true }
                    Key.DirectionRight -> { step(+1, wrap = !isScale); true }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { step(+1, wrap = true); true }
                    else -> false
                }
            }
            .focusable()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            r.title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.width(280.dp),
        )
        if (r.scaleEnds != null) {
            ScaleMeter(
                level = r.choices.indexOf(current) + 1,
                levels = r.choices.size,
                low = r.scaleEnds.first,
                high = r.scaleEnds.second,
                rowFocused = focused,
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                r.choices.forEach { choice ->
                    Chip(choice.label, selected = choice == current, rowFocused = focused)
                }
            }
        }
    }
}

@Composable
private fun LinkRow(row: OptionRow.Link, summary: String, onOpen: () -> Unit, onFocus: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val fill by animateColorAsState(if (focused) WrapColors.SurfaceFocused else WrapColors.Surface, label = "link")
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .fillMaxWidth()
            .background(fill, shape)
            .border(BorderStroke(if (focused) 3.dp else 1.dp, if (focused) WrapColors.Focus else WrapColors.Outline), shape)
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus() }
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.DirectionRight -> { onOpen(); true }
                    else -> false
                }
            }
            .focusable()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            row.title,
            style = MaterialTheme.typography.titleMedium,
            color = if (row.danger) WrapColors.Red else WrapColors.OnSurface,
            modifier = Modifier.width(280.dp),
        )
        if (summary.isNotEmpty()) Chip("$summary  ▶", selected = true, rowFocused = focused)
    }
}

/** A signal-strength style meter: one bar per level, rising to the right, filled up to the current level. */
@Composable
private fun ScaleMeter(level: Int, levels: Int, low: String, high: String, rowFocused: Boolean) {
    val on = if (rowFocused) WrapColors.Green else WrapColors.Green.copy(alpha = 0.6f)
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("◀", color = if (rowFocused && level > 1) WrapColors.OnSurface else Color0)
        Text(low, style = MaterialTheme.typography.bodyMedium, color = WrapColors.OnSurfaceDim)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
            for (i in 1..levels) {
                Box(
                    Modifier
                        .width(20.dp)
                        .height((12 + i * 3).dp)
                        .background(if (i <= level) on else WrapColors.Outline, RoundedCornerShape(4.dp)),
                )
            }
        }
        Text(high, style = MaterialTheme.typography.bodyMedium, color = WrapColors.OnSurfaceDim)
        Text("▶", color = if (rowFocused && level < levels) WrapColors.OnSurface else Color0)
        Text(
            "$level / $levels",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (rowFocused) WrapColors.Green else WrapColors.OnSurface,
            modifier = Modifier.width(80.dp),
        )
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, rowFocused: Boolean) {
    val shape = RoundedCornerShape(50)
    val bg = when {
        selected && rowFocused -> WrapColors.Green
        selected -> WrapColors.Green.copy(alpha = 0.25f)
        else -> Color0
    }
    Box(
        Modifier
            .background(bg, shape)
            .border(1.dp, if (selected) WrapColors.Green else WrapColors.Outline, shape)
            .padding(horizontal = 18.dp, vertical = 6.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = when {
                selected && rowFocused -> androidx.compose.ui.graphics.Color.Black
                selected -> WrapColors.Green
                else -> WrapColors.OnSurfaceDim
            },
        )
    }
}

private val Color0 = androidx.compose.ui.graphics.Color.Transparent


/** Every item as a focusable icon: coloured when on, greyed when off. OK toggles the focused one. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ItemIconStrip(
    enabled: Set<ItemType>,
    onSet: (Set<ItemType>) -> Unit,
    onHelp: (String) -> Unit,
    firstCell: Modifier,
) {
    // Grouped by category (bonuses, penalties, hazards); wraps onto a second line when the TV is not wide enough.
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val ordered = ItemCategory.entries.flatMap { c -> ItemType.entries.filter { it.category == c } }
        for ((i, type) in ordered.withIndex()) {
            val on = type in enabled
            ItemIconCell(
                type, on,
                onToggle = { onSet(if (on) enabled - type else enabled + type) },
                onFocus = { onHelp("${type.label} (${if (on) "on" else "off"}): ${type.help}  Press OK to turn it ${if (on) "off" else "on"}.") },
                modifier = if (i == 0) firstCell else Modifier,
            )
        }
    }
}

@Composable
private fun ItemIconCell(type: ItemType, on: Boolean, onToggle: () -> Unit, onFocus: () -> Unit, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .size(62.dp)
            .background(if (focused) WrapColors.SurfaceFocused else WrapColors.Surface, shape)
            .border(
                BorderStroke(if (focused) 3.dp else 1.dp, if (focused) WrapColors.Focus else if (on) itemColor(type).copy(alpha = 0.7f) else WrapColors.Outline),
                shape,
            )
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus() }
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { onToggle(); true }
                    else -> false
                }
            }
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            type.glyph,
            fontSize = 28.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = itemColor(type).copy(alpha = if (on) 1f else 0.25f),
            textAlign = TextAlign.Center,
        )
    }
}
