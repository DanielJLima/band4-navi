package io.github.danieljlima.band4navi.core

import kotlin.math.roundToInt

/** Liest Entfernungen wie "200 m", "1,2 km", "500 ft" oder "0.3 mi". */
object DistanceParser {

    private val PATTERN = Regex(
        "(?<![\\d.,])(\\d+(?:[.,]\\d+)*)\\s*(km|mi|ft|yd|m)(?![\\p{L}\\d/])",
        RegexOption.IGNORE_CASE,
    )
    private val THOUSANDS = Regex("\\d{1,3}(?:[.,]\\d{3})+")

    fun parse(text: String?): Int? {
        val match = find(text) ?: return null
        val unit = match.groupValues[2].lowercase()
        val number = toNumber(match.groupValues[1], unit) ?: return null
        val meters = when (unit) {
            "km" -> number * 1000
            "mi" -> number * 1609.344
            "ft" -> number * 0.3048
            "yd" -> number * 0.9144
            else -> number
        }
        return meters.roundToInt()
    }

    /** Entfernt alle Entfernungsangaben aus einem Text. */
    fun strip(text: String): String = normalize(text).replace(PATTERN, " ")

    private fun find(text: String?): MatchResult? = text?.let { PATTERN.find(normalize(it)) }

    /** Navi-Apps setzen gern geschuetzte Leerzeichen zwischen Zahl und Einheit. */
    private fun normalize(text: String): String =
        text.replace('\u00A0', ' ').replace('\u202F', ' ').replace('\u2009', ' ')

    private fun toNumber(raw: String, unit: String): Double? {
        val wholeUnits = unit == "m" || unit == "ft" || unit == "yd"
        if (wholeUnits && THOUSANDS.matches(raw)) {
            return raw.replace(".", "").replace(",", "").toDoubleOrNull()
        }
        return raw.replace(',', '.').toDoubleOrNull()
    }
}
