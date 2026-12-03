package com.codewall

import org.junit.Assert.assertEquals
import org.junit.Test

class AsciiVideoTimelineTest {
    @Test fun startsAtTrimInPoint() {
        assertEquals(2_000L, AsciiVideoTimeline.positionMs(0L, 10_000L, 0.43f, 0.2f, 0.8f, false))
    }

    @Test fun loopsInsideTrimmedRange() {
        assertEquals(2_000L, AsciiVideoTimeline.positionMs(6_000L, 10_000L, 0.43f, 0.2f, 0.8f, false))
    }

    @Test fun pingPongReversesAtTrimOutPoint() {
        assertEquals(7_000L, AsciiVideoTimeline.positionMs(7_000L, 10_000L, 0.43f, 0.2f, 0.8f, true))
    }

    @Test fun playbackSpeedScalesElapsedTime() {
        assertEquals(2_000L, AsciiVideoTimeline.positionMs(1_000L, 10_000L, 1f, 0f, 1f, false))
    }

    @Test fun invalidTrimStillReturnsValidTimestamp() {
        val position = AsciiVideoTimeline.positionMs(5_000L, 10_000L, 0.5f, 0.95f, 0.05f, false)
        assertEquals(true, position in 9_500L..10_000L)
    }
}
