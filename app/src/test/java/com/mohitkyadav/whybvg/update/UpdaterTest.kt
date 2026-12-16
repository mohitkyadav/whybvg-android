package com.mohitkyadav.whybvg.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    private val minute = 60_000L
    private val now = 1_800_000_000_000L

    @Test fun `checks on every start, at most every ten minutes`() {
        assertTrue(Updater.isCheckDue(now, checkedAt = 0)) // never checked
        assertFalse(Updater.isCheckDue(now, checkedAt = now))
        assertFalse(Updater.isCheckDue(now, checkedAt = now - 9 * minute))
        assertTrue(Updater.isCheckDue(now, checkedAt = now - 10 * minute))
        assertTrue(Updater.isCheckDue(now, checkedAt = now + 60 * minute)) // clock set back
    }

    @Test fun `versions compare by number`() {
        assertTrue(Updater.isNewer("2.4", "2.3"))
        assertTrue(Updater.isNewer("2.10", "2.9"))
        assertTrue(Updater.isNewer("3.0", "2.9.9"))
        assertFalse(Updater.isNewer("2.4", "2.4"))
        assertFalse(Updater.isNewer("2.3", "2.4"))
    }
}
