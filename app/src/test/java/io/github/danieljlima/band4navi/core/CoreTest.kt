package io.github.danieljlima.band4navi.core

import org.junit.Assert.assertEquals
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

private fun raw(
    state: String = "OnRoute",
    car: String = "NO_TURN",
    walk: String = "NO_TURN",
    turn: Int = 0,
    target: Int = 5000,
    street: String = "",
    exit: Int = 0,
    revision: Int? = 1,
) = CoMapsMapper.map(state, car, walk, "$turn\u00A0m", "$target\u00A0m", street, exit, revision)

private fun hint(state: NavState) = (state as NavState.OnRoute).hint

class CoMapsMapperTest {
    @Test fun carTurn() {
        assertEquals(NavHint(Direction.LEFT, 200, "Müllerstraße"), hint(raw(car = "TURN_LEFT", turn = 200, street = "Müllerstraße")))
    }

    @Test fun pedestrianDirectionIsUsedWhenCarFieldIsEmpty() {
        assertEquals(NavHint(Direction.RIGHT, 15), hint(raw(walk = "TURN_RIGHT", turn = 15)))
    }

    @Test fun missingDirectionIsUnknownOrDestination() {
        assertEquals(Direction.UNKNOWN, hint(raw(turn = 80, target = 500)).direction)
        assertEquals(Direction.DESTINATION, hint(raw(turn = 80, target = 80)).direction)
    }

    @Test fun roundaboutKeepsExit() {
        assertEquals(NavHint(Direction.ROUNDABOUT, 150, "Ring", 2), hint(raw(car = "ENTER_ROUND_ABOUT", turn = 150, street = "Ring", exit = 2)))
    }

    @Test fun sessionStates() {
        assertEquals(NavState.OffRoute(false), raw("OffRoute"))
        assertEquals(NavState.OffRoute(true), raw("RouteRebuilding"))
        assertEquals(NavState.Arrived, raw("RouteFinished"))
        assertEquals(NavState.Preparing, raw("RouteNotStarted"))
    }
}

/** Spielt Wege so durch, wie CoMaps sie meldet, und sammelt die Texte auf dem Band. */
class NavTrackerTest {
    private val tracker = NavTracker()
    private val titles = mutableListOf<String>()

    private fun send(state: NavState, profile: Profile = Profile.WALK, refresh: Boolean = false) {
        tracker.update(state, profile, refresh)?.let { titles += BandFormatter.format(it, false).title }
    }

    /** Zu Fuss nennt CoMaps die Richtung erst unter 20 m. */
    private fun walk(from: Int, to: Int, direction: String, street: String, after: Int, revision: Int? = 1, refresh: Boolean = false) {
        for (turn in from downTo to) {
            val walk = if (turn < 20) direction else "NO_TURN"
            send(raw(walk = walk, turn = turn, target = turn + after, street = street, revision = revision), refresh = refresh)
        }
    }

    @Test fun wholeWalk() {
        walk(200, 0, "TURN_LEFT", "A", after = 400)
        walk(250, 0, "TURN_RIGHT", "B", after = 150)
        walk(150, 15, "REACHED_YOUR_DESTINATION", "", after = 0)
        send(NavState.Idle)
        send(NavState.Idle)
        assertEquals(
            listOf("ABBIEGEN 80m", "LINKS 20m", "ABBIEGEN 80m", "RECHTS 20m", "ZIEL 80m", "ZIEL ERREICHT"),
            titles,
        )
    }

    @Test fun rerouting() {
        walk(200, 120, "TURN_LEFT", "A", after = 400)
        repeat(3) { send(raw("RouteRebuilding")) }
        send(raw("RouteNotStarted", revision = 2))
        walk(150, 10, "TURN_RIGHT", "B", after = 300, revision = 2)
        assertEquals(listOf("FALSCHER WEG", "NEUE ROUTE", "ABBIEGEN 80m", "RECHTS 20m"), titles)
    }

    @Test fun quickReroutingIsSeenByRevision() {
        walk(200, 120, "TURN_LEFT", "A", after = 400)
        walk(150, 100, "TURN_LEFT", "A", after = 400, revision = 2)
        assertEquals(listOf("NEUE ROUTE"), titles)
    }

    @Test fun returningWithoutRerouting() {
        walk(200, 120, "TURN_LEFT", "A", after = 400)
        repeat(3) { send(raw("OffRoute")) }
        walk(119, 100, "TURN_LEFT", "A", after = 400)
        assertEquals(listOf("FALSCHER WEG", "ROUTE OK"), titles)
    }

    @Test fun olderCoMapsWithoutRevision() {
        walk(200, 120, "TURN_LEFT", "A", after = 400, revision = null)
        send(raw("RouteRebuilding", revision = null))
        walk(150, 100, "TURN_LEFT", "A", after = 400, revision = null)
        assertEquals(listOf("FALSCHER WEG", "NEUE ROUTE"), titles)
    }

    @Test fun cancellingFarAwayIsNoArrival() {
        walk(200, 120, "TURN_LEFT", "A", after = 400)
        send(NavState.Idle)
        assertEquals(emptyList<String>(), titles)
    }

    @Test fun arrivalIsReportedOnce() {
        walk(60, 30, "REACHED_YOUR_DESTINATION", "", after = 0)
        send(NavState.Arrived)
        send(NavState.Idle)
        assertEquals(listOf("ZIEL 60m", "ZIEL ERREICHT"), titles)
    }

    @Test fun closeTurnSkipsTheVagueHint() {
        walk(35, 0, "TURN_LEFT", "A", after = 400)
        assertEquals(listOf("LINKS 20m"), titles)
    }

    @Test fun secondTurnWithoutStreetNameAlertsAgain() {
        walk(30, 2, "TURN_LEFT", "", after = 400)
        walk(50, 2, "TURN_LEFT", "", after = 300)
        // Das zweite "links" kommt so kurz nach dem ersten, dass es nur den genauen Hinweis gibt.
        assertEquals(listOf("LINKS 20m", "LINKS 20m"), titles)
    }

    @Test fun gpsJitterDoesNotRepeat() {
        for (turn in listOf(82, 80, 86, 79, 84, 60, 25, 19, 22, 18, 21, 17, 12)) {
            send(raw(walk = if (turn < 20) "TURN_LEFT" else "NO_TURN", turn = turn, street = "A"))
        }
        assertEquals(listOf("ABBIEGEN 80m", "LINKS 20m"), titles)
    }

    @Test fun pauseAfterTurningOnBike() {
        for (turn in 300 downTo 0 step 5) send(raw(car = "TURN_LEFT", turn = turn, target = turn + 900, street = "A"), Profile.BIKE)
        // Das naechste Manoever liegt nur 120 m hinter der Kurve.
        for (turn in 120 downTo 0 step 5) send(raw(car = "TURN_RIGHT", turn = turn, target = turn + 780, street = "B"), Profile.BIKE)
        assertEquals(listOf("LINKS 200m", "LINKS 50m", "RECHTS 80m", "RECHTS 50m"), titles)
    }

    @Test fun veryCloseTurnStillGetsTheExactHint() {
        walk(30, 0, "TURN_LEFT", "A", after = 400)
        walk(10, 0, "TURN_RIGHT", "B", after = 390)
        assertEquals(listOf("LINKS 20m", "RECHTS jetzt"), titles)
    }

    @Test fun arrivalWithoutNotificationFromCoMaps() {
        walk(150, 20, "REACHED_YOUR_DESTINATION", "", after = 0)
        // CoMaps beendet die Navigation still, die Nachfrage findet keine Route mehr.
        send(NavState.Idle)
        assertEquals(listOf("ZIEL 80m", "ZIEL ERREICHT"), titles)
    }

    @Test fun leavingTheRouteAtTheDestinationIsArrival() {
        walk(150, 30, "REACHED_YOUR_DESTINATION", "", after = 0)
        repeat(3) { send(raw("RouteNeedsRebuild")) }
        send(raw(walk = "NO_TURN", turn = 40, target = 40, revision = 2))
        send(raw(walk = "NO_TURN", turn = 25, target = 25, revision = 2))
        send(NavState.Idle)
        assertEquals(listOf("ZIEL 80m", "ZIEL ERREICHT"), titles)
    }

    @Test fun newRouteAfterArrivalWorks() {
        walk(60, 20, "REACHED_YOUR_DESTINATION", "", after = 0)
        send(NavState.Idle)
        walk(200, 0, "TURN_LEFT", "A", after = 900, revision = 3)
        assertEquals(listOf("ZIEL 60m", "ZIEL ERREICHT", "ABBIEGEN 80m", "LINKS 20m"), titles)
    }

    @Test fun bikeKnowsDirectionEarly() {
        for (turn in 600 downTo 0 step 5) send(raw(car = "TURN_LEFT", turn = turn, target = turn + 900, street = "A"), Profile.BIKE)
        assertEquals(listOf("LINKS 200m", "LINKS 50m"), titles)
    }

    @Test fun straightIsSilent() {
        for (turn in 300 downTo 0 step 5) send(raw(car = "GO_STRAIGHT", turn = turn, street = "A"), Profile.BIKE)
        assertEquals(emptyList<String>(), titles)
    }

    @Test fun refreshWhileWalking() {
        walk(400, 0, "TURN_LEFT", "A", after = 400, refresh = true)
        assertEquals(listOf("NOCH 300m", "NOCH 200m", "ABBIEGEN 80m", "LINKS 20m"), titles)
    }
}

class SimulationTest {
    private fun titles(profile: Profile, refresh: Boolean = false) =
        Simulation.run(profile, refresh).map { BandFormatter.format(it.alert, false).title }

    @Test fun walk() {
        val expected = listOf(
            "ABBIEGEN 80m", "LINKS 20m", "FALSCHER WEG", "NEUE ROUTE",
            "ABBIEGEN 80m", "RECHTS 20m", "ZIEL 80m", "ZIEL ERREICHT",
        )
        assertEquals(expected, titles(Profile.WALK))
        assertEquals(listOf("NOCH 200m") + expected, titles(Profile.WALK, refresh = true))
    }

    @Test fun bike() {
        val expected = listOf(
            "LINKS 200m", "LINKS 50m", "FALSCHER WEG", "NEUE ROUTE",
            "RECHTS 200m", "RECHTS 50m", "ZIEL 200m", "ZIEL ERREICHT",
        )
        assertEquals(expected, titles(Profile.BIKE))
        assertEquals(listOf("NOCH 400m") + expected, titles(Profile.BIKE, refresh = true))
    }

    @Test fun alertCountMatches() {
        assertEquals(8, Simulation.alertCount(Profile.WALK, false))
        assertEquals(9, Simulation.alertCount(Profile.BIKE, true))
    }

    @Test fun messagesHaveTimeToShow() {
        for (profile in Profile.entries) for (refresh in listOf(false, true)) {
            val sent = Simulation.run(profile, refresh)
            val gaps = sent.zipWithNext { a, b -> b.timeMs - a.timeMs }
            val total = Simulation.steps(profile, refresh).sumOf { it.durationMs }
            assertTrue("$profile $refresh: $gaps", gaps.min() >= 10_000)
            // Mit Auffrischen braucht es eine laengere Anfahrt, sonst gaebe es nichts aufzufrischen.
            assertTrue("$profile $refresh dauert $total ms", total < if (refresh) 240_000 else 180_000)
        }
    }
}

class AlertQueueTest {
    private val queue = AlertQueue(minGapMs = 5000, offRouteDelayMs = 5000)
    private val turn = Alert.Turn(NavHint(Direction.LEFT, 20, "A"))
    private val newRoute = Alert.NewRoute(NavHint(Direction.RIGHT, 80))

    @Test fun firstAlertGoesOutAtOnce() {
        assertEquals(1000L, queue.offer(turn, 1000))
        assertEquals(turn, queue.poll(1000))
        assertNull(queue.poll(1000))
    }

    @Test fun keepsDistance() {
        queue.offer(turn, 0)
        queue.poll(0)
        assertEquals(5000L, queue.offer(newRoute, 1000))
        assertNull(queue.poll(4999))
        assertEquals(newRoute, queue.poll(5000))
    }

    @Test fun quickReroutingSendsOnlyTheNewRoute() {
        queue.offer(Alert.OffRoute(true), 0)
        assertNull(queue.poll(3000))
        queue.offer(newRoute, 3000)
        assertEquals(newRoute, queue.poll(3000))
        assertNull(queue.poll(10_000))
    }

    @Test fun slowReroutingSendsBoth() {
        queue.offer(Alert.OffRoute(true), 0)
        assertEquals(Alert.OffRoute(true), queue.poll(5000))
        assertEquals(10_000L, queue.offer(newRoute, 8000))
    }

    @Test fun quickTurnsAreAllDelivered() {
        val second = Alert.Turn(NavHint(Direction.RIGHT, 20, "B"))
        queue.offer(turn, 0)
        queue.offer(second, 1000)
        assertEquals(turn, queue.poll(1000))
        assertNull(queue.poll(4000))
        assertEquals(second, queue.poll(6000))
    }

    @Test fun arrivalReplacesWhatIsWaiting() {
        queue.offer(turn, 0)
        queue.poll(0)
        queue.offer(Alert.OffRoute(true), 1000)
        queue.offer(Alert.Arrived, 2000)
        assertEquals(Alert.Arrived, queue.poll(5000))
        assertNull(queue.nextDue())
    }

    @Test fun progressNeverReplacesATurn() {
        queue.offer(turn, 0)
        queue.poll(0)
        queue.offer(turn, 1000)
        queue.offer(Alert.Progress(NavHint(Direction.LEFT, 300)), 2000)
        assertEquals(turn, queue.poll(5000))
    }
}

class BandFormatterTest {
    private fun turn(hint: NavHint, umlauts: Boolean = false) = BandFormatter.format(Alert.Turn(hint), umlauts)

    @Test fun typicalTurnFitsTheFirstLine() {
        val message = turn(NavHint(Direction.LEFT, 203, "Müllerstraße"))
        assertEquals(BandMessage("LINKS 200m", "Müllerstraße"), message)
        assertTrue(message.title.length <= 10)
    }

    @Test fun replacesUmlauts() {
        assertEquals("Muellerstrasse", turn(NavHint(Direction.LEFT, 200, "Müllerstraße"), umlauts = true).body)
    }

    @Test fun roundabout() {
        assertEquals(BandMessage("KREISEL 150m", "2. Ausfahrt, Ring"), turn(NavHint(Direction.ROUNDABOUT, 150, "Ring", 2)))
    }

    @Test fun progress() {
        val message = BandFormatter.format(Alert.Progress(NavHint(Direction.RIGHT, 1200, "Ring")), false)
        assertEquals(BandMessage("NOCH 1,2km", "dann RECHTS, Ring"), message)
    }

    @Test fun offRoute() {
        assertEquals(BandMessage("FALSCHER WEG", "Neue Route kommt"), BandFormatter.format(Alert.OffRoute(true), false))
        assertEquals(BandMessage("FALSCHER WEG", "Bitte umkehren"), BandFormatter.format(Alert.OffRoute(false), false))
    }

    @Test fun distances() {
        assertEquals("jetzt", BandFormatter.distance(4))
        assertEquals("990m", BandFormatter.distance(994))
        assertEquals("1,0km", BandFormatter.distance(995))
        assertEquals("12km", BandFormatter.distance(12000))
    }

    @Test fun longStreetsAreShortened() {
        assertEquals(40, turn(NavHint(Direction.LEFT, 50, "x".repeat(90))).body.length)
        assertEquals("Richtung folgt", turn(NavHint(Direction.UNKNOWN, 80)).body)
    }
}
