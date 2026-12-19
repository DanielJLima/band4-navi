package io.github.danieljlima.band4navi.core

/** Ab welcher Entfernung das Band vor einem Manoever vibriert, in Metern. */
enum class Profile(val thresholds: List<Int>) {
    WALK(listOf(80, 20)),
    BIKE(listOf(200, 50)),
    CAR(listOf(500, 150)),
}

/**
 * Navi-Apps melden sich etwa jede Sekunde. Der Planer laesst davon nur die Hinweise
 * durch, bei denen eine Schwelle zum ersten Mal unterschritten wird.
 */
class AlertPlanner {

    private data class Maneuver(val direction: Direction, val street: String?, val exit: Int?)

    private var current: Maneuver? = null
    private var closest = Int.MAX_VALUE
    private var thresholdsPassed = 0

    fun shouldAlert(hint: NavHint, profile: Profile): Boolean {
        if (hint.direction == Direction.STRAIGHT) return false

        val maneuver = Maneuver(hint.direction, hint.street, hint.roundaboutExit)
        val distance = hint.distanceMeters
        // Zweimal hintereinander "links" ohne Strassennamen sieht gleich aus. Dass ein neues
        // Manoever begonnen hat, zeigt dann nur die sprunghaft groessere Entfernung.
        val jumped = distance != null && closest != Int.MAX_VALUE && distance > closest + JUMP_METERS
        val isNew = maneuver != current || jumped
        if (isNew) {
            current = maneuver
            closest = Int.MAX_VALUE
            thresholdsPassed = 0
        }
        if (distance == null) return isNew

        closest = minOf(closest, distance)
        val passed = profile.thresholds.count { distance <= it }
        if (passed <= thresholdsPassed) return false
        thresholdsPassed = passed
        return true
    }

    fun reset() {
        current = null
        closest = Int.MAX_VALUE
        thresholdsPassed = 0
    }

    private companion object {
        /** Groesser als uebliche GPS-Schwankungen beim Gehen. */
        const val JUMP_METERS = 20
    }
}
