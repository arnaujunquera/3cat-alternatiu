package cat.ona.player

fun seekTarget(positionMs: Long, deltaMs: Long, durationMs: Long): Long? {
    if (durationMs <= 0 || positionMs < 0) return null
    return (positionMs.coerceAtMost(durationMs) + deltaMs).coerceIn(0L, durationMs)
}

// HLS refreshes its live window in steps. Allow one segment of drift at the live target.
fun timeshiftMs(positionMs: Long, liveTargetMs: Long): Long {
    if (positionMs < 0 || liveTargetMs <= positionMs) return 0
    val delay = liveTargetMs - positionMs
    return if (delay > 6_000) delay else 0
}
