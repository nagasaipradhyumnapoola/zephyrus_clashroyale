package com.zephyrus.controller.nativecore

import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Immutable
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

enum class LifecycleState {
    @SerializedName("DISABLED") DISABLED,
    @SerializedName("STANDBY") STANDBY,
    @SerializedName("NEEDS_PERMISSION") NEEDS_PERMISSION,
    @SerializedName("ACTIVATING") ACTIVATING,
    @SerializedName("GAME_LOBBY") GAME_LOBBY,
    @SerializedName("BATTLE_ACTIVE") BATTLE_ACTIVE,
    @SerializedName("PAUSED") PAUSED,
    @SerializedName("SESSION_ENDED") SESSION_ENDED,
    @SerializedName("ERROR") ERROR
}

/** Immutable mirror of the Rust `PermissionSnapshot` boundary. */
@Immutable
data class PermissionSnapshot(
    val microphone: Boolean = false,
    val overlay: Boolean = false,
    val accessibility: Boolean = false,
    @SerializedName("projection_consent") val projectionConsent: Boolean = false,
    val notifications: Boolean = false
)

/** Immutable mirror of the Rust 9-state `SessionManager` snapshot. */
@Immutable
data class SessionSnapshot(
    val state: LifecycleState = LifecycleState.DISABLED,
    @SerializedName("session_id") val sessionId: Long = 0L,
    @SerializedName("master_enabled") val masterEnabled: Boolean = false,
    @SerializedName("foreground_package") val foregroundPackage: String = "",
    @SerializedName("screen_locked") val screenLocked: Boolean = false,
    @SerializedName("practice_mode") val practiceMode: Boolean = false,
    @SerializedName("manually_paused") val manuallyPaused: Boolean = false,
    val permissions: PermissionSnapshot = PermissionSnapshot(),
    @SerializedName("last_transition_ms") val lastTransitionMs: Long = 0L,
    val reason: String = "Uninitialized"
)

/**
 * Typed JNI gateway to the Rust zephyrus-core native library (libzephyrus_core.so).
 */
object ZephyrusNative {

    private const val TAG = "ZephyrusNative"
    private val gson = Gson()

    @Volatile
    var isLoaded: Boolean = false
        private set

    @Volatile
    var loadError: String? = null
        private set

    init {
        try {
            System.loadLibrary("zephyrus_core")
            isLoaded = true
            Log.i(TAG, "Loaded libzephyrus_core.so (version=${safeVersion()})")
        } catch (t: Throwable) {
            isLoaded = false
            loadError = t.message ?: t.javaClass.simpleName
            Log.e(TAG, "Failed to load libzephyrus_core.so: $loadError", t)
        }
    }

    private fun parseSnapshot(json: String): SessionSnapshot = try {
        gson.fromJson(json, SessionSnapshot::class.java) ?: SessionSnapshot()
    } catch (_: Exception) {
        SessionSnapshot()
    }

    fun safeVersion(): String = if (isLoaded) nativeVersion() else "unavailable"

    fun initEngine(nowMs: Long = SystemClock.elapsedRealtime()): String =
        if (isLoaded) nativeInit(nowMs) else "{}"

    fun setMasterToggle(enabled: Boolean, nowMs: Long = SystemClock.elapsedRealtime()): SessionSnapshot =
        if (isLoaded) parseSnapshot(nativeSetMasterToggle(enabled, nowMs)) else SessionSnapshot()

    fun onForegroundPackage(packageName: String, nowMs: Long = SystemClock.elapsedRealtime()): SessionSnapshot =
        if (isLoaded) parseSnapshot(nativeOnForegroundPackage(packageName, nowMs)) else SessionSnapshot()

    fun setPermissions(
        microphone: Boolean,
        overlay: Boolean,
        accessibility: Boolean,
        projectionConsent: Boolean,
        notifications: Boolean,
        nowMs: Long = SystemClock.elapsedRealtime()
    ): SessionSnapshot = if (isLoaded) {
        parseSnapshot(
            nativeSetPermissions(
                microphone, overlay, accessibility, projectionConsent, notifications, nowMs
            )
        )
    } else {
        SessionSnapshot()
    }

    fun onScreenLock(locked: Boolean, nowMs: Long = SystemClock.elapsedRealtime()): SessionSnapshot =
        if (isLoaded) parseSnapshot(nativeOnScreenLock(locked, nowMs)) else SessionSnapshot()

    fun setManualPause(paused: Boolean, nowMs: Long = SystemClock.elapsedRealtime()): SessionSnapshot =
        if (isLoaded) parseSnapshot(nativeSetManualPause(paused, nowMs)) else SessionSnapshot()

    fun setPracticeMode(enabled: Boolean, nowMs: Long = SystemClock.elapsedRealtime()): SessionSnapshot =
        if (isLoaded) parseSnapshot(nativeSetPracticeMode(enabled, nowMs)) else SessionSnapshot()

    fun setBattleActive(active: Boolean, nowMs: Long = SystemClock.elapsedRealtime()): SessionSnapshot =
        if (isLoaded) parseSnapshot(nativeSetBattleActive(active, nowMs)) else SessionSnapshot()

    fun reportSubsystemError(detail: String, nowMs: Long = SystemClock.elapsedRealtime()): SessionSnapshot =
        if (isLoaded) parseSnapshot(nativeReportSubsystemError(detail, nowMs)) else SessionSnapshot()

    fun clearError(nowMs: Long = SystemClock.elapsedRealtime()): SessionSnapshot =
        if (isLoaded) parseSnapshot(nativeClearError(nowMs)) else SessionSnapshot()

    fun isAudioAllowed(): Boolean = isLoaded && nativeIsAudioAllowed()

    fun currentSessionId(): Long = if (isLoaded) nativeCurrentSessionId() else 0L

    fun isSessionEligible(sessionId: Long): Boolean = isLoaded && nativeIsSessionEligible(sessionId)

    /** Applies stable MINIMAL/NORMAL/BEGINNER/SILENT values without starting a session or audio. */
    fun setFeedbackMode(mode: String): Boolean = isLoaded && nativeSetFeedbackMode(mode)

    fun loadCardDataJson(json: String): Long =
        if (isLoaded) nativeLoadCardDataJson(json) else 0L

    fun parseTranscriptJson(
        transcript: String,
        deckCards: List<String>,
        nowMs: Long = SystemClock.elapsedRealtime()
    ): String = if (isLoaded) {
        nativeParseTranscript(transcript, gson.toJson(deckCards), nowMs)
    } else {
        "{}"
    }

    fun explainCard(cardName: String): String =
        if (isLoaded) nativeExplainCard(cardName) else ""

    fun explainMechanic(topic: String): String =
        if (isLoaded) nativeExplainMechanic(topic) else ""

    fun explainZone(zoneId: String): String =
        if (isLoaded) nativeExplainZone(zoneId) else ""

    fun initVision(modelPath: String, classesJson: String): Long =
        if (isLoaded) nativeInitVision(modelPath, classesJson) else 0L

    fun setGeometryJson(width: Int, height: Int, insetTop: Int, insetBottom: Int): String =
        if (isLoaded) nativeSetGeometry(width, height, insetTop, insetBottom) else "{}"

    fun processFrameJson(
        argbPixels: IntArray,
        width: Int,
        height: Int,
        insetTop: Int,
        insetBottom: Int,
        deckCards: List<String>,
        phase: String = "NORMAL_1X",
        nowMs: Long = SystemClock.elapsedRealtime(),
        sourceSessionId: Long,
        receivedAtMs: Long = SystemClock.elapsedRealtime()
    ): String = if (isLoaded) {
        nativeProcessFrame(
            argbPixels, width, height, insetTop, insetBottom, gson.toJson(deckCards), phase,
            nowMs, sourceSessionId, receivedAtMs
        )
    } else {
        "{}"
    }

    fun resolveZoneJson(zoneId: String, cardName: String): String =
        if (isLoaded) nativeResolveZoneJson(zoneId, cardName) else "{}"

    fun getGameStateJson(): String = if (isLoaded) nativeGetGameStateJson() else "{}"

    fun handleTranscriptJson(
        transcript: String,
        deckCards: List<String>,
        speechOnsetMs: Long,
        speechEndpointMs: Long,
        recognitionMs: Long,
        nowMs: Long = SystemClock.elapsedRealtime(),
        sourceSessionId: Long,
        requireAudio: Boolean
    ): String = if (isLoaded) {
        nativeHandleTranscript(
            transcript, gson.toJson(deckCards), speechOnsetMs, speechEndpointMs, recognitionMs,
            nowMs, sourceSessionId, requireAudio
        )
    } else {
        "{}"
    }

    fun tickQueueJson(nowMs: Long = SystemClock.elapsedRealtime()): String =
        if (isLoaded) nativeTickQueue(nowMs) else "{}"

    fun reportGestureResultJson(
        commandId: Long,
        dispatchedOk: Boolean,
        nowMs: Long = SystemClock.elapsedRealtime()
    ): String = if (isLoaded) nativeReportGestureResult(commandId, dispatchedOk, nowMs) else "null"

    fun startSimulatorJson(
        deckCards: List<String>,
        initialElixir: Int = 7,
        phase: String = "NORMAL_1X",
        nowMs: Long = SystemClock.elapsedRealtime()
    ): String = if (isLoaded) nativeStartSimulator(gson.toJson(deckCards), initialElixir, phase, nowMs) else "{}"

    fun stopSimulator() {
        if (isLoaded) nativeStopSimulator()
    }

    fun getSimulatorSnapshotJson(): String = if (isLoaded) nativeGetSimulatorSnapshotJson() else "{}"

    fun getPendingQueueJson(): String = if (isLoaded) nativeGetPendingQueueJson() else "[]"

    fun getHealthJson(): String = if (isLoaded) nativeGetHealthJson() else "{}"

    @JvmStatic private external fun nativeInit(nowMs: Long): String
    @JvmStatic private external fun nativeVersion(): String
    @JvmStatic private external fun nativeSetMasterToggle(enabled: Boolean, nowMs: Long): String
    @JvmStatic private external fun nativeOnForegroundPackage(packageName: String, nowMs: Long): String
    @JvmStatic private external fun nativeSetPermissions(
        microphone: Boolean,
        overlay: Boolean,
        accessibility: Boolean,
        projectionConsent: Boolean,
        notifications: Boolean,
        nowMs: Long
    ): String
    @JvmStatic private external fun nativeOnScreenLock(locked: Boolean, nowMs: Long): String
    @JvmStatic private external fun nativeSetManualPause(paused: Boolean, nowMs: Long): String
    @JvmStatic private external fun nativeSetPracticeMode(enabled: Boolean, nowMs: Long): String
    @JvmStatic private external fun nativeSetBattleActive(active: Boolean, nowMs: Long): String
    @JvmStatic private external fun nativeReportSubsystemError(detail: String, nowMs: Long): String
    @JvmStatic private external fun nativeClearError(nowMs: Long): String
    @JvmStatic private external fun nativeIsAudioAllowed(): Boolean
    @JvmStatic private external fun nativeCurrentSessionId(): Long
    @JvmStatic private external fun nativeIsSessionEligible(sessionId: Long): Boolean
    @JvmStatic private external fun nativeSetFeedbackMode(mode: String): Boolean
    @JvmStatic private external fun nativeLoadCardDataJson(cardDataJson: String): Long
    @JvmStatic private external fun nativeParseTranscript(transcript: String, deckJson: String, nowMs: Long): String
    @JvmStatic private external fun nativeExplainCard(cardName: String): String
    @JvmStatic private external fun nativeExplainMechanic(topic: String): String
    @JvmStatic private external fun nativeExplainZone(zoneId: String): String
    @JvmStatic private external fun nativeInitVision(modelPath: String, classesJson: String): Long
    @JvmStatic private external fun nativeSetGeometry(width: Int, height: Int, insetTop: Int, insetBottom: Int): String
    @JvmStatic private external fun nativeProcessFrame(
        argbPixels: IntArray,
        width: Int,
        height: Int,
        insetTop: Int,
        insetBottom: Int,
        deckJson: String,
        phase: String,
        nowMs: Long,
        sourceSessionId: Long,
        receivedAtMs: Long
    ): String
    @JvmStatic private external fun nativeResolveZoneJson(zoneId: String, cardName: String): String
    @JvmStatic private external fun nativeGetGameStateJson(): String
    @JvmStatic private external fun nativeHandleTranscript(
        transcript: String,
        deckJson: String,
        speechOnsetMs: Long,
        speechEndpointMs: Long,
        recognitionMs: Long,
        nowMs: Long,
        sourceSessionId: Long,
        requireAudio: Boolean
    ): String
    @JvmStatic private external fun nativeTickQueue(nowMs: Long): String
    @JvmStatic private external fun nativeReportGestureResult(
        commandId: Long,
        dispatchedOk: Boolean,
        nowMs: Long
    ): String
    @JvmStatic private external fun nativeStartSimulator(
        deckJson: String,
        initialElixir: Int,
        phase: String,
        nowMs: Long
    ): String
    @JvmStatic private external fun nativeStopSimulator()
    @JvmStatic private external fun nativeGetSimulatorSnapshotJson(): String
    @JvmStatic private external fun nativeGetPendingQueueJson(): String
    @JvmStatic private external fun nativeGetHealthJson(): String
}
