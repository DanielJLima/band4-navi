package io.github.danieljlima.band4navi.core

import java.util.Locale
import kotlin.math.roundToInt

data class BandMessage(val title: String, val body: String)

/** Kuerzt einen Hinweis so, dass er auf das schmale Display (80 x 160 Pixel) passt. */
object BandFormatter {

    private const val MAX_BODY = 40

    fun format(hint: NavHint, fallbackBody: String, replaceUmlauts: Boolean): BandMessage {
        val title = listOfNotNull(hint.direction.label, hint.distanceMeters?.let(::distance)).joinToString(" ")
        val body = listOfNotNull(hint.roundaboutExit?.let { "$it. Ausfahrt" }, hint.street)
            .joinToString(", ")
            .ifEmpty { fallbackBody }
        val message = BandMessage(title, shorten(body))
        return if (replaceUmlauts) {
            BandMessage(withoutUmlauts(message.title), withoutUmlauts(message.body))
        } else {
            message
        }
    }

    fun distance(meters: Int): String = when {
        meters < 10 -> "jetzt"
        meters < 995 -> "${(meters / 10.0).roundToInt() * 10} m"
        else -> String.format(Locale.GERMANY, "%.1f km", meters / 1000.0)
    }

    fun withoutUmlauts(text: String): String = buildString {
        for (c in text) {
            when (c) {
                'ä' -> append("ae")
                'ö' -> append("oe")
                'ü' -> append("ue")
                'Ä' -> append("Ae")
                'Ö' -> append("Oe")
                'Ü' -> append("Ue")
                'ß' -> append("ss")
                else -> append(c)
            }
        }
    }

    private fun shorten(text: String): String =
        if (text.length <= MAX_BODY) text else text.take(MAX_BODY - 3).trimEnd() + "..."
}
