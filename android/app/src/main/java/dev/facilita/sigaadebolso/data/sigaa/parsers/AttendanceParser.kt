package dev.facilita.sigaadebolso.data.sigaa.parsers

import dev.facilita.sigaadebolso.data.sigaa.AttendanceStatus
import dev.facilita.sigaadebolso.data.sigaa.SigaaAttendanceEntry
import dev.facilita.sigaadebolso.data.sigaa.SigaaAttendanceReport
import dev.facilita.sigaadebolso.data.sigaa.SigaaHtmlUtils
import dev.facilita.sigaadebolso.domain.rules.UfcRules
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/**
 * Parser do relatório de frequência/faltas da Turma Virtual do SIGAA/UFC.
 * Quando carga horária e horas por encontro são encontradas (ou informadas via fallback),
 * já calcula a folga em horas e em dias/encontros usando UfcRules.
 */
object AttendanceParser {
    private val WORKLOAD_REGEX = Regex(
        "(?:carga\\s+hor[aá]ria|ch\\s+total|total\\s+de\\s+aulas)\\s*:?\\s*(\\d+(?:[.,]\\d+)?)\\s*h?",
        RegexOption.IGNORE_CASE,
    )
    private val HOURS_PER_MEETING_REGEX = Regex(
        "(?:horas\\s*(?:/|por)\\s*(?:encontro|aula)|dura[çc][ãa]o\\s+da\\s+aula)\\s*:?\\s*(\\d+(?:[.,]\\d+)?)\\s*h?",
        RegexOption.IGNORE_CASE,
    )
    private val MAX_ABSENCES_REGEX = Regex(
        "(?:m[aá]ximo\\s+de\\s+faltas(?:\\s+permitid[oa]s?)?|limite\\s+de\\s+faltas)\\s*:?\\s*(\\d+(?:[.,]\\d+)?)\\s*h?",
        RegexOption.IGNORE_CASE,
    )
    private val TOTAL_ABSENCES_REGEX = Regex(
        "total\\s+de\\s+faltas\\s*:?\\s*(\\d+(?:[.,]\\d+)?)",
        RegexOption.IGNORE_CASE,
    )
    private val INTEGER_REGEX = Regex("(\\d+)")

    fun parse(
        html: String,
        fallbackWorkloadHours: Double? = null,
        fallbackHoursPerMeeting: Double? = null,
    ): SigaaAttendanceReport {
        val doc = Jsoup.parse(html)
        val fullText = SigaaHtmlUtils.cleanText(doc.body()?.text().orEmpty())

        val workloadHours = WORKLOAD_REGEX.find(fullText)
            ?.groupValues?.get(1)
            ?.let(SigaaHtmlUtils::parseBrazilianDouble)
            ?: fallbackWorkloadHours

        val hoursPerMeeting = HOURS_PER_MEETING_REGEX.find(fullText)
            ?.groupValues?.get(1)
            ?.let(SigaaHtmlUtils::parseBrazilianDouble)
            ?: fallbackHoursPerMeeting

        val explicitMaxAbsences = MAX_ABSENCES_REGEX.find(fullText)
            ?.groupValues?.get(1)
            ?.let(SigaaHtmlUtils::parseBrazilianDouble)

        val entries = extractEntries(doc)
        val totalFromEntries = entries.sumOf { it.absencesCount }.toDouble()
        val totalFromSummary = TOTAL_ABSENCES_REGEX.find(fullText)
            ?.groupValues?.get(1)
            ?.let(SigaaHtmlUtils::parseBrazilianDouble)

        val totalAbsencesHours = totalFromSummary ?: totalFromEntries

        val resolvedWorkloadHours = workloadHours ?: explicitMaxAbsences?.takeIf { it > 0 }?.let { it * 4.0 }
        val resolvedHoursPerMeeting = hoursPerMeeting ?: entries
            .map { it.absencesCount }
            .filter { it > 0 }
            .minOrNull()
            ?.toDouble()

        val allowance = if (
            resolvedWorkloadHours != null && resolvedWorkloadHours > 0 &&
            resolvedHoursPerMeeting != null && resolvedHoursPerMeeting > 0
        ) {
            UfcRules.calculateAttendanceAllowance(
                workloadHours = resolvedWorkloadHours,
                hoursPerMeeting = resolvedHoursPerMeeting,
                currentAbsencesHours = totalAbsencesHours,
            )
        } else {
            null
        }

        val maxAbsencesHours = explicitMaxAbsences ?: allowance?.maxAbsencesHours

        return SigaaAttendanceReport(
            workloadHours = resolvedWorkloadHours,
            hoursPerMeeting = resolvedHoursPerMeeting,
            totalAbsencesHours = totalAbsencesHours,
            maxAbsencesHours = maxAbsencesHours,
            entries = entries,
            allowance = allowance,
        )
    }

    private fun extractEntries(doc: Document): List<SigaaAttendanceEntry> {
        val table = doc.selectFirst("#faltas table, table.listing, table.tabelaRelatorio, table.listagem")
            ?: return emptyList()

        val headerCells = table.selectFirst("thead tr, tr")?.select("th, td")
            ?.map { SigaaHtmlUtils.normalizeText(it.text()) }
            .orEmpty()

        val dateCol = headerCells.indexOfFirst { it.contains("data") }.takeIf { it >= 0 } ?: 0
        val statusCol = headerCells.indexOfFirst { it.contains("situacao") || it.contains("status") || it.contains("presenca") }
        val absencesCol = headerCells.indexOfFirst { it.contains("falta") }

        val entries = mutableListOf<SigaaAttendanceEntry>()
        val rows = table.select("tbody tr").ifEmpty { table.select("tr").drop(1) }

        for (row in rows) {
            val cells = row.select("td")
            if (cells.isEmpty()) continue

            val dateRaw = cells.getOrNull(dateCol)?.let { SigaaHtmlUtils.cleanText(it.text()) }.orEmpty()
            val parsedDate = SigaaHtmlUtils.parseBrazilianDate(dateRaw)
            if (parsedDate == null) continue

            val statusRaw = statusCol.takeIf { it >= 0 }
                ?.let { cells.getOrNull(it)?.text() }
                ?.let(SigaaHtmlUtils::normalizeText)
                .orEmpty()

            val absencesRaw = if (absencesCol >= 0) {
                cells.getOrNull(absencesCol)?.text()?.let(SigaaHtmlUtils::cleanText).orEmpty()
            } else {
                // Layout real de 2 colunas do si3.ufc.br: Data | Situação (ex.: "2 Falta(s)").
                statusRaw
            }

            val parsedAbsences = INTEGER_REGEX.find(absencesRaw)?.groupValues?.get(1)?.toIntOrNull()
            val status = resolveStatus(statusRaw, parsedAbsences)
            val absencesCount = parsedAbsences ?: if (status == AttendanceStatus.ABSENT) 1 else 0

            entries.add(
                SigaaAttendanceEntry(
                    date = parsedDate,
                    dateRaw = dateRaw,
                    status = status,
                    absencesCount = absencesCount,
                ),
            )
        }

        return entries
    }

    private fun resolveStatus(normalizedStatus: String, parsedAbsences: Int?): AttendanceStatus = when {
        normalizedStatus.contains("justific") || normalizedStatus == "j" -> AttendanceStatus.JUSTIFIED
        normalizedStatus.contains("present") || normalizedStatus == "p" -> AttendanceStatus.PRESENT
        normalizedStatus.contains("falta") || normalizedStatus.contains("ausent") || normalizedStatus == "f" ->
            AttendanceStatus.ABSENT
        parsedAbsences != null && parsedAbsences > 0 -> AttendanceStatus.ABSENT
        parsedAbsences == 0 -> AttendanceStatus.PRESENT
        else -> AttendanceStatus.UNKNOWN
    }
}
