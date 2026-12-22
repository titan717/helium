package app.vaani.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.vaani.core.ThemePref
import app.vaani.res.Res
import app.vaani.res.inter_medium
import app.vaani.res.inter_regular
import app.vaani.res.inter_semibold
import app.vaani.res.outfit_bold
import app.vaani.res.outfit_medium
import app.vaani.res.outfit_semibold
import org.jetbrains.compose.resources.Font

/**
 * Helium design tokens. Shared 1:1 with the website (web/src/styles). Deep near-black surfaces,
 * one electric blue accent that glows, Outfit for display, Inter for reading.
 */
object He {
    val Bg = Color(0xFF050608)
    val Surface = Color(0xFF0D0F13)
    val Raised = Color(0xFF15181E)
    val Raised2 = Color(0xFF1B1F27)
    val Line = Color(0x14FFFFFF)
    val LineStrong = Color(0x24FFFFFF)
    val Text = Color(0xFFF4F6FB)
    val Muted = Color(0xFF9AA3B2)
    val Faint = Color(0xFF5C6575)
    val Accent = Color(0xFF2F6BFF)
    val AccentHi = Color(0xFF5B8CFF)
    val AccentSoft = Color(0xFF8FB4FF)
    val AccentDeep = Color(0xFF0B32D9)
    val Success = Color(0xFF3DDC97)
    val Warn = Color(0xFFF5B942)
    val Danger = Color(0xFFFF5A5F)
}

class Extra(
    val line: Color,
    val muted: Color,
    val success: Color,
    val pill: Color,
    val pillText: Color,
    val faint: Color = He.Faint,
    val raised: Color = He.Raised,
    val warn: Color = He.Warn,
    val reduceMotion: Boolean = false,
)

val LocalExtra = staticCompositionLocalOf { Extra(He.Line, He.Muted, He.Success, He.Raised, He.Text) }

private val scheme = darkColorScheme(
    primary = He.Accent, onPrimary = Color.White,
    primaryContainer = Color(0xFF0F1F4D), onPrimaryContainer = He.AccentSoft,
    secondary = He.Raised, onSecondary = He.Text,
    background = He.Bg, onBackground = He.Text,
    surface = He.Surface, onSurface = He.Text,
    surfaceVariant = He.Raised, onSurfaceVariant = He.Muted,
    surfaceContainer = Color(0xFF090B0E), surfaceContainerHigh = He.Raised, surfaceContainerHighest = He.Raised2,
    surfaceContainerLow = He.Surface, surfaceContainerLowest = He.Bg,
    outline = He.LineStrong, outlineVariant = He.Line,
    error = He.Danger, onError = Color.White,
    inverseSurface = He.Text, inverseOnSurface = He.Bg,
)

@Composable
fun outfit(): FontFamily = FontFamily(
    Font(Res.font.outfit_medium, FontWeight.Medium),
    Font(Res.font.outfit_semibold, FontWeight.SemiBold),
    Font(Res.font.outfit_bold, FontWeight.Bold),
)

@Composable
fun inter(): FontFamily = FontFamily(
    Font(Res.font.inter_regular, FontWeight.Normal),
    Font(Res.font.inter_medium, FontWeight.Medium),
    Font(Res.font.inter_semibold, FontWeight.SemiBold),
)

@Composable
private fun typography(): Typography {
    val display = outfit()
    val body = inter()
    fun d(size: Int, lh: Int, w: FontWeight = FontWeight.SemiBold, ls: Double = -0.02) =
        TextStyle(fontFamily = display, fontWeight = w, fontSize = size.sp, lineHeight = lh.sp, letterSpacing = (size * ls).sp)
    fun b(size: Int, lh: Int, w: FontWeight = FontWeight.Normal) =
        TextStyle(fontFamily = body, fontWeight = w, fontSize = size.sp, lineHeight = lh.sp)
    return Typography(
        displayLarge = d(56, 60), displayMedium = d(44, 48), displaySmall = d(36, 40),
        headlineLarge = d(32, 38), headlineMedium = d(28, 34), headlineSmall = d(22, 28),
        titleLarge = d(20, 26, ls = -0.01), titleMedium = b(16, 22, FontWeight.SemiBold), titleSmall = b(14, 20, FontWeight.SemiBold),
        bodyLarge = b(16, 24), bodyMedium = b(14, 21), bodySmall = b(12, 17),
        labelLarge = b(14, 20, FontWeight.Medium), labelMedium = b(12, 16, FontWeight.Medium), labelSmall = b(11, 14, FontWeight.Medium),
    )
}

/** Helium is dark by design (the glow needs the dark); [pref] is accepted for v1 settings compatibility. */
@Composable
fun HeliumTheme(pref: ThemePref = ThemePref.Dark, reduceMotion: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography()) {
        CompositionLocalProvider(LocalExtra provides Extra(He.Line, He.Muted, He.Success, He.Raised, He.Text, reduceMotion = reduceMotion)) {
            content()
        }
    }
}
