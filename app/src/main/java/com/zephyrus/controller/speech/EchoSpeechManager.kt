package com.zephyrus.controller.speech

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.zephyrus.controller.data.FeedbackMode
import com.zephyrus.controller.data.ZephyrusSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

enum class EchoPriority {
    URGENT,
    NORMAL,
    INFO
}

/**
 * Built-in offline TextToSpeech manager (Echo) with priority, deduplication,
 * expiry, earcon fallback, and microphone echo gating.
 */
object EchoSpeechManager : TextToSpeech.OnInitListener {

    private const val TAG = "ZephyrusEcho"
    private const val DEDUPE_COOLDOWN_MS = 2800L
    private const val ECHO_TAIL_GUARD_MS = 320L

    private var tts: TextToSpeech? = null
    private var appContext: Context? = null

    @Volatile
    private var isInitialized = false

    @Volatile
    private var isSpeakingNow = false

    @Volatile
    private var echoSuppressUntilMs = 0L

    @Volatile
    private var lastSpokenNormalized = ""

    @Volatile
    private var lastSpokenTimeMs = 0L

    @Volatile
    private var currentSettings = ZephyrusSettings()

    private val utteranceCounter = AtomicInteger(1)
    private val recentDedupe = ConcurrentHashMap<String, Long>()
    private val utteranceDeadlines = ConcurrentHashMap<String, Long>()

    private val _hasOfflineVoice = MutableStateFlow(false)
    val hasOfflineVoice: StateFlow<Boolean> = _hasOfflineVoice.asStateFlow()

    private val _offlineVoiceNames = MutableStateFlow<List<String>>(emptyList())
    val offlineVoiceNames: StateFlow<List<String>> = _offlineVoiceNames.asStateFlow()

    private val _selectedVoiceName = MutableStateFlow<String?>(null)
    val selectedVoiceName: StateFlow<String?> = _selectedVoiceName.asStateFlow()

    private val _lastSpokenMessage = MutableStateFlow("")
    val lastSpokenMessage: StateFlow<String> = _lastSpokenMessage.asStateFlow()

    fun init(context: Context) {
        if (tts != null) return
        val app = context.applicationContext
        appContext = app
        tts = TextToSpeech(app, this)
    }

    fun updateSettings(settings: ZephyrusSettings) {
        currentSettings = settings
        tts?.setSpeechRate(settings.speechRate)
        tts?.setPitch(settings.speechPitch)
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            isInitialized = false
            _hasOfflineVoice.value = false
            Log.e(TAG, "Android TextToSpeech initialization failed: status=$status")
            return
        }
        val engine = tts ?: return
        isInitialized = true
        engine.setSpeechRate(currentSettings.speechRate)
        engine.setPitch(currentSettings.speechPitch)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val deadline = utteranceId?.let { utteranceDeadlines.remove(it) }
                if (deadline != null && SystemClock.elapsedRealtime() > deadline) {
                    engine.stop()
                    isSpeakingNow = false
                    return
                }
                isSpeakingNow = true
            }

            override fun onDone(utteranceId: String?) {
                isSpeakingNow = false
                echoSuppressUntilMs = SystemClock.elapsedRealtime() + ECHO_TAIL_GUARD_MS
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                isSpeakingNow = false
                echoSuppressUntilMs = SystemClock.elapsedRealtime() + 150L
            }
        })

        selectOfflineEnglishVoice(engine)
    }

    private fun selectOfflineEnglishVoice(engine: TextToSpeech) {
        val voices = runCatching { engine.voices?.toList().orEmpty() }.getOrElse { emptyList() }
        val offlineEnglish = voices.filter { v ->
            !v.isNetworkConnectionRequired &&
                v.locale?.language.equals("en", ignoreCase = true) &&
                !v.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }
        _offlineVoiceNames.value = offlineEnglish.map { it.name }.sorted()
        _hasOfflineVoice.value = offlineEnglish.isNotEmpty()

        val preferred = offlineEnglish.firstOrNull {
            it.locale == Locale.US && it.quality >= Voice.QUALITY_NORMAL
        } ?: offlineEnglish.firstOrNull()

        if (preferred != null) {
            engine.voice = preferred
            engine.language = preferred.locale
            _selectedVoiceName.value = preferred.name
            Log.i(TAG, "Selected offline TTS voice: ${preferred.name} (${preferred.locale})")
        } else {
            engine.language = Locale.US
            _selectedVoiceName.value = null
            Log.w(TAG, "No installed offline English TTS voice detected")
        }
    }

    fun selectVoiceByName(name: String) {
        val engine = tts ?: return
        val match = runCatching { engine.voices?.firstOrNull { it.name == name } }.getOrNull() ?: return
        if (!match.isNetworkConnectionRequired) {
            engine.voice = match
            _selectedVoice.let { it.value = match.name }
        }
    }

    private val _selectedVoice get() = _selectedVoiceName

    fun shouldGateMicrophone(): Boolean {
        val now = SystemClock.elapsedRealtime()
        return isSpeakingNow || now < echoSuppressUntilMs
    }

    fun isSelfEchoTranscript(normalizedTranscript: String): Boolean {
        if (normalizedTranscript.isBlank() || lastSpokenNormalized.isBlank()) return false
        val age = SystemClock.elapsedRealtime() - lastSpokenTimeMs
        if (age > 3000L) return false
        return lastSpokenNormalized.contains(normalizedTranscript) ||
            normalizedTranscript.contains(lastSpokenNormalized)
    }

    fun speak(
        text: String,
        priority: EchoPriority = EchoPriority.NORMAL,
        dedupeKey: String = text,
        ttlMs: Long = 4500L,
        forcePreview: Boolean = false
    ) {
        if (text.isBlank()) return
        val mode = currentSettings.feedbackMode
        if (!forcePreview) {
            if (mode == FeedbackMode.SILENT) return
            if (mode == FeedbackMode.MINIMAL && priority == EchoPriority.INFO) return
        }

        val now = SystemClock.elapsedRealtime()
        val lastSame = recentDedupe[dedupeKey]
        if (!forcePreview && priority != EchoPriority.URGENT && lastSame != null && (now - lastSame) < DEDUPE_COOLDOWN_MS) {
            return
        }
        recentDedupe[dedupeKey] = now
        _lastSpokenMessage.value = text

        val engine = tts
        if (!isInitialized || engine == null || (!forcePreview && !_hasOfflineVoice.value)) {
            playEarcon(priority)
            return
        }

        val utteranceId = "zephyrus_${utteranceCounter.getAndIncrement()}"
        utteranceDeadlines[utteranceId] = now + ttlMs
        lastSpokenNormalized = text.lowercase().replace(Regex("[^a-z0-9 ]"), "").trim()
        lastSpokenTimeMs = now

        val queueMode = if (priority == EchoPriority.URGENT) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, currentSettings.speechVolume)
        }
        isSpeakingNow = true
        engine.speak(text, queueMode, params, utteranceId)
    }

    fun stopSpeaking() {
        isSpeakingNow = false
        echoSuppressUntilMs = SystemClock.elapsedRealtime() + 150L
        utteranceDeadlines.clear()
        tts?.stop()
    }

    fun playEarcon(priority: EchoPriority) {
        val tone = when (priority) {
            EchoPriority.URGENT -> ToneGenerator.TONE_PROP_BEEP2
            EchoPriority.NORMAL -> ToneGenerator.TONE_PROP_ACK
            EchoPriority.INFO -> ToneGenerator.TONE_PROP_BEEP
        }
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, (currentSettings.speechVolume * 80).toInt().coerceIn(10, 80))
            tg.startTone(tone, 90)
        }
    }

    fun openInstallTtsVoices(context: Context) {
        val intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun release() {
        stopSpeaking()
        tts?.shutdown()
        tts = null
        isInitialized = false
    }
}
