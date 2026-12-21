package io.github.danieljlima.band4navi

import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Was der Dienst gerade tut. */
enum class Phase { OFF, WAITING, NAVIGATING, SIMULATING }

/**
 * Stand und Verlauf fuer die Anzeige in der App. Liegt nur im Arbeitsspeicher, weil die
 * Texte verraten, wo man unterwegs ist.
 */
object NavStatus {
    @Volatile var phase = Phase.OFF
    @Volatile var lastReceived: String? = null

    val running get() = phase != Phase.OFF

    private const val MAX_SENT = 30
    private val TIME = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val sent = ArrayDeque<String>()

    /** Jede Zeile steht fuer genau eine Nachricht ans Band. */
    @Synchronized
    fun addSent(text: String) {
        sent.addFirst("${LocalTime.now().format(TIME)}  $text")
        if (sent.size > MAX_SENT) sent.removeLast()
    }

    @Synchronized
    fun sentHistory(): String? = if (sent.isEmpty()) null else sent.joinToString("\n")
}
