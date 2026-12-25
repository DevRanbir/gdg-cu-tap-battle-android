package org.gdgcu.tapbattle

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.gdgcu.tapbattle.game.Callsign
import org.gdgcu.tapbattle.game.rankPlayers
import org.gdgcu.tapbattle.ui.ResultPoster
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.random.Random

/**
 * Plays the real app on a real phone against the local Firebase emulators. It touches only its own
 * window, so it also works on phones that block taps sent over USB. A script on the computer
 * creates and starts the rooms, following the markers written to the log.
 */
@RunWith(AndroidJUnit4::class)
class PhonePlaythroughTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val args = InstrumentationRegistry.getArguments()
    private lateinit var activity: Activity

    private fun launch() {
        val intent = Intent(instrumentation.targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activity = instrumentation.startActivitySync(intent)
        Thread.sleep(1_200)
    }

    private fun mark(text: String) = Log.i("TapTest", text)

    private fun shot(name: String) {
        val file = File(instrumentation.targetContext.getExternalFilesDir(null), "$name.png")
        val image = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun walk(node: AccessibilityNodeInfo?, test: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (node == null) return null
        node.refresh() // Cached nodes keep old scores.
        if (test(node)) return node
        for (i in 0 until node.childCount) walk(node.getChild(i), test)?.let { return it }
        return null
    }

    private fun find(label: String, test: (AccessibilityNodeInfo) -> Boolean = { true }): AccessibilityNodeInfo {
        repeat(60) {
            walk(instrumentation.uiAutomation.rootInActiveWindow) {
                (it.text?.contains(label) == true || it.contentDescription?.contains(label) == true) && test(it)
            }?.let { return it }
            Thread.sleep(100)
        }
        shot("failed")
        error("Not on screen: $label")
    }

    private fun touch(action: Int, vararg points: Pair<Float, Float>, down: Long) {
        val props = Array(points.size) { i -> MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val coords = Array(points.size) { i -> MotionEvent.PointerCoords().apply { x = points[i].first; y = points[i].second; pressure = 1f; size = 1f } }
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, points.size, props, coords, 0, 0, 1f, 1f, 0, 0, 0x1002, 0)
        instrumentation.runOnMainSync { activity.window.decorView.dispatchTouchEvent(event) }
        event.recycle()
    }

    private fun press(label: String) {
        val node = find(label)
        val bounds = Rect().also(node::getBoundsInScreen)
        val at = bounds.exactCenterX() to bounds.exactCenterY()
        val down = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, at, down = down)
        Thread.sleep(40)
        touch(MotionEvent.ACTION_UP, at, down = down)
        Thread.sleep(500)
    }

    /** Dialogs live in their own window, so they are pressed through accessibility. */
    private fun choose(label: String) {
        var node: AccessibilityNodeInfo? = find(label)
        while (node != null && !node.isClickable) node = node.parent
        checkNotNull(node).performAction(AccessibilityNodeInfo.ACTION_CLICK)
        Thread.sleep(500)
    }

    /** Types through the input connection a keyboard uses, one key at a time, as fast as it can. */
    private fun type(label: String, text: String, enter: Boolean = false) {
        press(label)
        Thread.sleep(900) // The layout moves until the keyboard has finished sliding in.
        lateinit var keyboard: InputConnection
        instrumentation.runOnMainSync {
            keyboard = checkNotNull(activity.window.decorView.findFocus().onCreateInputConnection(EditorInfo()))
            keyboard.deleteSurroundingText(100, 100)
        }
        text.forEach { key -> instrumentation.runOnMainSync { keyboard.commitText(key.toString(), 1) } }
        Thread.sleep(300)
        if (enter) instrumentation.runOnMainSync { keyboard.performEditorAction(EditorInfo.IME_ACTION_GO) }
    }

    /** An app can only see pictures it made itself, so this never touches the owner's photos. */
    private fun deleteTestPosters() {
        val images = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        instrumentation.targetContext.contentResolver.delete(images, "${MediaStore.Images.Media.DISPLAY_NAME} LIKE 'tap-battle-%'", null)
    }

    /** Results a normal round does not reach: far down a big class, a tie, two players, one player. */
    @Test
    fun posters() {
        val context = instrumentation.targetContext
        val big = (1..130).associate { "player-$it" to 400 - it * 2 }
        val me = Callsign.idFor("Ranbir", "4b8f7f0e-6f0a-4a6e-9a51-0a8f2f0b7c11")
        val cases = listOf(
            mapOf(me to 194, "b" to 95, "c" to 40) to me,
            big.filterValues { it > 384 } to "player-2",
            big to "player-112",
            mapOf("a" to 120, "b" to 120, "c" to 64, "d" to 31) to "b",
            mapOf("a" to 88, "b" to 61) to "b",
            mapOf("a" to 1) to "a",
        )
        cases.forEachIndexed { i, (scores, id) ->
            val standings = rankPlayers(scores, id)
            val image = ResultPoster(context).draw(standings, standings.single { it.isYou })
            File(context.getExternalFilesDir(null), "poster$i.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun student() {
        val code = checkNotNull(args.getString("room"))
        launch()
        shot("1_entry")
        type("Room code", code.dropLast(1) + if (code.last() == 'Z') "Y" else "Z")
        shot("2_typing")
        press("Join room")
        find("No room has that code")
        Thread.sleep(700)
        shot("3_wrong_code")
        press("Change name")
        Thread.sleep(900)
        instrumentation.sendStringSync("Ranbir")
        find(" Ranbir.")
        shot("n1_name")
        choose("Save")
        find(" Ranbir.")
        find("Enter your room code")
        shot("n2_entry")
        type("Room code", code)
        press("Join room")
        find("Wait for the start")
        Thread.sleep(900)
        shot("4_waiting")

        val bounds = Rect().also(find("Tap to score a point")::getBoundsInScreen)
        val centre = bounds.exactCenterX() to bounds.exactCenterY()
        fun near(spread: Int = bounds.width() / 5) =
            centre.first + Random.nextInt(-spread, spread) to centre.second + Random.nextInt(-spread, spread)
        mark("WAITING")
        while (walk(instrumentation.uiAutomation.rootInActiveWindow) { it.contentDescription?.startsWith("Your score") == true } == null) Thread.sleep(50)

        var sent = 0
        val began = SystemClock.elapsedRealtime()
        val shots = ArrayDeque(listOf(1_500L to "5_start", 12_000L to "6_middle", 23_000L to "7_late"))
        while (SystemClock.elapsedRealtime() - began < 26_000) {
            val down = SystemClock.uptimeMillis()
            if (sent % 5 == 0) {
                // Two thumbs overlapping on the button must count as two taps.
                val a = near(); val b = near()
                touch(MotionEvent.ACTION_DOWN, a, down = down)
                touch(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), a, b, down = down)
                touch(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), a, b, down = down)
                touch(MotionEvent.ACTION_UP, a, down = down)
                sent += 2
            } else {
                val a = near()
                touch(MotionEvent.ACTION_DOWN, a, down = down)
                Thread.sleep(25)
                touch(MotionEvent.ACTION_UP, a, down = down)
                sent++
            }
            Thread.sleep(65)
            if (shots.isNotEmpty() && SystemClock.elapsedRealtime() - began > shots.first().first) shot(shots.removeFirst().second)
        }
        Thread.sleep(1_000)
        val shown = find("Your score").contentDescription.toString().filter(Char::isDigit).toInt()
        mark("SENT $sent SHOWN $shown")
        find("Full standings")
        check(find("You, ").text.endsWith(" Ranbir"))
        Thread.sleep(1_800)
        shot("8_final")
        press("Save poster")
        find("Saved to your photos")
        shot("9_saved")
        press("Share result")
        Thread.sleep(2_500)
        shot("10_share")
        instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        deleteTestPosters()
        assertTrue("sent $sent, shown $shown", shown == sent)
    }

    /** Taps for a while and returns how many presses were sent. */
    private fun tapFor(millis: Long): Int {
        val bounds = Rect().also(find("Tap to score a point")::getBoundsInScreen)
        val at = bounds.exactCenterX() to bounds.exactCenterY()
        val began = SystemClock.elapsedRealtime()
        var sent = 0
        while (SystemClock.elapsedRealtime() - began < millis) {
            val down = SystemClock.uptimeMillis()
            touch(MotionEvent.ACTION_DOWN, at, down = down)
            Thread.sleep(25)
            touch(MotionEvent.ACTION_UP, at, down = down)
            sent++
            Thread.sleep(65)
        }
        Thread.sleep(1_000)
        return sent
    }

    private fun shownScore() = find("Your score").contentDescription.toString().filter(Char::isDigit).toInt()

    /** A host's own code, a taken code, reopening an older room, and a student joining by the code. */
    @Test
    fun roomCodes() {
        launch()
        press("Host a room")
        type("Email", "test-host@example.test")
        type("Password", "emulator-only")
        press("Sign in")
        find("Choose a room code")
        type("Room code", "gdgcu1", enter = true)
        find("Join with this code")
        find("Room code G D G C U 1")
        press("Back")
        find("Open room G D G C U 1")

        type("Room code", "GDGCU1", enter = true)
        find("already has a room")
        Thread.sleep(700)
        shot("c1_taken")
        press("Open GDG CU1")
        find("Room code G D G C U 1")
        press("Back")

        press("Create room") // Empty field: a random code.
        find("Join with this code")
        press("Back")
        find("Your previous rooms")
        Thread.sleep(500)
        shot("c2_previous")
        press("Open room G D G C U 1")
        find("Room code G D G C U 1")
        press("Back")
        press("Back")
        type("Room code", "GDGCU1", enter = true)
        find("Wait for the start")
        shot("c3_joined")
        Thread.sleep(1_500)
        press("Leave")
        find("Enter your room code")
        Thread.sleep(1_500)
    }

    @Test
    fun hostPlays() {
        launch()
        press("Host a room")
        type("Email", "test-host@example.test")
        type("Password", "emulator-only")
        press("Sign in")
        find("How long is the round")
        press("Create room")
        find("Join with this code")
        shot("p1_room")
        val code = find("Room code").contentDescription.toString().removePrefix("Room code ").replace(" ", "")
        press("Start and play")
        find("Your score")
        mark("ROOM $code")
        var sent = tapFor(4_000)
        shot("p2_playing")
        assertTrue("first spell: sent $sent, shown ${shownScore()}", shownScore() == sent)

        press("Host controls")
        find("Round in progress")
        find("You, ")
        shot("p3_controls")
        press("Play")
        sent += tapFor(3_000)
        assertTrue("second spell: sent $sent, shown ${shownScore()}", shownScore() == sent)

        press("Host controls")
        press("End now")
        choose("End now")
        find("See your result")
        Thread.sleep(600)
        shot("p4_ended")
        press("See your result")
        find("Full standings")
        Thread.sleep(1_800)
        shot("p5_result")
        press("Host controls")
        press("Set up another round")
        choose("Clear scores")
        find("Join with this code")
        find("Players joined: 1") // The host is still in the room as a player.
        press("Start and play")
        assertTrue("a new round starts at zero, shown ${shownScore()}", shownScore() == 0)
        sent = tapFor(2_000)
        assertTrue("next round: sent $sent, shown ${shownScore()}", shownScore() == sent)
        shot("p6_next")

        // Leaving everything lands on the entry screen, not back inside the room.
        press("Host controls")
        press("Back")
        find("How long is the round")
        press("Back")
        find("Enter your room code")
    }

    @Test
    fun host() {
        launch()
        press("Host a room")
        type("Email", "test-host@example.test")
        type("Password", "wrong")
        press("Sign in")
        find("don't match")
        Thread.sleep(400)
        shot("h1_wrong_password")
        type("Password", "emulator-only")
        press("Sign in")
        find("How long is the round")
        Thread.sleep(700)
        shot("h2_new_room")
        press("Create room")
        find("Join with this code")
        Thread.sleep(700)
        find("Nobody has joined yet")
        shot("h3_room")
        val code = find("Room code").contentDescription.toString().removePrefix("Room code ").replace(" ", "")
        mark("LOBBY $code")
        find("Players joined: 3")
        find(" Asha")
        shot("h3b_joined")
        press("Only start")
        find("Round in progress")
        mark("ROOM $code")
        Thread.sleep(6_000)
        shot("h4_live")
        press("End now")
        shot("h5_confirm")
        choose("End now")
        find("Final standings")
        Thread.sleep(800)
        shot("h6_ended")
        press("Set up another round")
        choose("Clear scores")
        find("Join with this code")
        Thread.sleep(900)
        shot("h7_reset")
    }
}
