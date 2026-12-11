package lu.govjobs.monitor

import lu.govjobs.monitor.domain.ProgressMath
import lu.govjobs.monitor.domain.ProgressTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressMathTest {

    @Test
    fun `percent is clamped and rounded down`() {
        assertEquals(0, ProgressMath.percent(-0.5f))
        assertEquals(42, ProgressMath.percent(0.429f))
        assertEquals(100, ProgressMath.percent(1.7f))
    }

    @Test
    fun `remaining time is extrapolated linearly`() {
        // A quarter done after 30 s -> 90 s left.
        assertEquals(90_000L, ProgressMath.remainingMs(0.25f, 30_000L))
        assertEquals(0L, ProgressMath.remainingMs(1f, 30_000L))
    }

    @Test
    fun `no estimate while there is too little to go on`() {
        assertNull(ProgressMath.remainingMs(0.01f, 60_000L))
        assertNull(ProgressMath.remainingMs(0.5f, 500L))
    }

    @Test
    fun `durations are formatted as m-ss or h-mm-ss`() {
        assertEquals("0:07", ProgressMath.formatDuration(7_400L))
        assertEquals("12:34", ProgressMath.formatDuration(754_000L))
        assertEquals("1:02:03", ProgressMath.formatDuration(3_723_000L))
        assertEquals("0:00", ProgressMath.formatDuration(-5L))
    }

    @Test
    fun `tracker stays at zero until the number of pages is known`() {
        val tracker = ProgressTracker()
        assertEquals(0f, tracker.fraction(pagesDone = 0), 0f)
    }

    @Test
    fun `tracker counts pages, detail pages and saving`() {
        val tracker = ProgressTracker().apply { pagesTotal = 10; detailsTotal = 9 }
        // 10 pages + 9 details + 1 for saving = 20 units
        assertEquals(0.25f, tracker.fraction(pagesDone = 5), 0.0001f)
        assertEquals(0.75f, tracker.fraction(pagesDone = 10, detailsDone = 5), 0.0001f)
        assertEquals(0.99f, tracker.fraction(pagesDone = 10, detailsDone = 9, finishing = true), 0.0001f)
    }

    @Test
    fun `tracker never goes backwards when the estimate grows`() {
        val tracker = ProgressTracker().apply { pagesTotal = 4; detailsTotal = 0 }
        val before = tracker.fraction(pagesDone = 4) // 4 of 5 units
        tracker.detailsTotal = 20                   // more detail pages than expected
        val after = tracker.fraction(pagesDone = 4, detailsDone = 1)
        assertTrue(after >= before)
    }

    @Test
    fun `page estimate rounds up and is at least one`() {
        assertEquals(15, ProgressTracker.estimatedPages(286))
        assertEquals(1, ProgressTracker.estimatedPages(0))
        assertEquals(1, ProgressTracker.estimatedPages(20))
    }
}
