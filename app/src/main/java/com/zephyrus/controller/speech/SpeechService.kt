package com.zephyrus.controller.speech

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ActivityCompat
import com.k2fsa.sherpa.onnx.*
import com.zephyrus.controller.R
import com.zephyrus.controller.deck.DeckManager
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.nativecore.ZephyrusNative
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

data class SpeechRecognitionEvent(
    val text: String,
    val onsetMs: Long,
    val endpointMs: Long,
    val recognitionDoneMs: Long,
    val isPartial: Boolean,
    val sessionId: Long = 0L
)

/**
 * Estimates VAD boundaries from PCM positions anchored to recorder start. This is not
 * an acoustic ground-truth timestamp; it includes recorder-clock/driver uncertainty.
 */
internal class SpeechSampleTimeline(
    private val captureStartedMs: Long,
    private val sampleRate: Int = 16000
) {
    private var capturedSamples = 0L
    private var currentChunkStart = 0L
    private var vadOriginSample = 0L
    private var utteranceFloorSample = 0L
    private var onsetSample: Long? = null
    private var completedOnsetSample: Long? = null
    private var completedEndSample: Long? = null
    private var activeEndSample: Long? = null

    fun captured(sampleCount: Int) {
        require(sampleCount >= 0)
        currentChunkStart = capturedSamples
        capturedSamples += sampleCount
    }

    fun resetVad() {
        vadOriginSample = capturedSamples
        clearUtterance()
    }

    fun completedVadSegment(startSample: Int, sampleCount: Int) {
        if (startSample < 0 || sampleCount <= 0) return
        val start = vadOriginSample + startSample
        val end = start + sampleCount
        if (end <= utteranceFloorSample || end > capturedSamples) return
        val boundedStart = start.coerceAtLeast(utteranceFloorSample)
        completedOnsetSample = minOf(completedOnsetSample ?: boundedStart, boundedStart)
        completedEndSample = maxOf(completedEndSample ?: end, end)
    }

    fun speechActivity(active: Boolean) {
        if (!active) return
        onsetSample = onsetSample ?: currentChunkStart.coerceAtLeast(utteranceFloorSample)
        activeEndSample = capturedSamples
        // A newer active segment supersedes the completed boundary from a previous pause.
        completedEndSample = null
    }

    fun isUtteranceTooLong(): Boolean {
        val onset = completedOnsetSample ?: onsetSample ?: return false
        val end = completedEndSample ?: activeEndSample ?: return false
        return end - onset >= sampleRate.toLong() * 15L
    }

    /** Returns estimated onset/end; missing VAD evidence cannot become measured speech. */
    fun finishUtterance(recognitionDoneMs: Long): Pair<Long, Long>? {
        val onset = completedOnsetSample ?: onsetSample
        val end = completedEndSample ?: activeEndSample
        val result = if (onset != null && end != null && !isUtteranceTooLong()) {
            val onsetMs = sampleTimeMs(onset).coerceAtMost(recognitionDoneMs)
            onsetMs to sampleTimeMs(end).coerceIn(onsetMs, recognitionDoneMs)
        } else null
        clearUtterance()
        return result
    }

    private fun sampleTimeMs(sample: Long): Long = captureStartedMs + sample * 1000L / sampleRate

    private fun clearUtterance() {
        utteranceFloorSample = capturedSamples
        onsetSample = null
        completedOnsetSample = null
        completedEndSample = null
        activeEndSample = null
    }
}

/**
 * Game-scoped offline streaming speech recognizer using Silero VAD (int8) +
 * streaming English Zipformer (int8) with output-aware echo gating.
 */
class SpeechService : Service() {

    companion object {
        private const val TAG = "ZephyrusVoice"
        private const val CHANNEL_ID = "zephyrus_speech"
        private const val NOTIFICATION_ID = 1002
        private const val SAMPLE_RATE = 16000
        private const val STREAM_MODEL_DIR = "sherpa-onnx-streaming-zipformer-en-2023-06-26"
        private const val VAD_MODEL_ASSET = "silero_vad.int8.onnx"
        private val modelExtractionLock = Any()

        @Volatile var instance: SpeechService? = null
            private set

        @Volatile
        var vadThreshold: Float = 0.5f
    }

    private val handler = Handler(Looper.getMainLooper())
    private val resourceLock = Any()
    private val listenGeneration = AtomicLong(0L)
    @Volatile private var destroyed = false
    private var serviceSessionId = 0L
    private var isModelLoading = false

    private var vad: Vad? = null
    private var onlineRecognizer: OnlineRecognizer? = null
    private var audioRecord: AudioRecord? = null
    private var aec: AcousticEchoCanceler? = null
    private var recordingThread: Thread? = null

    @Volatile
    private var isListening = false

    @Volatile
    private var isModelLoaded = false

    private val hotwordsRevision = AtomicLong(0L)

    @Volatile
    var isVoiceActivityDetected = false
        private set

    var onTranscript: ((text: String, latencyMs: Long) -> Unit)? = null
    var onRecognitionEvent: ((SpeechRecognitionEvent) -> Unit)? = null
    var onPartialTranscript: ((String) -> Unit)? = null
    var onReady: (() -> Unit)? = null
        set(value) {
            field = value
            if (value != null && isReady()) {
                handler.post { if (!destroyed && isReady() && onReady === value) value() }
            }
        }

    fun isReady(): Boolean = isModelLoaded
    fun isActivelyListening(): Boolean = isListening

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        serviceSessionId = ZephyrusNative.currentSessionId()
        SentinelController.onSpeechServiceCreated(this)
        Log.i(TAG, "SpeechService created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        try {
            startForeground(NOTIFICATION_ID, buildNotification())
        } catch (e: RuntimeException) {
            postServiceError("Microphone service could not start: ${e.javaClass.simpleName}", serviceSessionId)
            stopSelf()
            return START_NOT_STICKY
        }
        synchronized(resourceLock) {
            if (destroyed || isModelLoaded || isModelLoading) return START_NOT_STICKY
            isModelLoading = true
        }
        thread(name = "Zephyrus-ModelLoad") {
            loadModels()
        }
        return START_NOT_STICKY
    }

    private fun loadModels() {
        var loadedVad: Vad? = null
        var loadedRecognizer: OnlineRecognizer? = null
        try {
            val startTime = SystemClock.elapsedRealtime()
            synchronized(modelExtractionLock) { extractModelFiles(application) }
            if (destroyed || !ZephyrusNative.isSessionEligible(serviceSessionId)) return
            val filesDir = application.filesDir.absolutePath

            val vadConfig = buildVadModelConfig(filesDir)
            loadedVad = Vad(config = vadConfig)

            val recognizerConfig = buildOnlineRecognizerConfig(filesDir)
            loadedRecognizer = OnlineRecognizer(config = recognizerConfig)
            synchronized(resourceLock) {
                if (destroyed || !ZephyrusNative.isSessionEligible(serviceSessionId)) return
                vad = loadedVad
                onlineRecognizer = loadedRecognizer
                loadedVad = null
                loadedRecognizer = null
                isModelLoaded = true
            }

            val elapsed = SystemClock.elapsedRealtime() - startTime
            Log.i(TAG, "Streaming Zipformer + Silero VAD loaded in ${elapsed}ms")

            handler.post { if (!destroyed && isReady()) onReady?.invoke() }
        } catch (e: Throwable) {
            Log.e(TAG, "STT model load failed: ${e.message}", e)
            isModelLoaded = false
            postServiceError("Offline speech models could not load", serviceSessionId)
        } finally {
            loadedRecognizer?.release()
            loadedVad?.release()
            synchronized(resourceLock) { isModelLoading = false }
        }
    }

    internal fun buildVadModelConfig(filesDir: String) = VadModelConfig(
        sileroVadModelConfig = SileroVadModelConfig(
            model = "$filesDir/$VAD_MODEL_ASSET",
            minSilenceDuration = 0.22f,
            minSpeechDuration = 0.20f,
            threshold = vadThreshold.coerceIn(0.25f, 0.85f),
            windowSize = 512,
        ),
        sampleRate = SAMPLE_RATE,
    )

    internal fun buildOnlineRecognizerConfig(filesDir: String): OnlineRecognizerConfig {
        val modelDir = "$filesDir/$STREAM_MODEL_DIR"
        return OnlineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = "$modelDir/encoder-epoch-99-avg-1-chunk-16-left-128.int8.onnx",
                    decoder = "$modelDir/decoder-epoch-99-avg-1-chunk-16-left-128.int8.onnx",
                    joiner = "$modelDir/joiner-epoch-99-avg-1-chunk-16-left-128.int8.onnx",
                ),
                tokens = "$modelDir/tokens.txt",
                numThreads = 2,
                debug = false,
                provider = "cpu",
                // Let the native runtime read the model's architecture metadata.
                modelType = "",
                modelingUnit = "bpe",
                bpeVocab = "$filesDir/voice_bpe.vocab",
            ),
            endpointConfig = EndpointConfig(
                rule1 = EndpointRule(false, 1.8f, 0.0f),
                // Allow Zipformer's chunk lookahead to flush final tokens after speech ends.
                rule2 = EndpointRule(true, 0.40f, 0.0f),
                rule3 = EndpointRule(false, 0.0f, 15.0f),
            ),
            enableEndpoint = true,
            decodingMethod = "modified_beam_search",
            maxActivePaths = 4,
            hotwordsFile = "$filesDir/hotwords.txt",
            hotwordsScore = 1.5f,
        )
    }

    fun reloadHotwords() {
        hotwordsRevision.incrementAndGet()
    }

    internal fun buildStreamHotwords(cards: List<String>): String = cards.take(8)
        .map { name -> name.replace(".", "").replace("-", " ")
            .replace(Regex("[^A-Za-z0-9 ]"), "").uppercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ").trim().take(64) }
        .filter { it.isNotEmpty() }.distinct().joinToString("/") { "$it :1.8" }

    internal fun extractModelFiles(context: Context) {
        val assetFiles = listOf(
            VAD_MODEL_ASSET,
            "hotwords.txt",
            "voice_bpe.vocab",
            "$STREAM_MODEL_DIR/encoder-epoch-99-avg-1-chunk-16-left-128.int8.onnx",
            "$STREAM_MODEL_DIR/decoder-epoch-99-avg-1-chunk-16-left-128.int8.onnx",
            "$STREAM_MODEL_DIR/joiner-epoch-99-avg-1-chunk-16-left-128.int8.onnx",
            "$STREAM_MODEL_DIR/tokens.txt",
        )
        for (assetPath in assetFiles) {
            val outFile = File(context.filesDir, assetPath)
            outFile.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input ->
                // Every dependency must be present; interrupted extraction is replaced atomically.
                val temporary = File(outFile.parentFile, "${outFile.name}.partial")
                temporary.outputStream().use { output ->
                    input.copyTo(output)
                }
                check(temporary.length() > 0L && temporary.renameTo(outFile)) {
                    "Unable to extract $assetPath"
                }
            }
        }
    }

    fun startListening() {
        synchronized(resourceLock) {
            if (destroyed || isListening || recordingThread != null || !isModelLoaded) return
            val sessionId = ZephyrusNative.currentSessionId()
            if (!ZephyrusNative.isAudioAllowed() || !ZephyrusNative.isSessionEligible(sessionId)) return
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) return

            var rec: AudioRecord? = null
            var localAec: AcousticEchoCanceler? = null
            try {
                val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                check(minBuf > 0) { "Unsupported microphone format" }
                fun createRecorder(source: Int) = AudioRecord(source, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2)
                rec = createRecorder(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                if (rec.state != AudioRecord.STATE_INITIALIZED) {
                    rec.release()
                    rec = createRecorder(MediaRecorder.AudioSource.MIC)
                }
                check(rec.state == AudioRecord.STATE_INITIALIZED) { "Microphone initialization failed" }
                val recorder = rec
                if (AcousticEchoCanceler.isAvailable()) {
                    localAec = runCatching {
                        AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true }
                    }.getOrNull()
                }
                // Permission/session may change while Android creates the recording resources.
                if (!ZephyrusNative.isAudioAllowed() || !ZephyrusNative.isSessionEligible(sessionId)) {
                    localAec?.release()
                    recorder.release()
                    return
                }
                recorder.startRecording()
                val captureStartedMs = SystemClock.elapsedRealtime()
                check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                audioRecord = recorder
                aec = localAec
                val generation = listenGeneration.incrementAndGet()
                isListening = true
                val recognizer = checkNotNull(onlineRecognizer)
                val detector = checkNotNull(vad)
                recordingThread = thread(start = false, name = "Zephyrus-AudioLoop") {
                    processStreamingAudio(recorder, recognizer, detector, sessionId, generation, captureStartedMs)
                }.also { it.start() }
            } catch (e: RuntimeException) {
                runCatching { localAec?.release() }
                runCatching { rec?.release() }
                isListening = false
                postServiceError("Microphone unavailable: ${e.javaClass.simpleName}", sessionId)
            }
        }
    }

    fun stopListening() {
        synchronized(resourceLock) {
            listenGeneration.incrementAndGet()
            isListening = false
            isVoiceActivityDetected = false
            // Stop first to unblock read. The recording thread owns release and the model handles.
            runCatching { audioRecord?.stop() }
        }
    }

    private fun isCurrentListening(sessionId: Long, generation: Long): Boolean =
        !destroyed && isListening && listenGeneration.get() == generation &&
            ZephyrusNative.isSessionEligible(sessionId) && ZephyrusNative.isAudioAllowed()

    private fun processStreamingAudio(
        recorder: AudioRecord,
        recognizer: OnlineRecognizer,
        detector: Vad,
        sessionId: Long,
        generation: Long,
        captureStartedMs: Long
    ) {
        var stream: OnlineStream? = null
        try {
            var streamRevision = hotwordsRevision.get()
            var activeStream = recognizer.createStream(buildStreamHotwords(DeckManager.currentDeck.map { it.name }))
            stream = activeStream
            detector.reset()
            val shortBuf = ShortArray(512)
            val floatBuf = FloatArray(512)
            val preRollCapacity = 16
            val preRollSlots = Array(preRollCapacity) { FloatArray(shortBuf.size) }
            val preRollLengths = IntArray(preRollCapacity)
            var preRollHead = 0
            var preRollCount = 0
            val timeline = SpeechSampleTimeline(captureStartedMs, SAMPLE_RATE)
            var inUtterance = false
            var lastPartial = ""
            var echoWasGated = false
            while (isCurrentListening(sessionId, generation)) {
                val readCount = recorder.read(shortBuf, 0, shortBuf.size)
                // Never feed audio read across a session exit or revoke into either model.
                if (!isCurrentListening(sessionId, generation)) break
                if (readCount < 0) error("Microphone read failed: $readCount")
                if (readCount == 0) continue
                timeline.captured(readCount)
                if (streamRevision != hotwordsRevision.get()) {
                    streamRevision = hotwordsRevision.get()
                    activeStream.release()
                    activeStream = recognizer.createStream(buildStreamHotwords(DeckManager.currentDeck.map { it.name }))
                    stream = activeStream
                    detector.reset()
                    timeline.resetVad()
                    preRollHead = 0
                    preRollCount = 0
                    inUtterance = false
                    lastPartial = ""
                    isVoiceActivityDetected = false
                    continue
                }
                if (EchoSpeechManager.shouldGateMicrophone()) {
                    if (!echoWasGated) {
                        recognizer.reset(activeStream)
                        detector.reset()
                        timeline.resetVad()
                        preRollHead = 0
                        preRollCount = 0
                        inUtterance = false
                    }
                    echoWasGated = true
                    isVoiceActivityDetected = false
                    lastPartial = ""
                    continue
                }
                // Discard the first read after playback: it can contain buffered output audio.
                if (echoWasGated) {
                    echoWasGated = false
                    timeline.resetVad()
                    preRollHead = 0
                    preRollCount = 0
                    inUtterance = false
                    continue
                }
                for (i in 0 until readCount) floatBuf[i] = shortBuf[i] / 32768.0f
                val samples = if (readCount == floatBuf.size) floatBuf else floatBuf.copyOf(readCount)
                detector.acceptWaveform(samples)
                // Read sample boundaries before freeing completed VAD segments. Using callback
                // delivery time here would hide endpoint silence and model decode delay.
                while (!detector.empty()) {
                    val segment = detector.front()
                    timeline.completedVadSegment(segment.start, segment.samples.size)
                    detector.pop()
                }
                val speechNow = detector.isSpeechDetected()
                timeline.speechActivity(speechNow)
                isVoiceActivityDetected = speechNow
                if (timeline.isUtteranceTooLong()) {
                    postServiceError("Spoken request exceeded 15 seconds. Stop and restart voice practice with a shorter command.", sessionId)
                    break
                }
                if (!isCurrentListening(sessionId, generation)) break
                if (!inUtterance) {
                    val writeIdx = if (preRollCount == preRollCapacity) {
                        val oldest = preRollHead
                        preRollHead = (preRollHead + 1) % preRollCapacity
                        oldest
                    } else {
                        val tail = (preRollHead + preRollCount) % preRollCapacity
                        preRollCount++
                        tail
                    }
                    System.arraycopy(samples, 0, preRollSlots[writeIdx], 0, readCount)
                    preRollLengths[writeIdx] = readCount
                    if (!speechNow) continue
                    inUtterance = true
                    while (preRollCount > 0 && isCurrentListening(sessionId, generation)) {
                        val slot = preRollSlots[preRollHead]
                        val slotLen = preRollLengths[preRollHead]
                        preRollHead = (preRollHead + 1) % preRollCapacity
                        preRollCount--
                        val chunk = if (slotLen == slot.size) slot else slot.copyOf(slotLen)
                        activeStream.acceptWaveform(chunk, SAMPLE_RATE)
                    }
                } else {
                    activeStream.acceptWaveform(samples, SAMPLE_RATE)
                }
                while (isCurrentListening(sessionId, generation) && recognizer.isReady(activeStream)) {
                    recognizer.decode(activeStream)
                }
                if (!isCurrentListening(sessionId, generation)) break
                val text = recognizer.getResult(activeStream).text.trim().lowercase(Locale.ROOT)
                val resultRevision = streamRevision
                if (text.isNotEmpty() && text != lastPartial) {
                    lastPartial = text
                    handler.post {
                        if (isCurrentListening(sessionId, generation) && resultRevision == hotwordsRevision.get() &&
                            !EchoSpeechManager.shouldGateMicrophone()) {
                            onPartialTranscript?.invoke(text)
                        }
                    }
                }
                if (recognizer.isEndpoint(activeStream) && !speechNow) {
                    recognizer.reset(activeStream)
                    preRollHead = 0
                    preRollCount = 0
                    inUtterance = false
                    lastPartial = ""
                    isVoiceActivityDetected = false
                    val doneMs = SystemClock.elapsedRealtime()
                    val boundaries = timeline.finishUtterance(doneMs) ?: continue
                    val onset = boundaries.first
                    val endpointMs = boundaries.second
                    if (text.isBlank() || EchoSpeechManager.isSelfEchoTranscript(text)) continue
                    val event = SpeechRecognitionEvent(text, onset, endpointMs, doneMs, false, sessionId)
                    handler.post {
                        if (isCurrentListening(sessionId, generation) && resultRevision == hotwordsRevision.get() &&
                            !EchoSpeechManager.shouldGateMicrophone() && !EchoSpeechManager.isSelfEchoTranscript(text)) {
                            // Rich callback is authoritative; legacy callback is only a fallback.
                            val receiver = onRecognitionEvent
                            if (receiver != null) receiver(event)
                            else onTranscript?.invoke(text, (doneMs - endpointMs).coerceAtLeast(1L))
                        }
                    }
                }
            }
        } catch (e: Throwable) {
            if (isCurrentListening(sessionId, generation)) {
                Log.e(TAG, "Offline speech stopped", e)
                postServiceError("Offline speech capture failed", sessionId)
            }
        } finally {
            runCatching { stream?.release() }
            synchronized(resourceLock) {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                runCatching { aec?.release() }
                aec = null
                audioRecord = null
                recordingThread = null
                isListening = false
                isVoiceActivityDetected = false
                if (destroyed) releaseModelsLocked()
            }
        }
    }

    private fun releaseModelsLocked() {
        onlineRecognizer?.release()
        onlineRecognizer = null
        vad?.release()
        vad = null
        isModelLoaded = false
    }

    private fun postServiceError(detail: String, sessionId: Long) {
        handler.post {
            if (!destroyed && ZephyrusNative.isSessionEligible(sessionId)) {
                SentinelController.onSpeechServiceError(detail)
            }
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "ZEPHYRUS Voice Engine",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Game-scoped offline voice recognition"
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(SentinelController.ACTION_EMERGENCY_STOP).setPackage(packageName)
        val stopPending = PendingIntent.getBroadcast(
            this,
            2002,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Game-scoped offline voice active")
            .setSmallIcon(R.drawable.ic_zephyrus_notification)
            .addAction(Notification.Action.Builder(null, "Emergency Stop", stopPending).build())
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        destroyed = true
        onReady = null
        onRecognitionEvent = null
        onTranscript = null
        onPartialTranscript = null
        handler.removeCallbacksAndMessages(null)
        stopListening()
        synchronized(resourceLock) {
            // A native decode cannot safely be freed while its worker still uses it.
            if (recordingThread == null) releaseModelsLocked()
        }
        if (instance === this) instance = null
        super.onDestroy()
        SentinelController.onSpeechServiceDestroyed()
        Log.i(TAG, "SpeechService destroyed")
    }
}
