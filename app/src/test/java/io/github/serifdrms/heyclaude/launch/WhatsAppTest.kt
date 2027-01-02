package io.github.serifdrms.heyclaude.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WhatsAppTest {
    @Test
    fun keepsOnlyTheDigitsOfAnInternationalNumber() {
        assertEquals("393331234567", WhatsApp.number("+39 333 123-4567"))
        assertEquals("393331234567", WhatsApp.number("0039 (333) 1234567"))
    }

    @Test
    fun refusesANumberWithoutACountryCode() {
        for (written in listOf("333 1234567", "02 1234567", "", null, "+", "+0039333", "+39", "+1234567890123456")) {
            assertNull(written, WhatsApp.number(written))
        }
    }

    @Test
    fun textCanNotBreakTheLink() {
        assertEquals("https://wa.me/39333", WhatsApp.link("39333", "  "))
        assertEquals(
            "https://wa.me/39333?text=Perch%C3%A9%20no%3F%20A%20%26%20B%20%3D%201%2B1%20%23%0A%F0%9F%98%80",
            WhatsApp.link("39333", "Perché no? A & B = 1+1 #\n😀"),
        )
    }
}
