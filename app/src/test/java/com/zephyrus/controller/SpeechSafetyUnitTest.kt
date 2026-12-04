package com.zephyrus.controller

import com.zephyrus.controller.speech.EchoTranscriptHistory
import com.zephyrus.controller.speech.SpeechSampleTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM unit tests for VAD timeline boundaries, 15s cap, and echo self-suppression. */
class SpeechSafetyUnitTest {

    @Test
    fun timelineComputesAccurateOnsetAndEndpointAcrossDecodeDelay() {
        val timeline = SpeechSampleTimeline(captureStartedMs = 1_000L, sampleRate = 16_000)
        repeat(20) { timeline.captured(512) } // 640 ms idle silence
        val speechStartChunk = 20
        repeat(15) { idx ->
            val chunkStart = speechStartChunk + idx
            timeline.captured(512)
            timeline.speechActivity(true)
            if (idx == 0) assertTrue(chunkStart >= 20)
        }
        // Simulate decode lag beyond last speech sample
        repeat(10) {
            timeline.captured(512)
            timeline.speechActivity(false)
        }

        val bounds = timeline.finishUtterance(recognitionDoneMs = 3_000L)
        assertNotNull("Completed speech must yield non-null boundaries", bounds)
        val (onsetMs, endpointMs) = bounds!!
        assertEquals(1_640L, onsetMs)
        assertTrue("Endpoint ($endpointMs) must precede or equal doneMs (3000)", endpointMs in (onsetMs + 1)..3_000L)
    }

    @Test
    fun timelineRejectsUtterancesExceedingFifteenSeconds() {
        val timeline = SpeechSampleTimeline(captureStartedMs = 0L, sampleRate = 16_000)
        repeat(475) { // 475 * 512 = 243,200 samples (> 15 * 16,000 = 240,000)
            timeline.captured(512)
            timeline.speechActivity(true)
        }
        assertTrue("Utterances >= 15s must fail closed", timeline.isUtteranceTooLong())
        assertNull("Overlong utterance must return null boundary", timeline.finishUtterance(20_000L))
    }

    @Test
    fun echoHistoryAllowsSafeCancelControlsOutsideActivePlaybackGate() {
        val history = EchoTranscriptHistory(recencyMs = 1_000L)
        history.recordPlayback("Playing Knight, cancel pending?", nowMs = 5_000L)

        assertTrue(
            "Recent echo of same command phrase while gated must be suppressed",
            history.isEcho("knight", nowMs = 5_300L, playbackGated = true)
        )
        assertFalse(
            "Exact emergency/cancel control outside playback gate must never be blocked",
            history.isEcho("cancel", nowMs = 5_300L, playbackGated = false)
        )
        assertFalse(
            "Compound phrase piggybacking on 'cancel' does not bypass echo suppression",
            history.isEcho("cancel then play knight", nowMs = 5_300L, playbackGated = false)
        )
        assertFalse(
            "Expired playback history must not block later speech",
            history.isEcho("knight", nowMs = 6_500L, playbackGated = true)
        )
    }
}
