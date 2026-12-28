package dev.facilita.sigaadebolso.data.sigaa.parsers

import dev.facilita.sigaadebolso.data.sigaa.ParticipantRole
import dev.facilita.sigaadebolso.data.sigaa.SigaaHtmlUtils
import dev.facilita.sigaadebolso.data.sigaa.SigaaParticipant
import dev.facilita.sigaadebolso.data.sigaa.SigaaParticipantsReport
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * Parser da lista de Participantes da Turma Virtual do SIGAA/UFC
 * (Docentes, Monitores/Apoio e Discentes), suportando busca case/accent-insensitive via
 * SigaaParticipantsReport.search().
 */
object ParticipantsParser {
    private val REGISTRATION_REGEX = Regex("(?:matr[ií]cula|siape)\\s*:?\\s*([A-Za-z0-9\\-]+)", RegexOption.IGNORE_CASE)
    private val EMAIL_REGEX = Regex("e-?mail\\s*:?\\s*([^\\s,;]+@[^\\s,;]+)", RegexOption.IGNORE_CASE)
    private val USERNAME_REGEX = Regex("usu[aá]rio\\s*:?\\s*([A-Za-z0-9._\\-]+)", RegexOption.IGNORE_CASE)
    private val IMG_USERNAME_REGEX = Regex("usu[aá]rio\\s+([A-Za-z0-9._\\-]+)", RegexOption.IGNORE_CASE)
    private val COURSE_REGEX = Regex("curso\\s*:?\\s*([^|\\n\\r]+)", RegexOption.IGNORE_CASE)

    fun parse(html: String): SigaaParticipantsReport {
        val doc = Jsoup.parse(html)
        val teachers = mutableListOf<SigaaParticipant>()
        val assistants = mutableListOf<SigaaParticipant>()
        val students = mutableListOf<SigaaParticipant>()

        // Estratégia 1: tabelas com cabeçalho de seção (fieldset > legend, caption, thead, th)
        val tables = doc.select("table.participantes, table.listagem")
        if (tables.isNotEmpty()) {
            for (table in tables) {
                val legendText = table.closest("fieldset")?.selectFirst("legend")?.text().orEmpty()
                val headerSource = listOf(legendText, table.selectFirst("caption, thead")?.text().orEmpty())
                    .firstOrNull { it.isNotBlank() }
                    .orEmpty()
                val sectionRole = detectRoleFromHeader(headerSource)
                var currentRole = sectionRole ?: ParticipantRole.STUDENT

                for (row in table.select("tr")) {
                    val headerText = row.select("th").joinToString(" ") { it.text() }
                    if (headerText.isNotBlank()) {
                        detectRoleFromHeader(headerText)?.let { currentRole = it }
                        continue
                    }

                    val rowParticipants = parseParticipantsFromRow(row, currentRole)
                    for (participant in rowParticipants) {
                        addByRole(participant, teachers, assistants, students)
                    }
                }
            }
        }

        // Estratégia 2: blocos HTML alternativos (.docentes, .monitores, .discentes)
        if (teachers.isEmpty() && assistants.isEmpty() && students.isEmpty()) {
            parseSectionCards(doc.select(".docentes li, .docente"), ParticipantRole.TEACHER, teachers, assistants, students)
            parseSectionCards(doc.select(".monitores li, .monitor"), ParticipantRole.ASSISTANT, teachers, assistants, students)
            parseSectionCards(doc.select(".discentes li, .discente"), ParticipantRole.STUDENT, teachers, assistants, students)
        }

        return SigaaParticipantsReport(
            teachers = teachers,
            assistants = assistants,
            students = students,
        )
    }

    private fun detectRoleFromHeader(raw: String): ParticipantRole? {
        val norm = SigaaHtmlUtils.normalizeText(raw)
        return when {
            norm.contains("docente") || norm.contains("professor") -> ParticipantRole.TEACHER
            norm.contains("monitor") || norm.contains("apoio") || norm.contains("tutor") -> ParticipantRole.ASSISTANT
            norm.contains("discente") || norm.contains("aluno") || norm.contains("colega") -> ParticipantRole.STUDENT
            else -> null
        }
    }

    private fun parseParticipantsFromRow(row: Element, defaultRole: ParticipantRole): List<SigaaParticipant> {
        val cells = row.select("td")
        if (cells.isEmpty()) return emptyList()

        // Layout real do si3.ufc.br: até 2 participantes lado a lado na mesma <tr>.
        val infoCells = cells.filter { td ->
            val text = SigaaHtmlUtils.cleanText(td.text())
            if (text.isBlank()) return@filter false
            td.selectFirst("strong, b, .nome") != null ||
                text.contains("Matrícula:", ignoreCase = true) ||
                text.contains("Curso:", ignoreCase = true) ||
                text.contains("Departamento:", ignoreCase = true) ||
                text.contains("E-mail:", ignoreCase = true)
        }

        if (infoCells.isNotEmpty()) {
            return infoCells.mapNotNull { parseParticipantCell(it, defaultRole) }
        }

        return listOfNotNull(parseParticipantRow(row, defaultRole))
    }

    private fun parseParticipantCell(infoCell: Element, defaultRole: ParticipantRole): SigaaParticipant? {
        val nameEl = infoCell.selectFirst("strong, b, .nome")
        val nameCandidate = nameEl?.let { el ->
            SigaaHtmlUtils.cleanText(el.ownText())
                .ifBlank { SigaaHtmlUtils.cleanText(el.selectFirst("a")?.text()) }
                .ifBlank { SigaaHtmlUtils.cleanText(el.text()) }
        }?.takeIf { it.isNotBlank() }
            ?: SigaaHtmlUtils.cleanText(infoCell.ownText())
                .ifBlank { SigaaHtmlUtils.cleanText(infoCell.text()).lineSequence().firstOrNull().orEmpty() }

        val cleanName = stripInlineLabels(nameCandidate)
        if (cleanName.isBlank()) return null

        val combinedText = infoCell.html()
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .let { Jsoup.parse(it).text() }
        val lineText = SigaaHtmlUtils.cleanText(infoCell.text())

        val registration = REGISTRATION_REGEX.find(combinedText)?.groupValues?.get(1)
            ?: REGISTRATION_REGEX.find(lineText)?.groupValues?.get(1)
        val email = EMAIL_REGEX.find(combinedText)?.groupValues?.get(1)
            ?: infoCell.selectFirst("a[href^=mailto:]")?.attr("href")?.removePrefix("mailto:")?.trim()
                ?.takeIf { it.isNotBlank() }
        val username = infoCell.selectFirst("img[title*=Usuário], img[title*=Usuario]")
            ?.attr("title")
            ?.let { IMG_USERNAME_REGEX.find(it)?.groupValues?.get(1) }
            ?: USERNAME_REGEX.find(combinedText)?.groupValues?.get(1)
            ?: USERNAME_REGEX.find(lineText)?.groupValues?.get(1)
        val course = cleanCourseField(COURSE_REGEX.find(combinedText)?.groupValues?.get(1))

        return SigaaParticipant(
            name = cleanName,
            role = defaultRole,
            registration = registration,
            email = email,
            course = course,
            username = username,
        )
    }

    private fun cleanCourseField(raw: String?): String? =
        raw?.substringBefore("Departamento")
            ?.substringBefore("Formação")
            ?.substringBefore("Turma(s)")
            ?.substringBefore("Usuário")
            ?.substringBefore("Matrícula")
            ?.substringBefore("SIAPE")
            ?.substringBefore("E-mail")
            ?.let(SigaaHtmlUtils::cleanText)
            ?.takeIf { it.isNotBlank() }

    private fun parseParticipantRow(row: Element, defaultRole: ParticipantRole): SigaaParticipant? {
        val cells = row.select("td")
        if (cells.isEmpty()) return null

        // Ignora células apenas com foto/avatar
        val infoCell = cells.firstOrNull { td ->
            SigaaHtmlUtils.cleanText(td.text()).isNotBlank()
        } ?: return null

        val nameCandidate = infoCell.selectFirst("strong, b, .nome")?.let { SigaaHtmlUtils.cleanText(it.text()) }
            ?: cells.firstOrNull { it.hasClass("nome") }?.let { SigaaHtmlUtils.cleanText(it.text()) }
            ?: SigaaHtmlUtils.cleanText(infoCell.ownText())
                .ifBlank { SigaaHtmlUtils.cleanText(infoCell.text()).lineSequence().firstOrNull().orEmpty() }

        val cleanName = stripInlineLabels(nameCandidate)
        if (cleanName.isBlank()) return null

        val combinedText = cells.joinToString("\n") { cell ->
            cell.html()
                .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                .let { Jsoup.parse(it).text() }
        }
        val lineText = SigaaHtmlUtils.cleanText(row.text())

        val registration = REGISTRATION_REGEX.find(combinedText)?.groupValues?.get(1)
            ?: REGISTRATION_REGEX.find(lineText)?.groupValues?.get(1)
        val email = EMAIL_REGEX.find(combinedText)?.groupValues?.get(1)
            ?: row.selectFirst("a[href^=mailto:]")?.attr("href")?.removePrefix("mailto:")?.trim()
                ?.takeIf { it.isNotBlank() }
        val username = row.selectFirst("img[title*=Usuário], img[title*=Usuario]")
            ?.attr("title")
            ?.let { IMG_USERNAME_REGEX.find(it)?.groupValues?.get(1) }
            ?: USERNAME_REGEX.find(combinedText)?.groupValues?.get(1)
            ?: USERNAME_REGEX.find(lineText)?.groupValues?.get(1)
        val course = cleanCourseField(COURSE_REGEX.find(combinedText)?.groupValues?.get(1))

        return SigaaParticipant(
            name = cleanName,
            role = defaultRole,
            registration = registration,
            email = email,
            course = course,
            username = username,
        )
    }

    private fun parseSectionCards(
        elements: List<Element>,
        role: ParticipantRole,
        teachers: MutableList<SigaaParticipant>,
        assistants: MutableList<SigaaParticipant>,
        students: MutableList<SigaaParticipant>,
    ) {
        for (el in elements) {
            val name = el.selectFirst("strong, b, .nome")?.let { SigaaHtmlUtils.cleanText(it.text()) }
                ?: stripInlineLabels(SigaaHtmlUtils.cleanText(el.text()))
            if (name.isBlank()) continue
            val text = el.text()
            val participant = SigaaParticipant(
                name = name,
                role = role,
                registration = REGISTRATION_REGEX.find(text)?.groupValues?.get(1),
                email = EMAIL_REGEX.find(text)?.groupValues?.get(1),
                username = USERNAME_REGEX.find(text)?.groupValues?.get(1),
                course = COURSE_REGEX.find(text)?.groupValues?.get(1)?.let(SigaaHtmlUtils::cleanText),
            )
            addByRole(participant, teachers, assistants, students)
        }
    }

    private fun stripInlineLabels(raw: String): String =
        raw.substringBefore("Matrícula")
            .substringBefore("SIAPE")
            .substringBefore("Usuário")
            .substringBefore("E-mail")
            .substringBefore("Curso:")
            .trim()

    private fun addByRole(
        participant: SigaaParticipant,
        teachers: MutableList<SigaaParticipant>,
        assistants: MutableList<SigaaParticipant>,
        students: MutableList<SigaaParticipant>,
    ) {
        when (participant.role) {
            ParticipantRole.TEACHER -> teachers.add(participant)
            ParticipantRole.ASSISTANT -> assistants.add(participant)
            ParticipantRole.STUDENT -> students.add(participant)
        }
    }
}
