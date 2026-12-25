package org.gdgcu.tapbattle

import org.gdgcu.tapbattle.game.*
import org.junit.Assert.*
import org.junit.Test

class GameLogicTest {
    private val active = RoomControl(RoomStatus.Active, 30, 1_000_000)

    @Test fun `countdown comes from server start and duration`() {
        val start = active.phaseAt(1_000_000) as RoomPhase.Active
        assertEquals(30, start.secondsLeft)
        assertEquals(1f, start.fraction)
        assertEquals(15, (active.phaseAt(1_015_000) as RoomPhase.Active).secondsLeft)
        assertEquals(1, (active.phaseAt(1_029_999) as RoomPhase.Active).secondsLeft)
        assertEquals(RoomPhase.Finished, active.phaseAt(1_030_000))
    }

    @Test fun `waiting and ended ignore the clock`() {
        assertEquals(RoomPhase.Waiting, RoomControl(RoomStatus.Waiting).phaseAt(0))
        assertEquals(RoomPhase.Finished, active.copy(status = RoomStatus.Ended).phaseAt(1_000_001))
        assertEquals(RoomPhase.Waiting, active.copy(startedAt = null).phaseAt(5))
    }

    @Test fun `equal scores share a rank and zero is not listed`() {
        val ranked = rankPlayers(mapOf("a" to 5, "b" to 9, "c" to 5, "d" to 1, "e" to 0), "c")
        assertEquals(listOf(1, 2, 2, 4), ranked.map { it.rank })
        assertEquals("c", ranked.single { it.isYou }.playerId)
    }

    @Test fun `checked-in players are listed but not ranked`() {
        val scores = mapOf("a" to 0, "b" to 0, "c" to 0)
        assertEquals(scores.keys, joinedPlayers(scores).map { it.first }.toSet())
        assertEquals(joinedPlayers(scores).map { it.second }.sorted(), joinedPlayers(scores).map { it.second })
        assertTrue(rankPlayers(scores, "a").isEmpty())
    }

    @Test fun `ordinals`() {
        assertEquals(listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "112th"), listOf(1, 2, 3, 4, 11, 12, 13, 21, 112).map(::ordinal))
    }

    @Test fun `room codes are valid and forgiving to type`() {
        repeat(500) { assertTrue(RoomCode.isValid(RoomCode.generate())) }
        assertEquals("K7M3QX", RoomCode.clean(" k7m-3qx "))
        assertFalse(RoomCode.isValid("../../"))
        assertTrue("a host may choose look-alikes", RoomCode.isValid("GDGCU1"))
        assertFalse(RoomCode.isValid("GDG"))
    }

    @Test fun `callsign is stable`() {
        val id = "4b8f7f0e-6f0a-4a6e-9a51-0a8f2f0b7c11"
        assertEquals(Callsign.of(id), Callsign.of(id))
        assertTrue(Callsign.of(id).matches(Regex("[A-Z][a-z]+ [A-Z][a-z]+")))
    }

    @Test fun `a typed name travels inside the player id`() {
        val device = "4b8f7f0e-6f0a-4a6e-9a51-0a8f2f0b7c11"
        for (length in 1..Callsign.MAX_NAME) {
            val id = Callsign.idFor("Ranbirkhuran".take(length), device)
            assertTrue(id, id.matches(Regex("[a-z0-9-]{36}")))
            assertTrue(Callsign.of(id).endsWith(" " + "Ranbirkhuran".take(length)))
        }
        assertEquals(device, Callsign.idFor("  !! ", device))
        assertEquals("JoseK", Callsign.cleanName("Jos\u00e9 K."))
        val words = listOf("Al", "Ranbir").map { Callsign.of(Callsign.idFor(it, device)).substringBefore(' ') }
        assertEquals("the word does not change with the name", words[0], words[1])
    }

    @Test fun `repeated names in a room are told apart`() {
        val ids = (0 until 20_000).map { "player-$it" }
        val names = Callsign.forRoom(ids)
        assertEquals(ids.size, names.values.toSet().size)
        assertEquals(names, Callsign.forRoom(ids.shuffled()))
    }

    @Test fun `server clock narrows from one-second Date headers`() {
        var elapsed = 0L
        val trueOffset = 1_700_000_000_400L
        val clock = ServerClock({ elapsed }, { 0L }) // Phone clock is decades wrong.
        repeat(12) {
            val sent = elapsed
            elapsed += 60
            val date = (sent + 30 + trueOffset) / 1_000 * 1_000
            clock.onResponse(date, sent, elapsed)
            elapsed += 270
        }
        assertTrue(kotlin.math.abs(clock.now() - (elapsed + trueOffset)) < 200)
    }
}
