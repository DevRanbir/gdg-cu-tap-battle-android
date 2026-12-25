package org.gdgcu.tapbattle.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.gdgcu.tapbattle.R

val Paper = Color.White
val Ink = Color.Black
val InkSoft = Color(0xFF2E2E2E)
val Mist = Color(0xFFE4E4E4)
val Line = Color(0xFF8A8A8A)
val Red = Color(0xFFE10600)

/**
 * Static cuts of Anybody. The variable font is not shipped on purpose: some phones (seen on HyperOS)
 * ignore variation settings and draw everything in its default weight, which is Thin.
 */
val WideBlack = FontFamily(Font(R.font.anybody_wide_black))
val MediumBlack = FontFamily(Font(R.font.anybody_medium_black))
val NarrowBlack = FontFamily(Font(R.font.anybody_narrow_black))
private val Strong = FontFamily(Font(R.font.anybody_strong))
private val Text = FontFamily(Font(R.font.anybody_text))

const val TABULAR = "tnum"

private fun style(family: FontFamily, size: TextUnit, line: TextUnit, numbers: Boolean = false) =
    TextStyle(fontFamily = family, fontSize = size, lineHeight = line, fontFeatureSettings = if (numbers) TABULAR else null)

private val type = Typography(
    displayLarge = style(WideBlack, 52.sp, 52.sp),
    displayMedium = style(WideBlack, 40.sp, 42.sp),
    displaySmall = style(WideBlack, 30.sp, 34.sp),
    headlineLarge = style(MediumBlack, 30.sp, 34.sp, numbers = true),
    headlineMedium = style(MediumBlack, 25.sp, 30.sp),
    headlineSmall = style(MediumBlack, 21.sp, 26.sp),
    titleLarge = style(Strong, 19.sp, 25.sp, numbers = true),
    titleMedium = style(Strong, 16.sp, 22.sp, numbers = true),
    titleSmall = style(Strong, 14.sp, 20.sp),
    bodyLarge = style(Text, 16.sp, 24.sp),
    bodyMedium = style(Text, 15.sp, 22.sp),
    bodySmall = style(Text, 14.sp, 20.sp),
    labelLarge = style(Strong, 16.sp, 20.sp),
    labelMedium = style(Strong, 13.sp, 17.sp),
    labelSmall = style(Strong, 12.sp, 16.sp),
)

private val colors = lightColorScheme(
    primary = Ink,
    onPrimary = Paper,
    primaryContainer = Ink,
    onPrimaryContainer = Paper,
    secondary = Red,
    onSecondary = Paper,
    secondaryContainer = Ink,
    onSecondaryContainer = Paper,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Mist,
    onSurfaceVariant = InkSoft,
    surfaceContainer = Paper,
    surfaceContainerHigh = Paper,
    surfaceContainerHighest = Mist,
    surfaceTint = Paper,
    outline = InkSoft,
    outlineVariant = Line,
    error = Red,
    onError = Paper,
)

/** Single light scheme: the brief fixes white, black and red, and phones sit under classroom lights. */
@Composable
fun TapBattleTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = colors,
    typography = type,
    shapes = Shapes(
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(20.dp),
        extraLarge = RoundedCornerShape(26.dp),
    ),
    content = content,
)
