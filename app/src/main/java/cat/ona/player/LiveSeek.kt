package cat.ona.player

fun seekTarget(positionMs: Long, deltaMs: Long, durationMs: Long): Long? {
    if (durationMs <= 0 || positionMs < 0) return null
    return (positionMs.coerceAtMost(durationMs) + deltaMs).coerceIn(0L, durationMs)
}

// Extend the default position continuously between HLS playlist refreshes. The window
// origin and playback position move together when old segments leave the playlist.
internal class LiveEdgeClock {
    private var anchorPosition: Long? = null
    private var anchorTime = 0L

    fun reset() { anchorPosition = null }

    fun position(origin: Long, default: Long, duration: Long, now: Long): Long {
        val published = origin + default
        val estimated = anchorPosition?.let { it + (now - anchorTime) }
        if (estimated == null || kotlin.math.abs(estimated - published) > 12_000) {
            anchorPosition = published
            anchorTime = now
            return default.coerceIn(0, duration)
        }
        return (estimated - origin).coerceIn(0, duration)
    }
}

// HLS refreshes its live window in steps. Allow one segment of drift at the live target.
fun timeshiftMs(positionMs: Long, liveTargetMs: Long): Long {
    if (positionMs < 0 || liveTargetMs <= positionMs) return 0
    val delay = liveTargetMs - positionMs
    return if (delay > 6_000) delay else 0
}
