package dev.facilita.sigaadebolso.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.facilita.sigaadebolso.domain.calendar.CalendarSemester
import dev.facilita.sigaadebolso.domain.calendar.UfcCalendar
import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import dev.facilita.sigaadebolso.domain.model.SyncMeta
import dev.facilita.sigaadebolso.domain.rules.GradeSituation
import dev.facilita.sigaadebolso.domain.rules.NextClassResolution
import dev.facilita.sigaadebolso.domain.rules.NextClassResolver
import dev.facilita.sigaadebolso.domain.rules.TrafficLightStatus
import dev.facilita.sigaadebolso.ui.components.BlocoChip
import dev.facilita.sigaadebolso.ui.components.InstrumentoCard
import dev.facilita.sigaadebolso.ui.components.InstrumentoIcons
import dev.facilita.sigaadebolso.ui.components.InstrumentoPrimaryButton
import dev.facilita.sigaadebolso.ui.components.SectionEyebrow
import dev.facilita.sigaadebolso.ui.components.StatusPill
import dev.facilita.sigaadebolso.ui.components.TrafficLightBadge
import dev.facilita.sigaadebolso.ui.components.formatHoursPtBr
import dev.facilita.sigaadebolso.ui.components.formatScorePtBr
import dev.facilita.sigaadebolso.ui.components.formatSyncTimestamp
import dev.facilita.sigaadebolso.ui.components.openBlocoMap
import dev.facilita.sigaadebolso.ui.components.weekdayShortPtBr
import dev.facilita.sigaadebolso.ui.theme.CortaCaminhoLogo
import dev.facilita.sigaadebolso.ui.theme.InstrumentoThemeTokens
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("pt-BR"))

@Composable
fun HomeScreen(
    courses: List<CourseSnapshot>,
    syncMeta: SyncMeta,
    activeSemester: CalendarSemester?,
    campusScope: String,
    isSyncing: Boolean,
    syncFeedback: String?,
    onRefreshClick: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = InstrumentoThemeTokens.colors
    val context = LocalContext.current

    val semesterStart = remember(activeSemester) {
        activeSemester?.startDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }
    val semesterEnd = remember(activeSemester) {
        activeSemester?.endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }
    val excludedDates = remember(activeSemester, campusScope) {
        if (activeSemester == null) {
            emptySet()
        } else {
            UfcCalendar.excludedDatesSet(
                semester = activeSemester,
                allowedScopes = setOf("nacional", "ceara", "ufc", campusScope),
            )
        }
    }

    val nextClass = remember(courses, semesterStart, semesterEnd, excludedDates) {
        val allSlots = courses.flatMap { course ->
            course.toScheduledClassSlots(startDate = semesterStart, endDate = semesterEnd)
        }
        NextClassResolver.resolve(
            slots = allSlots,
            now = LocalDateTime.now(),
            excludedDates = excludedDates,
        )
    }

    val statusCounts = remember(courses) {
        var ok = 0
        var warn = 0
        var danger = 0
        for (course in courses) {
            when (course.computedAllowance()?.status) {
                TrafficLightStatus.DANGER -> danger += 1
                TrafficLightStatus.WARN -> warn += 1
                TrafficLightStatus.OK -> ok += 1
                null -> ok += 1
            }
        }
        Triple(ok, warn, danger)
    }

    val sortedCourses = remember(courses) {
        courses.sortedWith(
            compareByDescending<CourseSnapshot> { course ->
                when (course.computedAllowance()?.status) {
                    TrafficLightStatus.DANGER -> 3
                    TrafficLightStatus.WARN -> 2
                    TrafficLightStatus.OK -> 1
                    null -> 0
                }
            }.thenBy { it.code },
        )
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CortaCaminhoLogo(size = 32.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "SIGAA de Bolso",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.text,
                        )
                        val semLabel = syncMeta.semester ?: activeSemester?.id
                        if (!semLabel.isNullOrBlank()) {
                            StatusPill(
                                text = semLabel,
                                color = colors.accent,
                                backgroundColor = colors.accentSoft,
                            )
                        }
                    }
                    Text(
                        text = "Sync: ${formatSyncTimestamp(syncMeta.lastSyncedAtMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                    )
                }

                IconButton(
                    onClick = onRefreshClick,
                    enabled = !isSyncing,
                    modifier = Modifier.size(44.dp),
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            color = colors.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Icon(
                            imageVector = InstrumentoIcons.Refresh,
                            contentDescription = "Atualizar dados do SIGAA",
                            tint = colors.accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }

        if (!syncFeedback.isNullOrBlank() || !syncMeta.lastError.isNullOrBlank()) {
            val isError = !syncMeta.lastError.isNullOrBlank() && syncFeedback == null
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = if (isError) colors.warnSoft else colors.accentSoft,
                    border = BorderStroke(
                        1.dp,
                        if (isError) colors.warn.copy(alpha = 0.45f) else colors.accent.copy(alpha = 0.45f),
                    ),
                ) {
                    Text(
                        text = syncFeedback ?: "Último sync: ${syncMeta.lastError}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isError) colors.warn else colors.accent,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        item {
            NextClassCard(
                resolution = nextClass,
                onOpenBlock = { block -> openBlocoMap(context, block) },
                onOpenCourseByCode = { code ->
                    courses.firstOrNull { it.code == code }?.let { onOpenCourse(it.courseKey) }
                },
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SummaryCounterCard(
                    label = "OK",
                    count = statusCounts.first,
                    color = colors.ok,
                    bg = colors.okSoft,
                    modifier = Modifier.weight(1f),
                )
                SummaryCounterCard(
                    label = "Atenção",
                    count = statusCounts.second,
                    color = colors.warn,
                    bg = colors.warnSoft,
                    modifier = Modifier.weight(1f),
                )
                SummaryCounterCard(
                    label = "Crítico",
                    count = statusCounts.third,
                    color = colors.danger,
                    bg = colors.dangerSoft,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SectionEyebrow("Turmas do semestre (${courses.size})")
                Text(
                    text = "Semáforo UFC 25%",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )
            }
        }

        if (sortedCourses.isEmpty()) {
            item {
                InstrumentoCard {
                    Text(
                        text = "Nenhuma turma em cache ainda",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                    )
                    Text(
                        text = "Atualize os dados direto do si3.ufc.br para ver horários, faltas em dias/horas e notas.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    InstrumentoPrimaryButton(
                        text = "Conectar ao SIGAA",
                        onClick = onOpenLogin,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            items(sortedCourses, key = { it.courseKey }) { course ->
                CourseSummaryCard(
                    course = course,
                    onClick = { onOpenCourse(course.courseKey) },
                    onOpenBlock = { block -> openBlocoMap(context, block) },
                )
            }
        }
    }
}

@Composable
private fun NextClassCard(
    resolution: NextClassResolution,
    onOpenBlock: (String) -> Unit,
    onOpenCourseByCode: (String) -> Unit,
) {
    val colors = InstrumentoThemeTokens.colors

    when (resolution) {
        is NextClassResolution.InProgress -> {
            InstrumentoCard(
                borderColor = colors.accent.copy(alpha = 0.65f),
                backgroundColor = colors.surfaceElevated,
                onClick = { onOpenCourseByCode(resolution.slot.courseCode) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StatusPill(
                        text = "EM ANDAMENTO · ${resolution.minutesRemaining} min",
                        color = colors.accent,
                        backgroundColor = colors.accentSoft,
                    )
                    Text(
                        text = "${resolution.slot.startTime.format(TIME_FMT)}–${resolution.slot.endTime.format(TIME_FMT)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.text,
                    )
                }
                Text(
                    text = "${resolution.slot.courseCode} · ${resolution.slot.courseName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = resolution.slot.location ?: "Local não informado",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    resolution.slot.blockNumber?.let { block ->
                        Spacer(modifier = Modifier.size(8.dp))
                        BlocoChip(blockNumber = block, onClick = { onOpenBlock(block) })
                    }
                }
            }
        }
        is NextClassResolution.Upcoming -> {
            val dayLabel = if (resolution.isToday) {
                "HOJE"
            } else {
                shortDayOfWeekPtBr(resolution.startsAt.dayOfWeek)
            }
            InstrumentoCard(
                borderColor = colors.borderStrong,
                backgroundColor = colors.surfaceElevated,
                onClick = { onOpenCourseByCode(resolution.slot.courseCode) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SectionEyebrow("Próxima aula · $dayLabel")
                    Text(
                        text = "${resolution.slot.startTime.format(TIME_FMT)}–${resolution.slot.endTime.format(TIME_FMT)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accent,
                    )
                }
                Text(
                    text = "${resolution.slot.courseCode} · ${resolution.slot.courseName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = resolution.slot.location ?: "Local não informado",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    resolution.slot.blockNumber?.let { block ->
                        Spacer(modifier = Modifier.size(8.dp))
                        BlocoChip(blockNumber = block, onClick = { onOpenBlock(block) })
                    }
                }
            }
        }
        NextClassResolution.None -> {
            InstrumentoCard(backgroundColor = colors.surfaceElevated) {
                SectionEyebrow("Próxima aula")
                Text(
                    text = "Nenhuma aula prevista nos próximos 14 dias",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                )
                Text(
                    text = "Confira sua grade semanal ou sincronize novamente com o SIGAA.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun SummaryCounterCard(
    label: String,
    count: Int,
    color: androidx.compose.ui.graphics.Color,
    bg: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, color.copy(alpha = 0.28f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge,
                color = color,
            )
            Text(
                text = label.uppercase(Locale.forLanguageTag("pt-BR")),
                style = MaterialTheme.typography.labelSmall,
                color = color,
            )
        }
    }
}

@Composable
private fun CourseSummaryCard(
    course: CourseSnapshot,
    onClick: () -> Unit,
    onOpenBlock: (String) -> Unit,
) {
    val colors = InstrumentoThemeTokens.colors
    val allowance = course.computedAllowance()
    val needed = course.computedNeededGrade()
    val status = allowance?.status ?: TrafficLightStatus.OK
    val statusColor = when (status) {
        TrafficLightStatus.OK -> colors.ok
        TrafficLightStatus.WARN -> colors.warn
        TrafficLightStatus.DANGER -> colors.danger
    }

    InstrumentoCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = course.code,
                style = MaterialTheme.typography.labelMedium,
                color = colors.accent,
            )
            TrafficLightBadge(status = status)
        }

        Text(
            text = course.name,
            style = MaterialTheme.typography.titleMedium,
            color = colors.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        val scheduleSummary = if (course.slots.isNotEmpty()) {
            course.slots.joinToString(" · ") {
                "${weekdayShortPtBr(it.weekdaySigaa)} ${it.startTime}–${it.endTime}"
            }
        } else {
            course.scheduleRaw ?: "Horário não informado"
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = scheduleSummary,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            course.blockNumber?.let { block ->
                Spacer(modifier = Modifier.size(8.dp))
                BlocoChip(blockNumber = block, onClick = { onOpenBlock(block) })
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        if (allowance != null) {
            val usedHours = course.attendance?.totalAbsencesHours ?: 0.0
            val progressFraction = allowance.usedRatio.toFloat().coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = statusColor,
                trackColor = colors.surfaceMuted,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Faltas: ${formatHoursPtBr(usedHours)} / ${formatHoursPtBr(allowance.maxAbsencesHours)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                )
                Text(
                    text = "Folga: ${formatHoursPtBr(allowance.remainingHours)} (${allowance.remainingMeetings} aula(s))",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                )
            }
        } else {
            val rawHours = course.attendance?.totalAbsencesHours ?: 0.0
            Text(
                text = "Faltas registradas: ${formatHoursPtBr(rawHours)}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
            )
        }

        val averageText = buildGradeSummaryLine(course, needed)
        if (averageText != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceMuted, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = averageText,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

private fun buildGradeSummaryLine(
    course: CourseSnapshot,
    needed: dev.facilita.sigaadebolso.domain.rules.NeededGradeResult?,
): String? {
    val grades = course.grades ?: return null
    val hasScore = grades.items.any { it.score != null } || grades.reportedAverage != null || grades.finalAverage != null
    if (!hasScore) return null

    val avg = grades.finalAverage ?: grades.reportedAverage ?: needed?.currentAverage
    val parts = mutableListOf<String>()
    if (avg != null) parts.add("Média: ${formatScorePtBr(avg)}")
    when (needed?.situation) {
        GradeSituation.APROVADO -> parts.add("Aprovado direto")
        GradeSituation.EM_CURSO -> needed.neededForDirect?.let { parts.add("Precisa ${formatScorePtBr(it)}/av") }
        GradeSituation.FINAL -> needed.neededForFinal?.let { parts.add("AF mínima: ${formatScorePtBr(it)}") }
        GradeSituation.REPROVADO -> parts.add("Abaixo de 4,0")
        null -> grades.situation?.let { parts.add(it) }
    }
    return parts.joinToString(" · ").takeIf { it.isNotBlank() }
}

private fun shortDayOfWeekPtBr(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> "SEG"
    DayOfWeek.TUESDAY -> "TER"
    DayOfWeek.WEDNESDAY -> "QUA"
    DayOfWeek.THURSDAY -> "QUI"
    DayOfWeek.FRIDAY -> "SEX"
    DayOfWeek.SATURDAY -> "SÁB"
    DayOfWeek.SUNDAY -> "DOM"
}
