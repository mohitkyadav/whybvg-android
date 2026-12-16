package com.mohitkyadav.whybvg.ui

import com.mohitkyadav.whybvg.core.Line
import com.mohitkyadav.whybvg.core.LineColor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LineIconTest {
    private fun line(name: String?, product: String?, color: LineColor? = null) =
        Line(name = name, product = product, color = color)

    /** Every line drawn on the map has an icon in exactly its map colour. */
    @Test fun `map lines have an icon in their colour`() {
        val network = Json.parseToJsonElement(File("src/main/assets/transit_network.json").readText())
        val lines = network.jsonObject.getValue("lines").jsonArray.map { it.jsonObject }
        assertTrue(lines.isNotEmpty())
        for (l in lines) {
            val name = l.getValue("name").jsonPrimitive.content
            val icon = LineIcon.of(line(name, if (name.startsWith("U")) "subway" else "suburban"))
            assertNotNull(name, icon)
            assertEquals(name, l.getValue("color").jsonPrimitive.content.uppercase(), icon!!.background)
        }
    }

    /** The drawing's own background is the colour used for badges and routes. */
    @Test fun `drawings match their colours`() {
        assertEquals(26, LineIcon.all.size)
        for (icon in LineIcon.all) {
            val xml = File("src/main/res/drawable/line_${icon.name.lowercase()}.xml").readText()
            assertTrue(icon.name, xml.contains("""android:fillColor="${icon.background}""""))
            assertTrue(icon.name, xml.contains("""android:fillColor="${icon.foreground}""""))
        }
    }

    @Test fun `official colours win over the API`() {
        val sent = LineColor(fg = "#000000", bg = "#123456")
        assertEquals("#FFFFFF" to "#AD5937", line("S41", "suburban", sent).badgeHex)
        assertEquals("#191919" to "#F0D722", line("U4", "subway").badgeHex)
        assertEquals("#000000" to "#123456", line("M27", "bus", sent).badgeHex)
    }

    /** The API sometimes sends an S5 as just "5". */
    @Test fun `missing letters are put back`() {
        assertEquals("S5", line("5", "suburban").withFullName().name)
        assertEquals("U2", line("2", "subway").withFullName().name)
        assertEquals("S41", line("S41", "suburban").withFullName().name)
        assertEquals("100", line("100", "bus").withFullName().name)
        assertEquals("12", line("12", "tram").withFullName().name)
        assertNull(line(null, "suburban").withFullName().name)
    }

    @Test fun `everything else keeps the text badge`() {
        assertNull(LineIcon.of(line("M1", "tram")))
        assertNull(LineIcon.of(line("S41", "bus"))) // a replacement bus
        assertNull(LineIcon.of(line("S99", "suburban"))) // no drawing
        assertNull(LineIcon.of(line("RE1", "regional")))
        assertNull(LineIcon.of(line(null, "subway")))
    }
}
