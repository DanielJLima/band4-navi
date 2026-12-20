package io.github.danieljlima.band4navi.core

/**
 * Entfernungen in Metern.
 *
 * @property early erster Hinweis vor dem Abbiegen
 * @property near zweiter Hinweis, sobald die Richtung bekannt ist
 * @property refreshStep Abstand beim Auffrischen
 * @property arrival So nah am Ziel gilt ein Ende der Navigation als Ankunft
 */
enum class Profile(val early: Int, val near: Int, val refreshStep: Int, val arrival: Int) {
    WALK(early = 80, near = 25, refreshStep = 100, arrival = 50),
    BIKE(early = 200, near = 50, refreshStep = 500, arrival = 80),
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

    private var offRoute: NavState.OffRoute? = null
    private var revision: Int? = null
    private var remaining: Int? = null

    /** Stand bei der letzten Meldung, um die seitdem zurueckgelegte Strecke zu kennen. */
    private var remainingAtAlert: Int? = null
    private var turnAtAlert: Int? = null

    fun update(state: NavState, profile: Profile, refresh: Boolean): Alert? = when (state) {
        is NavState.OnRoute -> onRoute(state, profile, refresh)
        is NavState.OffRoute -> offRoute(state)
        NavState.Arrived -> arrive(remaining != null || offRoute != null)
        // Bei der Ankunft beendet CoMaps die Navigation sofort. Der Zustand "angekommen" ist
        // von aussen meist nicht zu sehen, nur dass kurz vor dem Ziel nichts mehr kommt.
        NavState.Idle -> arrive((remaining ?: Int.MAX_VALUE) <= profile.arrival)
        NavState.Preparing -> null
    }

    fun reset() {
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
        followManeuver(hint)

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

    private fun offRoute(state: NavState.OffRoute): Alert? {
        val known = offRoute != null
        offRoute = state
        remaining = null
        return if (known) null else Alert.OffRoute(state.rerouting)
    }

    private fun arrive(arrived: Boolean): Alert? {
        reset()
        return if (arrived) Alert.Arrived else null
    }

    private fun followManeuver(hint: NavHint) {
        val distance = hint.distanceMeters
        val known = direction
        // Aus "unbekannt" wird kurz vor dem Abbiegen "links". Das bleibt dasselbe Manoever.
        val otherDirection = known != null && known != Direction.UNKNOWN &&
            hint.direction != Direction.UNKNOWN && hint.direction != known
        // Zweimal "links" ohne Strassennamen sieht gleich aus. Dass ein neues Manoever begonnen
        // hat, zeigt dann nur die sprunghaft groessere Entfernung.
        val jumped = distance != null && closest != Int.MAX_VALUE && distance > closest + JUMP_METERS
        if (known == null || otherDirection || jumped || hint.street != street) {
            forgetManeuver()
            direction = hint.direction
            street = hint.street
            turnAtAlert = distance
        } else if (hint.direction != Direction.UNKNOWN) {
            direction = hint.direction
        }
        if (distance != null) closest = minOf(closest, distance)
    }

    private fun turnAlert(hint: NavHint, profile: Profile): Boolean {
        val distance = hint.distanceMeters ?: return false
        if (hint.direction == Direction.STRAIGHT) return false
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
        // Kurz vor dem Abbiegen uebernehmen die normalen Hinweise.
        if (distance < profile.early + profile.refreshStep / 4) return false
        // Ueber 10 km rundet CoMaps auf ganze Kilometer, dann ist das Manoever oft genauer.
        val byTarget = difference(remainingAtAlert, remaining)
        val byTurn = difference(turnAtAlert, distance)
        return maxOf(byTarget, byTurn) >= profile.refreshStep
    }

    private fun difference(before: Int?, now: Int?): Int = if (before == null || now == null) 0 else before - now

    private fun forgetManeuver() {
        direction = null
        street = null
        closest = Int.MAX_VALUE
        earlyDone = false
        nearDone = false
    }

    private companion object {
        /** Groesser als uebliche GPS-Schwankungen beim Gehen. */
        const val JUMP_METERS = 20
        const val VAGUE_MIN_METERS = 40
    }
}
