package com.zephyrus.controller.speech

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.zephyrus.controller.data.FeedbackMode
import com.zephyrus.controller.data.ZephyrusSettings
import com.zephyrus.controller.nativecore.ZephyrusNative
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

/** Records actual playback, never queue deadlines. Safe controls cannot deploy an action. */
internal class EchoTranscriptHistory(private val recencyMs: Long = 1000L) {
    private val playedAtMs = mutableMapOf<String, Long>()

    @Synchronized
    fun recordPlayback(text: String, nowMs: Long) {
        normalize(text).takeIf { it.isNotBlank() }?.let { playedAtMs[it] = nowMs }
    }

    @Synchronized
    fun remove(text: String) { playedAtMs.remove(normalize(text)) }

    @Synchronized
    fun clear() { playedAtMs.clear() }

    @Synchronized
    fun isEcho(text: String, nowMs: Long, playbackGated: Boolean): Boolean {
        val normalized = normalize(text)
        if (normalized.isBlank()) return false
        // Exact controls only: "cancel then play Knight" must never gain this exception.
        if (!playbackGated && normalized in SAFE_CONTROLS) return false
        playedAtMs.entries.removeAll { nowMs - it.value !in 0L..recencyMs }
        return playedAtMs.keys.any { it.contains(normalized) || normalized.contains(it) }
    }

    private fun normalize(text: String) = text.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9 ]"), "").replace(Regex("\\s+"), " ").trim()

    companion object {
        private val SAFE_CONTROLS = setOf("cancel", "cancel command", "cancel commands", "cancel pending",
            "cancel pending commands", "stop", "emergency stop", "stop zephyrus", "pause", "pause listening")
    }
}

/**
 * Built-in offline TextToSpeech manager (Echo) with priority, deduplication,
 * expiry, earcon fallback, and microphone echo gating.
 */
object EchoSpeechManager {

    private const val TAG = "ZephyrusEcho"
    private const val DEDUPE_COOLDOWN_MS = 2800L
    private const val ECHO_TAIL_GUARD_MS = 320L

    private var tts: TextToSpeech? = null
    private val handler = Handler(Looper.getMainLooper())
    private var engineGeneration = 0L
    private data class PendingSpeech(val deadlineMs: Long, val sessionId: Long, val text: String,
        var started: Boolean = false)
    private val pendingSpeech = ConcurrentHashMap<String, PendingSpeech>()
    private val transcriptHistory = EchoTranscriptHistory()
    private var activeTone: ToneGenerator? = null

    @Volatile
    private var isInitialized = false

    @Volatile
    private var isSpeakingNow = false

    @Volatile
    private var echoSuppressUntilMs = 0L

    @Volatile
    private var currentSettings = ZephyrusSettings()

    private val utteranceCounter = AtomicInteger(1)
    private val recentDedupe = ConcurrentHashMap<String, Long>()

    private val _hasOfflineVoice = MutableStateFlow(false)
    val hasOfflineVoice: StateFlow<Boolean> = _hasOfflineVoice.asStateFlow()

    private val _offlineVoiceNames = MutableStateFlow<List<String>>(emptyList())
    val offlineVoiceNames: StateFlow<List<String>> = _offlineVoiceNames.asStateFlow()

    private val _selectedVoiceName = MutableStateFlow<String?>(null)
    val selectedVoiceName: StateFlow<String?> = _selectedVoiceName.asStateFlow()

    private val _lastSpokenMessage = MutableStateFlow("")
    val lastSpokenMessage: StateFlow<String> = _lastSpokenMessage.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (tts != null) return
        val generation = ++engineGeneration
        tts = TextToSpeech(context.applicationContext) { status ->
            // Android may callback before the constructor result has been assigned.
            handler.post { initializeEngine(status, generation) }
        }
    }

    @Synchronized
    fun updateSettings(settings: ZephyrusSettings) {
        currentSettings = settings
        tts?.setSpeechRate(settings.speechRate)
        tts?.setPitch(settings.speechPitch)
        if (settings.feedbackMode == FeedbackMode.SILENT) stopSpeaking()
    }

    @Synchronized
    private fun initializeEngine(status: Int, generation: Long) {
        if (generation != engineGeneration) return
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
                synchronized(this@EchoSpeechManager) {
                    if (generation != engineGeneration || engine !== tts) return
                    // Late callbacks from flushed utterances cannot affect the replacement queue.
                    val pending = utteranceId?.let { pendingSpeech[it] } ?: return
                    if (!isPendingAllowed(pending)) {
                        stopSpeaking()
                    } else {
                        pending.started = true
                        transcriptHistory.recordPlayback(pending.text, SystemClock.elapsedRealtime())
                    }
                }
            }
            override fun onDone(utteranceId: String?) = finishUtterance(utteranceId, generation, completed = true)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finishUtterance(utteranceId, generation, completed = false)
            override fun onStop(utteranceId: String?, interrupted: Boolean) = finishUtterance(utteranceId, generation, completed = false)
        })
        selectOfflineEnglishVoice(engine)
    }

    private fun isOfflineEnglishVoice(voice: Voice): Boolean =
        !voice.isNetworkConnectionRequired && voice.locale.language.equals("en", ignoreCase = true) &&
            voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true

    private fun isPendingAllowed(pending: PendingSpeech): Boolean =
        SystemClock.elapsedRealtime() <= pending.deadlineMs &&
            ZephyrusNative.isSessionEligible(pending.sessionId) && ZephyrusNative.isAudioAllowed()

    @Synchronized
    private fun finishUtterance(id: String?, generation: Long, completed: Boolean) {
        if (generation != engineGeneration || id == null) return
        val pending = pendingSpeech.remove(id) ?: return
        if (completed && pending.started) {
            transcriptHistory.recordPlayback(pending.text, SystemClock.elapsedRealtime())
        } else {
            transcriptHistory.remove(pending.text)
        }
        isSpeakingNow = pendingSpeech.isNotEmpty()
        echoSuppressUntilMs = SystemClock.elapsedRealtime() + ECHO_TAIL_GUARD_MS
    }

    private val playbackGuard = object : Runnable {
        override fun run() {
            synchronized(this@EchoSpeechManager) {
                if (pendingSpeech.isEmpty() && activeTone == null) return
                if (!ZephyrusNative.isAudioAllowed() || pendingSpeech.values.any { !isPendingAllowed(it) }) {
                    stopSpeaking()
                } else {
                    handler.postDelayed(this, 50L)
                }
            }
        }
    }

    private fun selectOfflineEnglishVoice(engine: TextToSpeech) {
        val voices = runCatching { engine.voices?.toList().orEmpty() }.getOrElse { emptyList() }
        val offlineEnglish = voices.filter { v ->
            isOfflineEnglishVoice(v)
        }
        _offlineVoiceNames.value = offlineEnglish.map { it.name }.sorted()
        _hasOfflineVoice.value = false

        val preferred = offlineEnglish.firstOrNull {
            it.locale == Locale.US && it.quality >= Voice.QUALITY_NORMAL
        } ?: offlineEnglish.firstOrNull()

        if (preferred != null) {
            val selected = engine.setVoice(preferred) == TextToSpeech.SUCCESS &&
                engine.voice?.let { isOfflineEnglishVoice(it) } == true
            _hasOfflineVoice.value = selected
            _selectedVoiceName.value = if (selected) preferred.name else null
            Log.i(TAG, "Selected offline TTS voice: ${preferred.name} (${preferred.locale})")
        } else {
            _selectedVoiceName.value = null
            Log.w(TAG, "No installed offline English TTS voice detected")
        }
    }

    @Synchronized
    fun selectVoiceByName(name: String) {
        val engine = tts ?: return
        val match = runCatching { engine.voices?.firstOrNull { it.name == name } }.getOrNull() ?: return
        if (isOfflineEnglishVoice(match) && engine.setVoice(match) == TextToSpeech.SUCCESS) {
            _hasOfflineVoice.value = engine.voice?.let { isOfflineEnglishVoice(it) } == true
            _selectedVoiceName.value = if (_hasOfflineVoice.value) match.name else null
        }
    }

    fun shouldGateMicrophone(): Boolean {
        val now = SystemClock.elapsedRealtime()
        return isSpeakingNow || now < echoSuppressUntilMs
    }

    fun isSelfEchoTranscript(normalizedTranscript: String): Boolean {
        return transcriptHistory.isEcho(normalizedTranscript, SystemClock.elapsedRealtime(), shouldGateMicrophone())
    }

    @Synchronized
    fun speak(
        text: String,
        priority: EchoPriority = EchoPriority.NORMAL,
        dedupeKey: String = text,
        ttlMs: Long = 4500L
    ) {
        val sessionId = ZephyrusNative.currentSessionId()
        if (text.isBlank() || ttlMs <= 0L || !ZephyrusNative.isAudioAllowed() ||
            !ZephyrusNative.isSessionEligible(sessionId)) return
        val mode = currentSettings.feedbackMode
        if (mode == FeedbackMode.SILENT || (mode == FeedbackMode.MINIMAL && priority == EchoPriority.INFO)) return
        val now = SystemClock.elapsedRealtime()
        recentDedupe.entries.removeAll { now - it.value >= DEDUPE_COOLDOWN_MS }
        val lastSame = recentDedupe[dedupeKey]
        if (priority != EchoPriority.URGENT && lastSame != null && now - lastSame < DEDUPE_COOLDOWN_MS) return
        recentDedupe[dedupeKey] = now
        _lastSpokenMessage.value = text
        val engine = tts
        // Never allow the system engine to silently select a network/default voice.
        if (!isInitialized || engine == null || !_hasOfflineVoice.value ||
            engine.voice?.let { isOfflineEnglishVoice(it) } != true) {
            playEarcon(priority)
            return
        }
        if (priority == EchoPriority.URGENT) stopSpeaking()
        val id = "zephyrus_${utteranceCounter.getAndIncrement()}"
        pendingSpeech[id] = PendingSpeech(now + ttlMs, sessionId, text)
        isSpeakingNow = true
        val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, currentSettings.speechVolume) }
        if (!ZephyrusNative.isSessionEligible(sessionId) || !ZephyrusNative.isAudioAllowed() ||
            engine.speak(text, TextToSpeech.QUEUE_ADD, params, id) != TextToSpeech.SUCCESS) {
            pendingSpeech.remove(id)
            isSpeakingNow = pendingSpeech.isNotEmpty()
            echoSuppressUntilMs = now + ECHO_TAIL_GUARD_MS
            return
        }
        handler.removeCallbacks(playbackGuard)
        handler.post(playbackGuard)
    }

    @Synchronized
    fun stopSpeaking() {
        pendingSpeech.clear()
        transcriptHistory.clear()
        isSpeakingNow = false
        echoSuppressUntilMs = SystemClock.elapsedRealtime() + ECHO_TAIL_GUARD_MS
        handler.removeCallbacks(playbackGuard)
        tts?.stop()
        activeTone?.release()
        activeTone = null
    }

    @Synchronized
    fun playEarcon(priority: EchoPriority) {
        if (!ZephyrusNative.isAudioAllowed() || currentSettings.feedbackMode == FeedbackMode.SILENT) return
        val tone = when (priority) {
            EchoPriority.URGENT -> ToneGenerator.TONE_PROP_BEEP2
            EchoPriority.NORMAL -> ToneGenerator.TONE_PROP_ACK
            EchoPriority.INFO -> ToneGenerator.TONE_PROP_BEEP
        }
        runCatching {
            activeTone?.release()
            val generator = ToneGenerator(AudioManager.STREAM_NOTIFICATION,
                (currentSettings.speechVolume * 80).toInt().coerceIn(0, 80))
            activeTone = generator
            echoSuppressUntilMs = SystemClock.elapsedRealtime() + 90L + ECHO_TAIL_GUARD_MS
            generator.startTone(tone, 90)
            handler.postDelayed({
                synchronized(this@EchoSpeechManager) {
                    if (activeTone === generator) {
                        generator.release()
                        activeTone = null
                    }
                }
            }, 120L)
            handler.removeCallbacks(playbackGuard)
            handler.post(playbackGuard)
        }
    }

    fun openInstallTtsVoices(context: Context) {
        val intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    @Synchronized
    fun release() {
        engineGeneration++
        stopSpeaking()
        tts?.shutdown()
        tts = null
        isInitialized = false
        _hasOfflineVoice.value = false
        _offlineVoiceNames.value = emptyList()
        _selectedVoiceName.value = null
    }
}
