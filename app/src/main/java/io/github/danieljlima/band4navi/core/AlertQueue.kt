package io.github.danieljlima.band4navi.core

/**
 * Sorgt fuer Abstand zwischen den Meldungen, damit das Band jede anzeigen kann.
 *
 * Kommt eine Meldung, waehrend die vorige noch wartet, gilt nur die neuere. So wird aus
 * "FALSCHER WEG" und kurz danach "NEUE ROUTE" eine einzige Meldung.
 */
class AlertQueue(
    private val minGapMs: Long = MIN_GAP_MS,
    private val offRouteDelayMs: Long = OFF_ROUTE_DELAY_MS,
) {
    private var pending: Alert? = null
    private var dueAt = 0L
    private var lastSentAt: Long? = null

    /** Nimmt eine Meldung an und gibt zurueck, wann [poll] sie abholen kann. */
    fun offer(alert: Alert, now: Long): Long {
        val waiting = pending
        // Ein Zwischenstand verdraengt nie einen wichtigeren Hinweis.
        if (alert is Alert.Progress && waiting != null && waiting !is Alert.Progress) return dueAt
        pending = alert
        val earliest = lastSentAt?.plus(minGapMs) ?: now
        // Oft berechnet CoMaps die Route schneller neu, als das Band zwei Meldungen zeigen kann.
        val delay = if (alert is Alert.OffRoute) offRouteDelayMs else 0
        dueAt = maxOf(earliest, now + delay)
        return dueAt
    }

    /** Zeitpunkt, zu dem die wartende Meldung faellig ist, oder null. */
    fun nextDue(): Long? = if (pending == null) null else dueAt

    fun poll(now: Long): Alert? {
        val alert = pending ?: return null
        if (now < dueAt) return null
        pending = null
        lastSentAt = now
        return alert
    }

    fun reset() {
        pending = null
        lastSentAt = null
    }

    companion object {
        const val MIN_GAP_MS = 5000L
        const val OFF_ROUTE_DELAY_MS = 5000L
    }
}
