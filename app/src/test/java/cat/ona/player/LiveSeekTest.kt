package cat.ona.player

import org.junit.Assert.*
import org.junit.Test

class LiveSeekTest {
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
