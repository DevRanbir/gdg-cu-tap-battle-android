package org.gdgcu.tapbattle.game

const val DEFAULT_DURATION_SECONDS = 30
val DURATION_RANGE = 10..600

enum class RoomStatus(val wire: String) {
    Waiting("waiting"),
    Active("active"),
    Ended("ended");

    companion object {
        fun fromWire(value: String?) = entries.firstOrNull { it.wire == value }
    }
}

/** Mirror of /rooms/{roomCode}/control. */
data class RoomControl(
    val status: RoomStatus,
    val durationSeconds: Int = DEFAULT_DURATION_SECONDS,
    val startedAt: Long? = null,
) {
    val durationMillis: Long get() = durationSeconds * 1_000L
}

sealed interface RoomPhase {
    data object Waiting : RoomPhase

    data class Active(val remainingMillis: Long, val durationMillis: Long) : RoomPhase {
        /** 1 at the start of the round, 0 at the deadline. */
        val fraction: Float
            get() = if (durationMillis <= 0) 0f else (remainingMillis.toFloat() / durationMillis).coerceIn(0f, 1f)

        /** Rounded up, so the clock shows 0:01 until the round is really over. */
        val secondsLeft: Int get() = ((remainingMillis + 999) / 1_000).toInt()
    }

    data object Finished : RoomPhase
}

/** The one place the shared countdown is derived, always from server time. */
fun RoomControl.phaseAt(serverNowMillis: Long): RoomPhase = when (status) {
    RoomStatus.Waiting -> RoomPhase.Waiting
    RoomStatus.Ended -> RoomPhase.Finished
    RoomStatus.Active -> {
        val start = startedAt
        if (start == null) {
            RoomPhase.Waiting
        } else {
            val remaining = start + durationMillis - serverNowMillis
            if (remaining <= 0) RoomPhase.Finished
            else RoomPhase.Active(remaining.coerceAtMost(durationMillis), durationMillis)
        }
    }
}

fun formatClock(seconds: Int): String = "%d:%02d".format(java.util.Locale.ROOT, seconds / 60, seconds % 60)
