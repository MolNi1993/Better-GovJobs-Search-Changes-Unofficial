package lu.govjobs.monitor

import lu.govjobs.monitor.debug.DebugLogPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugLogPolicyTest {

    private val hour = 60 * 60 * 1000L
    private val minute = 60 * 1000L
    private val installed = 1_000_000_000_000L

    @Test
    fun `active during the first 24 hours after installation`() {
        val p = DebugLogPolicy(firstInstallAt = installed, processStartAt = installed + 5 * hour)
        assertTrue(p.isActive(installed + 23 * hour))
        assertEquals(installed + 24 * hour, p.activeUntil(installed + 23 * hour))
    }

    @Test
    fun `afterwards only in the first minute after a start`() {
        val start = installed + 72 * hour
        val p = DebugLogPolicy(firstInstallAt = installed, processStartAt = start)
        assertTrue(p.isActive(start + 30_000))
        assertEquals(start + minute, p.activeUntil(start + 30_000))
        assertFalse(p.isActive(start + minute + 1))
        assertNull(p.activeUntil(start + 2 * minute))
    }

    @Test
    fun `the window after a start is configurable, zero switches it off`() {
        val start = installed + 72 * hour
        assertTrue(DebugLogPolicy(installed, start, minutesAfterStart = 30).isActive(start + 29 * minute))
        assertFalse(DebugLogPolicy(installed, start, minutesAfterStart = 0).isActive(start + 1))
    }

    @Test
    fun `permanent and manual activation always log and have no end`() {
        val start = installed + 72 * hour
        val later = start + 500 * hour
        val permanent = DebugLogPolicy(installed, start, permanent = true)
        val manual = DebugLogPolicy(installed, start, manualSession = true)
        assertTrue(permanent.isActive(later))
        assertTrue(manual.isActive(later))
        assertNull(permanent.activeUntil(later))
        assertNull(manual.activeUntil(later))
    }

    @Test
    fun `defaults match the specification`() {
        assertEquals(1, DebugLogPolicy.DEFAULT_MINUTES)
        assertEquals(24 * hour, DebugLogPolicy.FIRST_INSTALL_WINDOW_MS)
    }
}
