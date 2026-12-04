package com.zephyrus.controller

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.Vad
import com.zephyrus.controller.nativecore.LifecycleState
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.speech.SpeechService
import com.zephyrus.controller.speech.SpeechSampleTimeline
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.min

/**
 * Generated offline speech fixtures exercise models -> Rust NLU -> local simulator.
 * This does not exercise a microphone, speaker, acoustic echo path, or human speech accuracy.
 * Fixture clocks are excluded from production speech-latency telemetry.
 */
@RunWith(AndroidJUnit4::class)
class SyntheticSpeechPipelineTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val deck = listOf("Valkyrie", "Fireball", "Knight", "Giant", "Archers", "Arrows", "Musketeer", "Mini P.E.K.K.A")

    @Test
    fun offlineGeneratedSpeechRecognizesPlaysAndCancelsInSimulator() {
        var engine: TextToSpeech? = null
        var recognizer: OnlineRecognizer? = null
        var detector: Vad? = null
        val fixtures = mutableListOf<File>()
        try {
            val initialized = CountDownLatch(1)
            val initStatus = AtomicInteger(TextToSpeech.ERROR)
            instrumentation.runOnMainSync {
                engine = TextToSpeech(context) { status ->
                    initStatus.set(status)
                    initialized.countDown()
                }
            }
            assertTrue("Offline TTS engine initialization timed out", initialized.await(30, TimeUnit.SECONDS))
            assertEquals("Installed TTS engine must initialize", TextToSpeech.SUCCESS, initStatus.get())
            val tts = checkNotNull(engine)
            val offline = tts.voices.orEmpty().filter {
                !it.isNetworkConnectionRequired && it.locale.language.equals("en", true) &&
                    it.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
            }.sortedWith(compareBy({ if (it.locale == Locale.US) 0 else 1 }, { it.name }))
            assertTrue("An installed offline English voice is required; no network fallback or skipped pass", offline.isNotEmpty())
            assertEquals(TextToSpeech.SUCCESS, tts.setVoice(offline.first()))
            assertFalse("Selected voice must remain offline", checkNotNull(tts.voice).isNetworkConnectionRequired)
            tts.setSpeechRate(0.9f)
            Log.i(TAG, "Synthetic fixture voice=${tts.voice.name}; acoustic accuracy and latency are not measured")

            // No Android recorder or SpeechService lifecycle is started. Use the production model
            // extraction/configuration and the same 512-sample VAD/stream/decode/endpoint sequence.
            val factory = SpeechService()
            factory.extractModelFiles(context)
            val decoder = OnlineRecognizer(config = factory.buildOnlineRecognizerConfig(context.filesDir.absolutePath))
            recognizer = decoder
            val vad = Vad(config = factory.buildVadModelConfig(context.filesDir.absolutePath))
            detector = vad

            assertTrue(ZephyrusNative.isLoaded)
            ZephyrusNative.initEngine(100L)
            ZephyrusNative.setMasterToggle(false, 101L)
            ZephyrusNative.stopSimulator()
            ZephyrusNative.onScreenLock(false, 102L)
            ZephyrusNative.setPermissions(false, false, false, false, false, 110L)
            ZephyrusNative.onForegroundPackage(context.packageName, 120L)
            val session = ZephyrusNative.setPracticeMode(true, 130L)
            assertEquals(LifecycleState.BATTLE_ACTIVE, session.state)
            assertTrue(ZephyrusNative.isSessionEligible(session.sessionId))
            assertFalse("Synthetic fixtures never authorize microphone capture", ZephyrusNative.isAudioAllowed())
            val cardJson = context.assets.open("card-data.json").bufferedReader().use { it.readText() }
            assertTrue(ZephyrusNative.loadCardDataJson(cardJson) > 0L)

            val phrases = listOf("Play Knight on the left", "Fireball right bridge", "Cancel",
                "What cards do I have", "How much elixir do I have", "Do not play Knight left", "Stop",
                "Play Knight left then Fireball right bridge")
            val recognized = phrases.mapIndexed { index, phrase ->
                val file = File.createTempFile("zephyrus_synthetic_${index}_", ".wav", context.cacheDir)
                fixtures.add(file)
                synthesizeFixture(tts, phrase, file, "fixture_$index")
                val transcript = recognizeFixture(decoder, vad, readMono16k(file))
                Log.i(TAG, "Synthetic speech input='$phrase'; actual ASR='$transcript'")
                transcript
            }

            assertPlay(recognized[0], "Knight", "left_bridge", 1000L)
            assertPlay(recognized[1], "Fireball", "right_bridge", 2000L)

            ZephyrusNative.startSimulatorJson(deck, initialElixir = 0, nowMs = 3000L)
            command(recognized[0], 3010L)
            assertEquals("Recognized play must actually enter the insufficient-elixir queue", 1,
                JSONArray(ZephyrusNative.getPendingQueueJson()).length())
            val cancelled = command(recognized[2], 3020L)
            assertEquals("CANCEL_PENDING", cancelled.getJSONObject("envelope").getJSONObject("intent").getString("kind"))
            assertEquals(0, JSONArray(ZephyrusNative.getPendingQueueJson()).length())
            ZephyrusNative.tickQueueJson(9000L)
            assertEquals("Cancelled command must never become a simulator play", 0,
                JSONObject(ZephyrusNative.getSimulatorSnapshotJson()).getJSONArray("play_log").length())
            assertEquals("QUERY_HAND", command(recognized[3], 9010L)
                .getJSONObject("envelope").getJSONObject("intent").getString("kind"))
            assertEquals("QUERY_ELIXIR", command(recognized[4], 9020L)
                .getJSONObject("envelope").getJSONObject("intent").getString("kind"))
            val negated = command(recognized[5], 9030L)
            assertTrue("A recognized negation must never dispatch a card", negated.isNull("dispatched_plan"))
            assertEquals(0, JSONArray(ZephyrusNative.getPendingQueueJson()).length())
            assertEquals(0, JSONObject(ZephyrusNative.getSimulatorSnapshotJson()).getJSONArray("play_log").length())
            ZephyrusNative.startSimulatorJson(deck, initialElixir = 10, nowMs = 9040L)
            val sequence = command(recognized[7], 9050L)
            assertEquals("SEQUENTIAL_PLAY", sequence.getJSONObject("envelope").getJSONObject("intent").getString("kind"))
            ZephyrusNative.tickQueueJson(9300L)
            val sequenceLog = JSONObject(ZephyrusNative.getSimulatorSnapshotJson()).getJSONArray("play_log")
            assertEquals(2, sequenceLog.length())
            assertEquals("Knight", sequenceLog.getJSONObject(0).getString("card"))
            assertEquals("Fireball", sequenceLog.getJSONObject(1).getString("card"))
            val stopped = command(recognized[6], 9400L)
            assertEquals("STOP_COMPANION", stopped.getJSONObject("envelope").getJSONObject("intent").getString("kind"))
            assertFalse(ZephyrusNative.isSessionEligible(session.sessionId))
            assertFalse(JSONObject(ZephyrusNative.getSimulatorSnapshotJson()).getBoolean("active"))
            Log.i(TAG, "Synthetic fixture pipeline verified card plays, cancellation, hand/elixir queries, negation, ordered sequence and stop")
        } finally {
            ZephyrusNative.setMasterToggle(false, 10_000L)
            ZephyrusNative.stopSimulator()
            try {
                recognizer?.release()
            } finally {
                try {
                    detector?.release()
                } finally {
                    try {
                        instrumentation.runOnMainSync { engine?.stop(); engine?.shutdown() }
                    } finally {
                        fixtures.forEach { file ->
                            check(file.delete() || !file.exists()) { "Synthetic fixture cleanup failed" }
                        }
                    }
                }
            }
        }
    }

    private fun synthesizeFixture(engine: TextToSpeech, phrase: String, file: File, id: String) {
        val finished = CountDownLatch(1)
        val failure = AtomicReference<String?>(null)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) { if (utteranceId == id) finished.countDown() }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId == id) { failure.set("Offline file synthesis failed"); finished.countDown() }
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId == id) { failure.set("Offline file synthesis error=$errorCode"); finished.countDown() }
            }
        })
        assertEquals(TextToSpeech.SUCCESS, engine.synthesizeToFile(phrase, Bundle(), file, id))
        assertTrue("Offline synthesis timed out for '$phrase'", finished.await(30, TimeUnit.SECONDS))
        assertEquals(null, failure.get())
        assertTrue("Synthesized fixture must contain audio", file.length() > 44L)
    }

    private fun recognizeFixture(recognizer: OnlineRecognizer, vad: Vad, speech: FloatArray): String {
        val stream = recognizer.createStream(SpeechService().buildStreamHotwords(deck))
        try {
            vad.reset()
            var hadSpeech = false
            val completed = mutableListOf<String>()
            val timeline = SpeechSampleTimeline(1L)
            val preRoll = ArrayDeque<FloatArray>(16)
            var inUtterance = false
            // Padding is synthetic silence, never host microphone input.
            val samples = FloatArray(4000 + speech.size + 40000)
            speech.copyInto(samples, 4000)
            var offset = 0
            var decodeCount = 0
            while (offset < samples.size) {
                val chunk = samples.copyOfRange(offset, min(offset + 512, samples.size))
                offset += chunk.size
                timeline.captured(chunk.size)
                vad.acceptWaveform(chunk)
                hadSpeech = hadSpeech || vad.isSpeechDetected()
                while (!vad.empty()) {
                    hadSpeech = true
                    val segment = vad.front()
                    timeline.completedVadSegment(segment.start, segment.samples.size)
                    vad.pop()
                }
                val speechNow = vad.isSpeechDetected()
                timeline.speechActivity(speechNow)
                if (!inUtterance) {
                    if (preRoll.size >= 16) preRoll.removeFirst()
                    preRoll.addLast(chunk)
                    if (!speechNow) continue
                    inUtterance = true
                    while (preRoll.isNotEmpty()) stream.acceptWaveform(preRoll.removeFirst(), 16000)
                } else {
                    stream.acceptWaveform(chunk, 16000)
                }
                while (recognizer.isReady(stream)) {
                    recognizer.decode(stream)
                    check(++decodeCount < 5000) { "Streaming decode did not terminate" }
                }
                if (recognizer.isEndpoint(stream) && !speechNow) {
                    val boundaries = timeline.finishUtterance(Long.MAX_VALUE)
                    // Match production: an ASR endpoint without new VAD speech is never an input.
                    if (boundaries != null) {
                        recognizer.getResult(stream).text.trim().lowercase(Locale.ROOT)
                            .takeIf { it.isNotBlank() }?.let { completed.add(it) }
                    }
                    recognizer.reset(stream)
                    preRoll.clear()
                    inUtterance = false
                }
            }
            assertTrue("Generated speech must be detected by actual Silero VAD", hadSpeech)
            assertTrue("Actual Zipformer must decode fixture chunks", decodeCount > 0)
            assertEquals("Each fixture must produce exactly one stable nonblank endpoint: $completed", 1, completed.size)
            return completed.single()
        } finally {
            stream.release()
        }
    }

    private fun assertPlay(transcript: String, card: String, zone: String, nowMs: Long) {
        ZephyrusNative.startSimulatorJson(deck, initialElixir = 10, nowMs = nowMs)
        val result = command(transcript, nowMs + 10L)
        assertTrue("Generated speech may execute only inside simulator", result.getBoolean("use_simulator"))
        val plan = result.getJSONObject("dispatched_plan")
        assertEquals(card, plan.getString("card"))
        assertEquals(zone, plan.getString("zone"))
        ZephyrusNative.tickQueueJson(nowMs + 250L)
        val log = JSONObject(ZephyrusNative.getSimulatorSnapshotJson()).getJSONArray("play_log")
        assertEquals(1, log.length())
        assertEquals(card, log.getJSONObject(0).getString("card"))
        assertEquals(zone, log.getJSONObject(0).getString("zone"))
    }

    private fun command(transcript: String, nowMs: Long) = JSONObject(
        // Generated fixture timing is not a production microphone latency sample.
        ZephyrusNative.handleTranscriptJson(transcript, deck, 0L, 0L, 0L, nowMs,
            sourceSessionId = ZephyrusNative.currentSessionId(), requireAudio = false)
    )

    private fun readMono16k(file: File): FloatArray {
        val bytes = file.readBytes()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        fun text(at: Int) = String(bytes, at, 4, Charsets.US_ASCII)
        check(bytes.size >= 12 && text(0) == "RIFF" && text(8) == "WAVE") { "Expected PCM WAV from offline TTS" }
        var format = 0
        var channels = 0
        var rate = 0
        var bits = 0
        var dataOffset = -1
        var dataSize = 0
        var cursor = 12
        while (cursor + 8 <= bytes.size) {
            val size = buffer.getInt(cursor + 4).toLong() and 0xffffffffL
            val available = min(size, (bytes.size - cursor - 8).toLong()).toInt()
            when (text(cursor)) {
                "fmt " -> {
                    check(available >= 16)
                    format = buffer.getShort(cursor + 8).toInt() and 0xffff
                    channels = buffer.getShort(cursor + 10).toInt() and 0xffff
                    rate = buffer.getInt(cursor + 12)
                    bits = buffer.getShort(cursor + 22).toInt() and 0xffff
                }
                "data" -> { dataOffset = cursor + 8; dataSize = available }
            }
            val next = cursor.toLong() + 8L + size + (size and 1L)
            if (next > bytes.size || next <= cursor) break
            cursor = next.toInt()
        }
        check(dataOffset >= 0 && rate in 8000..96000 && channels in 1..2 &&
            ((format == 1 && bits == 16) || (format == 3 && bits == 32))) {
            "Unsupported generated WAV: format=$format channels=$channels rate=$rate bits=$bits"
        }
        val width = bits / 8
        val frameCount = dataSize / (width * channels)
        check(frameCount > 0)
        val mono = FloatArray(frameCount) { frame ->
            var sum = 0f
            repeat(channels) { channel ->
                val at = dataOffset + (frame * channels + channel) * width
                sum += if (format == 1) buffer.getShort(at) / 32768f else buffer.getFloat(at)
            }
            (sum / channels).coerceIn(-1f, 1f)
        }
        val outputSize = (frameCount.toLong() * 16000L / rate).toInt()
        return FloatArray(outputSize) { index ->
            val source = index.toDouble() * rate / 16000.0
            val left = source.toInt().coerceAtMost(mono.lastIndex)
            val right = (left + 1).coerceAtMost(mono.lastIndex)
            val fraction = (source - left).toFloat()
            mono[left] + (mono[right] - mono[left]) * fraction
        }
    }

    companion object { private const val TAG = "ZephyrusSyntheticSpeech" }
}
