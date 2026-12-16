package org.gdgcu.tapbattle.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Small REST adapter so each fork only needs its Realtime Database URL. */
class FirebaseRestRepository(private val databaseUrl: String) {
    val isConfigured: Boolean get() = databaseUrl.isNotBlank()

    suspend fun putScore(roomId: String, score: PlayerScore) = withContext(Dispatchers.IO) {
        requireConfigured()
        val payload = JSONObject()
            .put("name", score.name)
            .put("score", score.score)
            .put("updatedAt", score.updatedAt)
        request("PUT", path(roomId, "scores", score.playerId), payload.toString())
    }

    suspend fun getScores(roomId: String): List<PlayerScore> = withContext(Dispatchers.IO) {
        requireConfigured()
        val response = request("GET", path(roomId, "scores"))
        if (response.isBlank() || response == "null") return@withContext emptyList()

        val scores = JSONObject(response)
        buildList {
            val keys = scores.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val item = scores.optJSONObject(id) ?: continue
                add(
                    PlayerScore(
                        playerId = id,
                        name = item.optString("name", "Tapper"),
                        score = item.optInt("score", 0),
                        updatedAt = item.optLong("updatedAt", 0L),
                    ),
                )
            }
        }.sortedByDescending(PlayerScore::score)
    }

    private fun requireConfigured() {
        check(isConfigured) { "Set firebaseDatabaseUrl in gradle.properties or local.properties first." }
    }

    private fun path(vararg parts: String) = parts.joinToString("/") { part ->
        part.trim().replace("%", "%25").replace("/", "%2F").replace(".", "%2E")
    }

    private fun request(method: String, path: String, body: String? = null): String {
        val base = databaseUrl.trim().trimEnd('/')
        val connection = (URL("$base/$path.json").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        return try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            check(status in 200..299) { "Firebase HTTP $status: $response" }
            response
        } finally {
            connection.disconnect()
        }
    }
}
