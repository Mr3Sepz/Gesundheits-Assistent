package io.github.mr3sepz.gesundheit.ui

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import io.github.mr3sepz.gesundheit.data.Config
import io.github.mr3sepz.gesundheit.data.Look

val LocalLook = staticCompositionLocalOf { Look.MATERIAL }
val LocalDark = staticCompositionLocalOf { false }

private val Green = lightColorScheme(primary = Color(0xFF2E6B5E), onPrimary = Color.White, primaryContainer = Color(0xFFB4EFDD), onPrimaryContainer = Color(0xFF00201A), secondary = Color(0xFF4B635C), secondaryContainer = Color(0xFFCDE8DF), onSecondaryContainer = Color(0xFF07201A),
    background = Color(0xFFF5FBF7), surface = Color(0xFFF5FBF7), surfaceContainer = Color(0xFFE9EFEB), surfaceContainerLow = Color(0xFFEFF5F1), surfaceContainerHigh = Color(0xFFE3EAE6), surfaceVariant = Color(0xFFDBE5E0))
private val GreenDark = darkColorScheme(primary = Color(0xFF99D3C2), onPrimary = Color(0xFF00382D), primaryContainer = Color(0xFF145043), onPrimaryContainer = Color(0xFFB4EFDD), secondary = Color(0xFFB1CCC3), secondaryContainer = Color(0xFF334B45), onSecondaryContainer = Color(0xFFCDE8DF),
    background = Color(0xFF0F1512), surface = Color(0xFF0F1512), surfaceContainer = Color(0xFF1B211E), surfaceContainerLow = Color(0xFF171D1A), surfaceContainerHigh = Color(0xFF252B29), surfaceVariant = Color(0xFF3F4945))

private val Gray = Color(0xFFC0C0C0); private val Navy = Color(0xFF000080)
private val Classic = lightColorScheme(primary = Navy, onPrimary = Color.White, primaryContainer = Navy, onPrimaryContainer = Color.White, secondary = Navy, onSecondary = Color.White, secondaryContainer = Color(0xFF000080), onSecondaryContainer = Color.White, tertiary = Color(0xFF008080),
    background = Gray, onBackground = Color.Black, surface = Gray, onSurface = Color.Black, onSurfaceVariant = Color(0xFF303030), surfaceVariant = Gray, surfaceTint = Color.Transparent, outline = Color(0xFF606060), outlineVariant = Color(0xFF808080),
    surfaceContainer = Gray, surfaceContainerLow = Gray, surfaceContainerLowest = Color.White, surfaceContainerHigh = Gray, surfaceContainerHighest = Color.White, error = Color(0xFFA00000), errorContainer = Color(0xFFFFE0E0))

private val Slate = Color(0xFF527DA0)
private val Original = lightColorScheme(primary = Color(0xFF3F6A8C), onPrimary = Color.White, primaryContainer = Color(0xFFDAE1E7), onPrimaryContainer = Color(0xFF12303F), secondary = Color(0xFF12663B), onSecondary = Color.White, secondaryContainer = Color(0xFFFFE7C9), onSecondaryContainer = Color(0xFF3A2A12), tertiary = Color(0xFFB54242),
    background = Color(0xFFFFFBF6), onBackground = Color.Black, surface = Color(0xFFFFFBF6), onSurface = Color.Black, onSurfaceVariant = Color(0xFF4A3838), surfaceVariant = Color(0xFFFFEFDB), surfaceTint = Color.Transparent, outline = Color(0xFF9A8770), outlineVariant = Color(0xFFE4D5C4),
    surfaceContainer = Color(0xFFFFF7ED), surfaceContainerLow = Color(0xFFFFF7ED), surfaceContainerLowest = Color.White, surfaceContainerHigh = Color(0xFFFFF1E0), surfaceContainerHighest = Color.White)

/** Farben, die das Farbschema nicht kennt. */
data class Extra(val bar: Color, val onBar: Color, val rowA: Color, val rowB: Color, val good: Color, val warn: Color, val bad: Color, val series: List<Color>)
val LocalExtra = staticCompositionLocalOf { Extra(Color.White, Color.Black, Color.White, Color.White, Color.Green, Color.Yellow, Color.Red, emptyList()) }

@Composable
fun AppTheme(c: Config, content: @Composable () -> Unit) {
    val dark = c.look == Look.MATERIAL && when (c.dark) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val ctx = LocalContext.current
    val scheme = when (c.look) {
        Look.CLASSIC -> Classic; Look.ORIGINAL -> Original
        Look.MATERIAL -> if (c.dynamic && Build.VERSION.SDK_INT >= 31) (if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)) else if (dark) GreenDark else Green
    }
    val series = if (dark) listOf(0xFFFF8A80, 0xFF82B1FF, 0xFF7BD8A0, 0xFFFFCC66, 0xFFD0A6F5, 0xFF7FD6E0, 0xFFF5A3C7, 0xFFC3CC7A) else listOf(0xFFC62828, 0xFF1F5FBF, 0xFF1B7F4B, 0xFFB26A00, 0xFF7B3FA8, 0xFF00798C, 0xFFB03A74, 0xFF66701A)
    val extra = Extra(
        when (c.look) { Look.CLASSIC -> Navy; Look.ORIGINAL -> Slate; else -> scheme.surface }, if (c.look == Look.MATERIAL) scheme.onSurface else Color.White,
        when (c.look) { Look.CLASSIC -> Color.White; Look.ORIGINAL -> Color(0xFFFFEFDB); else -> Color.Transparent }, when (c.look) { Look.CLASSIC -> Color(0xFFECECEC); Look.ORIGINAL -> Color(0xFFFFF7ED); else -> Color.Transparent },
        if (dark) Color(0xFF7BD8A0) else Color(0xFF1B7F4B), if (dark) Color(0xFFFFCC66) else Color(0xFF9A5B00), if (dark) Color(0xFFFF8A80) else Color(0xFFB3261E), series.map { Color(it) })
    val r = when (c.look) { Look.CLASSIC -> 0; Look.ORIGINAL -> 5; else -> -1 }
    val shapes = if (r < 0) Shapes() else RoundedCornerShape(r.dp).let { Shapes(it, it, it, it, it) }
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect { (view.context as? Activity)?.window?.let { w -> WindowCompat.getInsetsController(w, view).run { isAppearanceLightStatusBars = c.look == Look.MATERIAL && !dark; isAppearanceLightNavigationBars = !dark } } }
    CompositionLocalProvider(LocalLook provides c.look, LocalDark provides dark, LocalExtra provides extra) { MaterialTheme(scheme, shapes, content = content) }
}

/** Erhabene bzw. eingedrückte Kante der alten grauen Oberflächen. */
fun Modifier.bevel(sunken: Boolean = false): Modifier = drawBehind {
    val p = 1.dp.toPx(); val w = size.width; val h = size.height
    fun ring(i: Float, tl: Color, br: Color) {
        drawLine(tl, Offset(i, i + p / 2), Offset(w - i, i + p / 2), p); drawLine(tl, Offset(i + p / 2, i), Offset(i + p / 2, h - i), p)
        drawLine(br, Offset(i, h - i - p / 2), Offset(w - i, h - i - p / 2), p); drawLine(br, Offset(w - i - p / 2, i), Offset(w - i - p / 2, h - i), p) }
    if (sunken) { ring(0f, Color(0xFF808080), Color.White); ring(p, Color(0xFF202020), Color(0xFFDFDFDF)) } else { ring(0f, Color.White, Color(0xFF202020)); ring(p, Color(0xFFDFDFDF), Color(0xFF808080)) }
}
