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

/**
 * Liest Hinweise aus dem Text einer Navi-Benachrichtigung (OsmAnd, Google Maps und
 * CoMaps ohne Freigabe). Versteht deutsche und englische Texte.
 */
object TextHintParser {

    private val ROUNDABOUT_EXIT = Regex("(\\d+)\\s*\\.?\\s*(?:st|nd|rd|th)?\\s*(?:ausfahrt|exit)")
    private val STREET = Regex(
        "(?:^|\\s)(?:auf|in|onto|on)\\s+(?:(?:die|den|das|der|the)\\s+)?(.+?)\\s*(?:abbiegen|weiterfahren|fahren)?$",
        RegexOption.IGNORE_CASE,
    )
    private val TRAILING_FILLER = Regex("(?:,?\\s*(?:dann|and go|then))?[\\s,.•·–-]*$", RegexOption.IGNORE_CASE)

    /** Gibt null zurueck, wenn der Text kein Abbiegehinweis ist, etwa "Route wird berechnet". */
    fun parse(title: String?, text: String?): NavHint? {
        val firstLine = text?.lineSequence()?.firstOrNull().orEmpty()
        // Nur der Titel nennt sicher die Entfernung bis zum Manoever. Im Text stehen
        // auch Reststrecke und Ankunftszeit.
        val distance = DistanceParser.parse(title)
        val direction = direction(title).takeUnless { it == Direction.UNKNOWN } ?: direction(firstLine)
        if (distance == null && direction == Direction.UNKNOWN) return null

        val exit = if (direction == Direction.ROUNDABOUT) exit(title) ?: exit(firstLine) else null
        return NavHint(direction, distance, street(title) ?: street(firstLine), exit)
    }

    /** CoMaps ohne Freigabe: Titel ist die Entfernung, Text ist nur der Strassenname. */
    fun parseDistanceAndStreet(title: String?, text: String?): NavHint? {
        val distance = DistanceParser.parse(title) ?: return null
        return NavHint(Direction.UNKNOWN, distance, text?.trim()?.ifEmpty { null })
    }

    private fun direction(raw: String?): Direction {
        val text = raw?.lowercase() ?: return Direction.UNKNOWN
        fun has(vararg words: String) = words.any { it in text }
        // Nur ganze Woerter, sonst wird aus der "Linksstrasse" ein Abbiegehinweis.
        val left = Regex("\\b(?:links|left)\\b").containsMatchIn(text)
        val right = Regex("\\b(?:rechts|right)\\b").containsMatchIn(text)
        return when {
            has("kreisverkehr", "kreisel", "roundabout") || exit(text) != null -> Direction.ROUNDABOUT
            Regex("\\b(?:wenden|u-turn)\\b").containsMatchIn(text) -> Direction.U_TURN
            has("ziel erreicht", "sie haben ihr ziel", "you have arrived", "arrive at") -> Direction.DESTINATION
            left && has("halb", "leicht", "slight") -> Direction.SLIGHT_LEFT
            right && has("halb", "leicht", "slight") -> Direction.SLIGHT_RIGHT
            left && has("scharf", "sharp") -> Direction.SHARP_LEFT
            right && has("scharf", "sharp") -> Direction.SHARP_RIGHT
            left && has("halten", "keep") -> Direction.KEEP_LEFT
            right && has("halten", "keep") -> Direction.KEEP_RIGHT
            left -> Direction.LEFT
            right -> Direction.RIGHT
            Regex("\\b(?:geradeaus|straight|head|continue)\\b").containsMatchIn(text) -> Direction.STRAIGHT
            else -> Direction.UNKNOWN
        }
    }

    private fun exit(raw: String?): Int? =
        raw?.let { ROUNDABOUT_EXIT.find(it.lowercase()) }?.groupValues?.get(1)?.toIntOrNull()

    private fun street(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = DistanceParser.strip(raw).replace(TRAILING_FILLER, "").trim()
        return STREET.find(cleaned)?.groupValues?.get(1)?.trim()?.ifEmpty { null }
    }
}
