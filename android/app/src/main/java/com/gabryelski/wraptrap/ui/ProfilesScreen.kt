package com.gabryelski.wraptrap.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.gabryelski.wraptrap.GameViewModel
import com.gabryelski.wraptrap.Screen
import com.gabryelski.wraptrap.profile.Profile

private val SeatNames = listOf("Green" to WrapColors.Green, "Red" to WrapColors.Red, "Blue" to WrapColors.Blue, "Pink" to WrapColors.Pink)

private fun Profile.summary() =
    "${stats.games} games · ${stats.wins}W ${stats.draws}D ${stats.losses}L · ${stats.coins} coins"

@Composable
fun ProfilesScreen(vm: GameViewModel) {
    val state = vm.profiles
    var selectedId by remember { mutableStateOf<String?>(null) }
    val selected = state.profile(selectedId ?: "")
    var renameText by remember(selectedId) { mutableStateOf(selected?.name ?: "") }

    LazyColumn(
        Modifier.fillMaxSize().tvSafe(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("Profiles", style = MaterialTheme.typography.displaySmall)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvButton("New profile", { selectedId = vm.createProfile() }, autoFocus = true)
                TvButton("Back", { vm.show(Screen.HOME) }, accent = WrapColors.Red)
            }
        }
        item { Text("Who plays each colour (OK to change)", style = MaterialTheme.typography.titleMedium, color = WrapColors.OnSurfaceDim) }
        items(4) { seat ->
            val (colour, accent) = SeatNames[seat]
            TvButton("$colour: ${state.seatProfile(seat).name}", { vm.cycleSeat(seat) }, Modifier.fillMaxWidth(), accent = accent)
        }
        item { Text("All profiles (OK to manage)", style = MaterialTheme.typography.titleMedium, color = WrapColors.OnSurfaceDim) }
        items(state.profiles, key = { it.id }) { p ->
            TvButton("${p.name}  —  ${p.summary()}", { selectedId = p.id }, Modifier.fillMaxWidth(), accent = if (p.id == selectedId) Color.White else WrapColors.Green)
        }
        if (selected != null) {
            item {
                Spacer(Modifier.height(6.dp))
                Text("Manage ${selected.name}", style = MaterialTheme.typography.titleMedium)
                if (!selected.isGuest) {
                    OutlinedTextField(renameText, { renameText = it }, singleLine = true, label = { Text("Name") })
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!selected.isGuest) {
                        TvButton("Save name", { vm.renameProfile(selected.id, renameText) })
                    }
                    TvButton("Reset stats", { vm.resetStats(selected.id) }, accent = WrapColors.Pink)
                    if (!selected.id.startsWith("guest-")) {
                        TvButton("Delete", { vm.deleteProfile(selected.id); selectedId = null }, accent = WrapColors.Red)
                    }
                }
            }
        }
    }
}
