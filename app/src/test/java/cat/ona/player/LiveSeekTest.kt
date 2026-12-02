package cat.ona.player

import org.junit.Assert.*
import org.junit.Test

class LiveSeekTest {
    @Test fun delayStaysStableAcrossSlidingSegmentsAndGrowsOnPause() {
        val clock = LiveEdgeClock()
        for (second in 0L..24L) {
            val windowStart = (second / 6) * 6000L
            val position = 100_000 + second * 1000 - windowStart
            val live = clock.position(windowStart, 145_000, 180_000, second * 1000)
            assertEquals(45_000L, timeshiftMs(position, live))
        }
        val pausedLive = clock.position(30_000, 145_000, 180_000, 30_000)
        assertEquals(51_000L, timeshiftMs(124_000 - 30_000, pausedLive))
    }

    @Test fun returningToLiveUsesThePublishedSeekTarget() {
        val clock = LiveEdgeClock()
        clock.position(0, 100_000, 120_000, 0)
        assertEquals(107_000L, clock.position(0, 100_000, 120_000, 7_000))
        clock.reset()
        assertEquals(100_000L, clock.position(0, 100_000, 120_000, 7_000))
    }

    @Test fun clampsAtStart() = assertEquals(0L, seekTarget(5000, -15000, 60000))
    @Test fun clampsAtEnd() = assertEquals(60000L, seekTarget(55000, 15000, 60000))
    @Test fun movesInsideWindow() = assertEquals(30000L, seekTarget(15000, 15000, 60000))
    @Test fun invalidWindow() = assertNull(seekTarget(1000, 15000, -1))
    @Test fun liveTargetToleratesPlaylistRefresh() {
        assertEquals(0L, timeshiftMs(72_000, 78_000))
        assertEquals(0L, timeshiftMs(80_000, 78_000))
    }
    @Test fun reportsDelayRelativeToPlayableLiveTarget() {
        assertEquals(15_000L, timeshiftMs(63_000, 78_000))
        assertEquals(0L, timeshiftMs(63_000, Long.MIN_VALUE + 1))
    }
}
