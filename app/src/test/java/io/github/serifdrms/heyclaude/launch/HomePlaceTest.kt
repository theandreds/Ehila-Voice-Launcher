package io.github.serifdrms.heyclaude.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePlaceTest {

    @Test
    fun anAddressIsKeptAsTyped() {
        assertEquals("Via Roma 1, Torino", HomePlace.read("  Via Roma 1,\n Torino "))
        assertNull(HomePlace.read("   "))
    }

    @Test
    fun coordinatesAreRecognised() {
        assertEquals("45.07,7.68", HomePlace.read("45.07, 7.68"))
        assertTrue(HomePlace.isPoint("45.07,7.68"))
        // Whole numbers are more likely a house number and a floor.
        assertEquals("12, 3", HomePlace.read("12, 3"))
    }

    @Test
    fun aPlaceLinkGivesThePinNotTheMapCentre() {
        val link = "https://www.google.com/maps/place/Via+Roma+1/@45.0,7.0,17z/data=!3m1!4b1!4m5!3m4!1s0x0:0x0!8m2!3d45.07!4d7.68"
        assertEquals("45.07,7.68", HomePlace.read(link))
    }

    @Test
    fun aSearchLinkGivesWhatWasSearchedFor() {
        assertEquals("Via Roma 1", HomePlace.read("https://www.google.com/maps/search/?api=1&query=Via+Roma+1"))
        assertEquals("45.07,7.68", HomePlace.read("https://maps.google.com/?q=45.07,7.68"))
    }

    @Test
    fun aShortLinkIsKeptUnlessTheAddressIsNextToIt() {
        val link = "https://maps.app.goo.gl/AbCd1234"
        assertEquals(link, HomePlace.read(link))
        assertTrue(HomePlace.isLink(link))
        assertEquals("Via Roma 1, 10121 Torino", HomePlace.read("Via Roma 1, 10121 Torino $link"))
    }

    @Test
    fun linksToOtherPlacesAreRefused() {
        assertNull(HomePlace.read("https://example.com/maps/place/Via+Roma+1"))
        assertNull(HomePlace.read("https://google.com.example.org/maps/"))
        assertNull(HomePlace.read("https://user@maps.app.goo.gl/AbCd1234"))
        assertFalse(HomePlace.isLink("Via Roma 1"))
    }
}
