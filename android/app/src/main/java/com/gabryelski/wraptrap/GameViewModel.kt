package com.gabryelski.wraptrap

import android.app.Application
import android.view.InputDevice
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gabryelski.wraptrap.engine.ActiveEffect
import com.gabryelski.wraptrap.engine.Crash
import com.gabryelski.wraptrap.engine.ItemView
import com.gabryelski.wraptrap.engine.Difficulty
import com.gabryelski.wraptrap.engine.Dir
import com.gabryelski.wraptrap.engine.GameEngine
import com.gabryelski.wraptrap.engine.Pos
import com.gabryelski.wraptrap.engine.Settings
import com.gabryelski.wraptrap.engine.SfxEvent
import com.gabryelski.wraptrap.engine.Winner
import com.gabryelski.wraptrap.profile.Outcome
import com.gabryelski.wraptrap.profile.Profile
import com.gabryelski.wraptrap.profile.ProfileState
import com.gabryelski.wraptrap.profile.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class Screen { HOME, OPTIONS, ABOUT, HELP, GAME, PROFILES }
/** Pages of the options menu: a hub plus one screen per category. */
enum class OptionsPage(val title: String) { HUB("Options"), GAME("Game"), ITEMS("Items"), SPEED("Speed and AI"), CONTROLS("Controls") }
enum class Phase { RUNNING, PAUSED, OVER }

/** Immutable snapshot of the board, safe to read from the UI thread. */
class Frame(
    val gridWidth: Int,
    val gridHeight: Int,
    val player1: List<Pos>,
    val player2: List<Pos>,
    val frameCount: Int,
    val difficulty: Difficulty,
    val winner: Winner,
    val crashes: List<Crash>,
    /** Empty unless this is a 3- or 4-player round. */
    val player3: List<Pos> = emptyList(),
    /** Empty unless this is a 4-player round. */
    val player4: List<Pos> = emptyList(),
    /** Per player (green, red, blue, pink); fallen snakes stay on the board but are drawn dimmed. */
    val alive: List<Boolean> = listOf(true, true, true, true),
    val items: List<ItemView> = emptyList(),
    /** Per player (green, red, blue, pink). */
    val scores: List<Int> = listOf(0, 0, 0, 0),
    val effects: List<List<ActiveEffect>> = listOf(emptyList(), emptyList(), emptyList(), emptyList()),
)

class GameViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)
    private val sfx by lazy { SoundFx() }

    private val profileStore = ProfileStore(app)

    /** All profiles and which one plays each seat (green, red, blue, pink). */
    var profiles by mutableStateOf(profileStore.load())
        private set

    var settings by mutableStateOf(store.load())
        private set
    var screen by mutableStateOf(Screen.HOME)
        private set
    var optionsPage by mutableStateOf(OptionsPage.HUB)
        private set
    var phase by mutableStateOf(Phase.RUNNING)
        private set
    var frame by mutableStateOf<Frame?>(null)
        private set

    private var engine: GameEngine? = null
    private var loop: Job? = null
    private var gridWidth = 30
    private var gridHeight = 30

    @Volatile
    private var paused = false

    fun updateSettings(transform: (Settings) -> Settings) {
        settings = transform(settings).also(store::save)
    }

    fun openOptions(page: OptionsPage) {
        optionsPage = page
        show(Screen.OPTIONS)
    }

    fun show(target: Screen) {
        if (target != Screen.GAME) stopLoop() else frame = null // GameScreen starts the round once it knows its size
        screen = target
    }

    /**
     * In multiplayer the controllers, in the order they were connected (lowest Android
     * device id first), drive player 0 (green), 1 (red) and, in bigger games, 2 (blue) and 3 (pink).
     * Extra pads are ignored.
     */
    fun gamepadPlayer(deviceId: Int): Int? {
        val maxPads = settings.playerCount
        // Real controllers (not virtual / keyboard-ish devices), oldest connection first.
        val pads = InputDevice.getDeviceIds().filter { id ->
            id >= 0 && InputDevice.getDevice(id)?.let { d ->
                !d.isVirtual && hasGamepadSource(d.sources)
            } == true
        }.sorted()
        val index = pads.indexOf(deviceId)
        if (index >= 0) return index.takeIf { it < maxPads }
        // Unknown device (e.g. only reports a joystick source): hand out slots in order of first use.
        val slot = padSlots.getOrPut(deviceId) { padSlots.size }
        return slot.takeIf { it < maxPads }
    }

    private val padSlots = mutableMapOf<Int, Int>()

    /** Start a new round. Grid dimensions are chosen by the UI (it knows the screen size). */
    fun startGame(width: Int, height: Int) {
        gridWidth = width
        gridHeight = height
        screen = Screen.GAME
        restart()
    }

    fun restart() {
        stopLoop()
        val e = GameEngine(settings, gridWidth, gridHeight)
        engine = e
        paused = false
        phase = Phase.RUNNING
        if (settings.sound) sfx.play(SfxEvent.START)
        publish(e)
        loop = viewModelScope.launch(Dispatchers.Default) {
            while (isActive && !e.gameOver) {
                val started = System.nanoTime()
                if (!paused) {
                    e.tick()
                    playSounds(e)
                    publish(e)
                    if (e.gameOver) break
                }
                val spentMs = (System.nanoTime() - started) / 1_000_000
                delay((e.tickPeriodMs().toLong() - spentMs).coerceAtLeast(1))
            }
            if (e.gameOver) {
                recordResults(e)
                phase = Phase.OVER
            }
        }
    }

    // ---- Profiles -------------------------------------------------------------------------

    @Synchronized
    private fun updateProfiles(transform: (ProfileState) -> ProfileState) {
        profiles = transform(profiles).also(profileStore::save)
    }

    /** Credit each human seat with the finished round: game, win/draw/loss and coins collected. */
    private fun recordResults(e: GameEngine) {
        val humanSeats = if (settings.multiplayer) settings.playerCount else 1 // vs AI: only green is a person
        val winnerSeat = when (e.winner) {
            Winner.PLAYER1 -> 0
            Winner.PLAYER2 -> 1
            Winner.PLAYER3 -> 2
            Winner.PLAYER4 -> 3
            else -> -1
        }
        updateProfiles { state ->
            var next = state
            for (seat in 0 until humanSeats) {
                val outcome = when {
                    e.winner == Winner.DRAW -> Outcome.DRAW
                    seat == winnerSeat -> Outcome.WIN
                    else -> Outcome.LOSS
                }
                val id = state.seats[seat]
                next = next.copy(profiles = next.profiles.map {
                    if (it.id == id) it.copy(stats = it.stats.record(outcome, e.snakes[seat].coins)) else it
                })
            }
            next
        }
    }

    fun assignSeat(seat: Int, profileId: String) =
        updateProfiles { s -> s.copy(seats = s.seats.toMutableList().also { it[seat] = profileId }) }

    /** Advance a seat to the next profile in the list. */
    fun cycleSeat(seat: Int) {
        val all = profiles.profiles
        val i = all.indexOfFirst { it.id == profiles.seats[seat] }
        assignSeat(seat, all[(i + 1) % all.size].id)
    }

    fun createProfile(): String {
        val id = ProfileStore.newId()
        updateProfiles { it.copy(profiles = it.profiles + Profile(id, "Player ${it.profiles.count { p -> !p.id.startsWith("guest-") } + 1}")) }
        return id
    }

    fun renameProfile(id: String, name: String) {
        val clean = name.trim().take(20).ifEmpty { return }
        updateProfiles { s -> s.copy(profiles = s.profiles.map { if (it.id == id) it.copy(name = clean) else it }) }
    }

    /** Guest profiles are permanent; deleting any other returns its seats to that seat's guest. */
    fun deleteProfile(id: String) {
        if (id.startsWith("guest-")) return
        updateProfiles { s ->
            s.copy(
                profiles = s.profiles.filterNot { it.id == id },
                seats = s.seats.mapIndexed { seat, p -> if (p == id) ProfileStore.guestId(seat) else p },
            )
        }
    }

    fun resetStats(id: String) =
        updateProfiles { s -> s.copy(profiles = s.profiles.map { if (it.id == id) it.copy(stats = com.gabryelski.wraptrap.profile.Stats()) else it }) }

    fun togglePause() {
        if (phase == Phase.OVER) return
        paused = !paused
        if (settings.sound) sfx.play(SfxEvent.PAUSE)
        phase = if (paused) Phase.PAUSED else Phase.RUNNING
    }

    fun resume() {
        if (phase == Phase.PAUSED) togglePause()
    }

    fun turn(player: Int, dir: Dir) {
        if (phase == Phase.RUNNING) engine?.queueTurn(player, dir)
    }

    private fun playSounds(e: GameEngine) {
        if (!settings.sound) return
        for (ev in e.events.toList()) {
            // In Human vs AI, an AI win is a loss for the person holding the remote.
            val shown = if (ev == SfxEvent.WIN && !settings.multiplayer && e.winner == Winner.PLAYER2) SfxEvent.LOSE else ev
            sfx.play(shown)
        }
    }

    private fun publish(e: GameEngine) {
        frame = frameOf(e)
    }

    private fun stopLoop() {
        loop?.cancel()
        loop = null
    }

    override fun onCleared() {
        stopLoop()
        sfx.release()
    }
}

/**
 * Real controllers have BOTH a joystick and a gamepad source (the TV remote has joystick only, built-in keyboards gamepad only). The GAMEPAD bit pattern is *not* usable on its own:
 * it overlaps with keyboard/dpad bits, so the TV's built-in "sim-kb" and remote devices match it.
 */
fun isGamepad(device: InputDevice): Boolean = hasGamepadSource(device.sources)

fun hasGamepadSource(sources: Int): Boolean =
    (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK &&
        (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD

/** Snapshot of an engine for drawing. */
fun frameOf(e: GameEngine) = Frame(
    gridWidth = e.gridWidth,
    gridHeight = e.gridHeight,
    player1 = e.player1.body.toList(),
    player2 = e.player2.body.toList(),
    frameCount = e.frameCount,
    difficulty = e.currentDifficulty(),
    winner = e.winner,
    crashes = e.crashes,
    player3 = e.player3?.body?.toList() ?: emptyList(),
    player4 = e.player4?.body?.toList() ?: emptyList(),
    alive = listOf(e.player1.alive, e.player2.alive, e.player3?.alive ?: true, e.player4?.alive ?: true),
    items = e.itemViews(),
    scores = e.snakes.map { it.score.toInt() } + List(4 - e.snakes.size) { 0 },
    effects = e.snakes.map { e.effectsOf(it) } + List(4 - e.snakes.size) { emptyList() },
)
