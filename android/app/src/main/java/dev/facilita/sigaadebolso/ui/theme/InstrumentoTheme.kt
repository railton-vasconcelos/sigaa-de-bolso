package dev.facilita.sigaadebolso.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.dp

val InstrumentoShapes = Shapes(
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
)

private fun InstrumentoColors.toMaterialColorScheme() = if (isDark) {
    darkColorScheme(
        primary = accent,
        onPrimary = accentContrast,
        secondary = route,
        onSecondary = routeContrast,
        background = bg,
        onBackground = text,
        surface = surface,
        onSurface = text,
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = textSecondary,
        outline = border,
        outlineVariant = borderStrong,
        error = danger,
        onError = bg,
    )
} else {
    lightColorScheme(
        primary = accent,
        onPrimary = accentContrast,
        secondary = route,
        onSecondary = routeContrast,
        background = bg,
        onBackground = text,
        surface = surface,
        onSurface = text,
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = textSecondary,
        outline = border,
        outlineVariant = borderStrong,
        error = danger,
        onError = accentContrast,
    )
}

object InstrumentoThemeTokens {
    val colors: InstrumentoColors
        @Composable
        @ReadOnlyComposable
        get() = LocalInstrumentoColors.current
}

@Composable
fun InstrumentoTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkInstrumentoColors else LightInstrumentoColors

    CompositionLocalProvider(LocalInstrumentoColors provides colors) {
        MaterialTheme(
            colorScheme = colors.toMaterialColorScheme(),
            typography = InstrumentoTypography,
            shapes = InstrumentoShapes,
            content = content,
        )
    }
}
