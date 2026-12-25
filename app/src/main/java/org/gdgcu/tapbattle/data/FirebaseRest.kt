package org.gdgcu.tapbattle.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSource
import org.gdgcu.tapbattle.game.ServerClock
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class PermissionDeniedException : IOException("Permission denied")
class HttpStatusException(val code: Int, val body: String) : IOException("HTTP $code")

/** Realtime Database over REST and Server-Sent Events. Holds no credentials and logs nothing. */
class FirebaseRest(databaseUrl: String, private val clock: ServerClock) {
    private val base: HttpUrl = databaseUrl.trim().toHttpUrl()

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()
        .also { it.dispatcher.maxRequestsPerHost = 12 }

    /** An increment is not idempotent, so OkHttp must never silently resend one. */
    private val incrementClient = client.newBuilder().retryOnConnectionFailure(false).build()

    /** Firebase sends a keep-alive every 30 seconds; silence for longer means the link is dead. */
    private val streamClient = client.newBuilder()
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .build()

    /** Every segment is percent-encoded separately, so none can reach outside its own node. */
    fun url(vararg segments: String, auth: String? = null, params: Map<String, String> = emptyMap()): HttpUrl {
        require(segments.isNotEmpty() && segments.all(::isSafeKey)) { "Invalid database path" }
        return base.newBuilder().apply {
            segments.forEachIndexed { i, segment ->
                addPathSegment(if (i == segments.lastIndex) "$segment.json" else segment)
            }
            params.forEach { (key, value) -> addQueryParameter(key, value) }
            auth?.let { addQueryParameter("auth", it) }
        }.build()
    }

    suspend fun get(url: HttpUrl): JsonElement = execute(client, Request.Builder().url(url).build())

    /** Adds exactly one on the server and returns the total the server stored. */
    suspend fun incrementByOne(url: HttpUrl): Int {
        val request = Request.Builder().url(url).put(INCREMENT.toRequestBody(JSON_TYPE)).build()
        return execute(incrementClient, request).jsonPrimitive.content.toDouble().toInt()
    }

    suspend fun put(url: HttpUrl, body: JsonElement, onlyIfAbsent: Boolean = false): JsonElement =
        execute(client, Request.Builder().url(url).put(body.toString().toRequestBody(JSON_TYPE)).apply {
            if (onlyIfAbsent) header("if-match", "null_etag")
        }.build())

    suspend fun patch(url: HttpUrl, body: JsonElement): JsonElement =
        execute(client, Request.Builder().url(url).patch(body.toString().toRequestBody(JSON_TYPE)).build())

    suspend fun postForm(url: HttpUrl, body: okhttp3.RequestBody): JsonElement =
        execute(client, Request.Builder().url(url).post(body).build())

    private suspend fun execute(http: OkHttpClient, request: Request): JsonElement =
        suspendCancellableCoroutine { continuation ->
            val call = http.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            val sent = clock.elapsed()
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!continuation.isCancelled) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use {
                            // Only database responses share the clock that `now` uses in the rules.
                            if (request.url.host == base.host) noteTime(it, sent)
                            readBody(it)
                        }
                    }
                    if (!continuation.isCancelled) {
                        result.fold({ continuation.resume(it) }, { continuation.resumeWithException(it) })
                    }
                }
            })
        }

    private fun noteTime(response: Response, sentElapsed: Long) {
        response.headers.getDate("Date")?.let { clock.onResponse(it.time, sentElapsed, clock.elapsed()) }
    }

    private fun readBody(response: Response): JsonElement {
        val text = response.body?.string().orEmpty()
        if (response.code == 401 || response.code == 403) throw PermissionDeniedException()
        if (!response.isSuccessful) throw HttpStatusException(response.code, text)
        return if (text.isBlank()) JsonNull else parse(text)
    }

    /**
     * Emits the whole node after each change. Fails with [PermissionDeniedException] when the rules
     * refuse or revoke access, and with another [IOException] when the connection drops.
     */
    fun observe(url: HttpUrl): Flow<JsonElement> = callbackFlow {
        val request = Request.Builder().url(url).header("Accept", "text/event-stream").build()
        val call = streamClient.newCall(request)
        val sent = clock.elapsed()
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                close(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    response.use {
                        noteTime(it, sent)
                        if (!it.isSuccessful) readBody(it)
                        var tree: JsonElement = JsonNull
                        readEvents(it.body!!.source()) { event, data ->
                            when (event) {
                                "put", "patch" -> {
                                    val message = parse(data) as? JsonObject ?: return@readEvents
                                    val path = message["path"]?.jsonPrimitive?.contentOrNull ?: "/"
                                    val value = message["data"] ?: JsonNull
                                    tree = if (event == "put") RtdbTree.put(tree, path, value)
                                    else RtdbTree.patch(tree, path, value)
                                    trySendBlocking(tree)
                                }
                                "cancel", "auth_revoked" -> throw PermissionDeniedException()
                            }
                        }
                    }
                    close(IOException("Stream closed"))
                } catch (e: Exception) {
                    close(e as? IOException ?: IOException(e))
                }
            }
        })
        awaitClose { call.cancel() }
    }.flowOn(Dispatchers.IO)

    companion object {
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
        const val INCREMENT = """{".sv":{"increment":1}}"""
        val SERVER_TIMESTAMP = JsonObject(mapOf(".sv" to JsonPrimitive("timestamp")))

        /** Realtime Database forbids these characters in keys; "." and ".." would also rewrite the path. */
        fun isSafeKey(key: String) =
            key.isNotBlank() && key.length <= 128 && key.none { it in ".$#[]/" || it.code < 32 || it.code == 127 }

        private fun parse(text: String): JsonElement = try {
            Json.parseToJsonElement(text)
        } catch (e: IllegalArgumentException) {
            throw IOException("Unexpected response", e)
        }

        internal fun readEvents(source: BufferedSource, onEvent: (event: String, data: String) -> Unit) {
            var event = ""
            val data = StringBuilder()
            while (true) {
                val line = source.readUtf8Line() ?: return
                when {
                    line.isEmpty() -> {
                        if (event.isNotEmpty()) onEvent(event, data.toString())
                        event = ""
                        data.clear()
                    }
                    line.startsWith("event:") -> event = line.substring(6).trim()
                    line.startsWith("data:") -> {
                        if (data.isNotEmpty()) data.append('\n')
                        data.append(line.substring(5).trim())
                    }
                }
            }
        }
    }
}
