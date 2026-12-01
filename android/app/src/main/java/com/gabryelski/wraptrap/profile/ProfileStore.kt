package com.gabryelski.wraptrap.profile

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Which profile plays each seat (green, red, blue, pink) plus the full profile list. */
data class ProfileState(
    val profiles: List<Profile>,
    /** Profile id per seat; always 4 entries. */
    val seats: List<String>,
) {
    fun profile(id: String) = profiles.firstOrNull { it.id == id }
    fun seatProfile(seat: Int) = profile(seats[seat]) ?: profiles.first()
}

/** Persists profiles and seat assignments in SharedPreferences (JSON). */
class ProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("wraptrap-profiles-v1", Context.MODE_PRIVATE)

    fun load(): ProfileState {
        val profiles = runCatching {
            val arr = JSONArray(prefs.getString("profiles", "[]"))
            (0 until arr.length()).map { i -> arr.getJSONObject(i).toProfile() }
        }.getOrDefault(emptyList())
        // Always keep one guest per seat so every seat has someone to record against.
        val withGuests = ensureGuests(profiles)
        val savedSeats = (prefs.getString("seats", null) ?: "").split(",")
        val seats = List(4) { i ->
            savedSeats.getOrNull(i)?.takeIf { id -> withGuests.any { it.id == id } } ?: guestId(i)
        }
        return ProfileState(withGuests, seats)
    }

    fun save(state: ProfileState) = prefs.edit {
        val arr = JSONArray()
        state.profiles.forEach { arr.put(it.toJson()) }
        putString("profiles", arr.toString())
        putString("seats", state.seats.joinToString(","))
    }

    companion object {
        fun guestId(seat: Int) = "guest-$seat"
        fun newId() = UUID.randomUUID().toString()

        fun ensureGuests(profiles: List<Profile>): List<Profile> {
            val missing = (0 until 4).filter { s -> profiles.none { it.id == guestId(s) } }
            return missing.map { Profile(guestId(it), "Guest ${it + 1}") } + profiles
        }
    }
}

private fun Profile.toJson() = JSONObject()
    .put("id", id).put("name", name)
    .put("games", stats.games).put("wins", stats.wins).put("draws", stats.draws)
    .put("losses", stats.losses).put("coins", stats.coins)

private fun JSONObject.toProfile() = Profile(
    id = getString("id"),
    name = getString("name"),
    stats = Stats(optInt("games"), optInt("wins"), optInt("draws"), optInt("losses"), optInt("coins")),
)
