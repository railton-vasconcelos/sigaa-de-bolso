package dev.facilita.sigaadebolso.data.sigaa.parsers

import dev.facilita.sigaadebolso.data.sigaa.CourseMaterialType
import dev.facilita.sigaadebolso.data.sigaa.SigaaCourseInfo
import dev.facilita.sigaadebolso.data.sigaa.SigaaCourseMaterial
import dev.facilita.sigaadebolso.data.sigaa.SigaaCourseNews
import dev.facilita.sigaadebolso.data.sigaa.SigaaCourseTopic
import dev.facilita.sigaadebolso.data.sigaa.SigaaHtmlUtils
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Parser da Turma Virtual do SIGAA/UFC (ementa, objetivos, notícias, tópicos e materiais/arquivos).
 */
object CourseInfoParser {
    private val COURSE_HEADER_REGEX = Regex("^([A-Z]{2,5}\\d{3,5})\\s*[-–—]\\s*(.+)$")
    private val DATE_REGEX = Regex("(\\d{2}/\\d{2}/\\d{4})")

    fun parse(html: String): SigaaCourseInfo {
        val doc = Jsoup.parse(html)
        val (code, name) = parseHeader(doc)
        val syllabus = extractLabeledSection(doc, listOf("ementa"))
        val objectives = extractLabeledSection(doc, listOf("objetivos", "objetivo"))
        val news = extractNews(doc)
        val topics = extractTopics(doc)

        return SigaaCourseInfo(
            code = code,
            name = name,
            syllabus = syllabus,
            objectives = objectives,
            news = news,
            topics = topics,
        )
    }

    private fun parseHeader(doc: Document): Pair<String?, String?> {
        val rawHeader = listOf(
            doc.selectFirst("#nomeTurma")?.text(),
            doc.selectFirst("#linkNomeTurma")?.text(),
            doc.selectFirst(".titulo-turma, #cabecalho-turma h2, #cabecalho-turma h3")?.text(),
            doc.selectFirst("h2")?.text(),
        ).firstNotNullOfOrNull { text ->
            SigaaHtmlUtils.cleanText(text).takeIf { it.isNotBlank() }
        } ?: return null to null

        val match = COURSE_HEADER_REGEX.find(rawHeader)
        return if (match != null) {
            val cleanedName = SigaaHtmlUtils.cleanText(match.groupValues[2])
                .replace(Regex("\\s*\\(\\d{4}\\.[12]\\s*[-–]\\s*T\\.?[A-Z0-9]+\\)\\s*$", RegexOption.IGNORE_CASE), "")
                .trim()
            match.groupValues[1].uppercase() to cleanedName
        } else {
            null to rawHeader
        }
    }

    private fun extractLabeledSection(doc: Document, labels: List<String>): String? {
        for (row in doc.select("tr")) {
            val th = row.selectFirst("th") ?: continue
            val thNorm = SigaaHtmlUtils.normalizeText(th.text()).trimEnd(':')
            if (labels.any { thNorm == it || thNorm.startsWith("$it ") }) {
                val td = row.selectFirst("td") ?: continue
                val text = SigaaHtmlUtils.cleanText(td.text())
                if (text.isNotBlank()) return text
            }
        }
        // Fallback em blocos div/section com data-section ou class matching
        for (label in labels) {
            val el = doc.selectFirst("#$label, .$label, [data-section=$label]")
            val text = el?.let { SigaaHtmlUtils.cleanText(it.text()) }
            if (!text.isNullOrBlank()) return text
        }
        return null
    }

    private fun extractNews(doc: Document): List<SigaaCourseNews> {
        val result = mutableListOf<SigaaCourseNews>()
        val newsElements = doc.select("#noticias .noticia, .noticias .noticia, div.noticia")
        for (el in newsElements) {
            val title = el.selectFirst("h4, h3, strong, .titulo-noticia")
                ?.let { SigaaHtmlUtils.cleanText(it.text()) }
                .orEmpty()
                .ifBlank { SigaaHtmlUtils.cleanText(el.text()).take(80) }
            if (title.isBlank()) continue

            val dateText = el.selectFirst(".data, .data-noticia, small")
                ?.let { SigaaHtmlUtils.cleanText(it.text()) }
                ?.let { DATE_REGEX.find(it)?.groupValues?.get(1) ?: it }
                ?: DATE_REGEX.find(el.text())?.groupValues?.get(1)

            val body = el.selectFirst(".texto, .conteudo-noticia, p")
                ?.let { SigaaHtmlUtils.cleanText(it.text()) }
                ?.takeIf { it.isNotBlank() && it != title }

            result.add(SigaaCourseNews(title = title, date = dateText, body = body))
        }
        return result
    }

    private fun extractTopics(doc: Document): List<SigaaCourseTopic> {
        val topics = mutableListOf<SigaaCourseTopic>()
        val topicElements = doc.select(".topico-aula")
        for (topicEl in topicElements) {
            val titleRaw = topicEl.selectFirst(".titulo, h3, h4")
                ?.let { SigaaHtmlUtils.cleanText(it.text()) }
                .orEmpty()
            if (titleRaw.isBlank()) continue

            val period = topicEl.selectFirst(".periodo, .datas, small")
                ?.let { SigaaHtmlUtils.cleanText(it.text()) }
                ?.takeIf { it.isNotBlank() }
                ?: Regex("\\(\\d{2}/\\d{2}/\\d{4}\\s*[-–a]\\s*\\d{2}/\\d{2}/\\d{4}\\)")
                    .find(titleRaw)?.value

            val cleanTitle = period?.let { titleRaw.replace(it, "").trim() }?.ifBlank { titleRaw } ?: titleRaw
            val description = topicEl.selectFirst(".descricao-topico, .conteudo-topico p, .texto")
                ?.let { SigaaHtmlUtils.cleanText(it.text()) }
                ?.takeIf { it.isNotBlank() }

            val materials = extractMaterialsFromTopic(topicEl, cleanTitle)
            topics.add(
                SigaaCourseTopic(
                    title = cleanTitle,
                    period = period,
                    description = description,
                    materials = materials,
                ),
            )
        }
        return topics
    }

    private fun extractMaterialsFromTopic(topicEl: Element, topicTitle: String): List<SigaaCourseMaterial> {
        val materials = mutableListOf<SigaaCourseMaterial>()
        val links = topicEl.select(".conteudo .item a, .materiais a, ul.arquivos a, .item a, a[onclick*=jsfcljs], a[href]")
        val seenKeys = mutableSetOf<String>()

        for (link in links) {
            val title = SigaaHtmlUtils.cleanText(link.text())
            if (title.isBlank()) continue
            val href = link.attr("href").trim()
                .takeIf { it.isNotEmpty() && it != "#" && !it.startsWith("javascript:", ignoreCase = true) }
            val onclick = link.attr("onclick")
            val jsfParams = SigaaHtmlUtils.extractJsfCljsParams(onclick)
            if (href == null && jsfParams.isEmpty()) continue

            val dedupKey = "$title|${href.orEmpty()}|${jsfParams.hashCode()}"
            if (!seenKeys.add(dedupKey)) continue

            val parentForm = link.closest("form")
            val (formAction, hiddenFields) = parentForm?.let {
                SigaaHtmlUtils.extractFormActionAndHiddenFields(it)
            } ?: (null to emptyMap())

            val mergedParams = linkedMapOf<String, String>().apply {
                if (jsfParams.isNotEmpty()) {
                    putAll(hiddenFields)
                    putAll(jsfParams)
                }
            }

            val contextText = SigaaHtmlUtils.normalizeText(
                listOfNotNull(
                    link.parent()?.text(),
                    link.attr("id"),
                    link.attr("onclick"),
                    link.attr("class"),
                    link.selectFirst("img")?.attr("src"),
                ).joinToString(" "),
            )
            val date = DATE_REGEX.find(link.parent()?.text().orEmpty())?.groupValues?.get(1)
            val type = classifyMaterialType(contextText, href, title)

            materials.add(
                SigaaCourseMaterial(
                    title = title,
                    topicTitle = topicTitle,
                    type = type,
                    date = date,
                    url = href,
                    formAction = formAction,
                    downloadParams = mergedParams,
                ),
            )
        }
        return materials
    }

    private fun classifyMaterialType(
        normalizedContext: String,
        href: String?,
        title: String,
    ): CourseMaterialType {
        val normTitle = SigaaHtmlUtils.normalizeText(title)
        return when {
            normalizedContext.contains("tarefa") || normTitle.contains("tarefa") || normTitle.contains("entrega") ->
                CourseMaterialType.ASSIGNMENT
            normalizedContext.contains("questionario") || normTitle.contains("questionario") ->
                CourseMaterialType.QUIZ
            normalizedContext.contains("arquivo") ||
                normalizedContext.contains("materialarquivo") ||
                normalizedContext.contains("porta_arquivos") ||
                normalizedContext.contains("download") ||
                normalizedContext.contains("pdf") ||
                normalizedContext.contains("doc.png") ||
                normalizedContext.contains("ppt.png") ||
                href?.contains("verArquivo", ignoreCase = true) == true ||
                Regex("\\.(pdf|docx?|pptx?|xlsx?|zip)$", RegexOption.IGNORE_CASE).containsMatchIn(title) ->
                CourseMaterialType.FILE
            href != null && (href.startsWith("http://") || href.startsWith("https://")) ->
                CourseMaterialType.LINK
            else -> CourseMaterialType.OTHER
        }
    }
}
