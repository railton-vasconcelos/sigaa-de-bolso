package dev.facilita.sigaadebolso.data.sigaa

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/**
 * Helpers puros de parsing HTML/JSF e normalização compartilhados entre o cliente e os 5 parsers.
 */
object SigaaHtmlUtils {
    private val COMBINING_MARKS_REGEX = Regex("\\p{M}+")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val BLOCK_REGEX = Regex("\\b(?:BLOCO|BL\\.?|B\\.)\\s*([0-9]{2,4}[A-Z]?)\\b", RegexOption.IGNORE_CASE)
    private val WEEKDAY_TIME_REGEX = Regex(
        "\\b(SEG|TER|QUA|QUI|SEX|S[AÁ]B)\\s+(\\d{2}:\\d{2})\\s*[-–—a]\\s*(\\d{2}:\\d{2})\\b",
        RegexOption.IGNORE_CASE,
    )
    private val COMPACT_SIGAA_SCHEDULE_REGEX = Regex("\\b([2-7]+)([MTN])([1-6]+)\\b", RegexOption.IGNORE_CASE)
    private val JSF_CLJS_REGEX = Regex("jsfcljs\\s*\\([^,]+,\\s*\\{([^\\}]*)\\}\\s*,\\s*['\"]([^'\"]*)['\"]\\s*\\)")
    private val JSF_CLJS_CSV_REGEX = Regex("jsfcljs\\s*\\([^,]+,\\s*['\"]([^'\"]+)['\"]\\s*,\\s*['\"]([^'\"]*)['\"]\\s*\\)")
    private val JS_KEY_VALUE_REGEX = Regex("['\"]([^'\"]+)['\"]\\s*:\\s*['\"]([^'\"]*)['\"]")
    private val BR_DATE_REGEX = Regex("\\b(\\d{2}/\\d{2}/\\d{4})\\b")
    private val BR_DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    private val WEEKDAY_ABBR_TO_SIGAA = mapOf(
        "SEG" to 2,
        "TER" to 3,
        "QUA" to 4,
        "QUI" to 5,
        "SEX" to 6,
        "SAB" to 7,
    )

    /**
     * Grade padrão de horários compactos SIGAA na UFC (em minutos a partir de 00:00).
     * Caso alguma unidade use T1=13:30 ou N1=18:00, o parser sempre prioriza horários por extenso
     * ("SEG 14:00-16:00") e mantém este mapa centralizado como fallback.
     */
    private val UFC_SLOT_START_MINUTES = mapOf(
        'M' to mapOf(1 to 8 * 60, 2 to 9 * 60, 3 to 10 * 60, 4 to 11 * 60, 5 to 12 * 60),
        'T' to mapOf(1 to 14 * 60, 2 to 15 * 60, 3 to 16 * 60, 4 to 17 * 60, 5 to 18 * 60),
        'N' to mapOf(1 to 18 * 60 + 30, 2 to 19 * 60 + 30, 3 to 20 * 60 + 30, 4 to 21 * 60 + 30),
    )

    fun extractViewState(html: String): String? =
        extractViewState(Jsoup.parse(html))

    fun extractViewState(doc: Document): String? =
        doc.selectFirst("input[name=javax.faces.ViewState]")
            ?.attr("value")
            ?.takeIf { it.isNotBlank() }

    fun extractFormActionAndHiddenFields(form: Element): Pair<String?, Map<String, String>> {
        val action = form.attr("action").trim().takeIf { it.isNotEmpty() }
        val fields = linkedMapOf<String, String>()
        for (input in form.select("input[name]")) {
            val type = input.attr("type").lowercase()
            if (type == "submit" || type == "button" || type == "image" || type == "file") continue
            val name = input.attr("name")
            if (name.isNotBlank()) {
                fields[name] = input.attr("value")
            }
        }
        return action to fields
    }

    /**
     * Extrai mapa de parâmetros JSF embutidos em:
     * - objeto JS: onclick="jsfcljs(form, {'k':'v',...}, 'target')"
     * - string CSV (JSF 1.2 Sun RI usado no si3.ufc.br): onclick="jsfcljs(document.forms['f'], 'k1,v1,k2,v2', '_blank')"
     */
    fun extractJsfCljsParams(onclick: String?): Map<String, String> {
        if (onclick.isNullOrBlank()) return emptyMap()
        val mapMatch = JSF_CLJS_REGEX.find(onclick)
        if (mapMatch != null) {
            val mapBody = mapMatch.groupValues[1]
            val params = linkedMapOf<String, String>()
            for (pair in JS_KEY_VALUE_REGEX.findAll(mapBody)) {
                params[pair.groupValues[1]] = pair.groupValues[2]
            }
            return params
        }
        val csvMatch = JSF_CLJS_CSV_REGEX.find(onclick) ?: return emptyMap()
        val parts = csvMatch.groupValues[1].split(",")
        val params = linkedMapOf<String, String>()
        var i = 0
        while (i + 1 < parts.size) {
            val key = parts[i].trim()
            val value = parts[i + 1].trim()
            if (key.isNotEmpty()) {
                params[key] = value
            }
            i += 2
        }
        return params
    }

    fun hasCaptcha(doc: Document): Boolean {
        val selectors = listOf(
            ".g-recaptcha",
            ".h-captcha",
            ".cf-turnstile",
            "iframe[src*=recaptcha]",
            "iframe[src*=hcaptcha]",
            "iframe[src*=captcha]",
            "img[src*=captcha]",
            "input[name*=captcha]",
            "input[id*=captcha]",
        )
        if (selectors.any { doc.selectFirst(it) != null }) return true
        val normalizedBody = normalizeText(doc.body()?.text().orEmpty())
        return normalizedBody.contains("verificacao de seguranca") &&
            (normalizedBody.contains("captcha") || normalizedBody.contains("nao sou um robo"))
    }

    fun isLoginPage(doc: Document, url: String? = null): Boolean {
        if (doc.selectFirst("#turmas-portal") != null) return false
        val hasLoginFields = doc.selectFirst("input[name=user.login]") != null &&
            doc.selectFirst("input[name=user.senha]") != null
        if (hasLoginFields) return true
        return url != null && url.contains("verTelaLogin.do", ignoreCase = true) && hasCaptcha(doc)
    }

    fun isBondSelectionPage(doc: Document, url: String? = null): Boolean {
        // Em JSF (POST -> forward), a URL pode continuar em vinculos.jsf mesmo após renderizar o portal.
        if (doc.selectFirst("#turmas-portal") != null) return false
        val normalized = normalizeText(doc.body()?.text().orEmpty())
        val hasBondTitle = normalized.contains("escolha o vinculo") ||
            normalized.contains("selecione o vinculo") ||
            normalized.contains("meus vinculos")
        val hasBondTable = doc.selectFirst("table.listagem a, form[action*=vinculo], a[href*=vinculo]") != null
        if (hasBondTitle && hasBondTable) return true
        return url != null && url.contains("vinculos.jsf", ignoreCase = true) && hasBondTable
    }

    fun detectLoginError(doc: Document): String? {
        val candidates = doc.select("#painel-erros, .erros, .erro, ul.erros li, div.erros, .alert-danger")
        for (el in candidates) {
            val text = cleanText(el.text())
            if (text.isNotBlank()) return text
        }
        val normalized = normalizeText(doc.body()?.text().orEmpty())
        if (normalized.contains("aplicativo externo") || normalized.contains("operacao negada")) {
            return "O SIGAA recusou o envio do formulário (validação de origem/Referer). Tente novamente ou use o navegador isolado."
        }
        return if (
            normalized.contains("usuario e/ou senha invalidos") ||
            normalized.contains("usuario ou senha invalidos") ||
            normalized.contains("senha invalida")
        ) {
            "Usuário e/ou senha inválidos."
        } else {
            null
        }
    }

    fun extractBlockNumber(location: String?): String? {
        if (location.isNullOrBlank()) return null
        return BLOCK_REGEX.find(location)?.groupValues?.get(1)?.uppercase()
    }

    fun parseScheduleSlots(raw: String?): List<SigaaTimeSlot> {
        if (raw.isNullOrBlank()) return emptyList()
        val explicit = parseWeekdayTimeSlots(raw)
        if (explicit.isNotEmpty()) return explicit
        return parseCompactScheduleSlots(raw)
    }

    fun parseWeekdayTimeSlots(raw: String): List<SigaaTimeSlot> {
        val seen = mutableSetOf<String>()
        val slots = mutableListOf<SigaaTimeSlot>()
        for (match in WEEKDAY_TIME_REGEX.findAll(raw)) {
            val abbr = normalizeText(match.groupValues[1]).uppercase()
            val weekday = WEEKDAY_ABBR_TO_SIGAA[abbr] ?: continue
            val start = match.groupValues[2]
            val end = match.groupValues[3]
            val startMin = hhmmToMinutes(start) ?: continue
            val endMin = hhmmToMinutes(end) ?: continue
            if (endMin <= startMin) continue
            val key = "$weekday-$start-$end"
            if (!seen.add(key)) continue
            slots.add(
                SigaaTimeSlot(
                    weekdaySigaa = weekday,
                    startTime = start,
                    endTime = end,
                    durationMinutes = endMin - startMin,
                ),
            )
        }
        return slots.sortedWith(compareBy({ it.weekdaySigaa }, { hhmmToMinutes(it.startTime) ?: 0 }))
    }

    fun parseCompactScheduleSlots(raw: String): List<SigaaTimeSlot> {
        val seen = mutableSetOf<String>()
        val slots = mutableListOf<SigaaTimeSlot>()
        for (match in COMPACT_SIGAA_SCHEDULE_REGEX.findAll(raw)) {
            val daysPart = match.groupValues[1]
            val shift = match.groupValues[2].uppercase()[0]
            val periods = match.groupValues[3].mapNotNull { it.digitToIntOrNull() }.sorted().distinct()
            val shiftMap = UFC_SLOT_START_MINUTES[shift] ?: continue
            val firstStart = shiftMap[periods.firstOrNull() ?: continue] ?: continue
            val lastStart = shiftMap[periods.lastOrNull() ?: continue] ?: continue
            val endMin = lastStart + 60
            val startStr = minutesToHhmm(firstStart)
            val endStr = minutesToHhmm(endMin)
            for (dayChar in daysPart) {
                val weekday = dayChar.digitToIntOrNull() ?: continue
                if (weekday !in 2..7) continue
                val key = "$weekday-$startStr-$endStr"
                if (!seen.add(key)) continue
                slots.add(
                    SigaaTimeSlot(
                        weekdaySigaa = weekday,
                        startTime = startStr,
                        endTime = endStr,
                        durationMinutes = endMin - firstStart,
                    ),
                )
            }
        }
        return slots.sortedWith(compareBy({ it.weekdaySigaa }, { hhmmToMinutes(it.startTime) ?: 0 }))
    }

    fun parseBrazilianDouble(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw
            .replace("\u00A0", " ")
            .replace("%", "")
            .trim()
        if (cleaned.isEmpty() || cleaned == "-" || cleaned == "--" || cleaned == "---" || cleaned.equals("N/A", ignoreCase = true)) {
            return null
        }
        val normalized = if (cleaned.contains(',')) {
            cleaned.replace(".", "").replace(",", ".")
        } else {
            cleaned
        }
        return normalized.toDoubleOrNull()
    }

    fun parseBrazilianDate(raw: String?): LocalDate? {
        if (raw.isNullOrBlank()) return null
        val match = BR_DATE_REGEX.find(raw) ?: return null
        return try {
            LocalDate.parse(match.groupValues[1], BR_DATE_FORMATTER)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun cleanText(raw: String?): String =
        raw?.replace("\u00A0", " ")?.replace(WHITESPACE_REGEX, " ")?.trim().orEmpty()

    fun normalizeText(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return COMBINING_MARKS_REGEX.replace(decomposed, "")
            .lowercase()
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    private fun hhmmToMinutes(hhmm: String): Int? {
        val parts = hhmm.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return if (h in 0..23 && m in 0..59) h * 60 + m else null
    }

    private fun minutesToHhmm(totalMinutes: Int): String {
        val h = (totalMinutes / 60).coerceIn(0, 23)
        val m = (totalMinutes % 60).coerceIn(0, 59)
        return String.format(Locale.US, "%02d:%02d", h, m)
    }
}
