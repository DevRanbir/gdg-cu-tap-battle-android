package org.gdgcu.tapbattle.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MobileOff
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.gdgcu.tapbattle.Stage
import org.gdgcu.tapbattle.StudentState
import org.gdgcu.tapbattle.TapProblem
import org.gdgcu.tapbattle.data.Link
import org.gdgcu.tapbattle.game.RoomCode
import org.gdgcu.tapbattle.game.RoomPhase
import org.gdgcu.tapbattle.game.formatClock
import org.gdgcu.tapbattle.game.phaseAt

/** A size in dp that ignores the font-scale setting, for display figures already sized to the screen. */
@Composable
fun Dp.asSp(): TextUnit = with(LocalDensity.current) { this@asSp.toSp() }

@Composable
fun PlayScreen(
    state: StudentState,
    serverNow: () -> Long,
    onTap: () -> Unit,
    onHaptics: (Boolean) -> Unit,
    leaveLabel: String,
    onLeave: () -> Unit,
) {
    val control = state.view.feed.control
    val active = state.view.stage == Stage.Active
    val red = remember { RedLevel() }
    DriveLevel(red, state.view.stage, state.accepted) {
        when (val phase = control?.phaseAt(serverNow())) {
            is RoomPhase.Active -> phase.fraction
            RoomPhase.Finished -> 0f
            else -> 1f
        }
    }
    val buzz = rememberTapBuzz()
    // The buzz answers the finger at once; the score and the wave still wait for the server.
    val tapped = { if (state.haptics) buzz.play(); onTap() }
    val switchHaptics = { on: Boolean -> if (on) buzz.play(); onHaptics(on) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Ink)) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1.25f).fillMaxHeight()) {
                    RoomHeader(state, switchHaptics, leaveLabel, onLeave)
                    Field(state, red, active, tapped, Modifier.weight(1f))
                }
                Slab(state, Modifier.weight(1f).fillMaxHeight(), Modifier.statusBarsPadding())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                RoomHeader(state, switchHaptics, leaveLabel, onLeave)
                Field(state, red, active, tapped, Modifier.weight(1f))
                Slab(state, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun RoomHeader(state: StudentState, onHaptics: (Boolean) -> Unit, leaveLabel: String, onLeave: () -> Unit) = Row(
    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    IconButton(onLeave) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, leaveLabel, tint = Paper) }
    val code = RoomCode.display(state.room.orEmpty())
    Text(code, Modifier.weight(1f).semantics { contentDescription = "Room $code" }, color = Paper, style = MaterialTheme.typography.titleLarge, maxLines = 1)
    IconToggleButton(state.haptics, onHaptics) {
        Icon(
            if (state.haptics) Icons.Rounded.Vibration else Icons.Rounded.MobileOff,
            if (state.haptics) "Vibration on" else "Vibration off",
            tint = Paper,
        )
    }
    Text(
        formatClock(state.view.secondsLeft),
        Modifier.padding(start = 4.dp, end = 16.dp).semantics { contentDescription = "${state.view.secondsLeft} seconds left" },
        style = MaterialTheme.typography.headlineLarge,
        color = Paper,
    )
}

@Composable
private fun Field(state: StudentState, red: RedLevel, active: Boolean, onTap: () -> Unit, modifier: Modifier) =
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = maxWidth
        val height = maxHeight
        val button = minOf(height * 0.50f, width * 0.62f, 300.dp)
        val buttonTop = height - button - minOf(34.dp, height * 0.06f)
        val heightPx = with(LocalDensity.current) { height.toPx() }

        Vessel(red, Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(buttonTop).padding(horizontal = 20.dp), Alignment.Center) {
                if (active) ScoreFigure(state.score, width - 40.dp, buttonTop * 0.86f)
                else WaitingText()
            }
        }
        TapButton(
            red, active, button, { heightPx }, onTap,
            Modifier.align(Alignment.TopCenter).offset(y = buttonTop),
        )
    }

private fun StudentState.notice() = when {
    view.feed.link == Link.Reconnecting -> "Reconnecting to the room" to Icons.Rounded.CloudOff
    view.stage != Stage.Active -> null
    tapProblem == TapProblem.Offline -> "You lost connection, so that tap didn't count." to Icons.Rounded.CloudOff
    tapProblem == TapProblem.Slow -> "Your connection is slow. Your score may take a moment." to Icons.Rounded.HourglassTop
    tapProblem == TapProblem.Refused -> "That tap didn't count. Tell your host." to Icons.Rounded.Lock
    else -> null
}

@Composable
private fun WaitingText() = Column(
    Modifier.verticalScroll(rememberScrollState()),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
) {
    Text("You're in. Wait for the start.", color = Paper, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
    Text(
        "The red drains as time runs out. Tap as fast as you can until it's gone.",
        color = Paper, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
    )
}

/** Fills the width at any length: short scores use the widest cut, longer ones a narrower cut. */
@Composable
private fun ScoreFigure(score: Int, maxWidth: Dp, maxHeight: Dp) {
    val text = score.toString()
    val family = when (text.length) {
        1, 2 -> WideBlack
        3 -> MediumBlack
        else -> NarrowBlack
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val base = TextStyle(fontFamily = family, fontSize = 100.sp, fontFeatureSettings = TABULAR)
    val size = remember(text.length, maxWidth, maxHeight, density) {
        val sample = measurer.measure("0".repeat(text.length), base, density = density).size
        with(density) {
            val scale = minOf(maxWidth.toPx() * 0.92f / sample.width, maxHeight.toPx() / (sample.height * 0.86f))
            (100.sp.toPx() * scale).toSp()
        }
    }
    Text(
        text,
        Modifier.semantics { contentDescription = "Your score, $score" },
        color = Paper,
        style = base.copy(fontSize = size, lineHeight = size),
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun Slab(state: StudentState, modifier: Modifier, inner: Modifier = Modifier) = Column(
    modifier.background(if (state.view.secondsLeft > 0) Red else Ink).background(Paper, SheetShape).then(inner).navigationBarsPadding().padding(horizontal = 12.dp).padding(top = 10.dp, bottom = 12.dp),
) {
    val standings = state.standings
    // A notice takes the heading's place, so it never covers the score or the button.
    val notice = state.notice()
    val headerHeight = with(LocalDensity.current) { MaterialTheme.typography.bodySmall.lineHeight.toDp() * 2 + 14.dp }
    if (notice != null) Box(Modifier.fillMaxWidth().height(headerHeight), Alignment.CenterStart) {
        Notice(notice.first, notice.second, Modifier.fillMaxWidth(), container = Red)
    } else Row(Modifier.fillMaxWidth().height(headerHeight).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Leaderboard", Modifier.weight(1f), color = Ink, style = MaterialTheme.typography.headlineSmall)
        if (standings.isNotEmpty()) Text(
            if (standings.size == 1) "1 player" else "${standings.size} players",
            color = InkSoft, style = MaterialTheme.typography.bodySmall,
        )
    }
    // Always four rows tall, so the field above never changes size mid-round.
    Box(Modifier.fillMaxWidth().height(rowsHeight()), Alignment.TopStart) {
        when {
            !state.view.feed.scoresLoaded -> Text("Loading scores", Modifier.padding(12.dp), color = InkSoft, style = MaterialTheme.typography.bodyMedium)
            standings.isEmpty() -> Text(
                "No points yet. The first tap takes the lead.",
                Modifier.padding(12.dp), color = InkSoft, style = MaterialTheme.typography.bodyMedium,
            )
            else -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val top = standings.take(3)
                val you = state.you
                val rows = if (you != null && you !in top) top + you else standings.take(4)
                rows.forEach { StandingRow(it) }
            }
        }
    }
}

@Composable
private fun rowsHeight(): Dp = with(LocalDensity.current) {
    MaterialTheme.typography.titleLarge.lineHeight.toDp() * 4 + 18.dp * 4 + 6.dp
}
