package dev.facilita.sigaadebolso.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Tokens semânticos oficiais da Direção 02. Instrumento (espelhados de web/src/styles/tokens.css).
 * Dark Mode First (#0F1115) + Light Mode fosco anti-glare (#D2D7DE, sem branco puro).
 */
@Immutable
data class InstrumentoColors(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceMuted: Color,
    val border: Color,
    val borderStrong: Color,
    val text: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentHover: Color,
    val accentSoft: Color,
    val accentContrast: Color,
    val route: Color,
    val routeSoft: Color,
    val routeBorder: Color,
    val routeText: Color,
    val routeContrast: Color,
    val ok: Color,
    val okSoft: Color,
    val warn: Color,
    val warnSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val focusRing: Color,
    val logoPath: Color,
    val logoSlash: Color,
    val logoNode: Color,
)

val DarkInstrumentoColors = InstrumentoColors(
    isDark = true,
    bg = Color(0xFF0F1115),
    surface = Color(0xFF161920),
    surfaceElevated = Color(0xFF1E222B),
    surfaceMuted = Color(0xFF12151B),
    border = Color(0xFF282E3A),
    borderStrong = Color(0xFF3B4454),
    text = Color(0xFFECEDF0),
    textSecondary = Color(0xFFC1C7D2),
    textMuted = Color(0xFF8F98A8),
    accent = Color(0xFF2EC4B6),
    accentHover = Color(0xFF4ED6C9),
    accentSoft = Color(0x1F2EC4B6),
    accentContrast = Color(0xFF071413),
    route = Color(0xFFF0A24B),
    routeSoft = Color(0x21F0A24B),
    routeBorder = Color(0x57F0A24B),
    routeText = Color(0xFFF4BA75),
    routeContrast = Color(0xFF120B04),
    ok = Color(0xFF4CD4A0),
    okSoft = Color(0x1F4CD4A0),
    warn = Color(0xFFF2C14E),
    warnSoft = Color(0x21F2C14E),
    danger = Color(0xFFF07178),
    dangerSoft = Color(0x21F07178),
    focusRing = Color(0xFF68E0D5),
    logoPath = Color(0xFF5A6578),
    logoSlash = Color(0xFF2EC4B6),
    logoNode = Color(0xFFF0A24B),
)

val LightInstrumentoColors = InstrumentoColors(
    isDark = false,
    bg = Color(0xFFD2D7DE),
    surface = Color(0xFFDFE3E9),
    surfaceElevated = Color(0xFFE7EBF0),
    surfaceMuted = Color(0xFFC6CDD6),
    border = Color(0xFFACB5C2),
    borderStrong = Color(0xFF8591A3),
    text = Color(0xFF12161F),
    textSecondary = Color(0xFF2B3342),
    textMuted = Color(0xFF444F61),
    accent = Color(0xFF08665C),
    accentHover = Color(0xFF064F48),
    accentSoft = Color(0x2108665C),
    accentContrast = Color(0xFFEAF0F2),
    route = Color(0xFF8E4D08),
    routeSoft = Color(0x218E4D08),
    routeBorder = Color(0x4D8E4D08),
    routeText = Color(0xFF6E3A05),
    routeContrast = Color(0xFFEAF0F2),
    ok = Color(0xFF105C41),
    okSoft = Color(0x21105C41),
    warn = Color(0xFF754B04),
    warnSoft = Color(0x21754B04),
    danger = Color(0xFF9A2630),
    dangerSoft = Color(0x219A2630),
    focusRing = Color(0xFF08665C),
    logoPath = Color(0xFF7C8798),
    logoSlash = Color(0xFF08665C),
    logoNode = Color(0xFFB85E08),
)

val LocalInstrumentoColors = staticCompositionLocalOf { DarkInstrumentoColors }
