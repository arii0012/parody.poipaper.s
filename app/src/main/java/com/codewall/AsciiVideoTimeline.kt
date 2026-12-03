package com.codewall

/** Pure playback clock: separated from MediaMetadataRetriever so trim/loop math is testable. */
internal object AsciiVideoTimeline {
    fun positionMs(
        elapsedMs: Long,
        durationMs: Long,
        speed: Float,
        start: Float,
        end: Float,
        pingPong: Boolean
    ): Long {
        val duration = durationMs.coerceAtLeast(1L)
        val segmentStart = (duration * start.coerceIn(0f, 0.95f)).toLong()
        val segmentEnd = (duration * end.coerceIn(0.05f, 1f))
            .toLong().coerceAtLeast(segmentStart + 1L).coerceAtMost(duration)
        val segmentDuration = (segmentEnd - segmentStart).coerceAtLeast(1L)
        val travel = (elapsedMs.coerceAtLeast(0L) * (0.25f + speed.coerceIn(0f, 1f) * 1.75f)).toLong()
        val phase = if (pingPong) {
            val cycle = segmentDuration * 2L
            val p = travel % cycle
            if (p <= segmentDuration) p else cycle - p
        } else travel % segmentDuration
        return (segmentStart + phase).coerceIn(0L, duration)
    }
}
