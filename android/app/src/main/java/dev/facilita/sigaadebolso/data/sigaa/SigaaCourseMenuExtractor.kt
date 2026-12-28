package dev.facilita.sigaadebolso.data.sigaa

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

data class SigaaMenuAction(
    val formAction: String? = null,
    val formParams: Map<String, String> = emptyMap(),
    val href: String? = null,
) {
    val isValid: Boolean
        get() = formParams.isNotEmpty() || !href.isNullOrBlank()
}

data class SigaaCourseMenuActions(
    val attendance: SigaaMenuAction? = null,
    val grades: SigaaMenuAction? = null,
    val participants: SigaaMenuAction? = null,
)

/**
 * Extrai as ações JSF/links do menu lateral da Turma Virtual do SIGAA/UFC
 * (Mapa de Freqüências, Ver Notas e Participantes).
 */
object SigaaCourseMenuExtractor {
    private const val DEFAULT_AVA_ACTION = "ava/index.jsf"

    fun extract(courseHtml: String): SigaaCourseMenuActions {
        val doc = Jsoup.parse(courseHtml)
        val candidates = doc.select("a, input[type=submit], button")

        var attendance: SigaaMenuAction? = null
        var grades: SigaaMenuAction? = null
        var participants: SigaaMenuAction? = null

        for (el in candidates) {
            val rawLabel = listOf(
                el.text(),
                el.attr("value"),
                el.attr("title"),
                el.attr("id"),
            ).joinToString(" ")
            val norm = SigaaHtmlUtils.normalizeText(rawLabel)
            val normOnClick = SigaaHtmlUtils.normalizeText(el.attr("onclick"))

            if (attendance == null && isAttendanceLink(norm, normOnClick)) {
                val action = toMenuAction(el)
                if (action.isValid) attendance = action
            }
            if (grades == null && isGradesLink(norm, normOnClick)) {
                val action = toMenuAction(el)
                if (action.isValid) grades = action
            }
            if (participants == null && isParticipantsLink(norm, normOnClick)) {
                val action = toMenuAction(el)
                if (action.isValid) participants = action
            }
        }

        return SigaaCourseMenuActions(
            attendance = attendance,
            grades = grades,
            participants = participants,
        )
    }

    private fun isAttendanceLink(normLabel: String, normOnClick: String): Boolean {
        val combined = "$normLabel $normOnClick"
        return combined.contains("mapa de frequencia") ||
            combined.contains("frequencia") ||
            combined.contains("minhas faltas") ||
            combined.contains("faltas")
    }

    private fun isGradesLink(normLabel: String, normOnClick: String): Boolean {
        val combined = "$normLabel $normOnClick"
        if (combined.contains("cadastrar nota") || combined.contains("avaliacao institucional")) {
            return false
        }
        return combined.contains("ver notas") ||
            combined.contains("relatorio de notas") ||
            combined.contains("exibirnotas") ||
            normLabel.trim() == "notas"
    }

    private fun isParticipantsLink(normLabel: String, normOnClick: String): Boolean {
        val combined = "$normLabel $normOnClick"
        return combined.contains("participantes")
    }

    private fun toMenuAction(el: Element): SigaaMenuAction {
        val onclick = el.attr("onclick")
        val jsfParams = SigaaHtmlUtils.extractJsfCljsParams(onclick)
        val href = el.attr("href")
            .trim()
            .takeIf { it.isNotEmpty() && it != "#" && !it.startsWith("javascript:", ignoreCase = true) }

        val parentForm = el.closest("form")
        val (formAction, hiddenFields) = parentForm?.let {
            SigaaHtmlUtils.extractFormActionAndHiddenFields(it)
        } ?: (null to emptyMap())

        val mergedParams = linkedMapOf<String, String>()
        if (jsfParams.isNotEmpty()) {
            mergedParams.putAll(hiddenFields)
            mergedParams.putAll(jsfParams)
        } else if (el.tagName().equals("input", ignoreCase = true) || el.tagName().equals("button", ignoreCase = true)) {
            val name = el.attr("name").trim()
            if (name.isNotEmpty()) {
                mergedParams.putAll(hiddenFields)
                mergedParams[name] = el.attr("value").ifBlank { name }
            }
        }

        return SigaaMenuAction(
            formAction = formAction ?: if (mergedParams.isNotEmpty()) DEFAULT_AVA_ACTION else null,
            formParams = mergedParams,
            href = href,
        )
    }
}
