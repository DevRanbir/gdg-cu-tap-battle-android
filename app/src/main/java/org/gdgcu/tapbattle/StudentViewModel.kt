package org.gdgcu.tapbattle

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.gdgcu.tapbattle.data.Link
import org.gdgcu.tapbattle.data.PermissionDeniedException
import org.gdgcu.tapbattle.data.backoffMillis
import org.gdgcu.tapbattle.game.Callsign
import org.gdgcu.tapbattle.game.RoomCode
import org.gdgcu.tapbattle.game.RoomPhase
import org.gdgcu.tapbattle.game.Standing
import org.gdgcu.tapbattle.game.phaseAt
import org.gdgcu.tapbattle.game.rankPlayers
import java.io.IOException

enum class EntryProblem { NotFound, Offline, Denied, Failed }
enum class TapProblem { Offline, Slow, Refused }

private data class Local(
    val name: String = "",
    val code: String = "",
    val joining: Boolean = false,
    val entryProblem: EntryProblem? = null,
    val room: String? = null,
    /** Highest total the server confirmed in the current round. */
    val confirmed: Int = 0,
    val accepted: Int = 0,
    val tapProblem: TapProblem? = null,
    val haptics: Boolean = true,
)

data class StudentState(
    val code: String,
    val joining: Boolean,
    val entryProblem: EntryProblem?,
    val name: String,
    val callsign: String,
    val haptics: Boolean,
    val room: String?,
    val view: RoomView,
    val score: Int,
    /** Goes up by one for each point the server accepts; drives feedback, never the score. */
    val accepted: Int,
    val tapProblem: TapProblem?,
    val standings: List<Standing>,
) {
    val you: Standing? get() = standings.firstOrNull { it.isYou }
}

class StudentViewModel(app: Application) : AndroidViewModel(app) {
    private val container = AppContainer.of(app)
    private val settings = container.settings
    private val rooms = container.rooms
    private val clock = container.clock
    private val watcher = RoomWatcher(viewModelScope, rooms, clock)
    private val local = MutableStateFlow(Local(name = settings.playerName, haptics = settings.haptics))

    private var joinJob: Job? = null
    private var pending = 0
    private var round: Long? = null
    private var checkInJob: Job? = null
    /** The database refused a check-in; playing still works, so stop asking until the next round. */
    private var checkInRefused = false

    val state = combine(local, watcher.view) { mine, view -> build(mine, view) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, build(local.value, watcher.view.value))

    init {
        viewModelScope.launch {
            watcher.view.collect { view ->
                checkIn(view)
                if (!view.feed.controlLoaded) return@collect
                val current = view.feed.control?.startedAt
                if (current != round) {
                    round = current
                    local.update { it.copy(confirmed = 0, tapProblem = null) }
                }
            }
        }
    }

    private fun build(mine: Local, view: RoomView): StudentState {
        val playerId = settings.playerId
        val score = maxOf(mine.confirmed, view.feed.scores[playerId] ?: 0)
        return StudentState(
            code = mine.code,
            joining = mine.joining,
            entryProblem = mine.entryProblem,
            name = mine.name,
            callsign = Callsign.of(playerId),
            haptics = mine.haptics,
            room = mine.room,
            view = view,
            score = score,
            accepted = mine.accepted,
            tapProblem = mine.tapProblem,
            standings = rankPlayers(view.feed.scores + (playerId to score), playerId),
        )
    }

    /** Also runs again after the host clears the room for another round. */
    private fun checkIn(view: RoomView) {
        if (view.stage != Stage.Waiting) checkInRefused = false
        val room = local.value.room ?: return
        val feed = view.feed
        val absent = view.stage == Stage.Waiting && feed.link == Link.Live && feed.control != null &&
            feed.scoresLoaded && settings.playerId !in feed.scores
        if (!absent || checkInRefused || checkInJob?.isActive == true) return
        checkInJob = viewModelScope.launch {
            for (attempt in 1..4) {
                try {
                    rooms.checkIn(room, settings.playerId)
                    return@launch
                } catch (_: PermissionDeniedException) {
                    checkInRefused = true
                    return@launch
                } catch (_: IOException) {
                    delay(backoffMillis(attempt))
                }
            }
        }
    }

    /** Takes a player who leaves before the start off the host's list. */
    private fun checkOut(room: String) {
        val waiting = watcher.view.value.stage == Stage.Waiting
        val playerId = settings.playerId
        val running = checkInJob
        checkInJob = null
        viewModelScope.launch {
            running?.cancelAndJoin()
            if (waiting) try {
                rooms.checkOut(room, playerId)
            } catch (_: IOException) {
                // The name stays on the list until the host clears the room.
            }
        }
    }

    fun setCode(input: String) {
        val code = RoomCode.clean(input)
        local.update { it.copy(code = code, entryProblem = null) }
    }

    /** Only from the entry screen: a new name is a new player, so it must not change inside a room. */
    fun setName(input: String) {
        val name = Callsign.cleanName(input)
        settings.playerName = name
        local.update { it.copy(name = name) }
    }

    fun previewName(input: String) = Callsign.of(settings.idFor(input))

    fun setHaptics(on: Boolean) {
        settings.haptics = on
        local.update { it.copy(haptics = on) }
    }

    fun join() {
        val code = local.value.code
        if (local.value.joining || code.length != RoomCode.LENGTH) return
        if (!RoomCode.isValid(code)) {
            local.update { it.copy(entryProblem = EntryProblem.NotFound) }
            return
        }
        local.update { it.copy(joining = true, entryProblem = null) }
        joinJob = viewModelScope.launch {
            val problem = try {
                if (rooms.readControl(code) == null) EntryProblem.NotFound else null
            } catch (_: PermissionDeniedException) {
                EntryProblem.Denied
            } catch (e: IOException) {
                if (e is org.gdgcu.tapbattle.data.HttpStatusException) EntryProblem.Failed else EntryProblem.Offline
            }
            if (problem == null) {
                open(code)
            } else {
                local.update { it.copy(joining = false, entryProblem = problem) }
            }
        }
    }

    /** Puts the host into their own room, which needs no code check. Does nothing if already there. */
    fun enter(code: String) {
        if (local.value.room == code) return
        joinJob?.cancel()
        open(code)
    }

    private fun open(code: String) {
        round = null
        checkInRefused = false
        local.update { it.copy(joining = false, room = code, confirmed = 0, tapProblem = null) }
        watcher.watch(code)
    }

    fun leave() {
        joinJob?.cancel()
        local.value.room?.let(::checkOut)
        watcher.stop()
        local.update { it.copy(room = null, joining = false, confirmed = 0, tapProblem = null, entryProblem = null) }
    }

    fun retry() = watcher.retry()
    fun setForeground(visible: Boolean) = watcher.setForeground(visible)

    /** Called once per finger press. One press sends one increment, and a failed one is never resent. */
    fun tap() {
        val room = local.value.room ?: return
        val control = watcher.view.value.feed.control ?: return
        if (control.phaseAt(clock.now()) !is RoomPhase.Active) return
        if (watcher.view.value.feed.link == Link.Denied) return
        if (pending >= MAX_PENDING) {
            local.update { it.copy(tapProblem = TapProblem.Slow) }
            return
        }
        val tapRound = control.startedAt
        pending++
        viewModelScope.launch {
            try {
                val total = rooms.addPoint(room, settings.playerId)
                if (isCurrent(room, tapRound)) local.update {
                    it.copy(confirmed = maxOf(it.confirmed, total), accepted = it.accepted + 1, tapProblem = null)
                }
            } catch (_: PermissionDeniedException) {
                // A tap in flight at the whistle is refused by design; only report refusals mid-round.
                val stillOpen = watcher.view.value.feed.control?.phaseAt(clock.now() + 1_500) is RoomPhase.Active
                if (stillOpen && isCurrent(room, tapRound)) local.update { it.copy(tapProblem = TapProblem.Refused) }
            } catch (_: IOException) {
                if (isCurrent(room, tapRound)) local.update { it.copy(tapProblem = TapProblem.Offline) }
            } finally {
                pending--
            }
        }
    }

    private fun isCurrent(room: String, tapRound: Long?) =
        local.value.room == room && watcher.view.value.feed.control?.startedAt == tapRound

    fun serverNow() = clock.now()

    private companion object {
        const val MAX_PENDING = 30
    }
}
