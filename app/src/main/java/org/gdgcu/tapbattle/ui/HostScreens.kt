package org.gdgcu.tapbattle.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.gdgcu.tapbattle.HostProblem
import org.gdgcu.tapbattle.HostState
import org.gdgcu.tapbattle.Stage
import org.gdgcu.tapbattle.data.Link
import org.gdgcu.tapbattle.data.SignInProblem
import org.gdgcu.tapbattle.game.DURATION_RANGE
import org.gdgcu.tapbattle.game.RoomCode
import org.gdgcu.tapbattle.game.RoomPhase
import org.gdgcu.tapbattle.game.formatClock
import org.gdgcu.tapbattle.game.phaseAt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HostFrame(title: String, onBack: () -> Unit, action: @Composable () -> Unit = {}, content: @Composable (PaddingValues) -> Unit) =
    Scaffold(
        containerColor = Paper,
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = { action() },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Ink, scrolledContainerColor = Ink, titleContentColor = Paper,
                    navigationIconContentColor = Paper, actionIconContentColor = Paper,
                ),
            )
        },
        content = content,
    )

@Composable
fun HostSignInScreen(state: HostState, onSignIn: (email: String, password: String, key: String) -> Unit, onBack: () -> Unit) {
    var email by rememberSaveable { mutableStateOf("") }
    // Deliberately not saveable: a password must not reach the saved instance state.
    var password by remember { mutableStateOf("") }
    var key by rememberSaveable { mutableStateOf(state.savedApiKey) }
    HostFrame("Host sign-in", onBack) { inset ->
        Column(
            Modifier.fillMaxSize().padding(inset).imePadding().verticalScroll(rememberScrollState())
                .widthIn(max = 520.dp).padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Only hosts sign in. Players join with a room code.", color = InkSoft, style = MaterialTheme.typography.bodyLarge)
            OutlinedTextField(
                email, { email = it }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            )
            OutlinedTextField(
                password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (state.needsApiKey) ImeAction.Next else ImeAction.Done),
            )
            if (state.needsApiKey) OutlinedTextField(
                key, { key = it }, Modifier.fillMaxWidth(), label = { Text("Firebase Web API key") }, singleLine = true,
                supportingText = { Text("In Firebase Console, open Project settings, then General. Saved on this phone after you sign in.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            )
            val message = state.signInMessage()
            if (message != null) Text(
                message, Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                color = Red, style = MaterialTheme.typography.titleSmall,
            )
            PrimaryButton(
                "Sign in", { onSignIn(email, password, key) }, Modifier.padding(top = 6.dp),
                enabled = email.isNotBlank() && password.isNotEmpty() && key.isNotBlank(),
                busy = state.busy,
            )
        }
    }
}

private fun HostState.signInMessage() = when {
    signInOffline -> "You're offline. Check your internet connection and sign in again."
    else -> when (signInProblem) {
        null -> null
        SignInProblem.WrongCredentials -> "That email and password don't match a host account."
        SignInProblem.ProviderDisabled -> "Host sign-in isn't available right now."
        SignInProblem.BadApiKey -> "Host sign-in isn't available right now."
        SignInProblem.TooManyAttempts -> "Too many attempts. Wait a few minutes, then sign in again."
        SignInProblem.Unknown -> "Couldn't sign you in. Try again."
    }
}

@Composable
fun HostHomeScreen(state: HostState, onCode: (String) -> Unit, onDuration: (Int) -> Unit, onCreate: () -> Unit, onOpen: (String) -> Unit, onSignOut: () -> Unit, onBack: () -> Unit) =
    HostFrame("Host a room", onBack, { TextButton(onSignOut) { Text("Sign out", color = Paper, style = MaterialTheme.typography.labelMedium) } }) { inset ->
        Column(
            Modifier.fillMaxSize().padding(inset).imePadding().verticalScroll(rememberScrollState())
                .widthIn(max = 520.dp).padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            val taken = state.problem == HostProblem.CodeTaken
            val ready = state.newCode.isEmpty() || RoomCode.isValid(state.newCode)
            val keyboard = LocalSoftwareKeyboardController.current
            Text("Choose a room code", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            Text(
                "Use 6 letters or numbers, or leave it empty for a random code.",
                Modifier.padding(top = 6.dp), color = InkSoft, style = MaterialTheme.typography.bodyMedium,
            )
            CodeField(
                state.newCode, if (taken) "That code already has a room" else null, onCode,
                { if (ready) keyboard?.hide(); onCreate() }, Modifier.padding(top = 14.dp),
            )
            if (taken) {
                Text(
                    "${RoomCode.display(state.newCode)} already has a room. Open it, or choose another code.",
                    Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Assertive },
                    color = Red, style = MaterialTheme.typography.titleSmall,
                )
                SecondaryButton("Open ${RoomCode.display(state.newCode)}", { onOpen(state.newCode) }, Modifier.padding(top = 10.dp))
            }
            Text("How long is the round?", Modifier.padding(top = 28.dp).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            DurationPicker(state.duration, true, onDuration, Modifier.padding(top = 16.dp))
            HostProblemText(state, Modifier.padding(top = 20.dp))
            PrimaryButton("Create room", onCreate, Modifier.padding(top = 28.dp), enabled = ready, busy = state.busy)
            if (state.rooms.isNotEmpty()) {
                Text("Your previous rooms", Modifier.padding(top = 32.dp, bottom = 10.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.rooms.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { code ->
                                SecondaryButton(
                                    RoomCode.display(code), { onOpen(code) },
                                    Modifier.weight(1f).semantics { contentDescription = "Open room ${code.toList().joinToString(" ")}" },
                                    enabled = !state.busy,
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

private enum class Confirm { End, Reset }

@Composable
fun HostRoomScreen(
    state: HostState,
    serverNow: () -> Long,
    onDuration: (Int) -> Unit,
    onStart: (play: Boolean) -> Unit,
    onPlay: () -> Unit,
    onEnd: () -> Unit,
    onReset: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val room = state.room ?: return
    val feed = state.view.feed
    val stage = state.view.stage
    val context = LocalContext.current
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    val red = remember { RedLevel() }
    DriveLevel(red, stage, 0) {
        when (val phase = feed.control?.phaseAt(serverNow())) {
            is RoomPhase.Active -> phase.fraction
            RoomPhase.Finished -> 0f
            else -> 1f
        }
    }

    HostFrame("Your room", onBack, {
        IconButton({
            val text = "Join my GDG Tap Battle room with the code ${RoomCode.display(room)}"
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
        }) { Icon(Icons.Rounded.Share, "Share room code") }
    }) { inset ->
        if (feed.roomMissing) {
            FullState("This room is gone", "Create a new one to keep playing.", Icons.Rounded.CloudOff, Modifier.padding(inset)) {
                PrimaryButton("Back to host page", onBack)
            }
            return@HostFrame
        }
        if (!feed.controlLoaded && feed.link != Link.Offline && feed.link != Link.Denied) {
            FullState("Opening the room", "Connecting to ${RoomCode.display(room)}.", null, Modifier.padding(inset))
            return@HostFrame
        }
        Column(Modifier.fillMaxSize().padding(top = inset.calculateTopPadding()), horizontalAlignment = Alignment.CenterHorizontally) {
            LazyColumn(Modifier.weight(1f).widthIn(max = 640.dp).fillMaxWidth(), contentPadding = PaddingValues(bottom = 20.dp)) {
                item { CodeBanner(room, stage, if (stage == Stage.Waiting) state.duration else state.view.secondsLeft, red) }
                item { HostProblemText(state, Modifier.padding(horizontal = 20.dp).padding(top = 14.dp)) }
                if (feed.link == Link.Reconnecting) item {
                    Notice("Reconnecting to the room", Icons.Rounded.CloudOff, Modifier.padding(horizontal = 20.dp).padding(top = 14.dp))
                }
                if (feed.link == Link.Offline || feed.link == Link.Denied) item {
                    Column(Modifier.padding(horizontal = 20.dp).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (feed.link == Link.Offline) Notice("Lost the connection. Scores here may be out of date.", Icons.Rounded.CloudOff)
                        else Notice("This room isn't available right now.", Icons.Rounded.Lock)
                        SecondaryButton("Reconnect", onRetry)
                    }
                }
                if (stage == Stage.Waiting) item {
                    Column(Modifier.padding(horizontal = 20.dp).padding(top = 22.dp)) {
                        Text("Round length", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                        DurationPicker(state.duration, !state.busy, onDuration, Modifier.padding(top = 10.dp))
                    }
                }
                item {
                    Text(
                        when (stage) {
                            Stage.Waiting -> if (state.joined.isEmpty()) "Players" else "Players joined: ${state.joined.size}"
                            Stage.Active -> "Live standings"
                            Stage.Finished -> "Final standings"
                        },
                        Modifier.padding(horizontal = 20.dp).padding(top = 24.dp, bottom = 6.dp).semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                if (if (stage == Stage.Waiting) state.joined.isEmpty() else state.standings.isEmpty()) item {
                    Text(
                        when {
                            !feed.scoresLoaded -> "Loading players"
                            stage == Stage.Waiting -> "Nobody has joined yet."
                            stage == Stage.Active -> "No points yet."
                            else -> "Nobody scored this round."
                        },
                        Modifier.padding(horizontal = 20.dp), color = InkSoft, style = MaterialTheme.typography.bodyMedium,
                    )
                }
                items(state.joined, key = { "joined-${it.first}" }) { (_, name) ->
                    Text(
                        name, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (stage != Stage.Waiting) items(state.standings, key = { it.playerId }) { StandingRow(it, Modifier.padding(horizontal = 8.dp)) }
            }
            Box(Modifier.widthIn(max = 640.dp).background(Paper).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                when (stage) {
                    Stage.Waiting -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton("Only start", { onStart(false) }, enabled = !state.busy)
                        PrimaryButton("Start and play", { onStart(true) }, busy = state.busy)
                    }
                    Stage.Active -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("Play", onPlay, Modifier.weight(1f))
                        PrimaryButton("End now", { confirm = Confirm.End }, Modifier.weight(1f), busy = state.busy, container = Ink)
                    }
                    Stage.Finished -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.standings.any { it.isYou }) SecondaryButton("See your result", onPlay)
                        PrimaryButton("Set up another round", { confirm = Confirm.Reset }, busy = state.busy)
                    }
                }
            }
        }
    }

    when (confirm) {
        null -> Unit
        // If the round runs out while the question is open, there is nothing left to end.
        Confirm.End -> if (stage == Stage.Active) ConfirmDialog(
            "End the round now?", "Everyone stops scoring and sees the final standings.", "End now", "Keep playing",
            { confirm = null; onEnd() }, { confirm = null },
        )
        Confirm.Reset -> ConfirmDialog(
            "Clear these scores?", "The room keeps its code. Players return to the start and these standings are deleted.", "Clear scores", "Keep them",
            { confirm = null; onReset() }, { confirm = null },
        )
    }
}

@Composable
private fun ConfirmDialog(title: String, body: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit) = AlertDialog(
    onDismissRequest = onNo,
    title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
    text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
    confirmButton = { TextButton(onYes) { Text(yes, color = Red, style = MaterialTheme.typography.labelLarge) } },
    dismissButton = { TextButton(onNo) { Text(no, style = MaterialTheme.typography.labelLarge) } },
)

/** Large enough to read across a classroom when the phone is mirrored to a projector. */
@Composable
private fun CodeBanner(room: String, stage: Stage, secondsLeft: Int, red: RedLevel) =
    Vessel(red, Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp)) {
            Text(
                when (stage) {
                    Stage.Waiting -> "Join with this code"
                    Stage.Active -> "Round in progress"
                    Stage.Finished -> "Time's up"
                },
                color = Paper, style = MaterialTheme.typography.titleMedium,
            )
            Text(
                RoomCode.display(room),
                Modifier.padding(top = 4.dp).semantics { contentDescription = "Room code ${room.toList().joinToString(" ")}" },
                color = Paper,
                style = MaterialTheme.typography.displayLarge.copy(fontFamily = MediumBlack, fontSize = 54.dp.asSp(), lineHeight = 60.dp.asSp()),
                maxLines = 1,
                softWrap = false,
            )
            Text(formatClock(secondsLeft), Modifier.padding(top = 10.dp), color = Paper, style = MaterialTheme.typography.headlineLarge)
        }
    }

@Composable
private fun DurationPicker(seconds: Int, enabled: Boolean, onChange: (Int) -> Unit, modifier: Modifier) = Column(modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        OutlinedIconButton({ onChange(seconds - 5) }, enabled = enabled && seconds > DURATION_RANGE.first) { Icon(Icons.Rounded.Remove, "5 seconds shorter") }
        Text(
            formatClock(seconds),
            Modifier.widthIn(min = 104.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "$seconds seconds" },
            style = MaterialTheme.typography.displayMedium.copy(fontFamily = MediumBlack, fontFeatureSettings = TABULAR),
        )
        OutlinedIconButton({ onChange(seconds + 5) }, enabled = enabled && seconds < DURATION_RANGE.last) { Icon(Icons.Rounded.Add, "5 seconds longer") }
    }
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(30 to "30 sec", 60 to "1 min", 300 to "5 min", 600 to "10 min").forEach { (value, label) ->
            FilterChip(
                seconds == value, { onChange(value) }, { Text(label, style = MaterialTheme.typography.labelMedium) }, enabled = enabled,
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Ink, selectedLabelColor = Paper),
            )
        }
    }
}

@Composable
private fun HostProblemText(state: HostState, modifier: Modifier) {
    val text = when (state.problem) {
        null, HostProblem.CodeTaken -> return // A taken code is explained beside its field.
        HostProblem.NotAllowed -> "This account can't host games."
        HostProblem.CannotClear -> "Couldn't clear the scores. Create a new room to keep playing."
        HostProblem.Offline -> "You're offline. Check your internet connection and try again."
        HostProblem.SessionEnded -> "Your sign-in expired. Go back, sign out and sign in again."
        HostProblem.Failed -> "That didn't work. Try again."
    }
    Text(text, modifier.semantics { liveRegion = LiveRegionMode.Assertive }, color = Red, style = MaterialTheme.typography.titleSmall)
}
