package org.gdgcu.tapbattle

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.gdgcu.tapbattle.data.*
import org.gdgcu.tapbattle.game.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.IOException

class FirebaseRestTest {
    private val server = MockWebServer()
    private lateinit var rest: FirebaseRest
    private lateinit var rooms: RoomRepository

    @Before fun start() {
        server.start()
        rest = FirebaseRest(server.url("/").toString(), ServerClock({ System.nanoTime() / 1_000_000 }))
        rooms = RoomRepository(rest)
    }

    @After fun stop() = server.shutdown()

    @Test fun `a tap sends exactly one atomic increment`() = runBlocking {
        server.enqueue(MockResponse().setBody("42"))
        assertEquals(42, rooms.addPoint("K7M3QX", "player-1"))
        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/rooms/K7M3QX/players/player-1/score.json", request.path)
        assertEquals("""{".sv":{"increment":1}}""", request.body.readUtf8())
        assertEquals(1, server.requestCount)
    }

    @Test fun `a dropped tap is not resent`() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.DISCONNECT_AFTER_REQUEST))
        server.enqueue(MockResponse().setBody("2"))
        try { rooms.addPoint("K7M3QX", "p"); fail() } catch (_: IOException) { }
        assertEquals(1, server.requestCount)
    }

    @Test fun `paths are encoded and unsafe keys refused`() {
        assertTrue(rest.url("rooms", "a b?x=1", "control").toString().endsWith("/rooms/a%20b%3Fx=1/control.json"))
        listOf("..", "a/b", "", "a.b", "x#y").forEach { bad ->
            assertThrows(IllegalArgumentException::class.java) { rest.url("rooms", bad) }
        }
    }

    @Test fun `permission errors and missing rooms are distinct`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"Permission denied"}"""))
        try { rooms.readControl("K7M3QX"); fail() } catch (_: PermissionDeniedException) { }
        server.enqueue(MockResponse().setBody("null"))
        assertNull(rooms.readControl("K7M3QX"))
    }

    @Test fun `stream applies put and patch then reports cancel`() = runBlocking {
        val events = """
            event: put
            data: {"path":"/","data":{"a":{"score":1}}}

            event: keep-alive
            data: null

            event: patch
            data: {"path":"/b","data":{"score":3}}

            event: put
            data: {"path":"/a/score","data":2}

            event: put
            data: {"path":"/b","data":null}

            event: cancel
            data: null


        """.trimIndent()
        server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(events))
        val seen = rooms.observeScores("K7M3QX").withReconnects { 1 }.toList()
        assertEquals(
            listOf(mapOf("a" to 1), mapOf("a" to 1, "b" to 3), mapOf("a" to 2, "b" to 3), mapOf("a" to 2)),
            seen.filter { it.link == Link.Live }.map { it.value },
        )
        assertEquals(Link.Denied, seen.last().link)
        assertEquals("text/event-stream", server.takeRequest().getHeader("Accept"))
        assertEquals(1, server.requestCount) // Permission errors are not retried.
    }

    @Test fun `reconnects are bounded`() = runBlocking {
        var attempts = 0
        val result = flow<Int> { attempts++; throw IOException("down") }.withReconnects { 0 }.toList()
        assertEquals(MAX_RECONNECTS + 1, attempts)
        assertEquals(Link.Offline, result.last().link)
        (1..12).forEach { assertTrue(backoffMillis(it) in 500..30_000) }
    }

    @Test fun `control parsing`() {
        fun parse(text: String) = parseControl(Json.parseToJsonElement(text))
        assertEquals(RoomControl(RoomStatus.Active, 45, 99), parse("""{"status":"active","durationSeconds":45,"startedAt":99}"""))
        assertEquals(30, parse("""{"status":"waiting"}""")!!.durationSeconds)
        assertEquals(30, parse("""{"status":"waiting","durationSeconds":99999}""")!!.durationSeconds)
        assertNull(parse("""{"status":"bogus"}"""))
        assertNull(parseControl(JsonNull))
    }

    @Test fun `sign-in keeps the token in memory and refreshes it before expiry`() = runBlocking {
        var elapsed = 0L
        val url = server.url("/auth").toString()
        val auth = InstructorAuth(rest, url, url) { elapsed }
        server.enqueue(MockResponse().setBody("""{"localId":"host","idToken":"one","refreshToken":"r","expiresIn":"3600"}"""))
        auth.signIn("host@example.test", "pw", "key")
        assertEquals("one", auth.token())
        elapsed = 3_500_000
        server.enqueue(MockResponse().setBody("""{"id_token":"two","refresh_token":"r2","expires_in":"3600"}"""))
        assertEquals("two", auth.token())
        assertEquals("/auth/v1/accounts:signInWithPassword?key=key", server.takeRequest().path)
        assertEquals("/auth/v1/token?key=key", server.takeRequest().path)
        auth.signOut()
        assertNull(auth.uid)
    }

    @Test fun `sign-in errors are explained`() {
        fun problem(message: String) = InstructorAuth.problemFor("""{"error":{"message":"$message"}}""")
        assertEquals(SignInProblem.WrongCredentials, problem("INVALID_LOGIN_CREDENTIALS"))
        assertEquals(SignInProblem.ProviderDisabled, problem("OPERATION_NOT_ALLOWED"))
        assertEquals(SignInProblem.BadApiKey, problem("API key not valid. Please pass a valid API key."))
        assertEquals(SignInProblem.Unknown, InstructorAuth.problemFor("<html>"))
    }

    @Test fun `starting a round uses the server timestamp and the token`() = runBlocking {
        val url = server.url("/auth").toString()
        val auth = InstructorAuth(rest, url, url) { 0L }
        server.enqueue(MockResponse().setBody("""{"localId":"host","idToken":"tok","refreshToken":"r","expiresIn":"3600"}"""))
        auth.signIn("host@example.test", "pw", "key"); server.takeRequest()
        server.enqueue(MockResponse().setBody("{}"))
        HostRepository(rest, auth).start("K7M3QX", 30)
        val request = server.takeRequest()
        assertEquals("/rooms/K7M3QX/control.json?auth=tok", request.path)
        assertEquals("""{"status":"active","durationSeconds":30,"startedAt":{".sv":"timestamp"}}""", request.body.readUtf8())
    }
}
