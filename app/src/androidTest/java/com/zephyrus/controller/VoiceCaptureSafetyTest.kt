package com.zephyrus.controller

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.Vad
import com.zephyrus.controller.capture.ScreenCaptureService
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.speech.EchoSpeechManager
import com.zephyrus.controller.speech.SpeechService
import com.zephyrus.controller.speech.SpeechSampleTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VoiceCaptureSafetyTest {
    @Test
    fun estimatedVadEndpointIncludesSilenceAndDecodeDelay() {
        val timeline = SpeechSampleTimeline(captureStartedMs = 1000L)
        timeline.captured(16000)
        timeline.completedVadSegment(startSample = 1600, sampleCount = 6400)
        val bounds = timeline.finishUtterance(recognitionDoneMs = 2050L)
        assertEquals(1100L to 1500L, bounds)
        assertEquals("Endpoint silence/decode must remain in recognition latency", 550L, 2050L - bounds!!.second)
    }

    @Test
    fun echoResetPreservesCaptureClockButClearsPreviousSpeech() {
        val timeline = SpeechSampleTimeline(captureStartedMs = 1000L)
        timeline.captured(16000)
        timeline.completedVadSegment(0, 8000)
        timeline.resetVad()
        assertNull(timeline.finishUtterance(2100L))
        timeline.captured(16000)
        timeline.completedVadSegment(startSample = 1600, sampleCount = 6400)
        assertEquals(2100L to 2500L, timeline.finishUtterance(3100L))
    }

    @Test
    fun silenceWithoutVadEvidenceHasNoMeasuredSpeechEndpoint() {
        val timeline = SpeechSampleTimeline(captureStartedMs = 1000L)
        timeline.captured(32000)
        timeline.speechActivity(false)
        assertNull(timeline.finishUtterance(3100L))
    }

    @Test
    fun disabledSessionCannotProduceSpeechOrExposeScreenPixels() {
        ZephyrusNative.initEngine()
        ZephyrusNative.setMasterToggle(false)
        val previousMessage = EchoSpeechManager.lastSpokenMessage.value
        EchoSpeechManager.speak("This must remain silent", dedupeKey = "blocked_voice_test")
        EchoSpeechManager.playEarcon(com.zephyrus.controller.speech.EchoPriority.URGENT)
        assertFalse(ZephyrusNative.isAudioAllowed())
        assertEquals(previousMessage, EchoSpeechManager.lastSpokenMessage.value)
        ScreenCaptureService.isPaused = true
        assertNull(ScreenCaptureService.copyLatestFrame(IntArray(0)))
        assertEquals(0L, ScreenCaptureService.getLatestFrameTimestampMs())
    }

    @Test
    fun overlongSpeechCannotProduceDispatchableBoundary() {
        val timeline = SpeechSampleTimeline(1000L)
        repeat(470) { timeline.captured(512); timeline.speechActivity(true) }
        assertNull("A continuous request beyond 15 seconds must be rejected", timeline.finishUtterance(Long.MAX_VALUE))
        timeline.captured(512)
        timeline.speechActivity(true)
        assertTrue("A subsequent short utterance has its own boundary", timeline.finishUtterance(Long.MAX_VALUE) != null)
    }

    /** No AudioRecord, service start, microphone permission, or synthesized speech is used. */
    @Test
    fun bundledOfflineModelsLoadAndDecodeSyntheticSilence() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val factory = SpeechService()
        factory.extractModelFiles(context)
        val path = context.filesDir.absolutePath
        var recognizer: OnlineRecognizer? = null
        var vad: Vad? = null
        var stream: OnlineStream? = null
        try {
            val decoder = OnlineRecognizer(config = factory.buildOnlineRecognizerConfig(path))
            recognizer = decoder
            val detector = Vad(config = factory.buildVadModelConfig(path))
            vad = detector
            val input = decoder.createStream()
            stream = input
            val silence = FloatArray(512)
            val preRoll = ArrayDeque<FloatArray>(8)
            var inUtterance = false
            var decodedChunks = 0
            val timeline = SpeechSampleTimeline(1000L)
            repeat(100) {
                timeline.captured(silence.size)
                detector.acceptWaveform(silence)
                while (!detector.empty()) detector.pop()
                val speechNow = detector.isSpeechDetected()
                timeline.speechActivity(speechNow)
                if (!inUtterance) {
                    if (preRoll.size >= 8) preRoll.removeFirst()
                    preRoll.addLast(silence)
                    if (speechNow) {
                        inUtterance = true
                        while (preRoll.isNotEmpty()) input.acceptWaveform(preRoll.removeFirst(), 16000)
                    }
                } else {
                    input.acceptWaveform(silence, 16000)
                }
                while (decoder.isReady(input)) {
                    decoder.decode(input)
                    decodedChunks++
                    assertTrue("Silence inference must terminate", decodedChunks < 1000)
                }
            }
            assertFalse("Silence must not trigger VAD", detector.isSpeechDetected())
            assertFalse("VAD-gated silence must not open ASR utterance", inUtterance)
            assertEquals(0, decodedChunks)
            assertNull("Silence must produce no dispatchable utterance boundary", timeline.finishUtterance(4200L))
            assertEquals("", decoder.getResult(input).text.trim())
        } finally {
            stream?.release()
            recognizer?.release()
            vad?.release()
        }
    }
}
