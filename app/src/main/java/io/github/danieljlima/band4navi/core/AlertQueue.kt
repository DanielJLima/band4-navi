package io.github.danieljlima.band4navi.core

/**
 * Sorgt fuer Abstand zwischen den Meldungen, damit das Band jede anzeigen kann.
 *
 * Abbiegehinweise gehen der Reihe nach raus und werden nie verworfen. Ueberholte Meldungen
 * fallen weg: Aus "FALSCHER WEG" und kurz danach "NEUE ROUTE" wird nur "NEUE ROUTE".
 */
class AlertQueue(
    private val minGapMs: Long = MIN_GAP_MS,
    private val offRouteDelayMs: Long = OFF_ROUTE_DELAY_MS,
) {
    private class Pending(val alert: Alert, val offeredAt: Long)

    private val pending = ArrayDeque<Pending>()
    private var lastSentAt: Long? = null

    /** Meldet, was mit einer Meldung passiert ist, fuer das Protokoll. */
    var onNote: ((String) -> Unit)? = null

    /** Nimmt eine Meldung an und gibt zurueck, wann [poll] die naechste abholen kann. */
    fun offer(alert: Alert, now: Long): Long? {
        when (alert) {
            // Ein Zwischenstand wartet nie hinter etwas anderem, er waere dann veraltet.
            is Alert.Progress -> {
                if (pending.any { it.alert !is Alert.Progress }) {
                    onNote?.invoke("verworfen, andere Meldung wartet: $alert")
                    return nextDue()
                }
                drop("ersetzt") { it is Alert.Progress }
            }
            is Alert.OffRoute -> drop("ueberholt") { it is Alert.Turn || it is Alert.Progress }
            is Alert.NewRoute, is Alert.BackOnRoute -> drop("ueberholt") { it is Alert.OffRoute || it is Alert.Progress }
            Alert.Arrived -> drop("ueberholt") { true }
            is Alert.Turn -> drop("ueberholt") { it is Alert.Progress }
        }
        pending.addLast(Pending(alert, now))
        return nextDue()
    }

    /** Zeitpunkt, zu dem die naechste Meldung faellig ist, oder null. */
    fun nextDue(): Long? {
        val head = pending.firstOrNull() ?: return null
        val earliest = lastSentAt?.plus(minGapMs) ?: head.offeredAt
        // Oft berechnet CoMaps die Route schneller neu, als das Band zwei Meldungen zeigen kann.
        val delay = if (head.alert is Alert.OffRoute) offRouteDelayMs else 0
        return maxOf(earliest, head.offeredAt + delay)
    }

    fun poll(now: Long): Alert? {
        val due = nextDue() ?: return null
        if (now < due) return null
        lastSentAt = now
        return pending.removeFirst().alert
    }

    fun reset() {
        pending.clear()
        lastSentAt = null
    }

    private fun drop(reason: String, predicate: (Alert) -> Boolean) {
        pending.filter { predicate(it.alert) }.forEach { onNote?.invoke("$reason: ${it.alert}") }
        pending.removeAll { predicate(it.alert) }
    }

    companion object {
        const val MIN_GAP_MS = 5000L
        const val OFF_ROUTE_DELAY_MS = 5000L
    }
}
