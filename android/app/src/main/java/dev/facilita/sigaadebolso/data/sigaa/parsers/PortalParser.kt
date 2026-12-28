package dev.facilita.sigaadebolso.data.sigaa.parsers

import dev.facilita.sigaadebolso.data.sigaa.SigaaBond
import dev.facilita.sigaadebolso.data.sigaa.SigaaCourseSummary
import dev.facilita.sigaadebolso.data.sigaa.SigaaHtmlUtils
import dev.facilita.sigaadebolso.data.sigaa.SigaaPortalData
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Parser do Portal do Discente (turmas matriculadas, semestre, horários, locais/blocos)
 * e da seleção de múltiplos vínculos (vinculos.jsf).
 */
object PortalParser {
    private val SEMESTER_REGEX = Regex("\\b(20\\d{2}\\.[12])\\b")
    private val COURSE_CODE_NAME_REGEX = Regex("^([A-Z]{2,5}\\d{3,5})\\s*[-–—]\\s*(.+)$")
    private val SECTION_REGEX = Regex("(?:Turma\\s*[:\\-]?\\s*|\\bT\\.\\s*)([A-Z0-9]{1,6})\\b", RegexOption.IGNORE_CASE)
    private val ID_TURMA_REGEX = Regex("idTurma['\"]?\\s*[:=]\\s*['\"]?(\\d+)")
    private val REGISTRATION_REGEX = Regex("\\b(\\d{6,10})\\b")

    fun parse(html: String): SigaaPortalData {
        val doc = Jsoup.parse(html)
        val viewState = SigaaHtmlUtils.extractViewState(doc)
        val semester = extractSemester(doc)
        val courses = extractCourses(doc, semester)
        return SigaaPortalData(
            semester = semester,
            courses = courses,
            viewState = viewState,
        )
    }

    fun parseBonds(html: String): List<SigaaBond> {
        val doc = Jsoup.parse(html)
        val bonds = mutableListOf<SigaaBond>()

        val rows = doc.select("table.listagem tbody tr, table.listagem tr")
        for (row in rows) {
            val link = row.selectFirst("a") ?: continue
            val cells = row.select("td")
            val rawRowText = SigaaHtmlUtils.cleanText(row.text())
            val label = SigaaHtmlUtils.cleanText(link.text()).ifBlank { rawRowText }
            if (label.isBlank()) continue

            val registration = REGISTRATION_REGEX.find(rawRowText)?.groupValues?.get(1)
            val unit = cells
                .map { SigaaHtmlUtils.cleanText(it.text()) }
                .firstOrNull { text ->
                    text.isNotBlank() &&
                        text != label &&
                        text != registration &&
                        !text.contains("Ativo", ignoreCase = true) &&
                        !text.equals("Selecionar", ignoreCase = true)
                }

            val onclick = link.attr("onclick")
            val jsfParams = SigaaHtmlUtils.extractJsfCljsParams(onclick)
            val parentForm = link.closest("form")
            val (formAction, hiddenFields) = parentForm?.let {
                SigaaHtmlUtils.extractFormActionAndHiddenFields(it)
            } ?: (null to emptyMap())

            val mergedParams = linkedMapOf<String, String>()
            if (jsfParams.isNotEmpty()) {
                mergedParams.putAll(hiddenFields)
                mergedParams.putAll(jsfParams)
            }

            val href = link.attr("href")
                .trim()
                .takeIf { it.isNotEmpty() && it != "#" && !it.startsWith("javascript:", ignoreCase = true) }

            bonds.add(
                SigaaBond(
                    index = bonds.size,
                    label = label,
                    registration = registration,
                    unit = unit,
                    href = href,
                    formAction = formAction,
                    formParams = mergedParams,
                ),
            )
        }

        if (bonds.isEmpty()) {
            // Fallback: links diretos em formulários fora de table.listagem
            val fallbackLinks = doc.select("form[action*=vinculo] a, a[onclick*=vinculo]")
            for (link in fallbackLinks) {
                val label = SigaaHtmlUtils.cleanText(link.text())
                if (label.isBlank()) continue
                val parentForm = link.closest("form")
                val (formAction, hiddenFields) = parentForm?.let {
                    SigaaHtmlUtils.extractFormActionAndHiddenFields(it)
                } ?: (null to emptyMap())
                val jsfParams = SigaaHtmlUtils.extractJsfCljsParams(link.attr("onclick"))
                val merged = linkedMapOf<String, String>().apply {
                    putAll(hiddenFields)
                    putAll(jsfParams)
                }
                val href = link.attr("href")
                    .trim()
                    .takeIf { it.isNotEmpty() && it != "#" && !it.startsWith("javascript:", ignoreCase = true) }

                bonds.add(
                    SigaaBond(
                        index = bonds.size,
                        label = label,
                        registration = REGISTRATION_REGEX.find(label)?.groupValues?.get(1),
                        href = href,
                        formAction = formAction,
                        formParams = merged,
                    ),
                )
            }
        }

        return bonds
    }

    private fun extractSemester(doc: Document): String? {
        val candidates = listOf(
            doc.selectFirst("#info-usuario .periodo .negrito")?.text(),
            doc.selectFirst("#info-usuario .periodo")?.text(),
            doc.selectFirst(".periodo-atual")?.text(),
            doc.selectFirst("#turmas-portal caption, #turmas-portal h4, #turmas-portal h3")?.text(),
            doc.selectFirst("#info-usuario")?.text(),
            doc.body()?.text(),
        )
        for (text in candidates) {
            if (text.isNullOrBlank()) continue
            val match = SEMESTER_REGEX.find(text)
            if (match != null) return match.groupValues[1]
        }
        return null
    }

    private fun extractCourses(doc: Document, semester: String?): List<SigaaCourseSummary> {
        val portalContainers = doc.select("#turmas-portal")
        // Quando há #turmas-portal na página (mesmo vazio com <p class="vazio">), não cair em #participantes (Comunidades Virtuais).
        val rows = if (portalContainers.isNotEmpty()) {
            portalContainers.select("table tr")
        } else {
            doc.select("table tr")
        }
        val courses = mutableListOf<SigaaCourseSummary>()

        for (row in rows) {
            val descCell = row.selectFirst("td.descricao") ?: continue
            val rawDesc = SigaaHtmlUtils.cleanText(descCell.text())
            if (rawDesc.isBlank()) continue

            val (code, name) = splitCodeAndName(rawDesc) ?: continue
            val infoCells = row.select("td.info")
            val location = infoCells.getOrNull(0)?.let { SigaaHtmlUtils.cleanText(it.text()) }
                ?.takeIf { it.isNotBlank() && !it.equals("--", ignoreCase = true) }
            val scheduleRaw = infoCells.getOrNull(1)?.let { SigaaHtmlUtils.cleanText(it.text()) }
                ?.takeIf { it.isNotBlank() && !it.equals("--", ignoreCase = true) }
                ?: row.selectFirst("td.horario")?.let { SigaaHtmlUtils.cleanText(it.text()) }
                    ?.takeIf { it.isNotBlank() }

            val fallbackScheduleText = scheduleRaw ?: SigaaHtmlUtils.cleanText(row.text())
            val slots = SigaaHtmlUtils.parseScheduleSlots(fallbackScheduleText)
            val resolvedLocation = location ?: extractFallbackLocation(row)
            val blockNumber = SigaaHtmlUtils.extractBlockNumber(resolvedLocation)

            val section = SECTION_REGEX.find(rawDesc)?.groupValues?.get(1)?.uppercase()
                ?: row.selectFirst("td.turma")?.let { SigaaHtmlUtils.cleanText(it.text()) }?.takeIf { it.isNotBlank() }

            val actionLink = descCell.selectFirst("a") ?: row.selectFirst("a[onclick]")
            val onclick = actionLink?.attr("onclick").orEmpty()
            val jsfParams = SigaaHtmlUtils.extractJsfCljsParams(onclick)
            val form = actionLink?.closest("form") ?: descCell.selectFirst("form")
            val (formAction, hiddenFields) = form?.let {
                SigaaHtmlUtils.extractFormActionAndHiddenFields(it)
            } ?: (null to emptyMap())

            val mergedParams = linkedMapOf<String, String>().apply {
                putAll(hiddenFields)
                putAll(jsfParams)
            }

            val idTurma = mergedParams["idTurma"]
                ?: form?.selectFirst("input[name=idTurma]")?.attr("value")?.takeIf { it.isNotBlank() }
                ?: ID_TURMA_REGEX.find(onclick)?.groupValues?.get(1)
                ?: actionLink?.attr("href")?.let { ID_TURMA_REGEX.find(it)?.groupValues?.get(1) }

            courses.add(
                SigaaCourseSummary(
                    idTurma = idTurma,
                    code = code,
                    name = name,
                    section = section,
                    scheduleRaw = scheduleRaw,
                    slots = slots,
                    location = resolvedLocation,
                    blockNumber = blockNumber,
                    semester = semester,
                    formAction = formAction,
                    formParams = mergedParams,
                ),
            )
        }

        return courses
    }

    private fun splitCodeAndName(raw: String): Pair<String, String>? {
        val cleaned = raw
            .replace(Regex("\\(\\d{4}\\.[12]\\s*-\\s*T\\.?\\w+\\)", RegexOption.IGNORE_CASE), "")
            .trim()
        val match = COURSE_CODE_NAME_REGEX.find(cleaned) ?: return null
        val code = match.groupValues[1].uppercase()
        val name = SigaaHtmlUtils.cleanText(match.groupValues[2])
            .replace(Regex("\\s*[-–—]?\\s*Turma\\s*[:\\-]?\\s*[A-Z0-9]{1,6}$", RegexOption.IGNORE_CASE), "")
            .trim()
        return if (name.isNotBlank()) code to name else null
    }

    private fun extractFallbackLocation(row: Element): String? {
        val localCell = row.selectFirst("td.local") ?: return null
        return SigaaHtmlUtils.cleanText(localCell.text()).takeIf { it.isNotBlank() }
    }
}
