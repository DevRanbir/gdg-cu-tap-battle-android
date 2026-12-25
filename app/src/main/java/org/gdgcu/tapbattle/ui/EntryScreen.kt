package org.gdgcu.tapbattle.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.drop
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import org.gdgcu.tapbattle.EntryProblem
import org.gdgcu.tapbattle.R
import org.gdgcu.tapbattle.StudentState
import org.gdgcu.tapbattle.game.Callsign
import org.gdgcu.tapbattle.game.RoomCode

@Composable
fun EntryScreen(
    state: StudentState,
    onCode: (String) -> Unit,
    onName: (String) -> Unit,
    previewName: (String) -> String,
    onJoin: () -> Unit,
    onHost: () -> Unit,
) {
    var naming by rememberSaveable { mutableStateOf(false) }
    if (naming) NameDialog(state.name, previewName, { onName(it); naming = false }, { naming = false })
    val keyboard = LocalSoftwareKeyboardController.current
    val join = { keyboard?.hide(); onJoin() }
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val red = remember { RedLevel() }

    BoxWithConstraints(Modifier.fillMaxSize().background(Paper).imePadding()) {
        // The form keeps its natural height near the thumbs; the arena takes whatever is left above it.
        val arena = if (typing) 156.dp else (maxHeight - 450.dp).coerceAtLeast(230.dp)
        val dome = minOf(maxWidth * 0.72f, arena - 178.dp)
        val domeTop = 58.dp
        val titleSize = minOf(maxWidth * 0.092f, 54.dp)
        val showDome = !typing && dome >= 110.dp
        val arenaPx = with(LocalDensity.current) { arena.toPx() }
        val surface = if (showDome) domeTop + dome * 0.5f else arena * 0.4f
        SideEffect { red.level = 1f - (surface - 10.dp) / (arena - 10.dp) }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(arena)) {
                Vessel(red, Modifier.fillMaxSize()) { }
                // The game's own button, half sunk in the red, carrying the GDG mark.
                if (showDome) TapDome(red, dome, { arenaPx }, Modifier.align(Alignment.TopCenter).offset(y = domeTop)) {
                    Image(painterResource(R.drawable.gdg_logo), "Google Developer Groups", Modifier.width(dome * 0.56f))
                }
                Text(
                    "GDG Tap Battle",
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 38.dp)
                        .semantics { heading() },
                    color = Paper,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = MediumBlack, fontSize = titleSize.asSp(), lineHeight = (titleSize * 1.1f).asSp(),
                    ),
                    maxLines = 1,
                    softWrap = false,
                )
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(28.dp).background(Paper, SheetShape))
            }
            Column(
                Modifier.align(Alignment.CenterHorizontally).widthIn(max = 520.dp).fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp),
            ) {
                Text("Enter your room code", color = Ink, style = MaterialTheme.typography.headlineMedium)
                CodeField(state.code, state.entryProblem?.message(), onCode, join, Modifier.padding(top = 14.dp))
                val problem = state.entryProblem?.message()
                if (problem != null) Text(
                    problem,
                    Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Assertive },
                    color = Red,
                    style = MaterialTheme.typography.titleMedium,
                )
                PrimaryButton(
                    "Join room", join,
                    Modifier.padding(top = 18.dp),
                    enabled = state.code.length == RoomCode.LENGTH,
                    busy = state.joining,
                )
                SecondaryButton("Host a room", onHost, Modifier.padding(top = 12.dp))
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("You'll play as ${state.callsign}.", Modifier.weight(1f), color = Ink, style = MaterialTheme.typography.bodyLarge)
                    TextButton({ naming = true }, enabled = !state.joining) { Text("Change name", color = Red, style = MaterialTheme.typography.labelMedium) }
                }
                Credit()
            }
        }
    }
}

@Composable
private fun NameDialog(current: String, preview: (String) -> String, onSave: (String) -> Unit, onCancel: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(current.replaceFirstChar(Char::uppercaseChar)) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Choose your name", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column {
                Text("We'll put a fun word in front. Leave it empty for a random name.", color = InkSoft, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    name, { name = Callsign.cleanName(it) },
                    Modifier.padding(top = 14.dp).fillMaxWidth().focusRequester(focus),
                    label = { Text("Your name") }, singleLine = true,
                    supportingText = { Text("Up to ${Callsign.MAX_NAME} letters or numbers, no spaces") },
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, autoCorrectEnabled = false, KeyboardType.Ascii, ImeAction.Done),
                    keyboardActions = KeyboardActions { onSave(name) },
                )
                Text("You'll play as ${preview(name)}.", Modifier.padding(top = 10.dp), color = Ink, style = MaterialTheme.typography.titleMedium)
            }
        },
        confirmButton = { TextButton({ onSave(name) }) { Text("Save", color = Red, style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton(onCancel) { Text("Cancel", style = MaterialTheme.typography.labelLarge) } },
    )
}

private const val AUTHOR_LINK = "https://linktr.ee/itsRanbirrr"

@Composable
private fun Credit() {
    val context = LocalContext.current
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "open Ranbir's links", role = Role.Button) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, AUTHOR_LINK.toUri()))
            } catch (_: ActivityNotFoundException) {
                // No browser on this phone; the credit still reads as text.
            }
        },
        Alignment.CenterStart,
    ) {
        Text(
            buildAnnotatedString {
                append("Made by ")
                withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { append("Ranbir Khurana") }
                append("\nAndroid Lead at GDGoC CU")
            },
            color = Ink,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private fun EntryProblem.message() = when (this) {
    EntryProblem.NotFound -> "No room has that code. Check it with your host."
    EntryProblem.Offline -> "Can't reach the game. Check your internet connection and join again."
    EntryProblem.Denied -> "This room isn't available right now. Ask your host for help."
    EntryProblem.Failed -> "Something went wrong. Try joining again."
}

/** Uppercases and filters as the person types, so a pasted "k7m-3qx" also works. */
private val CodeInput = InputTransformation {
    val typed = asCharSequence().toString()
    val clean = RoomCode.clean(typed)
    if (clean != typed) replace(0, length, clean)
}

@Composable
internal fun CodeField(code: String, message: String?, onCode: (String) -> Unit, onDone: () -> Unit, modifier: Modifier) {
    // The field owns its text: routing keystrokes through the view model drops some when typing fast.
    val field = rememberTextFieldState(code)
    val publish by rememberUpdatedState(onCode)
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.drop(1).collect { publish(it) } }
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        state = field,
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics {
            contentDescription = "Room code, 6 characters"
            if (message != null) error(message)
        },
        inputTransformation = CodeInput,
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = TextStyle(color = Color.Transparent),
        cursorBrush = SolidColor(Color.Transparent),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, KeyboardType.Ascii, ImeAction.Go),
        onKeyboardAction = { onDone() },
        decorator = { inner ->
            Box {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(RoomCode.LENGTH) { i ->
                        if (i == 3) Spacer(Modifier.width(4.dp))
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 62.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Paper)
                                .border(
                                    if (focused && i == field.text.length) 4.dp else 2.dp,
                                    if (message != null || (focused && i == field.text.length)) Red else Ink,
                                    RoundedCornerShape(10.dp),
                                ),
                            Alignment.Center,
                        ) {
                            Text(field.text.getOrNull(i)?.toString().orEmpty(), color = Ink, style = MaterialTheme.typography.headlineLarge)
                        }
                    }
                }
                Box(Modifier.matchParentSize()) { inner() }
            }
        },
    )
}
