package com.mohitkyadav.whybvg.map

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime
import java.time.ZonedDateTime

class PlanSheetTest {
    private val now = ZonedDateTime.parse("2026-12-18T21:10:30+01:00[Europe/Berlin]")

    @Test fun `a time that has passed means tomorrow`() {
        assertEquals("2026-12-18T22:00", nextAt(LocalTime.of(22, 0), now).toLocalDateTime().toString().take(16))
        assertEquals("2026-12-18T21:10", nextAt(LocalTime.of(21, 10), now).toLocalDateTime().toString().take(16)) // this minute
        assertEquals("2026-12-19T08:30", nextAt(LocalTime.of(8, 30), now).toLocalDateTime().toString().take(16))
    }
}
