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
import kotlin.concurrent.thread

data class SpeechRecognitionEvent(
    val text: String,
    val onsetMs: Long,
    val endpointMs: Long,
    val recognitionDoneMs: Long,
    val isPartial: Boolean
)

/**
 * Game-scoped offline streaming speech recognizer using Silero VAD (int8) +
 * streaming English Zipformer (20M int8) with output-aware echo gating.
 */
class SpeechService : Service() {

    companion object {
        private const val TAG = "ZephyrusVoice"
        private const val CHANNEL_ID = "zephyrus_speech"
        private const val NOTIFICATION_ID = 1002
        private const val SAMPLE_RATE = 16000
        private const val STREAM_MODEL_DIR = "sherpa-onnx-streaming-zipformer-en-20M-2023-02-17-mobile"
        private const val VAD_MODEL_ASSET = "silero_vad.int8.onnx"

        var instance: SpeechService? = null
            private set

        @Volatile
        var vadThreshold: Float = 0.5f
    }

    private val handler = Handler(Looper.getMainLooper())

    private var vad: Vad? = null
    private var onlineRecognizer: OnlineRecognizer? = null
    private var audioRecord: AudioRecord? = null
    private var aec: AcousticEchoCanceler? = null
    private var recordingThread: Thread? = null

    @Volatile
    private var isListening = false

    @Volatile
    private var isModelLoaded = false

    @Volatile
    private var isReloadingHotwords = false

    @Volatile
    var isVoiceActivityDetected = false
        private set

    var onTranscript: ((text: String, latencyMs: Long) -> Unit)? = null
    var onRecognitionEvent: ((SpeechRecognitionEvent) -> Unit)? = null
    var onPartialTranscript: ((String) -> Unit)? = null

    fun isReady(): Boolean = isModelLoaded
    fun isActivelyListening(): Boolean = isListening

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        Log.i(TAG, "SpeechService created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        thread(name = "Zephyrus-ModelLoad") {
            loadModels()
        }
        return START_NOT_STICKY
    }

    private fun loadModels() {
        if (isModelLoaded) return
        try {
            val startTime = SystemClock.elapsedRealtime()
            extractModelFiles(application)
            val filesDir = application.filesDir.absolutePath

            val vadConfig = VadModelConfig(
                sileroVadModelConfig = SileroVadModelConfig(
                    model = "$filesDir/$VAD_MODEL_ASSET",
                    minSilenceDuration = 0.22f,
                    minSpeechDuration = 0.20f,
                    threshold = vadThreshold.coerceIn(0.25f, 0.85f),
                    windowSize = 512,
                ),
                sampleRate = SAMPLE_RATE,
            )
            vad = Vad(config = vadConfig)

            val recognizerConfig = buildOnlineRecognizerConfig(filesDir)
            onlineRecognizer = OnlineRecognizer(config = recognizerConfig)
            isModelLoaded = true

            val elapsed = SystemClock.elapsedRealtime() - startTime
            Log.i(TAG, "Streaming Zipformer + Silero VAD loaded in ${elapsed}ms")

            if (ZephyrusNative.isAudioAllowed() && !isListening) {
                startListening()
            }
        } catch (e: Exception) {
            Log.e(TAG, "STT model load failed: ${e.message}", e)
            isModelLoaded = false
            SentinelController.init(applicationContext)
        }
    }

    private fun buildOnlineRecognizerConfig(filesDir: String): OnlineRecognizerConfig {
        val modelDir = "$filesDir/$STREAM_MODEL_DIR"
        return OnlineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = "$modelDir/encoder-epoch-99-avg-1.int8.onnx",
                    decoder = "$modelDir/decoder-epoch-99-avg-1.onnx",
                    joiner = "$modelDir/joiner-epoch-99-avg-1.int8.onnx",
                ),
                tokens = "$modelDir/tokens.txt",
                numThreads = 2,
                debug = false,
                provider = "cpu",
                modelType = "zipformer",
            ),
            endpointConfig = EndpointConfig(
                rule1 = EndpointRule(false, 1.8f, 0.0f),
                rule2 = EndpointRule(true, 0.55f, 0.0f),
                rule3 = EndpointRule(false, 0.0f, 15.0f),
            ),
            enableEndpoint = true,
            decodingMethod = "greedy_search",
            maxActivePaths = 4,
        )
    }

    fun reloadHotwords() {
        if (!isModelLoaded || isReloadingHotwords) return
        thread(name = "Zephyrus-HotwordsReload") {
            isReloadingHotwords = true
            try {
                // Streaming greedy decoder stays warm; deck hotwords are applied in Rust IntentEngine biasing.
                Log.i(TAG, "Deck vocabulary synchronized (${DeckManager.currentDeck.size} cards)")
            } finally {
                isReloadingHotwords = false
            }
        }
    }

    private fun extractModelFiles(context: Context) {
        val modelOutDir = File(context.filesDir, STREAM_MODEL_DIR)
        val encoderFile = File(modelOutDir, "encoder-epoch-99-avg-1.int8.onnx")
        val vadFile = File(context.filesDir, VAD_MODEL_ASSET)
        if (encoderFile.exists() && vadFile.exists()) return

        modelOutDir.mkdirs()
        val assetFiles = listOf(
            VAD_MODEL_ASSET,
            "hotwords.txt",
            "$STREAM_MODEL_DIR/encoder-epoch-99-avg-1.int8.onnx",
            "$STREAM_MODEL_DIR/decoder-epoch-99-avg-1.onnx",
            "$STREAM_MODEL_DIR/joiner-epoch-99-avg-1.int8.onnx",
            "$STREAM_MODEL_DIR/tokens.txt",
        )
        for (assetPath in assetFiles) {
            val outFile = File(context.filesDir, assetPath)
            outFile.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }
    }

    fun startListening() {
        if (isListening || !isModelLoaded) return
        if (!ZephyrusNative.isAudioAllowed()) {
            Log.w(TAG, "STT start blocked: session not eligible for audio capture")
            return
        }
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val source = MediaRecorder.AudioSource.VOICE_COMMUNICATION
        audioRecord = AudioRecord(
            source,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2
        )
        if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord?.release()
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        }
        if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord init failed")
            return
        }

        val rec = audioRecord!!
        if (AcousticEchoCanceler.isAvailable()) {
            aec = AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true }
        }

        rec.startRecording()
        isListening = true
        vad?.reset()

        recordingThread = thread(name = "Zephyrus-AudioLoop") {
            processStreamingAudio()
        }
        Log.i(TAG, "Streaming listening started")
    }

    fun stopListening() {
        if (!isListening) return
        isListening = false
        isVoiceActivityDetected = false
        try {
            recordingThread?.join(800)
        } catch (_: InterruptedException) {
        }
        recordingThread = null
        try {
            aec?.release()
        } catch (_: Exception) {
        }
        aec = null
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null
        Log.i(TAG, "Streaming listening stopped")
    }

    private fun processStreamingAudio() {
        val chunkSize = 512
        val shortBuf = ShortArray(chunkSize)
        val floatBuf = FloatArray(chunkSize)
        val recognizer = onlineRecognizer ?: return
        val stream = recognizer.createStream()
        var speechOnsetMs = 0L
        var lastPartial = ""

        try {
            while (isListening && ZephyrusNative.isAudioAllowed()) {
                val readCount = audioRecord?.read(shortBuf, 0, shortBuf.size) ?: break
                if (readCount <= 0) continue

                // Gate microphone frames while ZEPHYRUS TTS is speaking to prevent self-recognition
                if (EchoSpeechManager.shouldGateMicrophone()) {
                    isVoiceActivityDetected = false
                    continue
                }

                for (i in 0 until readCount) {
                    floatBuf[i] = shortBuf[i] / 32768.0f
                }

                vad?.acceptWaveform(if (readCount == chunkSize) floatBuf else floatBuf.copyOf(readCount))
                val speechNow = vad?.isSpeechDetected() == true
                if (speechNow && !isVoiceActivityDetected) {
                    speechOnsetMs = SystemClock.elapsedRealtime()
                }
                isVoiceActivityDetected = speechNow

                stream.acceptWaveform(if (readCount == chunkSize) floatBuf else floatBuf.copyOf(readCount), SAMPLE_RATE)
                while (recognizer.isReady(stream)) {
                    recognizer.decode(stream)
                }

                val currentText = recognizer.getResult(stream).text.trim().lowercase()
                if (currentText.isNotEmpty() && currentText != lastPartial) {
                    lastPartial = currentText
                    handler.post { onPartialTranscript?.invoke(currentText) }
                }

                if (recognizer.isEndpoint(stream)) {
                    val endpointMs = SystemClock.elapsedRealtime()
                    val finalResult = recognizer.getResult(stream).text.trim().lowercase()
                    recognizer.reset(stream)
                    lastPartial = ""
                    isVoiceActivityDetected = false

                    if (finalResult.isNotBlank() && !EchoSpeechManager.isSelfEchoTranscript(finalResult)) {
                        val recogDoneMs = SystemClock.elapsedRealtime()
                        val latency = (recogDoneMs - endpointMs).coerceAtLeast(1L)
                        val onset = if (speechOnsetMs > 0L) speechOnsetMs else endpointMs
                        handler.post {
                            onRecognitionEvent?.invoke(
                                SpeechRecognitionEvent(
                                    text = finalResult,
                                    onsetMs = onset,
                                    endpointMs = endpointMs,
                                    recognitionDoneMs = recogDoneMs,
                                    isPartial = false
                                )
                            )
                            onTranscript?.invoke(finalResult, latency)
                        }
                    }
                    speechOnsetMs = 0L
                }
            }
        } catch (e: Exception) {
            if (isListening) Log.e(TAG, "Streaming STT error: ${e.message}", e)
        } finally {
            stream.release()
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
        super.onDestroy()
        stopListening()
        onlineRecognizer?.release()
        onlineRecognizer = null
        vad?.release()
        vad = null
        isModelLoaded = false
        instance = null
        Log.i(TAG, "SpeechService destroyed")
    }
}
