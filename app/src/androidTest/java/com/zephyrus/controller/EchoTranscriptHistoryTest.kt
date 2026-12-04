package com.zephyrus.controller

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.zephyrus.controller.speech.EchoTranscriptHistory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EchoTranscriptHistoryTest {
    @Test
    fun actualPlaybackHistoryExpiresWithoutAddingQueueTtl() {
        val history = EchoTranscriptHistory()
        history.recordPlayback("Play Knight on the left", 1000L)
        assertTrue(history.isEcho("Knight on the left", 1500L, false))
        assertFalse(history.isEcho("Knight on the left", 2001L, false))
    }

    @Test
    fun neverSpokenStoppedOrFailedTextCannotSuppressInput() {
        val history = EchoTranscriptHistory()
        assertFalse(history.isEcho("Knight left", 1000L, false))
        history.recordPlayback("Knight left", 1000L)
        history.remove("Knight left")
        assertFalse(history.isEcho("Knight left", 1050L, false))
        history.recordPlayback("Knight left", 1100L)
        history.clear()
        assertFalse(history.isEcho("Knight left", 1150L, false))
    }

    @Test
    fun exactSafeControlsSurviveRecentConfirmationOutsidePlaybackGate() {
        val history = EchoTranscriptHistory()
        history.recordPlayback("Command cancelled. Stop or pause listening.", 1000L)
        listOf("cancel", "stop", "pause", "pause listening").forEach {
            assertFalse("Safe control '$it' must remain available", history.isEcho(it, 1100L, false))
            assertTrue("Active playback remains gated", history.isEcho(it, 1100L, true))
        }
        history.recordPlayback("Cancel then play Knight", 1000L)
        assertTrue("Compound plays receive no safe-control exception",
            history.isEcho("cancel then play Knight", 1100L, false))
    }
}
