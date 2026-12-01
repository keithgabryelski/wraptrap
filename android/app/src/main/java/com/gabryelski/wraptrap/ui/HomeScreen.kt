package com.gabryelski.wraptrap.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.gabryelski.wraptrap.GameViewModel
import com.gabryelski.wraptrap.Screen
import com.gabryelski.wraptrap.Frame
import com.gabryelski.wraptrap.frameOf
import com.gabryelski.wraptrap.engine.GameEngine
import com.gabryelski.wraptrap.engine.PlayerMode
import com.gabryelski.wraptrap.engine.Settings
import com.gabryelski.wraptrap.engine.SpeedIncrease
import com.gabryelski.wraptrap.engine.StartSpeed
import com.gabryelski.wraptrap.engine.autopilot
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlin.random.Random

@Composable
fun HomeScreen(vm: GameViewModel, onExit: () -> Unit) {
    val demo = rememberDemoFrame(vm.settings)

    Row(
        Modifier.fillMaxSize().tvSafe(),
        horizontalArrangement = Arrangement.spacedBy(64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = WrapColors.Green)) { append("WRAP") }
                    withStyle(SpanStyle(color = WrapColors.Red)) { append("TRAP") }
                },
                style = MaterialTheme.typography.displayLarge,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Trap your opponent before they trap you!",
                style = MaterialTheme.typography.bodyLarge,
                color = WrapColors.OnSurfaceDim,
            )
            Spacer(Modifier.height(24.dp))

            Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TvButton(
                    "Play",
                    onClick = { vm.show(Screen.GAME) },
                    modifier = Modifier.fillMaxWidth(),
                    autoFocus = true,
                )
                TvButton("Profiles", onClick = { vm.show(Screen.PROFILES) }, modifier = Modifier.fillMaxWidth())
                TvButton("Options", onClick = { vm.openOptions(com.gabryelski.wraptrap.OptionsPage.HUB) }, modifier = Modifier.fillMaxWidth())
                TvButton("How to play", onClick = { vm.show(Screen.HELP) }, modifier = Modifier.fillMaxWidth())
                TvButton("Exit", onClick = onExit, modifier = Modifier.fillMaxWidth(), accent = WrapColors.Red)
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "Playing as ${vm.profiles.seatProfile(0).name}",
                style = MaterialTheme.typography.bodyMedium,
                color = WrapColors.Green,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (vm.settings.multiplayer) {
                    "${vm.settings.playerCount}-Player: last snake standing wins. Steer with the keys or gamepad for your colour; choose which snake the TV remote steers in Options."
                } else {
                    "Steer with the D-pad or swipe. OK or tap pauses. Back opens the menu."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = WrapColors.OnSurfaceDim,
            )
        }

        BoxWithConstraints(
            Modifier
                .fillMaxHeight()
                .weight(0.8f),
            contentAlignment = Alignment.Center,
        ) {
            val shape = RoundedCornerShape(16.dp)
            val side = minOf(maxWidth, maxHeight, 460.dp)
            demo?.let { frame ->
                BoardCanvas(
                    frame = frame,
                    wrapEdges = vm.settings.wrapEdges,
                    multiplayer = true,
                    width = side,
                    height = side,
                    modifier = Modifier
                        .clip(shape)
                        .border(2.dp, WrapColors.Outline, shape),
                )
            }
        }
    }
}

/**
 * Runs an endless demo round on the home screen: two to four AI snakes (matching the Players option) play with
 * the current options until someone wins, rest on the result for a moment, then start over.
 */
@Composable
private fun rememberDemoFrame(settings: Settings): Frame? {
    var frame by remember { mutableStateOf<Frame?>(null) }
    LaunchedEffect(settings) {
        val demo = settings.copy(
            players = when {
                settings.hasPlayer4 -> PlayerMode.FOUR_PLAYER
                settings.hasPlayer3 -> PlayerMode.THREE_PLAYER
                else -> PlayerMode.TWO_PLAYER
            },
            startSpeed = StartSpeed.LEVEL_6,
            speedIncrease = SpeedIncrease.OFF,
        )
        while (true) {
            val engine = GameEngine(demo, 30, 30)
            val rnd = Random.Default
            frame = frameOf(engine)
            delay(700)
            while (!engine.gameOver && engine.frameCount < 1500) {
                engine.autopilot(rnd)
                engine.tick()
                frame = frameOf(engine)
                delay(engine.tickPeriodMs().toLong())
            }
            frame = frameOf(engine)
            delay(2800)
        }
    }
    return frame
}
