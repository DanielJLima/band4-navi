package io.github.danieljlima.band4navi.core

import java.util.Locale
import kotlin.math.roundToInt

data class BandMessage(val title: String, val body: String)

/**
 * Macht aus einer Meldung den Text fuer das schmale Display. In eine Titelzeile des
 * Band 4 passen etwa 10 Zeichen, deshalb steht die Einheit ohne Leerzeichen an der Zahl.
 */
object BandFormatter {

    private const val MAX_BODY = 40

    fun format(alert: Alert, replaceUmlauts: Boolean): BandMessage {
        val message = when (alert) {
            is Alert.Turn -> BandMessage(summary(alert.hint), details(alert.hint))
            is Alert.Progress -> BandMessage("NOCH ${alert.hint.distanceMeters?.let(::distance).orEmpty()}", preview(alert.hint))
            is Alert.OffRoute -> BandMessage("FALSCHER WEG", if (alert.rerouting) "Neue Route kommt" else "Bitte umkehren")
            is Alert.NewRoute -> BandMessage("NEUE ROUTE", summary(alert.hint))
            is Alert.BackOnRoute -> BandMessage("ROUTE OK", summary(alert.hint))
            Alert.Arrived -> BandMessage("ZIEL ERREICHT", "Du bist da!")
        }
        val short = message.copy(body = shorten(message.body))
        return if (replaceUmlauts) BandMessage(withoutUmlauts(short.title), withoutUmlauts(short.body)) else short
    }

    fun distance(meters: Int): String = when {
        meters < 10 -> "jetzt"
        meters < 995 -> "${(meters / 10.0).roundToInt() * 10}m"
        meters < 9950 -> String.format(Locale.GERMANY, "%.1fkm", meters / 1000.0)
        else -> "${(meters / 1000.0).roundToInt()}km"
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

    private fun summary(hint: NavHint): String =
        listOfNotNull(hint.direction.label, hint.distanceMeters?.let(::distance)).joinToString(" ")

    private fun details(hint: NavHint): String =
        listOfNotNull(hint.roundaboutExit?.let { "$it. Ausfahrt" }, hint.street).joinToString(", ").ifEmpty {
            when (hint.direction) {
                Direction.DESTINATION -> "Gleich da"
                Direction.UNKNOWN -> "Richtung folgt"
                else -> "Weg ohne Namen"
            }
        }

    private fun preview(hint: NavHint): String = when (hint.direction) {
        Direction.DESTINATION -> "bis zum Ziel"
        else -> listOfNotNull("dann ${hint.direction.label}", hint.street).joinToString(", ")
    }

    private fun shorten(text: String): String =
        if (text.length <= MAX_BODY) text else text.take(MAX_BODY - 3).trimEnd() + "..."
}
