package org.gdgcu.tapbattle

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.gdgcu.tapbattle.data.Link
import org.gdgcu.tapbattle.game.RoomCode
import org.gdgcu.tapbattle.ui.EntryScreen
import org.gdgcu.tapbattle.ui.FinalScreen
import org.gdgcu.tapbattle.ui.FullState
import org.gdgcu.tapbattle.ui.HostHomeScreen
import org.gdgcu.tapbattle.ui.HostRoomScreen
import org.gdgcu.tapbattle.ui.HostSignInScreen
import org.gdgcu.tapbattle.ui.Paper
import org.gdgcu.tapbattle.ui.PlayScreen
import org.gdgcu.tapbattle.ui.PrimaryButton
import org.gdgcu.tapbattle.ui.SecondaryButton
import org.gdgcu.tapbattle.ui.TapBattleTheme

class MainActivity : ComponentActivity() {
    private val student by viewModels<StudentViewModel>()
    private val host by viewModels<HostViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        setContent {
            TapBattleTheme {
                var hosting by rememberSaveable { mutableStateOf(false) }
                if (hosting) HostMode(host, student) { hosting = false } else StudentMode(student) { hosting = true }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        student.setForeground(true)
        host.setForeground(true)
    }

    override fun onStop() {
        student.setForeground(false)
        host.setForeground(false)
        super.onStop()
    }
}

@Composable
private fun StudentMode(model: StudentViewModel, onHost: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    if (state.room == null) {
        SystemBars(darkStatus = true)
        EntryScreen(state, model::setCode, model::setName, model::previewName, model::join, onHost)
    } else {
        RoomPlay(model, state, isHost = false, onLeave = model::leave)
    }
}

/** The tap screen and results. A host sees the same ones, but leaving goes back to the room controls. */
@Composable
private fun RoomPlay(model: StudentViewModel, state: StudentState, isHost: Boolean, onLeave: () -> Unit) {
    val leaveLabel = if (isHost) "Host controls" else "Leave room"
    BackHandler(onBack = onLeave)
    KeepScreenOn()
    val feed = state.view.feed
    val problem = @Composable { title: String, body: String, denied: Boolean ->
        FullState(title, body, if (denied) Icons.Rounded.Lock else Icons.Rounded.CloudOff, Modifier.safeDrawingPadding()) {
            PrimaryButton("Reconnect", model::retry)
            SecondaryButton(leaveLabel, onLeave)
        }
    }
    val finished = state.view.stage == Stage.Finished && feed.link != Link.Denied && feed.control != null
    val playing = feed.control != null && state.view.stage != Stage.Finished && feed.link != Link.Denied && feed.link != Link.Offline
    SystemBars(darkStatus = playing || finished)
    Box(Modifier.fillMaxSize().background(Paper)) {
        when {
            feed.link == Link.Denied -> problem("Room not available", if (isHost) "Go back to the host controls and try again." else "Ask your host for help, then try again.", true)
            feed.roomMissing -> FullState("This room has closed", if (isHost) "Create a new one from the host page." else "Ask your host for a new code.", Icons.Rounded.SearchOff, Modifier.safeDrawingPadding()) {
                PrimaryButton(if (isHost) leaveLabel else "Enter another code", onLeave)
            }
            // Final results stay readable without a connection.
            feed.link == Link.Offline && state.view.stage != Stage.Finished -> problem("You're offline", "Points you scored are saved. Check your internet connection, then reconnect.", false)
            feed.control == null -> FullState("Joining the room", "Connecting to ${RoomCode.display(state.room.orEmpty())}.", null, Modifier.safeDrawingPadding()) {
                SecondaryButton(if (isHost) leaveLabel else "Cancel", onLeave)
            }
            state.view.stage == Stage.Finished -> FinalScreen(state, isHost, onLeave)
            else -> PlayScreen(state, model::serverNow, model::tap, model::setHaptics, leaveLabel, onLeave)
        }
    }
}

@Composable
private fun HostMode(model: HostViewModel, player: StudentViewModel, onExit: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val playerState by player.state.collectAsStateWithLifecycle()
    val room = state.room
    if (room != null && state.playing && playerState.room == room) {
        RoomPlay(player, playerState, isHost = true) { model.setPlaying(false) }
        return
    }
    val closeRoom = { player.leave(); model.closeRoom() }
    SystemBars(darkStatus = true)
    BackHandler { if (room != null) closeRoom() else onExit() }
    when {
        !state.signedIn -> HostSignInScreen(state, model::signIn, onExit)
        room == null -> HostHomeScreen(state, model::setNewCode, model::setDuration, model::createRoom, model::openRoom, model::signOut, onExit)
        else -> {
            KeepScreenOn()
            HostRoomScreen(
                state, model::serverNow, model::setDuration,
                onStart = { play ->
                    if (play) player.enter(room) // Joined first, so the round opens without a pause.
                    model.start(play)
                },
                onPlay = { player.enter(room); model.setPlaying(true) },
                model::end, model::reset, model::retry, closeRoom,
            )
        }
    }
}

@Composable
private fun SystemBars(darkStatus: Boolean) {
    val view = LocalView.current
    LaunchedEffect(darkStatus) {
        val window = (view.context as? ComponentActivity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !darkStatus
            isAppearanceLightNavigationBars = true
        }
    }
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
