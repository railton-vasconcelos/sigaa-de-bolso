package dev.facilita.sigaadebolso.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.facilita.sigaadebolso.R

/**
 * Escala tipográfica oficial da Direção 02. Instrumento.
 * Fontes estáticas IBM Plex Sans e IBM Plex Mono embutidas em res/font/ (zero requisição externa).
 */
val InstrumentoSansFamily: FontFamily = FontFamily(
    Font(resId = R.font.ibm_plex_sans_regular, weight = FontWeight.Normal),
    Font(resId = R.font.ibm_plex_sans_medium, weight = FontWeight.Medium),
    Font(resId = R.font.ibm_plex_sans_semibold, weight = FontWeight.SemiBold),
    Font(resId = R.font.ibm_plex_sans_bold, weight = FontWeight.Bold),
)

val InstrumentoMonoFamily: FontFamily = FontFamily(
    Font(resId = R.font.ibm_plex_mono_regular, weight = FontWeight.Normal),
    Font(resId = R.font.ibm_plex_mono_medium, weight = FontWeight.Medium),
    Font(resId = R.font.ibm_plex_mono_semibold, weight = FontWeight.SemiBold),
)

val InstrumentoMonoStyle = TextStyle(
    fontFamily = InstrumentoMonoFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 13.sp,
    lineHeight = 18.sp,
    fontFeatureSettings = "tnum",
)

val InstrumentoTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = InstrumentoSansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = InstrumentoSansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = InstrumentoSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = InstrumentoSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = InstrumentoSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = InstrumentoSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontFamily = InstrumentoMonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = InstrumentoMonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontFeatureSettings = "tnum",
    ),
)
