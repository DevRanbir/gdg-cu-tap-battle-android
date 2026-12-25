package org.gdgcu.tapbattle.game

import java.util.concurrent.atomic.AtomicReference

/**
 * Estimates Firebase server time without trusting the phone's wall clock.
 *
 * An HTTP Date header D is truncated to seconds, so the server's clock read somewhere in
 * [D, D + 1s) between sending the request and receiving the response. Each response therefore
 * bounds the offset, and intersecting the bounds of several responses narrows it quickly.
 */
class ServerClock(
    private val elapsedMillis: () -> Long,
    wallMillis: () -> Long = System::currentTimeMillis,
) {
    private data class Bounds(val low: Long, val high: Long)

    private val fallback = wallMillis() - elapsedMillis()
    private val bounds = AtomicReference<Bounds?>(null)

    fun elapsed() = elapsedMillis()

    fun onResponse(dateMillis: Long, sentElapsed: Long, receivedElapsed: Long) {
        val sample = Bounds(dateMillis - receivedElapsed, dateMillis + 1_000 - sentElapsed)
        bounds.updateAndGet { known ->
            if (known == null) return@updateAndGet sample
            val low = maxOf(known.low, sample.low)
            val high = minOf(known.high, sample.high)
            // Disjoint bounds mean the clocks drifted or a server differs; trust the newest reading.
            if (low <= high) Bounds(low, high) else sample
        }
    }

    fun now(): Long {
        val known = bounds.get()
        val offset = if (known == null) fallback else (known.low + known.high) / 2
        return elapsedMillis() + offset
    }
}
