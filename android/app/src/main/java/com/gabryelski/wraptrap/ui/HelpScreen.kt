package com.gabryelski.wraptrap.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabryelski.wraptrap.GameViewModel
import com.gabryelski.wraptrap.Screen
import com.gabryelski.wraptrap.engine.ItemCategory
import com.gabryelski.wraptrap.engine.ItemType

private val basics = listOf(
    "Goal" to "Trap your opponent before they trap you. Crash into a wall, a snake or a hazard and you're out. Last snake alive wins.",
    "Steering" to "D-pad, left stick or a finger swipe turns your snake. OK or a tap pauses. In multiplayer games use WASD (green), arrows or the TV remote (red), IJKL (blue), TFGH (pink), or one gamepad per snake.",
    "Growing" to "Snakes grow as they move, and the game speeds up over time (see Options).",
    "Scoring" to "Every moment you stay alive earns points, and the longer your snake, the faster they pile up. Cash ($) adds a flat bonus.",
    "Item shapes" to "Round = bonus, diamond = penalty, triangle = hazard, square = rock, rings = portal. Touch bonuses and penalties; avoid hazards.",
)

/** How to play, plus a legend of every item symbol and what it does. */
@Composable
fun HelpScreen(vm: GameViewModel) {
    Column(Modifier.fillMaxSize().tvSafe()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Text("How to play", style = MaterialTheme.typography.headlineMedium)
            TvButton("Back", { vm.show(Screen.HOME) }, Modifier.width(200.dp), autoFocus = true)
            TvButton("About", { vm.show(Screen.ABOUT) }, Modifier.width(200.dp))
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item { SectionLabel("The basics") }
            for ((title, text) in basics) {
                item(key = title) {
                    HelpRow {
                        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(206.dp))
                        Text(text, style = MaterialTheme.typography.bodyMedium, color = WrapColors.OnSurfaceDim, modifier = Modifier.weight(1f))
                    }
                }
            }
            for (category in ItemCategory.entries) {
                item(key = category.name) { SectionLabel(category.label) }
                for (type in ItemType.entries.filter { it.category == category }) {
                    item(key = type.name) {
                        HelpRow {
                            Text(
                                type.glyph,
                                fontSize = 28.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = itemColor(type),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(56.dp),
                            )
                            Text(type.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(150.dp))
                            Text(type.help, style = MaterialTheme.typography.bodyMedium, color = WrapColors.OnSurfaceDim, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        Text(
            "▲ ▼  scroll    BACK  return",
            style = MaterialTheme.typography.bodyMedium,
            color = WrapColors.OnSurfaceDim,
        )
    }
}

@Composable
private fun SectionLabel(text: String) = Text(
    text.uppercase(),
    style = MaterialTheme.typography.labelLarge,
    color = WrapColors.Green,
    modifier = Modifier.padding(top = 14.dp, bottom = 2.dp),
)

/** Focusable so the D-pad can scroll the list. */
@Composable
private fun HelpRow(content: @Composable () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val fill by animateColorAsState(if (focused) WrapColors.SurfaceFocused else WrapColors.Surface, label = "help")
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .background(fill, shape)
            .border(BorderStroke(if (focused) 3.dp else 1.dp, if (focused) WrapColors.Focus else WrapColors.Outline), shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}
