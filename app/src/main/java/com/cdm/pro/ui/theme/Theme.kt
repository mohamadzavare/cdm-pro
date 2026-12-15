package com.cdm.pro.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.cdm.pro.R
import com.cdm.pro.data.AppSettings

/** CDM Pro accent palettes. Silver is the default approved by Mohamad. */
data class AccentPalette(
    val key: String,
    val label: String,
    val primary: Color,
    val bright: Color,
    val deep: Color,
    val onPrimary: Color,
) {
    val gradient: Brush get() = Brush.linearGradient(listOf(bright, primary, deep))
}

val ACCENTS: List<AccentPalette> = listOf(
    AccentPalette("silver", "نقره‌ای", Color(0xFFC7CED8), Color(0xFFF4F6F8), Color(0xFF7E8894), Color(0xFF14171C)),
    AccentPalette("emerald", "سبز زمردی", Color(0xFF2FBF8F), Color(0xFF7FE7C4), Color(0xFF0E7A5F), Color(0xFF04150E)),
    AccentPalette("teal", "فیروزه‌ای", Color(0xFF35C4B5), Color(0xFF8FE8DD), Color(0xFF127A70), Color(0xFF04211D)),
    AccentPalette("coral", "قرمز مرجانی", Color(0xFFFF7A59), Color(0xFFFFB59E), Color(0xFFD94F30), Color(0xFF2B0D05)),
    AccentPalette("gold", "طلایی", Color(0xFFF5C518), Color(0xFFFFE27A), Color(0xFFC98F04), Color(0xFF241A02)),
)

fun accentOf(key: String): AccentPalette = ACCENTS.firstOrNull { it.key == key } ?: ACCENTS.first()

val LocalAccent = staticCompositionLocalOf { ACCENTS.first() }

/** Shared CDM Pro surface colours (deep black glass, like the approved concept). */
object CdmColors {
    val Background = Color(0xFF08090C)
    val Surface = Color(0xFF11141A)
    val SurfaceRaised = Color(0xFF171C26)
    val CardBorder = Color(0xFF262E3D)
    val TextPrimary = Color(0xFFF2F4F8)
    val TextSecondary = Color(0xFF9AA5B5)
    val Success = Color(0xFF7DD87D)
    val Warning = Color(0xFFFFC46B)
    val Danger = Color(0xFFFF8A7A)
}

val Vazirmatn = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_regular, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
    Font(R.font.vazirmatn_bold, FontWeight.ExtraBold),
)

private fun cdmTypography(): Typography {
    val base = Typography()
    fun style(s: TextStyle, size: Int, weight: FontWeight = FontWeight.Medium) =
        s.copy(
            fontFamily = Vazirmatn,
            fontSize = size.sp,
            fontWeight = weight,
            lineHeight = (size * 1.55f).sp,
        )
    return Typography(
        displayLarge = style(base.displayLarge, 52, FontWeight.ExtraBold),
        headlineLarge = style(base.headlineLarge, 34, FontWeight.ExtraBold),
        headlineMedium = style(base.headlineMedium, 27, FontWeight.ExtraBold),
        headlineSmall = style(base.headlineSmall, 22, FontWeight.ExtraBold),
        titleLarge = style(base.titleLarge, 21, FontWeight.ExtraBold),
        titleMedium = style(base.titleMedium, 18, FontWeight.Bold),
        titleSmall = style(base.titleSmall, 15, FontWeight.Bold),
        bodyLarge = style(base.bodyLarge, 17, FontWeight.Medium),
        bodyMedium = style(base.bodyMedium, 15, FontWeight.Medium),
        bodySmall = style(base.bodySmall, 13, FontWeight.Medium),
        labelLarge = style(base.labelLarge, 15, FontWeight.Bold),
        labelMedium = style(base.labelMedium, 13, FontWeight.Bold),
        labelSmall = style(base.labelSmall, 12, FontWeight.Bold),
    )
}

@Composable
fun AppTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val accent = accentOf(settings.accent)
    val scheme = darkColorScheme(
        primary = accent.primary,
        onPrimary = accent.onPrimary,
        primaryContainer = accent.deep,
        onPrimaryContainer = Color.White,
        secondary = accent.bright,
        onSecondary = accent.onPrimary,
        background = CdmColors.Background,
        onBackground = CdmColors.TextPrimary,
        surface = CdmColors.Surface,
        onSurface = CdmColors.TextPrimary,
        surfaceVariant = CdmColors.SurfaceRaised,
        onSurfaceVariant = CdmColors.TextSecondary,
        outline = CdmColors.CardBorder,
        error = CdmColors.Danger,
    )
    CompositionLocalProvider(
        LocalAccent provides accent,
        LocalLayoutDirection provides LayoutDirection.Rtl,
    ) {
        MaterialTheme(colorScheme = scheme, typography = cdmTypography(), content = content)
    }
}
