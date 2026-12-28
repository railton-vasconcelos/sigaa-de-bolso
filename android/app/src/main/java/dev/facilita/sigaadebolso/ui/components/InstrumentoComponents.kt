package dev.facilita.sigaadebolso.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.facilita.sigaadebolso.domain.rules.NextClassResolver
import dev.facilita.sigaadebolso.domain.rules.TrafficLightStatus
import dev.facilita.sigaadebolso.ui.theme.InstrumentoThemeTokens
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PT_BR: Locale = Locale.forLanguageTag("pt-BR")
private val SYNC_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM HH:mm", PT_BR)
private val FORTALEZA_ZONE: ZoneId = ZoneId.of("America/Fortaleza")

@Composable
fun InstrumentoCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    backgroundColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = InstrumentoThemeTokens.colors
    val shape = RoundedCornerShape(8.dp)
    val baseModifier = if (onClick != null) {
        modifier
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        modifier
    }

    Surface(
        modifier = baseModifier.fillMaxWidth(),
        shape = shape,
        color = backgroundColor ?: colors.surface,
        border = BorderStroke(1.dp, borderColor ?: colors.border),
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
fun InstrumentoPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = InstrumentoThemeTokens.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accent,
            contentColor = colors.accentContrast,
            disabledContainerColor = colors.surfaceMuted,
            disabledContentColor = colors.textMuted,
        ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun InstrumentoSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color? = null,
) {
    val colors = InstrumentoThemeTokens.colors
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = contentColor ?: colors.text,
            disabledContentColor = colors.textMuted,
        ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SectionEyebrow(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = InstrumentoThemeTokens.colors
    Text(
        text = text.uppercase(PT_BR),
        style = MaterialTheme.typography.labelSmall,
        color = colors.textMuted,
        modifier = modifier,
    )
}

@Composable
fun TrafficLightBadge(
    status: TrafficLightStatus,
    modifier: Modifier = Modifier,
    customLabel: String? = null,
) {
    val colors = InstrumentoThemeTokens.colors
    val (fg, bg, defaultLabel) = when (status) {
        TrafficLightStatus.OK -> Triple(colors.ok, colors.okSoft, "OK")
        TrafficLightStatus.WARN -> Triple(colors.warn, colors.warnSoft, "ATENÇÃO")
        TrafficLightStatus.DANGER -> Triple(colors.danger, colors.dangerSoft, "CRÍTICO")
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(fg, RoundedCornerShape(50)),
            )
            Text(
                text = customLabel ?: defaultLabel,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
            )
        }
    }
}

@Composable
fun BlocoChip(
    blockNumber: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = InstrumentoThemeTokens.colors
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = colors.routeSoft,
        border = BorderStroke(1.dp, colors.routeBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = InstrumentoIcons.MapPin,
                contentDescription = null,
                tint = colors.routeText,
                modifier = Modifier.size(13.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Bloco $blockNumber",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.routeText,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = backgroundColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            maxLines = 1,
        )
    }
}

fun formatHoursPtBr(value: Double): String =
    if (value % 1.0 == 0.0) {
        "${value.toInt()}h"
    } else {
        String.format(PT_BR, "%.1fh", value)
    }

fun formatScorePtBr(value: Double): String =
    String.format(PT_BR, "%.1f", value)

fun formatSyncTimestamp(millis: Long?): String {
    if (millis == null || millis <= 0L) return "Nunca sincronizado"
    val instant = Instant.ofEpochMilli(millis)
    return SYNC_TIME_FORMATTER.format(instant.atZone(FORTALEZA_ZONE))
}

fun weekdayShortPtBr(weekdaySigaa: Int): String = when (weekdaySigaa) {
    2 -> "SEG"
    3 -> "TER"
    4 -> "QUA"
    5 -> "QUI"
    6 -> "SEX"
    7 -> "SÁB"
    else -> "?"
}

fun weekdayFullPtBr(weekdaySigaa: Int): String = when (weekdaySigaa) {
    2 -> "Segunda-feira"
    3 -> "Terça-feira"
    4 -> "Quarta-feira"
    5 -> "Quinta-feira"
    6 -> "Sexta-feira"
    7 -> "Sábado"
    else -> "Outro"
}

fun openBlocoMap(context: Context, blockNumber: String) {
    val url = NextClassResolver.buildBlocoUrl(blockNumber)
    openExternalUrl(context, url)
}

fun openExternalUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Sem navegador instalado — ignora silenciosamente sem crashar.
    }
}
