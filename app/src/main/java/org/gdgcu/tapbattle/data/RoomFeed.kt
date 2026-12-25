package org.gdgcu.tapbattle.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transform
import org.gdgcu.tapbattle.game.RoomControl
import java.io.IOException
import kotlin.random.Random

/** Latest value of one stream together with how it is doing. */
data class Observed<T>(val value: T?, val loaded: Boolean, val link: Link)

enum class Link { Connecting, Live, Reconnecting, Offline, Denied }

data class RoomFeed(
    val control: RoomControl? = null,
    val controlLoaded: Boolean = false,
    val scores: Map<String, Int> = emptyMap(),
    val scoresLoaded: Boolean = false,
    val link: Link = Link.Connecting,
) {
    val roomMissing: Boolean get() = controlLoaded && control == null
}

const val MAX_RECONNECTS = 8

/** 1, 2, 4, 8, 16, then 30 seconds, each shortened by up to half so a class does not reconnect in step. */
fun backoffMillis(failure: Int, random: Random = Random): Long {
    val full = (1_000L shl (failure - 1).coerceIn(0, 5)).coerceAtMost(30_000L)
    return full / 2 + random.nextLong(full / 2 + 1)
}

/** Reconnects after transient failures up to [MAX_RECONNECTS] in a row; a permission error is final. */
fun <T> Flow<T>.withReconnects(backoff: (Int) -> Long = { backoffMillis(it) }): Flow<Observed<T>> = flow {
    var last: T? = null
    var loaded = false
    var failures = 0
    while (true) {
        try {
            this@withReconnects.collect {
                failures = 0
                last = it
                loaded = true
                emit(Observed(it, true, Link.Live))
            }
        } catch (e: PermissionDeniedException) {
            emit(Observed(last, loaded, Link.Denied))
            return@flow
        } catch (_: IOException) {
            // Handled below, like a stream that simply ended.
        }
        failures++
        if (failures > MAX_RECONNECTS) {
            emit(Observed(last, loaded, Link.Offline))
            return@flow
        }
        emit(Observed(last, loaded, Link.Reconnecting))
        delay(backoff(failures))
    }
}

/** At most five leaderboard updates a second: a full room can produce hundreds of points a second. */
private fun <T> Flow<T>.calm(): Flow<T> = conflate().transform {
    emit(it)
    delay(200)
}

fun RoomRepository.observeRoom(room: String): Flow<RoomFeed> = combine(
    observeControl(room).withReconnects().onStart { emit(Observed(null, false, Link.Connecting)) },
    observeScores(room).withReconnects().calm().onStart { emit(Observed(null, false, Link.Connecting)) },
) { control, scores ->
    RoomFeed(
        control = control.value,
        controlLoaded = control.loaded,
        scores = scores.value.orEmpty(),
        scoresLoaded = scores.loaded,
        link = listOf(Link.Denied, Link.Offline, Link.Reconnecting, Link.Connecting)
            .firstOrNull { it == control.link || it == scores.link } ?: Link.Live,
    )
}
