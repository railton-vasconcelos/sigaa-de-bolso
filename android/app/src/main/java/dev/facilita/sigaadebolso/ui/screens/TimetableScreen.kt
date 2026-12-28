package dev.facilita.sigaadebolso.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.facilita.sigaadebolso.domain.calendar.CalendarSemester
import dev.facilita.sigaadebolso.domain.calendar.UfcCalendar
import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import dev.facilita.sigaadebolso.ui.components.BlocoChip
import dev.facilita.sigaadebolso.ui.components.InstrumentoCard
import dev.facilita.sigaadebolso.ui.components.InstrumentoIcons
import dev.facilita.sigaadebolso.ui.components.InstrumentoPrimaryButton
import dev.facilita.sigaadebolso.ui.components.InstrumentoSecondaryButton
import dev.facilita.sigaadebolso.ui.components.SectionEyebrow
import dev.facilita.sigaadebolso.ui.components.StatusPill
import dev.facilita.sigaadebolso.ui.components.openBlocoMap
import dev.facilita.sigaadebolso.ui.components.weekdayFullPtBr
import dev.facilita.sigaadebolso.ui.components.weekdayShortPtBr
import dev.facilita.sigaadebolso.ui.theme.InstrumentoThemeTokens
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class DaySlotItem(
    val courseKey: String,
    val code: String,
    val name: String,
    val weekdaySigaa: Int,
    val startTime: String,
    val endTime: String,
    val location: String?,
    val blockNumber: String?,
)

private val BR_DAY_FMT = DateTimeFormatter.ofPattern("dd/MM", Locale.forLanguageTag("pt-BR"))

@Composable
fun TimetableScreen(
    courses: List<CourseSnapshot>,
    activeSemester: CalendarSemester?,
    campusScope: String,
    onExportIcsSave: () -> Unit,
    onExportIcsShare: () -> Unit,
    onOpenCourse: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = InstrumentoThemeTokens.colors
    val context = LocalContext.current
    var gridMode by remember { mutableStateOf(true) }

    val todayWeekdaySigaa = remember {
        when (LocalDate.now().dayOfWeek) {
            java.time.DayOfWeek.MONDAY -> 2
            java.time.DayOfWeek.TUESDAY -> 3
            java.time.DayOfWeek.WEDNESDAY -> 4
            java.time.DayOfWeek.THURSDAY -> 5
            java.time.DayOfWeek.FRIDAY -> 6
            java.time.DayOfWeek.SATURDAY -> 7
            else -> -1
        }
    }

    val slotsByDay = remember(courses) {
        val grouped = mutableMapOf<Int, MutableList<DaySlotItem>>()
        for (course in courses) {
            for (slot in course.slots) {
                grouped.getOrPut(slot.weekdaySigaa) { mutableListOf() }.add(
                    DaySlotItem(
                        courseKey = course.courseKey,
                        code = course.code,
                        name = course.name,
                        weekdaySigaa = slot.weekdaySigaa,
                        startTime = slot.startTime,
                        endTime = slot.endTime,
                        location = course.location,
                        blockNumber = course.blockNumber,
                    ),
                )
            }
        }
        grouped.mapValues { (_, list) -> list.sortedBy { it.startTime } }
    }

    val activeDays = remember(slotsByDay) {
        val hasSat = slotsByDay.containsKey(7)
        if (hasSat) listOf(2, 3, 4, 5, 6, 7) else listOf(2, 3, 4, 5, 6)
    }

    val excludedDays = remember(activeSemester, campusScope) {
        if (activeSemester == null) {
            emptyList()
        } else {
            UfcCalendar.excludedDaysFor(
                semester = activeSemester,
                allowedScopes = setOf("nacional", "ceara", "ufc", campusScope),
            )
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Grade semanal",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.text,
                    )
                    Text(
                        text = activeSemester?.let {
                            "UFC ${it.id} · ${formatIsoShort(it.startDate)} a ${formatIsoShort(it.endDate)}"
                        } ?: "${courses.size} turma(s) em cache",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                    )
                }
                if (activeSemester != null) {
                    StatusPill(
                        text = if (activeSemester.verified) "Oficial" else "Previsto",
                        color = if (activeSemester.verified) colors.ok else colors.warn,
                        backgroundColor = if (activeSemester.verified) colors.okSoft else colors.warnSoft,
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                InstrumentoPrimaryButton(
                    text = "Salvar .ics",
                    enabled = courses.isNotEmpty() && activeSemester != null,
                    onClick = onExportIcsSave,
                    modifier = Modifier.weight(1f),
                )
                InstrumentoSecondaryButton(
                    text = "Compartilhar .ics",
                    enabled = courses.isNotEmpty() && activeSemester != null,
                    onClick = onExportIcsShare,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = gridMode,
                    onClick = { gridMode = true },
                    label = { Text("Colunas", style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.accentSoft,
                        selectedLabelColor = colors.accent,
                        containerColor = colors.surface,
                        labelColor = colors.textSecondary,
                    ),
                )
                FilterChip(
                    selected = !gridMode,
                    onClick = { gridMode = false },
                    label = { Text("Lista por dia", style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.accentSoft,
                        selectedLabelColor = colors.accent,
                        containerColor = colors.surface,
                        labelColor = colors.textSecondary,
                    ),
                )
            }
        }

        if (courses.isEmpty() || slotsByDay.isEmpty()) {
            item {
                InstrumentoCard {
                    Text(
                        text = "Sem horários para exibir",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                    )
                    Text(
                        text = "Sincronize suas turmas no Início para montar a grade semanal e exportar o .ics com feriados excluídos.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            }
        } else if (gridMode) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    for (day in activeDays) {
                        val isToday = day == todayWeekdaySigaa
                        val dayItems = slotsByDay[day].orEmpty()
                        Surface(
                            modifier = Modifier.width(164.dp),
                            shape = RoundedCornerShape(8.dp),
                            color = if (isToday) colors.surfaceElevated else colors.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isToday) colors.accent else colors.border,
                            ),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = weekdayShortPtBr(day),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isToday) colors.accent else colors.text,
                                    )
                                    if (isToday) {
                                        StatusPill("HOJE", colors.accent, colors.accentSoft)
                                    }
                                }

                                if (dayItems.isEmpty()) {
                                    Text(
                                        text = "Livre",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted,
                                        modifier = Modifier.padding(vertical = 8.dp),
                                    )
                                } else {
                                    for (item in dayItems) {
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { onOpenCourse(item.courseKey) },
                                            shape = RoundedCornerShape(6.dp),
                                            color = colors.surfaceMuted,
                                            border = BorderStroke(1.dp, colors.border),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                            ) {
                                                Text(
                                                    text = "${item.startTime}–${item.endTime}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.accent,
                                                )
                                                Text(
                                                    text = item.code,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = colors.text,
                                                )
                                                Text(
                                                    text = item.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = colors.textSecondary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                item.blockNumber?.let { block ->
                                                    Text(
                                                        text = "Bloco $block",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.routeText,
                                                        modifier = Modifier.clickable { openBlocoMap(context, block) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            items(activeDays, key = { it }) { day ->
                val dayItems = slotsByDay[day].orEmpty()
                if (dayItems.isNotEmpty()) {
                    val isToday = day == todayWeekdaySigaa
                    InstrumentoCard(
                        borderColor = if (isToday) colors.accent else colors.border,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = weekdayFullPtBr(day),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isToday) colors.accent else colors.text,
                            )
                            if (isToday) {
                                StatusPill("HOJE", colors.accent, colors.accentSoft)
                            }
                        }
                        for (item in dayItems) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onOpenCourse(item.courseKey) },
                                shape = RoundedCornerShape(6.dp),
                                color = colors.surfaceMuted,
                                border = BorderStroke(1.dp, colors.border),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = "${item.startTime}–${item.endTime} · ${item.code}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.accent,
                                        )
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    item.blockNumber?.let { block ->
                                        Spacer(modifier = Modifier.size(8.dp))
                                        BlocoChip(
                                            blockNumber = block,
                                            onClick = { openBlocoMap(context, block) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (excludedDays.isNotEmpty()) {
            item {
                InstrumentoCard(backgroundColor = colors.surfaceMuted) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = InstrumentoIcons.Download,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        SectionEyebrow("Feriados e recessos fora do .ics (${excludedDays.size})")
                    }
                    Text(
                        text = "Ao exportar o .ics (RFC 5545, America/Fortaleza), estas datas são excluídas automaticamente via EXDATE:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    for (day in excludedDays.take(8)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = day.date.format(BR_DAY_FMT),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent,
                            )
                            Text(
                                text = day.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 12.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (excludedDays.size > 8) {
                        Text(
                            text = "+ ${excludedDays.size - 8} data(s) do calendário oficial UFC",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                        )
                    }
                }
            }
        }
    }
}

private fun formatIsoShort(isoDate: String): String =
    runCatching { LocalDate.parse(isoDate).format(BR_DAY_FMT) }.getOrDefault(isoDate)
