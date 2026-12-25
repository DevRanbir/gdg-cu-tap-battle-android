package org.gdgcu.tapbattle.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.gdgcu.tapbattle.game.Standing

/** White content rises over the black arena with this edge, on every screen. */
val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    container: Color = Red,
) = Button(
    onClick = onClick,
    modifier = modifier.fillMaxWidth().heightIn(min = 58.dp),
    enabled = enabled && !busy,
    shape = MaterialTheme.shapes.medium,
    colors = ButtonDefaults.buttonColors(
        containerColor = container,
        contentColor = Paper,
        disabledContainerColor = if (busy) container else Mist,
        disabledContentColor = if (busy) Paper else InkSoft,
    ),
) {
    if (busy) CircularProgressIndicator(Modifier.size(22.dp).semantics { contentDescription = "Working" }, color = Paper, strokeWidth = 2.5.dp)
    else Text(text, style = MaterialTheme.typography.labelLarge)
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) = OutlinedButton(
    onClick = onClick,
    modifier = modifier.fillMaxWidth().heightIn(min = 54.dp),
    enabled = enabled,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(2.dp, if (enabled) Ink else Line),
    colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink, disabledContentColor = InkSoft),
) { Text(text, style = MaterialTheme.typography.labelLarge) }

/** A whole-screen state: loading, offline, missing room or no permission. */
@Composable
fun FullState(
    title: String,
    body: String,
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) = Box(modifier.fillMaxSize(), Alignment.Center) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).widthIn(max = 480.dp).fillMaxWidth().padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(44.dp), tint = Red)
        else CircularProgressIndicator(Modifier.size(40.dp), color = Red, strokeWidth = 4.dp)
        Text(title, Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.headlineLarge)
        Text(body, style = MaterialTheme.typography.bodyLarge, color = InkSoft)
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { actions() }
    }
}

/** A short message that sits beside live content without replacing it. */
@Composable
fun Notice(text: String, icon: ImageVector, modifier: Modifier = Modifier, container: Color = Ink) = Row(
    modifier
        .clip(RoundedCornerShape(12.dp))
        .background(container)
        .padding(horizontal = 14.dp, vertical = 7.dp)
        .semantics { liveRegion = LiveRegionMode.Polite },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Icon(icon, null, Modifier.size(20.dp), tint = Paper)
    Text(text, color = Paper, style = MaterialTheme.typography.bodySmall)
}

@Composable
fun StandingRow(standing: Standing, modifier: Modifier = Modifier) {
    val background = if (standing.isYou) Ink else Color.Transparent
    val ink = if (standing.isYou) Paper else Ink
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            standing.rank.toString(),
            Modifier.widthIn(min = 36.dp),
            color = ink,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            if (standing.isYou) "You, ${standing.name}" else standing.name,
            Modifier.weight(1f).padding(end = 12.dp),
            color = ink,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(standing.score.toString(), color = ink, style = MaterialTheme.typography.titleLarge)
    }
}
