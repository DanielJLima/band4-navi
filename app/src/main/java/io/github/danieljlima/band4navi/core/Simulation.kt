package io.github.danieljlima.band4navi.core

/**
 * Eine erfundene Strecke im Zeitraffer, um die Anzeige auf dem Band ohne Laufen zu testen.
 *
 * Sie liefert dieselben Rohwerte wie CoMaps und laeuft durch denselben Code. Ob CoMaps selbst
 * richtig navigiert, zeigt sie nicht.
 */
object Simulation {

    data class Step(val state: NavState, val durationMs: Long)

    /** Zeit, um das Handy vor dem Start zu sperren. */
    const val LEAD_MS = 8000L

    /** Zeit pro Schritt. Damit liegen gut 10 Sekunden zwischen zwei Meldungen. */
    private const val TICK_MS = 1250L

    /** So lange dauert die Neuberechnung nach dem Verlaufen. */
    private const val REROUTE_MS = 15_000L

    data class Sent(val timeMs: Long, val alert: Alert)

    /** Spielt die Strecke ohne Warten durch, so wie der Dienst sie abspielt. */
    fun run(profile: Profile, refresh: Boolean): List<Sent> {
        val tracker = NavTracker()
        val queue = AlertQueue()
        val sent = mutableListOf<Sent>()
        var time = 0L
        fun flushUntil(end: Long) {
            while (true) {
                val due = queue.nextDue() ?: return
                if (due > end) return
                queue.poll(due)?.let { sent += Sent(due, it) }
            }
        }
        for (step in steps(profile, refresh)) {
            flushUntil(time)
            tracker.update(step.state, profile, refresh)?.let { queue.offer(it, time) }
            time += step.durationMs
        }
        flushUntil(time + AlertQueue.MIN_GAP_MS)
        return sent
    }

    /** So viele Meldungen sollten auf dem Band ankommen. */
    fun alertCount(profile: Profile, refresh: Boolean): Int = run(profile, refresh).size

    fun steps(profile: Profile, refresh: Boolean): List<Step> {
        val bike = profile == Profile.BIKE
        val stride = if (bike) 10 else 5
        // Zum Auffrischen braucht es eine laengere erste Strecke, sonst waere nichts zu sehen.
        val first = if (bike) (if (refresh) 900 else 300) else (if (refresh) 300 else 150)
        val leg = if (bike) 300 else 130

        fun leg(from: Int, to: Int, turn: String, street: String, after: Int, revision: Int) =
            (from downTo to step stride).map { distance ->
                val state = CoMapsMapper.map(
                    sessionState = "OnRoute",
                    carDirection = if (bike) turn else "NO_TURN",
                    // Zu Fuss nennt CoMaps die Richtung erst unter 20 m.
                    pedestrianDirection = if (!bike && distance < 20) turn else "NO_TURN",
                    distanceToTurn = "$distance m",
                    distanceToTarget = "${distance + after} m",
                    nextStreet = street,
                    exitNumber = 0,
                    routeRevision = revision,
                )
                Step(state, TICK_MS)
            }

        return buildList {
            add(Step(NavState.Preparing, LEAD_MS))
            addAll(leg(first, 0, "TURN_LEFT", "Müllerstraße", after = 2 * leg, revision = 1))
            // Kurz hinter der ersten Abbiegung falsch gelaufen.
            addAll(leg(leg, leg - 6 * stride, "TURN_RIGHT", "Bahnhofstraße", after = leg, revision = 1))
            add(Step(NavState.OffRoute(rerouting = true), REROUTE_MS))
            addAll(leg(leg, 0, "TURN_RIGHT", "Goethestraße", after = leg, revision = 2))
            // CoMaps beendet die Navigation schon kurz vor dem Ziel.
            addAll(leg(leg, 20, "REACHED_YOUR_DESTINATION", "", after = 0, revision = 2))
            add(Step(NavState.Idle, TICK_MS))
        }
    }
}
