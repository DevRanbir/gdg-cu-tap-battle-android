package org.gdgcu.tapbattle

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.gdgcu.tapbattle.data.Link
import org.gdgcu.tapbattle.data.RoomFeed
import org.gdgcu.tapbattle.data.RoomRepository
import org.gdgcu.tapbattle.data.observeRoom
import org.gdgcu.tapbattle.game.RoomPhase
import org.gdgcu.tapbattle.game.ServerClock
import org.gdgcu.tapbattle.game.phaseAt

enum class Stage { Waiting, Active, Finished }

data class RoomView(
    val feed: RoomFeed = RoomFeed(),
    val stage: Stage = Stage.Waiting,
    val secondsLeft: Int = 0,
)

/** Watches one room and turns its control node into a stage and a ticking clock. */
class RoomWatcher(
    private val scope: CoroutineScope,
    private val rooms: RoomRepository,
    private val clock: ServerClock,
) {
    private val _view = MutableStateFlow(RoomView())
    val view = _view.asStateFlow()

    private var room: String? = null
    private var job: Job? = null
    private var foreground = true

    fun watch(code: String) {
        room = code
        _view.value = RoomView()
        connect()
    }

    fun stop() {
        room = null
        job?.cancel()
        _view.value = RoomView()
    }

    fun retry() = connect()

    /** Streams close while the app is hidden: each one counts against Firebase's connection limit. */
    fun setForeground(visible: Boolean) {
        if (visible == foreground) return
        foreground = visible
        if (visible) connect() else job?.cancel()
    }

    private fun connect() {
        val code = room ?: return
        job?.cancel()
        if (!foreground) return
        job = scope.launch {
            rooms.observeRoom(code).collectLatest { incoming ->
                // A reconnect starts blank; keep showing the last known room until it loads.
                val known = _view.value.feed
                val feed = incoming.copy(
                    control = if (incoming.controlLoaded) incoming.control else known.control,
                    controlLoaded = incoming.controlLoaded || known.controlLoaded,
                    scores = if (incoming.scoresLoaded) incoming.scores else known.scores,
                    scoresLoaded = incoming.scoresLoaded || known.scoresLoaded,
                    link = if (incoming.link == Link.Connecting && known.controlLoaded) Link.Reconnecting else incoming.link,
                )
                while (true) {
                    val phase = feed.control?.phaseAt(clock.now()) ?: RoomPhase.Waiting
                    _view.value = when (phase) {
                        RoomPhase.Waiting -> RoomView(feed, Stage.Waiting, feed.control?.durationSeconds ?: 0)
                        is RoomPhase.Active -> RoomView(feed, Stage.Active, phase.secondsLeft)
                        RoomPhase.Finished -> RoomView(feed, Stage.Finished, 0)
                    }
                    if (phase !is RoomPhase.Active) break
                    delay(minOf(50, phase.remainingMillis))
                }
            }
        }
    }
}
