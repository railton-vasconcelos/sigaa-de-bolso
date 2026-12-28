package dev.facilita.sigaadebolso.data.sigaa.parsers

import dev.facilita.sigaadebolso.data.sigaa.SigaaGradeItem
import dev.facilita.sigaadebolso.data.sigaa.SigaaGradesReport
import dev.facilita.sigaadebolso.data.sigaa.SigaaHtmlUtils
import dev.facilita.sigaadebolso.domain.rules.UfcRules
import org.jsoup.Jsoup

/**
 * Parser da tabela "Ver Notas" (`table.tabelaRelatorio`) do SIGAA/UFC.
 * Suporta vírgula decimal BR, travessões (`--`) para notas não lançadas e colunas dinâmicas.
 */
object GradesParser {
    private val WEIGHT_REGEX = Regex("peso\\s*[:=]?\\s*(\\d+(?:[.,]\\d+)?)", RegexOption.IGNORE_CASE)
    private val INT_REGEX = Regex("(\\d+)")

    fun parse(
        html: String,
        totalEvaluationsOverride: Int? = null,
    ): SigaaGradesReport {
        val doc = Jsoup.parse(html)
        val table = doc.selectFirst("table.tabelaRelatorio")
            ?: doc.selectFirst("table.listagem")
            ?: return SigaaGradesReport()

        val genericCaptions = setOf("alunos matriculados", "notas", "notas da turma")
        val captionCandidate = table.selectFirst("caption")?.let { SigaaHtmlUtils.cleanText(it.text()) }
            ?.takeIf { it.isNotBlank() && SigaaHtmlUtils.normalizeText(it) !in genericCaptions }
        val courseName = captionCandidate
            ?: doc.selectFirst("#nomeTurma, h3, h2")?.let { SigaaHtmlUtils.cleanText(it.text()) }
                ?.takeIf { it.isNotBlank() }

        val headerRow = table.selectFirst("thead tr") ?: table.selectFirst("tr") ?: return SigaaGradesReport(courseName = courseName)
        val rawHeaders = headerRow.select("th, td").map { SigaaHtmlUtils.cleanText(it.text()) }
        val normHeaders = rawHeaders.map { SigaaHtmlUtils.normalizeText(it) }

        val dataRow = table.select("tbody tr").firstOrNull { row ->
            row.select("td").isNotEmpty()
        } ?: table.select("tr").drop(1).firstOrNull { row ->
            row.select("td").isNotEmpty()
        } ?: return SigaaGradesReport(courseName = courseName)

        val cells = dataRow.select("td").map { SigaaHtmlUtils.cleanText(it.text()) }
        val items = mutableListOf<SigaaGradeItem>()

        var reportedAverage: Double? = null
        var finalExamScore: Double? = null
        var finalAverage: Double? = null
        var absences: Int? = null
        var situation: String? = null

        for (index in rawHeaders.indices) {
            val rawHeader = rawHeaders[index]
            val normHeader = normHeaders[index]
            val cellValue = cells.getOrNull(index)

            when {
                isMetaColumn(normHeader) -> continue
                normHeader == "sit." || normHeader == "sit" || normHeader.contains("situacao") -> {
                    situation = cellValue?.takeIf { it.isNotBlank() && it != "--" && it != "-" }
                }
                normHeader == "resultado" -> {
                    val numericResult = SigaaHtmlUtils.parseBrazilianDouble(cellValue)
                    if (numericResult != null) {
                        reportedAverage = numericResult
                        if (finalExamScore != null) {
                            finalAverage = numericResult
                        }
                    } else {
                        situation = cellValue?.takeIf { it.isNotBlank() && it != "--" && it != "-" }
                    }
                }
                normHeader.contains("falta") -> {
                    absences = cellValue?.let { INT_REGEX.find(it)?.groupValues?.get(1)?.toIntOrNull() }
                }
                normHeader.contains("media final") || normHeader == "mf" -> {
                    finalAverage = SigaaHtmlUtils.parseBrazilianDouble(cellValue)
                }
                normHeader == "nota final" ||
                    normHeader == "af" ||
                    normHeader.contains("avaliacao final") ||
                    normHeader.contains("rec.") ||
                    normHeader.contains("recuperacao") ||
                    normHeader == "final" -> {
                    finalExamScore = SigaaHtmlUtils.parseBrazilianDouble(cellValue)
                }
                normHeader == "media" || normHeader.contains("media parcial") || normHeader.contains("nota parcial") -> {
                    reportedAverage = SigaaHtmlUtils.parseBrazilianDouble(cellValue)
                }
                isEvaluationColumn(normHeader) -> {
                    val weight = WEIGHT_REGEX.find(rawHeader)?.groupValues?.get(1)
                        ?.let(SigaaHtmlUtils::parseBrazilianDouble)
                    val score = SigaaHtmlUtils.parseBrazilianDouble(cellValue)
                    items.add(
                        SigaaGradeItem(
                            label = rawHeader,
                            weight = weight,
                            score = score,
                        ),
                    )
                }
            }
        }

        val effectiveTotalEvals = totalEvaluationsOverride ?: items.size
        val launchedScores = items.mapNotNull { it.score }
        val neededResult = if (effectiveTotalEvals > 0 && launchedScores.size <= effectiveTotalEvals) {
            UfcRules.calculateNeededGrade(
                currentGrades = launchedScores,
                totalEvaluations = effectiveTotalEvals,
            )
        } else {
            null
        }

        return SigaaGradesReport(
            courseName = courseName,
            items = items,
            reportedAverage = reportedAverage,
            finalExamScore = finalExamScore,
            finalAverage = finalAverage,
            absences = absences,
            situation = situation,
            neededResult = neededResult,
        )
    }

    private fun isMetaColumn(normHeader: String): Boolean =
        normHeader.contains("matricula") ||
            normHeader == "nome" ||
            normHeader.contains("discente") ||
            normHeader.contains("aluno") ||
            normHeader.contains("codigo") ||
            normHeader.contains("componente") ||
            normHeader.contains("disciplina") ||
            normHeader == "turma"

    private fun isEvaluationColumn(normHeader: String): Boolean {
        if (normHeader.isBlank()) return false
        return normHeader.startsWith("ap") ||
            normHeader.startsWith("unid") ||
            normHeader.startsWith("nota") ||
            normHeader.startsWith("av") ||
            normHeader.startsWith("prova") ||
            normHeader.startsWith("trabalho") ||
            normHeader.matches(Regex("n\\s*\\d+")) ||
            normHeader.matches(Regex("p\\s*\\d+"))
    }
}
