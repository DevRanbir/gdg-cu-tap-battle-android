package org.gdgcu.tapbattle

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.gdgcu.tapbattle.data.HttpStatusException
import org.gdgcu.tapbattle.data.PermissionDeniedException
import org.gdgcu.tapbattle.data.RoomCodeTakenException
import org.gdgcu.tapbattle.data.SignInException
import org.gdgcu.tapbattle.data.SignInProblem
import org.gdgcu.tapbattle.game.DEFAULT_DURATION_SECONDS
import org.gdgcu.tapbattle.game.DURATION_RANGE
import org.gdgcu.tapbattle.game.RoomCode
import org.gdgcu.tapbattle.game.Standing
import org.gdgcu.tapbattle.game.joinedPlayers
import org.gdgcu.tapbattle.game.rankPlayers
import java.io.IOException

enum class HostProblem { CodeTaken, NotAllowed, CannotClear, Offline, SessionEnded, Failed }

private data class HostLocal(
    val signedIn: Boolean,
    val busy: Boolean = false,
    val signInProblem: SignInProblem? = null,
    val signInOffline: Boolean = false,
    val problem: HostProblem? = null,
    val room: String? = null,
    val duration: Int = DEFAULT_DURATION_SECONDS,
    /** The code typed for a new room; empty means a random one. */
    val newCode: String = "",
    val rooms: List<String> = emptyList(),
    /** The host is on the tap screen instead of the room controls. */
    val playing: Boolean = false,
)

data class HostState(
    val signedIn: Boolean,
    val needsApiKey: Boolean,
    val savedApiKey: String,
    val busy: Boolean,
    val signInProblem: SignInProblem?,
    val signInOffline: Boolean,
    val problem: HostProblem?,
    val room: String?,
    val newCode: String,
    val rooms: List<String>,
    val playing: Boolean,
    val duration: Int,
    val view: RoomView,
    val standings: List<Standing>,
    /** Player IDs and names in the room before the start. */
    val joined: List<Pair<String, String>>,
)

class HostViewModel(app: Application) : AndroidViewModel(app) {
    private val container = AppContainer.of(app)
    private val settings = container.settings
    private val auth = container.auth
    private val host = container.host
    private val watcher = RoomWatcher(viewModelScope, container.rooms, container.clock)
    private val local = MutableStateFlow(HostLocal(signedIn = auth.uid != null, rooms = settings.hostedRooms))

    val state = combine(local, watcher.view, ::build)
        .stateIn(viewModelScope, SharingStarted.Eagerly, build(local.value, watcher.view.value))

    private var durationJob: Job? = null
    private var adoptDuration = false

    init {
        // A reopened room keeps the length it was created with.
        viewModelScope.launch {
            watcher.view.collect { view ->
                val control = view.feed.control
                val room = local.value.room
                if (view.feed.roomMissing && room != null && room in local.value.rooms) remember { it - room }
                if (adoptDuration && control != null) {
                    adoptDuration = false
                    local.update { it.copy(duration = control.durationSeconds) }
                }
            }
        }
    }

    private fun build(mine: HostLocal, view: RoomView) = HostState(
        signedIn = mine.signedIn,
        needsApiKey = BuildConfig.FIREBASE_WEB_API_KEY.isBlank(),
        savedApiKey = settings.webApiKey,
        busy = mine.busy,
        signInProblem = mine.signInProblem,
        signInOffline = mine.signInOffline,
        problem = mine.problem,
        room = mine.room,
        newCode = mine.newCode,
        rooms = mine.rooms,
        playing = mine.playing,
        duration = mine.duration,
        view = view,
        standings = rankPlayers(view.feed.scores, yourId = settings.playerId),
        joined = if (view.stage == Stage.Waiting) joinedPlayers(view.feed.scores) else emptyList(),
    )

    fun signIn(email: String, password: String, apiKey: String) {
        if (local.value.busy) return
        local.update { it.copy(busy = true, signInProblem = null, signInOffline = false) }
        viewModelScope.launch {
            try {
                auth.signIn(email.trim(), password, apiKey.trim())
                if (BuildConfig.FIREBASE_WEB_API_KEY.isBlank()) settings.webApiKey = apiKey.trim()
                local.update { it.copy(busy = false, signedIn = true) }
            } catch (e: SignInException) {
                local.update { it.copy(busy = false, signInProblem = e.problem) }
            } catch (_: IOException) {
                local.update { it.copy(busy = false, signInOffline = true) }
            }
        }
    }

    fun signOut() {
        closeRoom()
        auth.signOut()
        local.update { it.copy(signedIn = false, problem = null) }
    }

    fun setDuration(seconds: Int) {
        val duration = seconds.coerceIn(DURATION_RANGE)
        local.update { it.copy(duration = duration) }
        val room = local.value.room ?: return
        durationJob?.cancel()
        durationJob = viewModelScope.launch {
            delay(350) // One write after a run of presses, not one for each.
            val problem = attempt { host.setDuration(room, duration) }
            if (problem != null) local.update { it.copy(problem = problem) }
        }
    }

    fun setNewCode(input: String) = local.update { it.copy(newCode = RoomCode.clean(input), problem = null) }

    fun createRoom() {
        val chosen = local.value.newCode
        if (chosen.isNotEmpty() && !RoomCode.isValid(chosen)) return
        write {
            val code = if (chosen.isEmpty()) host.createRoom(local.value.duration)
            else chosen.also { host.createRoom(it, local.value.duration) }
            open(code)
        }
    }

    fun openRoom(code: String) {
        if (!local.value.busy) open(code)
    }

    private fun open(code: String) {
        adoptDuration = true
        watcher.watch(code)
        remember { listOf(code) + (it - code) }
        local.update { it.copy(room = code, newCode = "", problem = null, playing = false) }
    }

    private fun remember(change: (List<String>) -> List<String>) {
        val rooms = change(local.value.rooms).take(MAX_ROOMS)
        settings.hostedRooms = rooms
        local.update { it.copy(rooms = rooms) }
    }

    fun closeRoom() {
        durationJob?.cancel()
        watcher.stop()
        local.update { it.copy(room = null, problem = null, playing = false) }
    }

    fun start(play: Boolean) = write {
        durationJob?.cancelAndJoin()
        val room = requireRoom()
        host.start(room, local.value.duration)
        local.update { if (it.room == room) it.copy(playing = play) else it }
    }

    fun setPlaying(playing: Boolean) = local.update { it.copy(playing = playing && it.room != null) }

    fun end() = write { host.end(requireRoom()) }

    /** Clearing scores has its own rule, so it can be refused for a host who may do everything else. */
    fun reset() = write(ifRefused = HostProblem.CannotClear) { host.reset(requireRoom(), local.value.duration) }

    fun retry() = watcher.retry()
    fun setForeground(visible: Boolean) = watcher.setForeground(visible)
    fun serverNow() = container.clock.now()

    private fun requireRoom() = checkNotNull(local.value.room)

    private fun write(ifRefused: HostProblem = HostProblem.NotAllowed, block: suspend () -> Unit) {
        if (local.value.busy) return
        local.update { it.copy(busy = true, problem = null) }
        viewModelScope.launch {
            val problem = attempt(block).let { if (it == HostProblem.NotAllowed) ifRefused else it }
            local.update { it.copy(busy = false, problem = problem) }
        }
    }

    private suspend fun attempt(block: suspend () -> Unit): HostProblem? = try {
        block()
        null
    } catch (e: CancellationException) {
        throw e // Also an IllegalStateException, so it has to be let through first.
    } catch (_: RoomCodeTakenException) {
        HostProblem.CodeTaken
    } catch (_: PermissionDeniedException) {
        HostProblem.NotAllowed
    } catch (_: SignInException) {
        HostProblem.SessionEnded
    } catch (e: IOException) {
        if (e is HttpStatusException) HostProblem.Failed else HostProblem.Offline
    } catch (_: IllegalStateException) {
        HostProblem.Failed
    }

    private companion object {
        const val MAX_ROOMS = 8
    }
}
