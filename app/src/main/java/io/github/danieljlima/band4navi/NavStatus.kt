package io.github.danieljlima.band4navi

/**
 * Letzter Stand fuer die Anzeige in der App. Liegt nur im Arbeitsspeicher, weil die
 * Texte verraten, wo man unterwegs ist.
 */
object NavStatus {
    @Volatile var running = false
    @Volatile var simulating = false
    @Volatile var lastReceived: String? = null
    @Volatile var lastSent: String? = null
}
