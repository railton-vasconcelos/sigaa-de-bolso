package dev.facilita.sigaadebolso.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.facilita.sigaadebolso.data.sigaa.AttendanceStatus
import dev.facilita.sigaadebolso.data.sigaa.CourseMaterialType
import dev.facilita.sigaadebolso.data.sigaa.ParticipantRole
import dev.facilita.sigaadebolso.data.sigaa.SigaaParticipant
import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import dev.facilita.sigaadebolso.domain.model.parseAttendanceStatus
import dev.facilita.sigaadebolso.domain.model.parseMaterialType
import dev.facilita.sigaadebolso.domain.rules.GradeSituation
import dev.facilita.sigaadebolso.domain.rules.TrafficLightStatus
import dev.facilita.sigaadebolso.domain.rules.UfcRules
import dev.facilita.sigaadebolso.ui.components.BlocoChip
import dev.facilita.sigaadebolso.ui.components.InstrumentoCard
import dev.facilita.sigaadebolso.ui.components.InstrumentoIcons
import dev.facilita.sigaadebolso.ui.components.InstrumentoSecondaryButton
import dev.facilita.sigaadebolso.ui.components.SectionEyebrow
import dev.facilita.sigaadebolso.ui.components.StatusPill
import dev.facilita.sigaadebolso.ui.components.TrafficLightBadge
import dev.facilita.sigaadebolso.ui.components.formatHoursPtBr
import dev.facilita.sigaadebolso.ui.components.formatScorePtBr
import dev.facilita.sigaadebolso.ui.components.openBlocoMap
import dev.facilita.sigaadebolso.ui.components.weekdayShortPtBr
import dev.facilita.sigaadebolso.ui.theme.InstrumentoThemeTokens

private val DETAIL_TABS = listOf("Informações", "Faltas", "Notas & Simulador", "Participantes")

@Composable
fun CourseDetailScreen(
    course: CourseSnapshot,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = InstrumentoThemeTokens.colors
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = InstrumentoIcons.Back,
                            contentDescription = "Voltar",
                            tint = colors.text,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = course.code,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent,
                            )
                            course.section?.let { sec ->
                                StatusPill("T.$sec", colors.textSecondary, colors.surfaceMuted)
                            }
                        }
                        Text(
                            text = course.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    course.blockNumber?.let { block ->
                        BlocoChip(
                            blockNumber = block,
                            onClick = { openBlocoMap(context, block) },
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                }

                val scheduleLine = buildList {
                    if (course.slots.isNotEmpty()) {
                        add(course.slots.joinToString(" · ") { "${weekdayShortPtBr(it.weekdaySigaa)} ${it.startTime}–${it.endTime}" })
                    } else if (!course.scheduleRaw.isNullOrBlank()) {
                        add(course.scheduleRaw)
                    }
                    if (!course.location.isNullOrBlank()) add(course.location)
                }.joinToString("  |  ")

                if (scheduleLine.isNotBlank()) {
                    Text(
                        text = scheduleLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                    )
                }

                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = colors.surface,
                    contentColor = colors.accent,
                    edgePadding = 12.dp,
                    divider = { HorizontalDivider(color = colors.border) },
                ) {
                    DETAIL_TABS.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selectedTab == index) colors.accent else colors.textMuted,
                                )
                            },
                        )
                    }
                }
            }
        }

        when (selectedTab) {
            0 -> CourseInfoTab(course = course, modifier = Modifier.weight(1f))
            1 -> CourseAttendanceTab(course = course, modifier = Modifier.weight(1f))
            2 -> CourseGradesSimulatorTab(course = course, modifier = Modifier.weight(1f))
            3 -> CourseParticipantsTab(course = course, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun CourseInfoTab(
    course: CourseSnapshot,
    modifier: Modifier = Modifier,
) {
    val colors = InstrumentoThemeTokens.colors
    val info = course.info

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (info == null || (info.syllabus.isNullOrBlank() && info.objectives.isNullOrBlank() && info.news.isEmpty() && info.topics.isEmpty())) {
            item {
                InstrumentoCard {
                    Text(
                        text = "Nenhuma informação extra encontrada",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                    )
                    Text(
                        text = "A Turma Virtual não exibiu ementa, notícias ou tópicos no último sync.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            }
            return@LazyColumn
        }

        if (!info.syllabus.isNullOrBlank()) {
            item {
                InstrumentoCard {
                    SectionEyebrow("Ementa")
                    Text(
                        text = info.syllabus,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            }
        }

        if (!info.objectives.isNullOrBlank()) {
            item {
                InstrumentoCard {
                    SectionEyebrow("Objetivos")
                    Text(
                        text = info.objectives,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            }
        }

        if (info.news.isNotEmpty()) {
            item { SectionEyebrow("Notícias (${info.news.size})") }
            items(info.news) { news ->
                InstrumentoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = news.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text,
                            modifier = Modifier.weight(1f),
                        )
                        news.date?.let { date ->
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = date,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                            )
                        }
                    }
                    if (!news.body.isNullOrBlank()) {
                        Text(
                            text = news.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
        }

        if (info.topics.isNotEmpty()) {
            item { SectionEyebrow("Tópicos & Materiais (${info.topics.size})") }
            items(info.topics) { topic ->
                InstrumentoCard {
                    Text(
                        text = topic.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                    )
                    if (!topic.period.isNullOrBlank()) {
                        Text(
                            text = topic.period,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent,
                        )
                    }
                    if (!topic.description.isNullOrBlank()) {
                        Text(
                            text = topic.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    }
                    for (material in topic.materials) {
                        val matType = parseMaterialType(material.type)
                        val (tagLabel, tagFg, tagBg) = when (matType) {
                            CourseMaterialType.FILE -> Triple("ARQUIVO", colors.accent, colors.accentSoft)
                            CourseMaterialType.ASSIGNMENT -> Triple("TAREFA", colors.warn, colors.warnSoft)
                            CourseMaterialType.QUIZ -> Triple("QUIZ", colors.routeText, colors.routeSoft)
                            CourseMaterialType.LINK -> Triple("LINK", colors.ok, colors.okSoft)
                            CourseMaterialType.OTHER -> Triple("ITEM", colors.textSecondary, colors.surfaceMuted)
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(6.dp),
                            color = colors.surfaceMuted,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                StatusPill(tagLabel, tagFg, tagBg)
                                Text(
                                    text = material.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.text,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                material.date?.let { date ->
                                    Text(
                                        text = date,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted,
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

@Composable
private fun CourseAttendanceTab(
    course: CourseSnapshot,
    modifier: Modifier = Modifier,
) {
    val colors = InstrumentoThemeTokens.colors
    val attendance = course.attendance
    var manualWorkloadInput by remember(course.courseKey) {
        mutableStateOf(
            attendance?.workloadHours?.let { formatNumberInput(it) } ?: "64",
        )
    }
    var manualHpmInput by remember(course.courseKey) {
        mutableStateOf(
            (course.inferredHoursPerMeeting() ?: 2.0).let { formatNumberInput(it) },
        )
    }

    val manualWorkload = manualWorkloadInput.replace(',', '.').toDoubleOrNull()
    val manualHpm = manualHpmInput.replace(',', '.').toDoubleOrNull()

    val allowance = course.computedAllowance() ?: if (
        manualWorkload != null && manualWorkload > 0 && manualHpm != null && manualHpm > 0
    ) {
        UfcRules.calculateAttendanceAllowance(
            workloadHours = manualWorkload,
            hoursPerMeeting = manualHpm,
            currentAbsencesHours = attendance?.totalAbsencesHours ?: 0.0,
        )
    } else {
        null
    }

    val usedHours = attendance?.totalAbsencesHours ?: 0.0

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            val status = allowance?.status ?: TrafficLightStatus.OK
            val statusColor = when (status) {
                TrafficLightStatus.OK -> colors.ok
                TrafficLightStatus.WARN -> colors.warn
                TrafficLightStatus.DANGER -> colors.danger
            }

            InstrumentoCard(
                borderColor = statusColor.copy(alpha = 0.45f),
                backgroundColor = colors.surfaceElevated,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionEyebrow("Limite UFC (25% da carga horária)")
                    TrafficLightBadge(status = status)
                }

                if (allowance != null) {
                    LinearProgressIndicator(
                        progress = { allowance.usedRatio.toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = statusColor,
                        trackColor = colors.surfaceMuted,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricTile(
                            label = "Faltas usadas",
                            value = formatHoursPtBr(usedHours),
                            sub = "de ${formatHoursPtBr(allowance.maxAbsencesHours)}",
                            color = colors.text,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Restam (horas)",
                            value = formatHoursPtBr(allowance.remainingHours),
                            sub = "${(allowance.usedRatio * 100).toInt()}% usado",
                            color = statusColor,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Restam (dias)",
                            value = "${allowance.remainingMeetings}",
                            sub = "encontros",
                            color = statusColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Text(
                        text = "Faltas registradas: ${formatHoursPtBr(usedHours)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                    )
                }
            }
        }

        if (course.computedAllowance() == null) {
            item {
                InstrumentoCard(backgroundColor = colors.surfaceMuted) {
                    SectionEyebrow("Completar cálculo em dias/encontros")
                    Text(
                        text = "O SIGAA não informou a carga horária no HTML desta turma. Ajuste abaixo (cálculo local):",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = manualWorkloadInput,
                            onValueChange = { manualWorkloadInput = it },
                            label = { Text("CH total (h)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.borderStrong,
                                focusedTextColor = colors.text,
                                unfocusedTextColor = colors.text,
                            ),
                        )
                        OutlinedTextField(
                            value = manualHpmInput,
                            onValueChange = { manualHpmInput = it },
                            label = { Text("Horas/aula") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.borderStrong,
                                focusedTextColor = colors.text,
                                unfocusedTextColor = colors.text,
                            ),
                        )
                    }
                }
            }
        }

        item {
            SectionEyebrow("Histórico de frequência (${attendance?.entries?.size ?: 0})")
        }

        val entries = attendance?.entries.orEmpty()
        if (entries.isEmpty()) {
            item {
                InstrumentoCard {
                    Text(
                        text = "Nenhum registro diário lançado no SIGAA.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            }
        } else {
            items(entries) { entry ->
                val status = parseAttendanceStatus(entry.status)
                val (label, fg, bg) = when (status) {
                    AttendanceStatus.ABSENT -> Triple("${entry.absencesCount} falta(s)", colors.danger, colors.dangerSoft)
                    AttendanceStatus.PRESENT -> Triple("Presente", colors.ok, colors.okSoft)
                    AttendanceStatus.JUSTIFIED -> Triple("Justificada", colors.warn, colors.warnSoft)
                    AttendanceStatus.UNKNOWN -> Triple("${entry.absencesCount}", colors.textMuted, colors.surfaceMuted)
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = entry.dateRaw,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.text,
                        )
                        StatusPill(label, fg, bg)
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseGradesSimulatorTab(
    course: CourseSnapshot,
    modifier: Modifier = Modifier,
) {
    val colors = InstrumentoThemeTokens.colors
    val grades = course.grades
    val officialItems = grades?.items.orEmpty()

    val initialCount = officialItems.size.coerceAtLeast(2)
    var totalEvaluations by remember(course.courseKey) { mutableIntStateOf(initialCount) }
    val simulatedInputs = remember(course.courseKey) {
        mutableStateListOf<String>().apply {
            for (i in 0 until initialCount) {
                add(officialItems.getOrNull(i)?.score?.let { formatNumberInput(it) }.orEmpty())
            }
        }
    }

    fun resizeSlots(newSize: Int) {
        val clamped = newSize.coerceIn(1, 8)
        totalEvaluations = clamped
        while (simulatedInputs.size < clamped) {
            simulatedInputs.add("")
        }
        while (simulatedInputs.size > clamped) {
            simulatedInputs.removeAt(simulatedInputs.lastIndex)
        }
    }

    val validScores = simulatedInputs.mapNotNull { raw ->
        raw.replace(',', '.').trim().toDoubleOrNull()?.coerceIn(0.0, 10.0)
    }

    val simResult = remember(validScores, totalEvaluations) {
        if (validScores.size <= totalEvaluations) {
            UfcRules.calculateNeededGrade(
                currentGrades = validScores,
                totalEvaluations = totalEvaluations,
            )
        } else {
            null
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            InstrumentoCard(backgroundColor = colors.surfaceElevated) {
                SectionEyebrow("Resumo oficial (SIGAA)")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MetricTile(
                        label = "Média parcial",
                        value = grades?.reportedAverage?.let(::formatScorePtBr) ?: "—",
                        sub = "SIGAA",
                        color = colors.accent,
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        label = "AF / Final",
                        value = grades?.finalExamScore?.let(::formatScorePtBr) ?: "—",
                        sub = "nota",
                        color = colors.text,
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        label = "Média final",
                        value = grades?.finalAverage?.let(::formatScorePtBr) ?: "—",
                        sub = grades?.situation ?: "em curso",
                        color = colors.text,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (officialItems.isNotEmpty()) {
                    HorizontalDivider(color = colors.border)
                    for (item in officialItems) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = item.label + (item.weight?.let { " (peso ${formatNumberInput(it)})" }.orEmpty()),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                            Text(
                                text = item.score?.let(::formatScorePtBr) ?: "--",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (item.score != null) colors.text else colors.textMuted,
                            )
                        }
                    }
                }
            }
        }

        item {
            InstrumentoCard(borderColor = colors.accent.copy(alpha = 0.4f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SectionEyebrow("Simulador UFC (média 7,0 · AF 5,0)")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(32.dp),
                            shape = RoundedCornerShape(8.dp),
                            color = colors.surfaceMuted,
                            onClick = { resizeSlots(totalEvaluations - 1) },
                        ) {
                            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                                Text("−", color = colors.text, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        Text(
                            text = "$totalEvaluations av.",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.text,
                        )
                        Surface(
                            modifier = Modifier.size(32.dp),
                            shape = RoundedCornerShape(8.dp),
                            color = colors.surfaceMuted,
                            onClick = { resizeSlots(totalEvaluations + 1) },
                        ) {
                            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                                Text("+", color = colors.text, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (idx in 0 until totalEvaluations) {
                        val label = officialItems.getOrNull(idx)?.label ?: "AP${idx + 1}"
                        OutlinedTextField(
                            value = simulatedInputs.getOrElse(idx) { "" },
                            onValueChange = { raw ->
                                if (idx < simulatedInputs.size) {
                                    simulatedInputs[idx] = raw
                                }
                            },
                            label = { Text("$label (0,0 a 10,0)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(8.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.borderStrong,
                                focusedTextColor = colors.text,
                                unfocusedTextColor = colors.text,
                                focusedContainerColor = colors.surfaceMuted,
                                unfocusedContainerColor = colors.surfaceMuted,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                if (simResult != null) {
                    val banner = when (simResult.situation) {
                        GradeSituation.APROVADO -> SimulationBanner(
                            headline = "Aprovado direto",
                            detail = "Média simulada: ${formatScorePtBr(simResult.currentAverage)} (meta 7,0 atingida).",
                            fg = colors.ok,
                            bg = colors.okSoft,
                        )
                        GradeSituation.EM_CURSO -> SimulationBanner(
                            headline = "Precisa ${formatScorePtBr(simResult.neededForDirect ?: 0.0)} por avaliação",
                            detail = "Média atual com ${validScores.size} nota(s): ${formatScorePtBr(simResult.currentAverage)}.",
                            fg = colors.accent,
                            bg = colors.accentSoft,
                        )
                        GradeSituation.FINAL -> SimulationBanner(
                            headline = "Avaliação Final · precisa ${formatScorePtBr(simResult.neededForFinal ?: 4.0)} na AF",
                            detail = "Média ${formatScorePtBr(simResult.currentAverage)} → regra UFC: (média + AF) / 2 ≥ 5,0 com AF ≥ 4,0.",
                            fg = colors.warn,
                            bg = colors.warnSoft,
                        )
                        GradeSituation.REPROVADO -> SimulationBanner(
                            headline = "Abaixo do piso para AF (4,0)",
                            detail = "Média simulada: ${formatScorePtBr(simResult.currentAverage)}.",
                            fg = colors.danger,
                            bg = colors.dangerSoft,
                        )
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = banner.bg,
                        border = BorderStroke(1.dp, banner.fg.copy(alpha = 0.4f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = banner.headline,
                                style = MaterialTheme.typography.titleMedium,
                                color = banner.fg,
                            )
                            Text(
                                text = banner.detail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }

                InstrumentoSecondaryButton(
                    text = "Restaurar notas do SIGAA",
                    onClick = {
                        totalEvaluations = initialCount
                        simulatedInputs.clear()
                        for (i in 0 until initialCount) {
                            simulatedInputs.add(officialItems.getOrNull(i)?.score?.let { formatNumberInput(it) }.orEmpty())
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun CourseParticipantsTab(
    course: CourseSnapshot,
    modifier: Modifier = Modifier,
) {
    val colors = InstrumentoThemeTokens.colors
    var query by remember(course.courseKey) { mutableStateOf("") }
    val report = remember(course.participants) { course.participants?.toReport() }
    val filtered = remember(report, query) {
        report?.search(query).orEmpty()
    }

    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Buscar por nome, matrícula ou curso...", color = colors.textMuted) },
            leadingIcon = {
                Icon(
                    imageVector = InstrumentoIcons.Search,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(18.dp),
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(
                            imageVector = InstrumentoIcons.Close,
                            contentDescription = "Limpar busca",
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.borderStrong,
                focusedTextColor = colors.text,
                unfocusedTextColor = colors.text,
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (report == null) {
                item {
                    InstrumentoCard {
                        Text(
                            text = "Lista de participantes não carregada",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text,
                        )
                        Text(
                            text = "Sincronize a turma para baixar docentes, monitores e colegas.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    }
                }
            } else {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill("Docentes: ${report.teachers.size}", colors.accent, colors.accentSoft)
                        if (report.assistants.isNotEmpty()) {
                            StatusPill("Monitores: ${report.assistants.size}", colors.routeText, colors.routeSoft)
                        }
                        StatusPill("Discentes: ${report.students.size}", colors.textSecondary, colors.surfaceMuted)
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        InstrumentoCard {
                            Text(
                                text = "Nenhum participante encontrado para \"$query\"",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                        }
                    }
                } else {
                    items(filtered) { participant ->
                        ParticipantCard(participant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ParticipantCard(participant: SigaaParticipant) {
    val colors = InstrumentoThemeTokens.colors
    val (roleLabel, fg, bg) = when (participant.role) {
        ParticipantRole.TEACHER -> Triple("DOCENTE", colors.accent, colors.accentSoft)
        ParticipantRole.ASSISTANT -> Triple("MONITOR", colors.routeText, colors.routeSoft)
        ParticipantRole.STUDENT -> Triple("DISCENTE", colors.textMuted, colors.surfaceMuted)
    }

    InstrumentoCard(contentPadding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = participant.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.text,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.size(8.dp))
            StatusPill(roleLabel, fg, bg)
        }
        val details = listOfNotNull(
            participant.registration?.let { "ID: $it" },
            participant.course,
            participant.email,
        ).joinToString(" · ")
        if (details.isNotBlank()) {
            Text(
                text = details,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    sub: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val colors = InstrumentoThemeTokens.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = colors.surfaceMuted,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = color,
                maxLines = 1,
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class SimulationBanner(
    val headline: String,
    val detail: String,
    val fg: androidx.compose.ui.graphics.Color,
    val bg: androidx.compose.ui.graphics.Color,
)

private fun formatNumberInput(value: Double): String =
    if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        formatScorePtBr(value)
    }
