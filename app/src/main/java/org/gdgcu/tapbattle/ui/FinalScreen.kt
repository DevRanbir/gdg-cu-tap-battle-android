package org.gdgcu.tapbattle.ui

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import kotlinx.coroutines.launch
import java.io.IOException
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.gdgcu.tapbattle.StudentState
import org.gdgcu.tapbattle.game.Standing
import org.gdgcu.tapbattle.game.ordinal

@Composable
fun FinalScreen(state: StudentState, isHost: Boolean, onLeave: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Paper).navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().background(Ink).statusBarsPadding(), Alignment.Center) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 24.dp)) {
                IconButton(onLeave, Modifier.offset(x = (-12).dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, if (isHost) "Host controls" else "Leave room", tint = Paper) }
                Text(headline(state), Modifier.semantics { heading() }, color = Paper, style = MaterialTheme.typography.displayMedium)
                Text(summary(state), Modifier.padding(top = 8.dp), color = Paper, style = MaterialTheme.typography.bodyLarge)
            }
        }
        LazyColumn(
            Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
        ) {
            if (state.standings.isNotEmpty()) {
                item { Podium(state.standings.take(3)) }
                item {
                    Text(
                        "Full standings",
                        Modifier.padding(top = 32.dp, bottom = 8.dp).semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                items(state.standings, key = { it.playerId }) { StandingRow(it) }
            }
        }
        HorizontalDivider(color = Line)
        Column(Modifier.widthIn(max = 560.dp).padding(horizontal = 20.dp, vertical = 14.dp)) {
            val you = state.you
            if (you != null) ShareRow(state.standings, you)
            if (isHost) SecondaryButton("Host controls", onLeave, Modifier.padding(top = if (you != null) 10.dp else 0.dp))
            else Text(
                "Stay here to play again. The next round opens when your host resets the room.",
                Modifier.padding(top = if (you != null) 12.dp else 0.dp),
                color = InkSoft, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun ShareRow(standings: List<Standing>, you: Standing) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var savedScore by remember { mutableStateOf<List<Standing>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    fun run(failure: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        problem = null
        scope.launch {
            try {
                action()
            } catch (_: IOException) {
                problem = failure
            } catch (_: ActivityNotFoundException) {
                problem = "No app on this phone can share pictures."
            } finally {
                busy = false
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PrimaryButton(
            "Share result",
            { run("Couldn't make the poster. Free up some storage and try again.") { sharePoster(context, standings, you) } },
            Modifier.weight(1f),
        )
        if (ResultPoster.canSave) {
            val saved = savedScore == standings
            SecondaryButton(
                if (saved) "Saved" else "Save poster",
                { run("Couldn't save the poster. Free up some storage and try again.") { savePoster(context, standings, you); savedScore = standings } },
                Modifier.weight(1f),
                enabled = !saved,
            )
        }
    }
    val message = problem ?: if (savedScore == standings) "Saved to your photos, in the GDG Tap Battle album." else null
    if (message != null) Text(
        message,
        Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
        color = if (problem != null) Red else Ink,
        style = MaterialTheme.typography.titleSmall,
    )
}

private fun headline(state: StudentState): String {
    val you = state.you ?: return "Time's up"
    val tied = state.standings.count { it.rank == you.rank } > 1
    return when {
        tied -> "You tied for ${ordinal(you.rank)}"
        you.rank == 1 -> "You won"
        else -> "You came ${ordinal(you.rank)}"
    }
}

private fun summary(state: StudentState): String {
    val you = state.you
    val players = state.standings.size
    return when {
        players == 0 -> "Nobody scored this round."
        you == null -> "You didn't score this round."
        players == 1 -> "${points(you.score)}. You were the only one to score."
        you.rank == 1 -> "${points(you.score)}, the best of $players players."
        else -> {
            val gap = state.standings.first().score - you.score
            "${points(you.score)}, $gap behind ${state.standings.first().name}."
        }
    }
}

private fun points(n: Int) = if (n == 1) "1 point" else "$n points"

private val EaseOutExpo = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/** Third rises first and the winner last: the only staged animation in the app. */
@Composable
fun Podium(top: List<Standing>, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.Bottom,
) {
    listOf(1, 0, 2).forEach { place ->
        val standing = top.getOrNull(place)
        if (standing == null) Spacer(Modifier.weight(1f)) else Step(standing, place, Modifier.weight(1f))
    }
}

@Composable
private fun Step(standing: Standing, place: Int, modifier: Modifier) {
    val height = listOf(196.dp, 138.dp, 96.dp)[place]
    val shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
    val fill = listOf(Red, Ink, Paper)[place]
    val ink: Color = if (place == 2) Ink else Paper
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(620, delayMillis = (2 - place) * 260, easing = EaseOutExpo)) }

    Column(modifier.semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (standing.isYou) "You" else standing.name,
            Modifier.graphicsLayer { alpha = rise.value }.padding(bottom = 8.dp),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Box(Modifier.fillMaxWidth().height(height).clipToBounds()) {
            Column(
                Modifier.fillMaxSize()
                    .graphicsLayer { translationY = size.height * (1f - rise.value) }
                    .background(fill, shape)
                    .then(if (place == 2) Modifier.border(2.dp, Ink, shape) else Modifier)
                    .padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(standing.score.toString(), color = ink, style = MaterialTheme.typography.headlineLarge, maxLines = 1)
                if (place < 2) Text(ordinal(standing.rank), color = ink, style = MaterialTheme.typography.titleLarge)
                else Text(ordinal(standing.rank), color = ink, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
