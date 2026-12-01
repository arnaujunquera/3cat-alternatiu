package cat.ona.player

fun seekTarget(positionMs: Long, deltaMs: Long, durationMs: Long): Long? {
    if (durationMs <= 0 || positionMs < 0) return null
    return (positionMs.coerceAtMost(durationMs) + deltaMs).coerceIn(0L, durationMs)
}
