package com.novahub.app.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.novahub.app.G
import com.novahub.app.R

data class NovaPalette(
    val id: String, val name: String,
    val primary: Color, val secondary: Color, val bgTop: Color, val bgBottom: Color
)

val PALETTES = listOf(
    NovaPalette("nova", "Nova", Color(0xFF8B5CF6), Color(0xFF38BDF8), Color(0xFF1A0B3D), Color(0xFF05030C)),
    NovaPalette("neon", "Neón", Color(0xFF22D3EE), Color(0xFFA78BFA), Color(0xFF062A3A), Color(0xFF03060C)),
    NovaPalette("magenta", "Magenta", Color(0xFFF472B6), Color(0xFF818CF8), Color(0xFF3A0B2E), Color(0xFF0A0310)),
    NovaPalette("matrix", "Matrix", Color(0xFF4ADE80), Color(0xFF38BDF8), Color(0xFF062A14), Color(0xFF020805)),
)

val ACCENTS = listOf(
    0xFF8B5CF6, 0xFF38BDF8, 0xFF22D3EE, 0xFF4ADE80,
    0xFFFACC15, 0xFFFB923C, 0xFFF472B6, 0xFFEF4444
).map { it.toInt() }

val Poppins = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold),
    Font(R.font.poppins_extrabold, FontWeight.ExtraBold),
    Font(R.font.poppins_extrabold, FontWeight.Black)
)

private val Base = Typography().let { t ->
    val c = Color(0xFFECE9FF)
    t.copy(
        displayLarge = t.displayLarge.copy(color = c), displayMedium = t.displayMedium.copy(color = c), displaySmall = t.displaySmall.copy(color = c),
        headlineLarge = t.headlineLarge.copy(color = c), headlineMedium = t.headlineMedium.copy(color = c), headlineSmall = t.headlineSmall.copy(color = c),
        titleLarge = t.titleLarge.copy(color = c), titleMedium = t.titleMedium.copy(color = c), titleSmall = t.titleSmall.copy(color = c),
        bodyLarge = t.bodyLarge.copy(color = c), bodyMedium = t.bodyMedium.copy(color = c), bodySmall = t.bodySmall.copy(color = c),
        labelLarge = t.labelLarge.copy(color = c), labelMedium = t.labelMedium.copy(color = c), labelSmall = t.labelSmall.copy(color = c)
    )
}
val NovaTypography = Typography(
    displayLarge = Base.displayLarge.copy(fontFamily = Poppins), displayMedium = Base.displayMedium.copy(fontFamily = Poppins),
    displaySmall = Base.displaySmall.copy(fontFamily = Poppins), headlineLarge = Base.headlineLarge.copy(fontFamily = Poppins),
    headlineMedium = Base.headlineMedium.copy(fontFamily = Poppins), headlineSmall = Base.headlineSmall.copy(fontFamily = Poppins),
    titleLarge = Base.titleLarge.copy(fontFamily = Poppins, fontWeight = FontWeight.SemiBold),
    titleMedium = Base.titleMedium.copy(fontFamily = Poppins, fontWeight = FontWeight.SemiBold),
    titleSmall = Base.titleSmall.copy(fontFamily = Poppins), bodyLarge = Base.bodyLarge.copy(fontFamily = Poppins),
    bodyMedium = Base.bodyMedium.copy(fontFamily = Poppins), bodySmall = Base.bodySmall.copy(fontFamily = Poppins),
    labelLarge = Base.labelLarge.copy(fontFamily = Poppins), labelMedium = Base.labelMedium.copy(fontFamily = Poppins),
    labelSmall = Base.labelSmall.copy(fontFamily = Poppins)
)

val LocalPalette = compositionLocalOf { PALETTES[0] }

@Composable
fun NovaTheme(content: @Composable () -> Unit) {
    val p = G.prefs
    val base = PALETTES.firstOrNull { it.id == p.themeId } ?: PALETTES[0]
    val pal = if (p.accent != 0) base.copy(primary = Color(p.accent)) else base
    val scheme = darkColorScheme(
        primary = pal.primary, secondary = pal.secondary, tertiary = pal.secondary,
        background = pal.bgBottom, surface = Color(0xFF120D24), surfaceVariant = Color(0xFF1C1340),
        onPrimary = Color.White, onBackground = Color(0xFFECE9FF), onSurface = Color(0xFFECE9FF),
        onSurfaceVariant = Color(0xFF9A92C4), outline = Color(0xFF2A1F4D),
        secondaryContainer = Color(0xFF2A1F4D), onSecondaryContainer = Color(0xFFECE9FF),
        error = Color(0xFFFB7185)
    )
    CompositionLocalProvider(LocalPalette provides pal, LocalContentColor provides Color(0xFFECE9FF)) {
        MaterialTheme(colorScheme = scheme, typography = NovaTypography, content = content)
    }
}
