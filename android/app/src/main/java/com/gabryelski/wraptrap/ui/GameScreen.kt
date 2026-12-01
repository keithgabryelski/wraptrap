package com.gabryelski.wraptrap.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import kotlin.math.abs
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.gabryelski.wraptrap.Frame
import com.gabryelski.wraptrap.GameViewModel
import com.gabryelski.wraptrap.Phase
import com.gabryelski.wraptrap.Screen
import com.gabryelski.wraptrap.hasGamepadSource
import com.gabryelski.wraptrap.isGamepad
import com.gabryelski.wraptrap.engine.ActiveEffect
import com.gabryelski.wraptrap.engine.Dir
import com.gabryelski.wraptrap.engine.Settings
import com.gabryelski.wraptrap.engine.Winner

private val GridCell = 14.dp
private val HudHeight = 32.dp

@Composable
fun GameScreen(vm: GameViewModel) {
    val settings = vm.settings
    val frame = vm.frame
    val phase = vm.phase
    val rootFocus = remember { FocusRequester() }

    BackHandler {
        when (phase) {
            Phase.RUNNING -> vm.togglePause()
            Phase.PAUSED -> vm.resume()
            Phase.OVER -> vm.show(Screen.HOME)
        }
    }

    // While playing, a hidden root node owns focus and turns the remote into a controller.
    // During pause / game over we step aside so the overlay buttons get focus instead.
    LaunchedEffect(phase, frame == null) {
        if (phase == Phase.RUNNING && frame != null) runCatching { rootFocus.requestFocus() }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .focusRequester(rootFocus)
            .onPreviewKeyEvent { e -> if (vm.phase == Phase.RUNNING) handleGameKey(vm, e) else false }
            // Touch: swipe anywhere to steer (keep swiping without lifting), tap to pause.
            .pointerInput(Unit) {
                val threshold = 28.dp.toPx()
                var dx = 0f
                var dy = 0f
                detectDragGestures(
                    onDragStart = { dx = 0f; dy = 0f },
                    onDrag = { change, drag ->
                        change.consume()
                        dx += drag.x; dy += drag.y
                        if (maxOf(abs(dx), abs(dy)) >= threshold) {
                            val dir = if (abs(dx) > abs(dy)) (if (dx > 0) Dir.RIGHT else Dir.LEFT)
                            else (if (dy > 0) Dir.DOWN else Dir.UP)
                            (if (vm.settings.multiplayer) vm.settings.remote.player else 0)?.let { vm.turn(it, dir) }
                            dx = 0f; dy = 0f
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { if (vm.phase == Phase.RUNNING) vm.togglePause() })
            }
            .focusable(),
    ) {
        // The board always fills the whole screen apart from a thin score line on top.
        val gridW = maxOf(40, (maxWidth / GridCell).toInt())
        val gridH = maxOf(20, ((maxHeight - HudHeight) / GridCell).toInt())

        LaunchedEffect(frame == null) {
            if (frame == null) vm.startGame(gridW, gridH)
        }
        if (frame == null) return@BoxWithConstraints

        val cell = min(maxWidth / gridW, (maxHeight - HudHeight) / gridH)
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            TopHud(frame, settings, Modifier.fillMaxWidth().height(HudHeight))
            Board(vm, frame, settings, cell * gridW, cell * gridH)
        }
    }
}

@Composable
private fun Board(vm: GameViewModel, frame: Frame, settings: Settings, width: Dp, height: Dp) {
    BoardCanvas(
        frame = frame,
        wrapEdges = settings.wrapEdges,
        multiplayer = settings.multiplayer,
        width = width,
        height = height,
    ) {
        when (vm.phase) {
            Phase.PAUSED -> OverlayCard(Alignment.Center, "PAUSED", null, width) {
                TvButton("Resume", vm::resume, Modifier.fillMaxWidth(), autoFocus = true)
                TvButton("Restart", vm::restart, Modifier.fillMaxWidth())
                TvButton(
                    if (settings.sound) "Sound: On (mute)" else "Sound: Off (unmute)",
                    { vm.updateSettings { it.copy(sound = !it.sound) } },
                    Modifier.fillMaxWidth(),
                )
                TvButton("Quit to menu", { vm.show(Screen.HOME) }, Modifier.fillMaxWidth(), accent = WrapColors.Red)
            }
            Phase.OVER -> OverlayCard(
                gameOverAlignment(frame),
                title = winnerText(frame.winner, settings.multiplayer),
                subtitle = null,
                boardWidth = width,
                titleColor = when (frame.winner) {
                    Winner.PLAYER1 -> WrapColors.Green
                    Winner.PLAYER2 -> WrapColors.Red
                    Winner.PLAYER3 -> WrapColors.Blue
                    Winner.PLAYER4 -> WrapColors.Pink
                    else -> WrapColors.OnSurface
                },
            ) {
                ResultList(frame, settings)
                TvButton("Play again", vm::restart, Modifier.fillMaxWidth(), autoFocus = true)
                TvButton("Main menu", { vm.show(Screen.HOME) }, Modifier.fillMaxWidth())
            }
            Phase.RUNNING -> Unit
        }
    }
}

/** Put the game-over card in the half of the board farthest from the crash, as the web version does. */
private fun gameOverAlignment(frame: Frame): Alignment {
    if (frame.crashes.isEmpty()) return Alignment.Center
    val ax = frame.crashes.map { it.pos.x }.average()
    val ay = frame.crashes.map { it.pos.y }.average()
    val horizontal = if (ax < frame.gridWidth / 2.0) Alignment.End else Alignment.Start
    val vertical = if (ay < frame.gridHeight / 2.0) Alignment.Bottom else Alignment.Top
    return when {
        vertical == Alignment.Bottom && horizontal == Alignment.End -> Alignment.BottomEnd
        vertical == Alignment.Bottom -> Alignment.BottomStart
        horizontal == Alignment.End -> Alignment.TopEnd
        else -> Alignment.TopStart
    }
}

@Composable
private fun OverlayCard(
    alignment: Alignment,
    title: String,
    subtitle: String?,
    boardWidth: Dp,
    titleColor: Color = WrapColors.OnSurface,
    content: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = alignment) {
        Column(
            Modifier
                .width(min(340.dp, boardWidth * 0.7f))
                .background(WrapColors.Background.copy(alpha = 0.94f), RoundedCornerShape(20.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                color = titleColor,
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = WrapColors.OnSurfaceDim)
            }
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

private fun winnerText(winner: Winner, multiplayer: Boolean) = when (winner) {
    Winner.DRAW -> "DRAW!"
    Winner.PLAYER3 -> "PLAYER 3 WINS!"
    Winner.PLAYER4 -> "PLAYER 4 WINS!"
    Winner.PLAYER1 -> if (multiplayer) "PLAYER 1 WINS!" else "YOU WIN!"
    Winner.PLAYER2 -> if (multiplayer) "PLAYER 2 WINS!" else "AI WINS!"
    Winner.NONE -> "GAME OVER"
}

/** One line per player in their colour: name, points and a win (star) or crash (cross) icon. */
@Composable
private fun ResultList(frame: Frame, settings: Settings) {
    val names = if (settings.multiplayer) listOf("Player 1", "Player 2", "Player 3", "Player 4") else listOf("Human", "AI")
    val colors = listOf(WrapColors.Green, WrapColors.Red, WrapColors.Blue, WrapColors.Pink)
    val winners = listOf(Winner.PLAYER1, Winner.PLAYER2, Winner.PLAYER3, Winner.PLAYER4)
    val count = settings.playerCount
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in 0 until count) {
            val won = frame.winner == winners[i]
            val crashed = !frame.alive[i]
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (won) "\u2605" else if (crashed) "\u2715" else "\u2022",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    color = if (won) Color(0xFFFFD54F) else if (crashed) colors[i].copy(alpha = 0.7f) else colors[i],
                    modifier = Modifier.width(24.dp),
                )
                Text(names[i], fontSize = 16.sp, color = colors[i], modifier = Modifier.weight(1f), maxLines = 1)
                Text(
                    "%,d pts".format(frame.scores[i]),
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = colors[i],
                    maxLines = 1,
                )
                Text(
                    if (won) "WIN" else if (crashed) "CRASH" else "",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (won) Color(0xFFFFD54F) else colors[i].copy(alpha = 0.7f),
                    modifier = Modifier.width(52.dp),
                )
            }
        }
    }
}

// ---- HUD -------------------------------------------------------------------

private fun names(settings: Settings) =
    if (settings.multiplayer) "Player 1" to "Player 2" else "Human" to "AI"

@Composable
private fun TopHud(frame: Frame, settings: Settings, modifier: Modifier) {
    val (n1, n2) = names(settings)
    val size = 16.sp
    Row(
        modifier.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        HudEntry(n1, WrapColors.Green, frame.scores[0], frame.effects[0], size)
        if (settings.hasPlayer3) HudEntry("Player 3", WrapColors.Blue, frame.scores[2], frame.effects[2], size)
        if (settings.hasPlayer4) HudEntry("Player 4", WrapColors.Pink, frame.scores[3], frame.effects[3], size)
        if (settings.showDetails) {
            Text(
                buildString {
                    append("Frame ${frame.frameCount}")
                    if (!settings.multiplayer) append("  ·  AI ${frame.difficulty.label}")
                },
                fontSize = size,
                color = WrapColors.OnSurfaceDim,
                maxLines = 1,
            )
        }
        HudEntry(n2, WrapColors.Red, frame.scores[1], frame.effects[1], size)
    }
}

/** One player's name, score and active effects on a single line. */
@Composable
private fun HudEntry(name: String, color: Color, score: Int, effects: List<ActiveEffect>, size: androidx.compose.ui.unit.TextUnit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Dot(color)
        Text(name, fontSize = size, color = color, maxLines = 1)
        Text(
            "%,d".format(score),
            fontSize = size * 1.3f,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = WrapColors.OnSurface,
            maxLines = 1,
        )
        if (effects.isNotEmpty()) {
            Text(
                effects.joinToString(" ") { e -> e.type.glyph + (e.secondsLeft?.let { "$it" } ?: "") },
                fontSize = size,
                color = Color(0xFFFFD54F),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Dot(color: Color) = Box(Modifier.size(14.dp).background(color, CircleShape))

// ---- Input -----------------------------------------------------------------

/** Returns true when the key was consumed. */
private fun handleGameKey(vm: GameViewModel, e: KeyEvent): Boolean {
    val dir = when (e.key) {
        Key.DirectionUp, Key.W -> Dir.UP
        Key.DirectionDown, Key.S -> Dir.DOWN
        Key.DirectionLeft, Key.A -> Dir.LEFT
        Key.DirectionRight, Key.D -> Dir.RIGHT
        // IJKL steers the third player's snake (3- and 4-player games).
        Key.I -> if (vm.settings.hasPlayer3) Dir.UP else null
        Key.K -> if (vm.settings.hasPlayer3) Dir.DOWN else null
        Key.J -> if (vm.settings.hasPlayer3) Dir.LEFT else null
        Key.L -> if (vm.settings.hasPlayer3) Dir.RIGHT else null
        // TFGH steers the fourth player's snake (4-player games only).
        Key.T -> if (vm.settings.hasPlayer4) Dir.UP else null
        Key.G -> if (vm.settings.hasPlayer4) Dir.DOWN else null
        Key.F -> if (vm.settings.hasPlayer4) Dir.LEFT else null
        Key.H -> if (vm.settings.hasPlayer4) Dir.RIGHT else null
        else -> null
    }
    if (dir != null) {
        if (e.type == KeyEventType.KeyDown) {
            val wasd = e.key == Key.W || e.key == Key.A || e.key == Key.S || e.key == Key.D
            val ijkl = e.key == Key.I || e.key == Key.J || e.key == Key.K || e.key == Key.L
            val tfgh = e.key == Key.T || e.key == Key.F || e.key == Key.G || e.key == Key.H
            val native = e.nativeKeyEvent
            val fromPad = hasGamepadSource(native.source) || (native.device?.let(::isGamepad) == true)
            val player = when {
                !vm.settings.multiplayer -> 0
                wasd -> 0
                ijkl -> 2
                tfgh -> 3
                fromPad -> vm.gamepadPlayer(native.deviceId)
                else -> vm.settings.remote.player // TV remote or arrow keys
            }
            if (player != null) vm.turn(player, dir)
        }
        return true
    }

    val isPause = when (e.key) {
        Key.Enter, Key.NumPadEnter, Key.DirectionCenter, Key.Spacebar, Key.P, Key.Menu,
        Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause, Key.ButtonStart, Key.ButtonA,
        -> true
        else -> false
    }
    if (isPause) {
        if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) vm.togglePause()
        return true
    }
    return false
}
