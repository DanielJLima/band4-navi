package io.github.danieljlima.band4navi

/**
 * Letzter Stand fuer die Anzeige in der App. Liegt nur im Arbeitsspeicher, weil die
 * Texte verraten, wo man unterwegs ist.
 */
object Diagnostics {
    @Volatile var listenerConnected = false
    @Volatile var lastReceived: String? = null
    @Volatile var lastSent: String? = null
}
