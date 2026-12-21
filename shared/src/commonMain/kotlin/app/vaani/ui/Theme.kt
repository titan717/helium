package app.vaani.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.vaani.core.ThemePref

/** Vaani palette: warm paper, deep ink, a single marigold accent. */
object VaaniColors {
    val Marigold = Color(0xFFE8730C)
    val MarigoldDeep = Color(0xFFB85507)
    val Ink = Color(0xFF16181D)
    val Paper = Color(0xFFFAF7F2)
    val PaperRaised = Color(0xFFFFFFFF)
    val Line = Color(0xFFE7E1D7)
    val Muted = Color(0xFF6B6760)
    val Leaf = Color(0xFF2F7D5B)
    val Rose = Color(0xFFC2413B)
    val Night = Color(0xFF111214)
    val NightRaised = Color(0xFF1B1C1F)
    val NightLine = Color(0xFF2C2D31)
}

data class Extra(val line: Color, val muted: Color, val success: Color, val pill: Color, val pillText: Color)

val LocalExtra = staticCompositionLocalOf { Extra(VaaniColors.Line, VaaniColors.Muted, VaaniColors.Leaf, VaaniColors.Ink, Color.White) }

private val Light = lightColorScheme(
    primary = VaaniColors.Marigold, onPrimary = Color.White,
    primaryContainer = Color(0xFFFDE8D4), onPrimaryContainer = Color(0xFF5A2A00),
    secondary = VaaniColors.Ink, onSecondary = Color.White,
    background = VaaniColors.Paper, onBackground = VaaniColors.Ink,
    surface = VaaniColors.PaperRaised, onSurface = VaaniColors.Ink,
    surfaceVariant = Color(0xFFF3EEE6), onSurfaceVariant = VaaniColors.Muted,
    surfaceContainer = Color(0xFFF5F1EA), surfaceContainerHigh = Color(0xFFEFE9E0),
    outline = VaaniColors.Line, outlineVariant = VaaniColors.Line,
    error = VaaniColors.Rose, onError = Color.White,
)

private val Dark = darkColorScheme(
    primary = Color(0xFFF2913D), onPrimary = Color(0xFF2A1400),
    primaryContainer = Color(0xFF4A2608), onPrimaryContainer = Color(0xFFFFDCC0),
    secondary = Color(0xFFECE8E1), onSecondary = VaaniColors.Night,
    background = VaaniColors.Night, onBackground = Color(0xFFECE8E1),
    surface = VaaniColors.NightRaised, onSurface = Color(0xFFECE8E1),
    surfaceVariant = Color(0xFF232428), onSurfaceVariant = Color(0xFFA6A29B),
    surfaceContainer = Color(0xFF1F2023), surfaceContainerHigh = Color(0xFF26272B),
    outline = VaaniColors.NightLine, outlineVariant = VaaniColors.NightLine,
    error = Color(0xFFFF8A80), onError = Color(0xFF3B0000),
)

private fun typography(): Typography {
    val base = Typography()
    val sans = FontFamily.Default
    val serif = FontFamily.Serif
    return base.copy(
        displaySmall = TextStyle(fontFamily = serif, fontWeight = FontWeight.Normal, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
        headlineMedium = TextStyle(fontFamily = serif, fontWeight = FontWeight.Normal, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.3).sp),
        headlineSmall = TextStyle(fontFamily = serif, fontWeight = FontWeight.Normal, fontSize = 23.sp, lineHeight = 30.sp),
        titleLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 26.sp),
        titleMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 22.sp),
        titleSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
        bodyLarge = TextStyle(fontFamily = sans, fontSize = 15.sp, lineHeight = 23.sp),
        bodyMedium = TextStyle(fontFamily = sans, fontSize = 14.sp, lineHeight = 21.sp),
        bodySmall = TextStyle(fontFamily = sans, fontSize = 12.5.sp, lineHeight = 18.sp),
        labelLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
        labelMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 12.sp),
    )
}

@Composable
fun VaaniTheme(pref: ThemePref = ThemePref.System, content: @Composable () -> Unit) {
    val dark = when (pref) { ThemePref.System -> isSystemInDarkTheme(); ThemePref.Light -> false; ThemePref.Dark -> true }
    val extra = if (dark) Extra(VaaniColors.NightLine, Color(0xFFA6A29B), Color(0xFF5CC596), Color(0xFF26272B), Color(0xFFF4F1EC))
    else Extra(VaaniColors.Line, VaaniColors.Muted, VaaniColors.Leaf, VaaniColors.Ink, Color.White)
    androidx.compose.runtime.CompositionLocalProvider(LocalExtra provides extra) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = typography(), content = content)
    }
}
