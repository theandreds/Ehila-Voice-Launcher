package io.github.serifdrms.heyclaude.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapsTripTest {

    private fun record(service: String, foreground: Boolean) = listOf(
        "  * ServiceRecord{1a2b3c u0 com.google.android.apps.maps/$service c:com.google.android.apps.maps}",
        "    isForeground=$foreground foregroundId=1",
    )

    private val navigation = "com.google.android.libraries.geo.navcore.service.base.NavigationService"

    @Test
    fun onlyMapsOwnNavigationCounts() {
        assertTrue(MapsTrip.isNavigating(record(navigation, true).asSequence()))
        assertFalse(MapsTrip.isNavigating(record(navigation, false).asSequence()))
        // Downloading a map in the foreground is no trip.
        assertFalse(MapsTrip.isNavigating((record(navigation, false) + record(".OfflineService", true)).asSequence()))
        assertFalse(MapsTrip.isNavigating(emptySequence()))
    }

    private fun mode(vararg numbers: Int) = MapsTrip.travelMode(
        sequenceOf("  TASK 1", "    View Hierarchy:") + numbers.map { "  LocationController: speed=0.0 currentTravelMode=$it, x=1" },
    )

    @Test
    fun onlyTheCarIsACar() {
        assertEquals(MapsTrip.BY_CAR, mode(0))
        assertEquals(MapsTrip.NOT_BY_CAR, mode(1))
        assertEquals(MapsTrip.NOT_BY_CAR, mode(2))
        assertEquals(MapsTrip.NOT_BY_CAR, mode(10))
        assertEquals(MapsTrip.NOT_BY_CAR, mode(0, 1))
        assertEquals(MapsTrip.UNCLEAR, mode())
    }

    private val drive = MapsTrip.BY_CAR

    @Test
    fun aChangeCountsOnceSeenTwice() {
        val tracker = TripTracker()
        tracker.read(drive)
        assertTrue(tracker.unsure)
        assertFalse(tracker.driving)
        tracker.read(drive)
        assertTrue(tracker.driving)
        tracker.read(MapsTrip.NONE)
        assertTrue(tracker.driving)
        tracker.read(drive)
        tracker.read(MapsTrip.NONE)
        assertTrue(tracker.driving)
        tracker.read(MapsTrip.NONE)
        assertFalse(tracker.driving)
    }

    @Test
    fun skippingLastsForOneTrip() {
        val tracker = TripTracker()
        repeat(2) { tracker.read(drive) }
        tracker.skip()
        repeat(5) { tracker.read(drive) }
        assertFalse(tracker.driving)
        repeat(2) { tracker.read(MapsTrip.NONE) }
        repeat(2) { tracker.read(drive) }
        assertTrue(tracker.driving)
    }

    @Test
    fun aHiccupKeepsTheTripButALostHelperEndsIt() {
        val tracker = TripTracker()
        repeat(2) { tracker.read(drive) }
        repeat(2) { tracker.read(null) }
        assertTrue(tracker.driving)
        repeat(2) { tracker.read(null) }
        assertFalse(tracker.driving)
    }

    @Test
    fun anUnclearTripNeitherBeginsNorEnds() {
        val tracker = TripTracker()
        repeat(4) { tracker.read(MapsTrip.UNCLEAR) }
        assertFalse(tracker.driving)
        repeat(2) { tracker.read(drive) }
        repeat(4) { tracker.read(MapsTrip.UNCLEAR) }
        assertTrue(tracker.driving)
        repeat(2) { tracker.read(MapsTrip.NOT_BY_CAR) }
        assertFalse(tracker.driving)
    }
}
