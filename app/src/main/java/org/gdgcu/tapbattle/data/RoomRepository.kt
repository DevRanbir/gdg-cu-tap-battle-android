package org.gdgcu.tapbattle.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.gdgcu.tapbattle.game.RoomCode
import org.gdgcu.tapbattle.game.RoomControl
import org.gdgcu.tapbattle.game.RoomStatus

/** Everything a student device may do: read one room, check one player in or out, and add one point. */
class RoomRepository(private val rest: FirebaseRest) {
    suspend fun readControl(room: String): RoomControl? =
        parseControl(rest.get(rest.url("rooms", room, "control")))

    fun observeControl(room: String): Flow<RoomControl?> =
        rest.observe(rest.url("rooms", room, "control")).map(::parseControl)

    fun observeScores(room: String): Flow<Map<String, Int>> =
        rest.observe(rest.url("rooms", room, "players")).map(::parseScores)

    /** Lists a waiting player for the host. The rules allow it only before the start, and only once. */
    suspend fun checkIn(room: String, playerId: String) {
        rest.put(rest.url("rooms", room, "players", playerId, "score"), JsonPrimitive(0))
    }

    suspend fun checkOut(room: String, playerId: String) {
        rest.put(rest.url("rooms", room, "players", playerId, "score"), JsonNull)
    }

    suspend fun addPoint(room: String, playerId: String): Int =
        rest.incrementByOne(rest.url("rooms", room, "players", playerId, "score"))
}

class RoomCodeTakenException : Exception("That room code is in use")

/** Instructor writes. Each carries a short-lived ID token that the database rules check. */
class HostRepository(private val rest: FirebaseRest, private val auth: InstructorAuth) {
    suspend fun createRoom(durationSeconds: Int): String {
        repeat(5) {
            val code = RoomCode.generate()
            try {
                rest.put(controlUrl(code), control(RoomStatus.Waiting, durationSeconds), onlyIfAbsent = true)
                return code
            } catch (e: HttpStatusException) {
                if (e.code != 412) throw e // 412: that code is taken, so try another.
            }
        }
        error("Could not find a free room code")
    }

    /** Creates a room under a code the host chose, and never replaces a room that is already there. */
    suspend fun createRoom(code: String, durationSeconds: Int) {
        try {
            rest.put(controlUrl(code), control(RoomStatus.Waiting, durationSeconds), onlyIfAbsent = true)
        } catch (e: HttpStatusException) {
            throw if (e.code == 412) RoomCodeTakenException() else e
        }
    }

    /** Lets waiting players see a new round length before the start. */
    suspend fun setDuration(room: String, durationSeconds: Int) {
        rest.put(rest.url("rooms", room, "control", "durationSeconds", auth = auth.token()), JsonPrimitive(durationSeconds))
    }

    suspend fun start(room: String, durationSeconds: Int) {
        rest.put(controlUrl(room), control(RoomStatus.Active, durationSeconds, FirebaseRest.SERVER_TIMESTAMP))
    }

    suspend fun end(room: String) {
        rest.put(rest.url("rooms", room, "control", "status", auth = auth.token()), JsonPrimitive(RoomStatus.Ended.wire))
    }

    /** Clears the scores and returns to waiting in one atomic update. */
    suspend fun reset(room: String, durationSeconds: Int) {
        val update = JsonObject(mapOf("control" to control(RoomStatus.Waiting, durationSeconds), "players" to JsonNull))
        rest.patch(rest.url("rooms", room, auth = auth.token()), update)
    }

    private suspend fun controlUrl(room: String) = rest.url("rooms", room, "control", auth = auth.token())

    private fun control(status: RoomStatus, durationSeconds: Int, startedAt: JsonObject? = null) = JsonObject(
        buildMap {
            put("status", JsonPrimitive(status.wire))
            put("durationSeconds", JsonPrimitive(durationSeconds))
            startedAt?.let { put("startedAt", it) }
        },
    )
}
