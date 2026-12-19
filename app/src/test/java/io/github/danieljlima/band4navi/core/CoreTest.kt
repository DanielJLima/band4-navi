package io.github.danieljlima.band4navi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DistanceParserTest {
    @Test fun metersAndKilometers() {
        assertEquals(200, DistanceParser.parse("200 m"))
        assertEquals(200, DistanceParser.parse("200\u00A0m"))
        assertEquals(1200, DistanceParser.parse("1,2\u202Fkm"))
        assertEquals(1200, DistanceParser.parse("1.2 km"))
        assertEquals(1200, DistanceParser.parse("1.200 m"))
    }

    @Test fun imperial() {
        assertEquals(152, DistanceParser.parse("500 ft"))
        assertEquals(483, DistanceParser.parse("0.3 mi"))
    }

    @Test fun ignoresOtherNumbers() {
        assertNull(DistanceParser.parse("12 min"))
        assertNull(DistanceParser.parse("50 km/h"))
        assertNull(DistanceParser.parse("Route wird berechnet..."))
        assertNull(DistanceParser.parse(null))
    }
}

class CoMapsMapperTest {
    @Test fun carTurn() {
        val hint = CoMapsMapper.map("TURN_LEFT", "NO_TURN", "200\u00A0m", "Müllerstraße", 0)
        assertEquals(NavHint(Direction.LEFT, 200, "Müllerstraße"), hint)
    }

    @Test fun pedestrianTurnIsUsedWhenCarFieldIsEmpty() {
        val hint = CoMapsMapper.map("NO_TURN", "TURN_RIGHT", "40\u00A0m", "", 0)
        assertEquals(NavHint(Direction.RIGHT, 40), hint)
    }

    @Test fun straightAndUnknownNames() {
        assertEquals(Direction.STRAIGHT, CoMapsMapper.map(null, null, "900 m", null, null).direction)
        assertEquals(Direction.UNKNOWN, CoMapsMapper.map("SOMETHING_NEW", "NO_TURN", "900 m", null, null).direction)
    }

    @Test fun roundaboutKeepsExit() {
        val hint = CoMapsMapper.map("ENTER_ROUND_ABOUT", "NO_TURN", "150 m", "Ring", 2)
        assertEquals(NavHint(Direction.ROUNDABOUT, 150, "Ring", 2), hint)
    }
}

class AlertPlannerTest {
    private val planner = AlertPlanner()
    private fun left(meters: Int, street: String? = "A") = planner.shouldAlert(NavHint(Direction.LEFT, meters, street), Profile.WALK)

    @Test fun alertsOncePerThreshold() {
        val alerts = (200 downTo 0 step 5).filter { left(it) }
        assertEquals(listOf(80, 20), alerts)
    }

    @Test fun nearbyTurnAlertsOnlyOnce() {
        assertTrue(left(15))
        assertFalse(left(10))
        assertFalse(left(3))
    }

    @Test fun gpsJitterDoesNotRepeat() {
        assertTrue(left(80))
        assertFalse(left(86))
        assertFalse(left(79))
    }

    @Test fun secondTurnWithoutStreetNameAlertsAgain() {
        assertTrue(left(10, null))
        assertFalse(left(2, null))
        assertTrue(left(60, null))
        assertTrue(left(20, null))
    }

    @Test fun newStreetStartsNewManeuver() {
        assertTrue(left(18, "A"))
        assertTrue(left(18, "B"))
    }

    @Test fun straightIsSilent() {
        assertFalse(planner.shouldAlert(NavHint(Direction.STRAIGHT, 5), Profile.CAR))
    }

    @Test fun missingDistanceAlertsOnce() {
        val hint = NavHint(Direction.RIGHT, null, "A")
        assertTrue(planner.shouldAlert(hint, Profile.WALK))
        assertFalse(planner.shouldAlert(hint, Profile.WALK))
    }

    @Test fun resetAllowsSameHintAgain() {
        assertTrue(left(50))
        planner.reset()
        assertTrue(left(50))
    }
}

class BandFormatterTest {
    private fun format(hint: NavHint, umlauts: Boolean = false) = BandFormatter.format(hint, "CoMaps", umlauts)

    @Test fun typicalTurn() {
        assertEquals(BandMessage("LINKS 200 m", "Müllerstraße"), format(NavHint(Direction.LEFT, 203, "Müllerstraße")))
    }

    @Test fun replacesUmlauts() {
        assertEquals("Muellerstrasse", format(NavHint(Direction.LEFT, 200, "Müllerstraße"), umlauts = true).body)
    }

    @Test fun roundabout() {
        assertEquals(BandMessage("KREISEL 150 m", "2. Ausfahrt, Ring"), format(NavHint(Direction.ROUNDABOUT, 150, "Ring", 2)))
    }

    @Test fun distances() {
        assertEquals("jetzt", BandFormatter.distance(4))
        assertEquals("990 m", BandFormatter.distance(994))
        assertEquals("1,0 km", BandFormatter.distance(995))
        assertEquals("1,2 km", BandFormatter.distance(1234))
    }

    @Test fun missingParts() {
        assertEquals(BandMessage("RECHTS", "CoMaps"), format(NavHint(Direction.RIGHT, null)))
        assertEquals(40, format(NavHint(Direction.LEFT, 50, "x".repeat(90))).body.length)
    }
}
