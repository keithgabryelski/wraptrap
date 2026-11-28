package com.gabryelski.wraptrap

import android.content.Context
import androidx.core.content.edit
import com.gabryelski.wraptrap.engine.Difficulty
import com.gabryelski.wraptrap.engine.DifficultyIncrease
import com.gabryelski.wraptrap.engine.EdgeBehavior
import com.gabryelski.wraptrap.engine.GrowthMode
import com.gabryelski.wraptrap.engine.CashValue
import com.gabryelski.wraptrap.engine.HazardMode
import com.gabryelski.wraptrap.engine.ItemFrequency
import com.gabryelski.wraptrap.engine.ItemLifetime
import com.gabryelski.wraptrap.engine.ItemType
import com.gabryelski.wraptrap.engine.PlayerMode
import com.gabryelski.wraptrap.engine.RemoteControl
import com.gabryelski.wraptrap.engine.Settings
import com.gabryelski.wraptrap.engine.SpeedIncrease
import com.gabryelski.wraptrap.engine.StartSpeed

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("wraptrap-options-v1", Context.MODE_PRIVATE)

    fun load(): Settings {
        val d = Settings()
        return Settings(
            edges = enumOf("edges", d.edges),
            growth = enumOf("growth", d.growth),
            players = enumOf("players", d.players),
            remote = enumOf("remote", d.remote),
            startSpeed = enumOf("startSpeed", d.startSpeed),
            speedIncrease = enumOf("speedIncrease", d.speedIncrease),
            startDifficulty = enumOf("startDifficulty", d.startDifficulty),
            difficultyIncrease = enumOf("difficultyIncrease", d.difficultyIncrease),
            showDetails = prefs.getBoolean("showDetails", d.showDetails),
            items = (prefs.getString("items", null) ?: "").split(",")
                .mapNotNull { n -> ItemType.entries.firstOrNull { it.name == n } }.toSet(),
            itemFrequency = enumOf("itemFrequency", d.itemFrequency),
            hazardMode = enumOf("hazardMode", d.hazardMode),
            itemLifetime = enumOf("itemLifetime", d.itemLifetime),
            cashValue = enumOf("cashValue", d.cashValue),
            sound = prefs.getBoolean("sound", d.sound),
        )
    }

    fun save(s: Settings) = prefs.edit {
        putString("edges", s.edges.name)
        putString("growth", s.growth.name)
        putString("players", s.players.name)
        putString("remote", s.remote.name)
        putString("startSpeed", s.startSpeed.name)
        putString("speedIncrease", s.speedIncrease.name)
        putString("startDifficulty", s.startDifficulty.name)
        putString("difficultyIncrease", s.difficultyIncrease.name)
        putBoolean("showDetails", s.showDetails)
        putString("items", s.items.joinToString(",") { it.name })
        putString("itemFrequency", s.itemFrequency.name)
        putString("hazardMode", s.hazardMode.name)
        putString("itemLifetime", s.itemLifetime.name)
        putString("cashValue", s.cashValue.name)
        putBoolean("sound", s.sound)
    }

    private inline fun <reified E : Enum<E>> enumOf(key: String, default: E): E {
        val name = prefs.getString(key, null) ?: return default
        return enumValues<E>().firstOrNull { it.name == name } ?: default
    }
}
