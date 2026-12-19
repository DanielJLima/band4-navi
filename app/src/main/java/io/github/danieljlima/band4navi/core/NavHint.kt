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

    /** Die Navi-App verraet die Richtung nicht. */
    UNKNOWN("ABBIEGEN"),
}

/** Ein Navigationshinweis, unabhaengig davon, aus welcher App er stammt. */
data class NavHint(
    val direction: Direction,
    val distanceMeters: Int?,
    val street: String? = null,
    val roundaboutExit: Int? = null,
)
