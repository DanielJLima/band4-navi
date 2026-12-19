package io.github.danieljlima.band4navi.core

/** Uebersetzt die Werte aus der CoMaps-Schnittstelle in einen [NavHint]. */
object CoMapsMapper {

    fun map(
        carDirection: String?,
        pedestrianDirection: String?,
        distanceToTurn: String?,
        nextStreet: String?,
        exitNumber: Int?,
    ): NavHint {
        // Je nach Routenart ist nur eines der beiden Richtungsfelder gefuellt.
        val name = carDirection?.takeUnless { it == "NO_TURN" } ?: pedestrianDirection ?: "NO_TURN"
        val direction = direction(name)
        return NavHint(
            direction = direction,
            distanceMeters = DistanceParser.parse(distanceToTurn),
            street = nextStreet?.trim()?.ifEmpty { null },
            roundaboutExit = exitNumber?.takeIf { direction == Direction.ROUNDABOUT && it > 0 },
        )
    }

    private fun direction(name: String): Direction = when (name) {
        "TURN_LEFT" -> Direction.LEFT
        "TURN_RIGHT" -> Direction.RIGHT
        "TURN_SLIGHT_LEFT" -> Direction.SLIGHT_LEFT
        "TURN_SLIGHT_RIGHT" -> Direction.SLIGHT_RIGHT
        "TURN_SHARP_LEFT" -> Direction.SHARP_LEFT
        "TURN_SHARP_RIGHT" -> Direction.SHARP_RIGHT
        "EXIT_HIGHWAY_TO_LEFT" -> Direction.KEEP_LEFT
        "EXIT_HIGHWAY_TO_RIGHT" -> Direction.KEEP_RIGHT
        "U_TURN_LEFT", "U_TURN_RIGHT" -> Direction.U_TURN
        "ENTER_ROUND_ABOUT", "LEAVE_ROUND_ABOUT" -> Direction.ROUNDABOUT
        "REACHED_YOUR_DESTINATION" -> Direction.DESTINATION
        "NO_TURN", "GO_STRAIGHT", "STAY_ON_ROUND_ABOUT", "START_AT_THE_END_OF_STREET" -> Direction.STRAIGHT
        else -> Direction.UNKNOWN
    }
}
