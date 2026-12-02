package app.caroule.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.caroule.R

/** Brand colours, the same tokens as the tracking page (server/public/track.css). */
@Immutable
data class CaRouleColors(
    val violet: Color = Color(0xFF7557DC),
    val violetSoft: Color,
    val violetText: Color,
    val background: Color,
    val backgroundGlow: Color,
    val surface: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val green: Color,
    val greenSoft: Color,
    val yellow: Color,
    val yellowSoft: Color,
    val red: Color,
    val redSoft: Color,
    val isDark: Boolean,
)

private val Light = CaRouleColors(
    violetSoft = Color(0xFFECE7FB),
    violetText = Color(0xFF5B3FC9),
    background = Color(0xFFF2F1F7),
    backgroundGlow = Color(0xFFE6E0FA),
    surface = Color(0xFFFFFFFF),
    border = Color(0xFFE4E1EE),
    text = Color(0xFF292735),
    muted = Color(0xFF6E6A80),
    green = Color(0xFF1F9D55),
    greenSoft = Color(0xFFE3F6EA),
    yellow = Color(0xFFA86B00),
    yellowSoft = Color(0xFFFDF3D7),
    red = Color(0xFFC93838),
    redSoft = Color(0xFFFBE5E5),
    isDark = false,
)

private val Dark = CaRouleColors(
    violetSoft = Color(0xFF2C2650),
    violetText = Color(0xFFA993F5),
    background = Color(0xFF16141F),
    backgroundGlow = Color(0xFF2A2152),
    surface = Color(0xFF211F2D),
    border = Color(0xFF322F42),
    text = Color(0xFFF2F1F7),
    muted = Color(0xFFA19DB3),
    green = Color(0xFF4ADE80),
    greenSoft = Color(0xFF183326),
    yellow = Color(0xFFF5C542),
    yellowSoft = Color(0xFF3A3016),
    red = Color(0xFFF87171),
    redSoft = Color(0xFF3D1F24),
    isDark = true,
)

val LocalCaRouleColors = staticCompositionLocalOf { Light }

/** Shortcut for the brand colours inside [CaRouleTheme]. */
val brand: CaRouleColors
    @Composable get() = LocalCaRouleColors.current

private fun manrope(weight: Int) =
    Font(R.font.manrope, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val Manrope = FontFamily(manrope(400), manrope(500), manrope(600), manrope(700), manrope(800))

private val typography = Typography().run {
    fun TextStyle.manrope() = copy(fontFamily = Manrope)
    copy(
        displayLarge = displayLarge.manrope().copy(fontWeight = FontWeight.ExtraBold, fontSize = 52.sp, lineHeight = 56.sp, letterSpacing = (-1.5).sp),
        displayMedium = displayMedium.manrope().copy(fontWeight = FontWeight.ExtraBold, fontSize = 46.sp, lineHeight = 50.sp, letterSpacing = (-1.2).sp),
        headlineMedium = headlineMedium.manrope().copy(fontWeight = FontWeight.Bold),
        headlineSmall = headlineSmall.manrope().copy(fontWeight = FontWeight.Bold),
        titleLarge = titleLarge.manrope().copy(fontWeight = FontWeight.Bold),
        titleMedium = titleMedium.manrope().copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = bodyLarge.manrope(),
        bodyMedium = bodyMedium.manrope(),
        bodySmall = bodySmall.manrope(),
        labelLarge = labelLarge.manrope().copy(fontWeight = FontWeight.Bold, fontSize = 16.sp),
        labelMedium = labelMedium.manrope(),
        labelSmall = labelSmall.manrope(),
    )
}

/** Light or dark following the phone setting, like the tracking page. */
@Composable
fun CaRouleTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (dark) Dark else Light
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = c.violet,
        onPrimary = Color.White,
        primaryContainer = c.violetSoft,
        onPrimaryContainer = c.violetText,
        background = c.background,
        onBackground = c.text,
        surface = c.surface,
        onSurface = c.text,
        surfaceVariant = c.surface,
        onSurfaceVariant = c.muted,
        outline = c.border,
        error = c.red,
    )
    CompositionLocalProvider(LocalCaRouleColors provides c) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = Shapes(medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp)),
            content = content,
        )
    }
}
