package dev.facilita.sigaadebolso.widget

import androidx.glance.unit.ColorProvider
import dev.facilita.sigaadebolso.domain.rules.TrafficLightStatus
import dev.facilita.sigaadebolso.ui.theme.DarkInstrumentoColors
import dev.facilita.sigaadebolso.ui.theme.LightInstrumentoColors

/**
 * Paleta Glance espelhando exatamente os tokens 02. Instrumento
 * (Dark #0F1115 / Light fosco #D2D7DE).
 */
data class WidgetPalette(
    val bg: ColorProvider,
    val surface: ColorProvider,
    val surfaceElevated: ColorProvider,
    val surfaceMuted: ColorProvider,
    val border: ColorProvider,
    val text: ColorProvider,
    val textSecondary: ColorProvider,
    val textMuted: ColorProvider,
    val accent: ColorProvider,
    val accentSoft: ColorProvider,
    val routeSoft: ColorProvider,
    val routeText: ColorProvider,
    val routeBorder: ColorProvider,
    val ok: ColorProvider,
    val okSoft: ColorProvider,
    val warn: ColorProvider,
    val warnSoft: ColorProvider,
    val danger: ColorProvider,
    val dangerSoft: ColorProvider,
) {
    fun statusColor(status: TrafficLightStatus): ColorProvider = when (status) {
        TrafficLightStatus.OK -> ok
        TrafficLightStatus.WARN -> warn
        TrafficLightStatus.DANGER -> danger
    }

    fun statusSoft(status: TrafficLightStatus): ColorProvider = when (status) {
        TrafficLightStatus.OK -> okSoft
        TrafficLightStatus.WARN -> warnSoft
        TrafficLightStatus.DANGER -> dangerSoft
    }
}

fun widgetPalette(isDarkTheme: Boolean): WidgetPalette {
    val c = if (isDarkTheme) DarkInstrumentoColors else LightInstrumentoColors
    return WidgetPalette(
        bg = ColorProvider(c.bg),
        surface = ColorProvider(c.surface),
        surfaceElevated = ColorProvider(c.surfaceElevated),
        surfaceMuted = ColorProvider(c.surfaceMuted),
        border = ColorProvider(c.border),
        text = ColorProvider(c.text),
        textSecondary = ColorProvider(c.textSecondary),
        textMuted = ColorProvider(c.textMuted),
        accent = ColorProvider(c.accent),
        accentSoft = ColorProvider(c.accentSoft),
        routeSoft = ColorProvider(c.routeSoft),
        routeText = ColorProvider(c.routeText),
        routeBorder = ColorProvider(c.routeBorder),
        ok = ColorProvider(c.ok),
        okSoft = ColorProvider(c.okSoft),
        warn = ColorProvider(c.warn),
        warnSoft = ColorProvider(c.warnSoft),
        danger = ColorProvider(c.danger),
        dangerSoft = ColorProvider(c.dangerSoft),
    )
}
