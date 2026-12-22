package io.github.danieljlima.band4navi.core

/**
 * Entfernungen in Metern.
 *
 * @property early erster Hinweis vor dem Abbiegen
 * @property near zweiter Hinweis, sobald die Richtung bekannt ist
 * @property refreshStep Abstand beim Auffrischen
 * @property arrival So nah am Ziel gilt ein Ende der Navigation als Ankunft
 * @property settle Nach dem Abbiegen erst so weit gehen, bevor das naechste Manoever kommt
 */
enum class Profile(val early: Int, val near: Int, val refreshStep: Int, val arrival: Int, val settle: Int) {
    WALK(early = 80, near = 25, refreshStep = 100, arrival = 50, settle = 15),
    BIKE(early = 200, near = 50, refreshStep = 500, arrival = 80, settle = 40),
}

/**
 * CoMaps meldet sich etwa jede Sekunde. Der Tracker laesst davon nur das durch, wofuer das
 * Band vibrieren soll.
 */
class NavTracker {

    /** Das Manoever, auf das gerade zugelaufen wird. */
    private var direction: Direction? = null
    private var street: String? = null
    private var closest = Int.MAX_VALUE
    private var earlyDone = false
    private var nearDone = false

    /** Ruhepause nach dem Abbiegen: Entfernung zum Manoever beim Wechsel und noetige Strecke. */
    private var settleFrom: Int? = null
    private var settleNeed = 0

    /** Nach der Ankunft wird die alte Route ignoriert, bis eine neue beginnt. */
    private var afterArrival = false
    private var arrivedRevision: Int? = null

    /** Erklaert Entscheidungen fuer das Protokoll. */
    var onNote: ((String) -> Unit)? = null

    private var offRoute: NavState.OffRoute? = null
    private var revision: Int? = null
    private var remaining: Int? = null

    /** Stand bei der letzten Meldung, um die seitdem zurueckgelegte Strecke zu kennen. */
    private var remainingAtAlert: Int? = null
    private var turnAtAlert: Int? = null

    fun update(state: NavState, profile: Profile, refresh: Boolean): Alert? {
        if (afterArrival && !leaveArrival(state, profile)) return null
        return when (state) {
            is NavState.OnRoute -> onRoute(state, profile, refresh)
            is NavState.OffRoute -> offRoute(state, profile)
            NavState.Arrived -> arrive(remaining != null || offRoute != null)
            // Bei der Ankunft beendet CoMaps die Navigation sofort. Der Zustand "angekommen" ist
            // von aussen meist nicht zu sehen, nur dass kurz vor dem Ziel nichts mehr kommt.
            NavState.Idle -> {
                val near = (remaining ?: Int.MAX_VALUE) <= profile.arrival
                if (!near && remaining != null) note("Navigation beendet, ${remaining} m vor dem Ziel")
                arrive(near)
            }
            NavState.Preparing -> null
        }
    }

    /** Am Ziel springt das GPS oft hin und her. Erst eine wirklich neue Route zaehlt wieder. */
    private fun leaveArrival(state: NavState, profile: Profile): Boolean {
        val newRoute = state is NavState.OnRoute &&
            (state.remainingMeters ?: 0) > 2 * profile.arrival &&
            (state.routeRevision == null || state.routeRevision != arrivedRevision)
        if (state != NavState.Idle && !newRoute) {
            note("nach der Ankunft ignoriert")
            return false
        }
        afterArrival = false
        arrivedRevision = null
        reset()
        if (newRoute) note("neue Route nach der Ankunft")
        return true
    }

    fun reset() {
        afterArrival = false
        arrivedRevision = null
        forgetManeuver()
        offRoute = null
        revision = null
        remaining = null
        remainingAtAlert = null
        turnAtAlert = null
    }

    private fun onRoute(state: NavState.OnRoute, profile: Profile, refresh: Boolean): Alert? {
        val hint = state.hint
        val routeChanged = revision != null && state.routeRevision != null && revision != state.routeRevision
        val returned = offRoute
        offRoute = null
        revision = state.routeRevision
        remaining = state.remainingMeters
        if (remainingAtAlert == null) remainingAtAlert = remaining

        // Aeltere CoMaps-Versionen ohne Versionsnummer der Route: nach Neuberechnung ist sie neu.
        val newRoute = routeChanged || (returned?.rerouting == true && state.routeRevision == null)
        if (newRoute) forgetManeuver()
        followManeuver(hint, profile)

        val turn = turnAlert(hint, profile)
        val alert = when {
            newRoute -> Alert.NewRoute(hint)
            returned != null -> Alert.BackOnRoute(hint)
            turn -> Alert.Turn(hint)
            refresh && isRefreshDue(hint, profile) -> Alert.Progress(hint)
            else -> null
        }
        if (alert != null) {
            remainingAtAlert = remaining
            turnAtAlert = hint.distanceMeters
        }
        return alert
    }

    private fun offRoute(state: NavState.OffRoute, profile: Profile): Alert? {
        // Kurz vor dem Ziel ist "Route verlassen" fast immer das Ankommen.
        if ((remaining ?: Int.MAX_VALUE) <= profile.arrival) {
            note("Route ${remaining} m vor dem Ziel verlassen, gilt als Ankunft")
            return arrive(true)
        }
        val known = offRoute != null
        offRoute = state
        remaining = null
        return if (known) null else Alert.OffRoute(state.rerouting)
    }

    private fun arrive(arrived: Boolean): Alert? {
        val routeRevision = revision
        reset()
        if (!arrived) return null
        afterArrival = true
        arrivedRevision = routeRevision
        return Alert.Arrived
    }

    private fun followManeuver(hint: NavHint, profile: Profile) {
        val distance = hint.distanceMeters
        val known = direction
        // Aus "unbekannt" wird kurz vor dem Abbiegen "links". Das bleibt dasselbe Manoever.
        val otherDirection = known != null && known != Direction.UNKNOWN &&
            hint.direction != Direction.UNKNOWN && hint.direction != known
        // Zweimal "links" ohne Strassennamen sieht gleich aus. Dass ein neues Manoever begonnen
        // hat, zeigt dann nur die sprunghaft groessere Entfernung.
        val jumped = distance != null && closest != Int.MAX_VALUE && distance > closest + JUMP_METERS
        if (known == null || otherDirection || jumped || hint.street != street) {
            // Wer gerade einen Hinweis bekommen hat, biegt noch ab. Das naechste Manoever wartet.
            val justTurned = known != null && (earlyDone || nearDone)
            forgetManeuver()
            direction = hint.direction
            street = hint.street
            turnAtAlert = distance
            if (justTurned && distance != null) {
                settleFrom = distance
                settleNeed = minOf(profile.settle, distance / 2)
                note("neues Manoever in $distance m, Ruhepause fuer $settleNeed m")
            }
        } else if (hint.direction != Direction.UNKNOWN) {
            direction = hint.direction
        }
        if (distance != null) closest = minOf(closest, distance)
    }

    private fun turnAlert(hint: NavHint, profile: Profile): Boolean {
        val distance = hint.distanceMeters ?: return false
        if (hint.direction == Direction.STRAIGHT) return false
        if (isSettling(distance)) return false
        val vague = hint.direction == Direction.UNKNOWN || hint.direction == Direction.DESTINATION

        if (!vague && !nearDone && distance <= profile.near) {
            nearDone = true
            earlyDone = true
            return true
        }
        // Ist es schon nah, folgt gleich der genaue Hinweis oder die Ankunft.
        if (!earlyDone && distance <= profile.early && (!vague || distance >= VAGUE_MIN_METERS)) {
            earlyDone = true
            return true
        }
        return false
    }

    private fun isRefreshDue(hint: NavHint, profile: Profile): Boolean {
        val distance = hint.distanceMeters ?: return false
        if (isSettling(distance)) return false
        // Kurz vor dem Abbiegen uebernehmen die normalen Hinweise.
        if (distance < profile.early + profile.refreshStep / 4) return false
        // Ueber 10 km rundet CoMaps auf ganze Kilometer, dann ist das Manoever oft genauer.
        val byTarget = difference(remainingAtAlert, remaining)
        val byTurn = difference(turnAtAlert, distance)
        return maxOf(byTarget, byTurn) >= profile.refreshStep
    }

    private fun isSettling(distance: Int): Boolean {
        val from = settleFrom ?: return false
        if (from - distance < settleNeed) return true
        settleFrom = null
        return false
    }

    private fun note(text: String) {
        onNote?.invoke(text)
    }

    private fun difference(before: Int?, now: Int?): Int = if (before == null || now == null) 0 else before - now

    private fun forgetManeuver() {
        direction = null
        street = null
        closest = Int.MAX_VALUE
        earlyDone = false
        nearDone = false
        settleFrom = null
        settleNeed = 0
    }

    private companion object {
        /** Groesser als uebliche GPS-Schwankungen beim Gehen. */
        const val JUMP_METERS = 20
        const val VAGUE_MIN_METERS = 40
    }
}
