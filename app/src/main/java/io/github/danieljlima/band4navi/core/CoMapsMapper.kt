package io.github.danieljlima.band4navi.core

import kotlin.math.abs

/** Uebersetzt die Werte aus der CoMaps-Schnittstelle. */
object CoMapsMapper {

    fun map(
        sessionState: String?,
        carDirection: String?,
        pedestrianDirection: String?,
        distanceToTurn: String?,
        distanceToTarget: String?,
        nextStreet: String?,
        exitNumber: Int?,
        routeRevision: Int?,
    ): NavState = when (sessionState) {
        "OnRoute" -> {
            val turn = DistanceParser.parse(distanceToTurn)
            val target = DistanceParser.parse(distanceToTarget)
            val direction = direction(carDirection, pedestrianDirection, turn, target)
            NavState.OnRoute(
                hint = NavHint(
                    direction = direction,
                    distanceMeters = turn,
                    street = nextStreet?.trim()?.ifEmpty { null },
                    roundaboutExit = exitNumber?.takeIf { direction == Direction.ROUNDABOUT && it > 0 },
                ),
                remainingMeters = target,
                routeRevision = routeRevision,
            )
        }
        "OffRoute" -> NavState.OffRoute(rerouting = false)
        "RouteNeedsRebuild", "RouteRebuilding" -> NavState.OffRoute(rerouting = true)
        "RouteFinished" -> NavState.Arrived
        else -> NavState.Preparing
    }

    private fun direction(car: String?, pedestrian: String?, turn: Int?, target: Int?): Direction {
        // Je nach Routenart ist nur eines der beiden Richtungsfelder gefuellt.
        val name = car?.takeUnless { it == NONE } ?: pedestrian?.takeUnless { it == NONE }
        return when (name) {
            // Zu Fuss bleibt die Richtung leer, bis man 20 m vor dem Manoever ist.
            null -> if (turn != null && target != null && abs(turn - target) <= 2) Direction.DESTINATION else Direction.UNKNOWN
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
            "GO_STRAIGHT", "STAY_ON_ROUND_ABOUT", "START_AT_THE_END_OF_STREET" -> Direction.STRAIGHT
            else -> Direction.UNKNOWN
        }
    }

    private const val NONE = "NO_TURN"
}
