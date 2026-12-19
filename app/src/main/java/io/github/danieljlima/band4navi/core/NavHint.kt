package io.github.danieljlima.band4navi.core

/** Richtung des naechsten Manoevers mit dem kurzen Text fuer das Band. */
enum class Direction(val label: String) {
    LEFT("LINKS"),
    RIGHT("RECHTS"),
    SLIGHT_LEFT("HALB LINKS"),
    SLIGHT_RIGHT("HALB RECHTS"),
    SHARP_LEFT("SCHARF LINKS"),
    SHARP_RIGHT("SCHARF RECHTS"),
    KEEP_LEFT("LINKS HALTEN"),
    KEEP_RIGHT("RECHTS HALTEN"),
    U_TURN("WENDEN"),
    ROUNDABOUT("KREISEL"),
    DESTINATION("ZIEL"),

    /** Es geht einfach weiter, dafuer soll das Band nicht vibrieren. */
    STRAIGHT("GERADEAUS"),

    /** CoMaps nennt die Richtung noch nicht. Zu Fuss ist das bis 20 m vor dem Abbiegen normal. */
    UNKNOWN("ABBIEGEN"),
}

/** Das naechste Manoever. */
data class NavHint(
    val direction: Direction,
    val distanceMeters: Int?,
    val street: String? = null,
    val roundaboutExit: Int? = null,
)

/** Was CoMaps gerade meldet. */
sealed interface NavState {
    data class OnRoute(val hint: NavHint, val remainingMeters: Int?, val routeRevision: Int?) : NavState

    /** Route verlassen. [rerouting] ist false, wenn die Neuberechnung in CoMaps ausgeschaltet ist. */
    data class OffRoute(val rerouting: Boolean) : NavState

    data object Arrived : NavState

    /** Route wird vorbereitet, ist aber noch nicht gestartet. */
    data object Preparing : NavState

    /** Keine Navigation. */
    data object Idle : NavState
}

/** Was das Band melden soll. */
sealed interface Alert {
    data class Turn(val hint: NavHint) : Alert
    data class Progress(val hint: NavHint) : Alert
    data class OffRoute(val rerouting: Boolean) : Alert
    data class NewRoute(val hint: NavHint) : Alert
    data class BackOnRoute(val hint: NavHint) : Alert
    data object Arrived : Alert
}
