package com.zephyrus.controller.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.zephyrusDataStore: DataStore<Preferences> by preferencesDataStore(name = "zephyrus_settings")

enum class FeedbackMode(val label: String, val summary: String) {
    MINIMAL("Minimal", "Confirmations and critical alerts only"),
    NORMAL("Normal", "Command confirmations, elixir alerts, and session status"),
    BEGINNER("Beginner", "Explains cards, elixir, arena zones, and hand state"),
    SILENT("Silent", "Visual HUD feedback only; speech output muted")
}

enum class GestureMode(val label: String) {
    TAP_TAP("Tap Slot -> Tap Arena"),
    DRAG_DROP("Drag Card to Arena")
}

/** Immutable persisted user preferences backed by Android DataStore. */
@Immutable
data class ZephyrusSettings(
    val feedbackMode: FeedbackMode = FeedbackMode.NORMAL,
    val speechRate: Float = 1.05f,
    val speechPitch: Float = 1.0f,
    val speechVolume: Float = 0.9f,
    val micSensitivity: Float = 0.5f,
    val gestureMode: GestureMode = GestureMode.TAP_TAP,
    val developerDiagnosticsEnabled: Boolean = false,
    val overlayCompactDefault: Boolean = true
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val FEEDBACK_MODE = stringPreferencesKey("feedback_mode")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val SPEECH_VOLUME = floatPreferencesKey("speech_volume")
        val MIC_SENSITIVITY = floatPreferencesKey("mic_sensitivity")
        val GESTURE_MODE = stringPreferencesKey("gesture_mode")
        val DEV_DIAGNOSTICS = booleanPreferencesKey("developer_diagnostics")
        val OVERLAY_COMPACT = booleanPreferencesKey("overlay_compact")
    }

    val settingsFlow: Flow<ZephyrusSettings> = context.zephyrusDataStore.data.map { prefs ->
        ZephyrusSettings(
            feedbackMode = prefs[Keys.FEEDBACK_MODE]?.let {
                runCatching { FeedbackMode.valueOf(it) }.getOrNull()
            } ?: FeedbackMode.NORMAL,
            speechRate = (prefs[Keys.SPEECH_RATE] ?: 1.05f).coerceIn(0.6f, 1.8f),
            speechPitch = (prefs[Keys.SPEECH_PITCH] ?: 1.0f).coerceIn(0.6f, 1.6f),
            speechVolume = (prefs[Keys.SPEECH_VOLUME] ?: 0.9f).coerceIn(0.0f, 1.0f),
            micSensitivity = (prefs[Keys.MIC_SENSITIVITY] ?: 0.5f).coerceIn(0.2f, 0.85f),
            gestureMode = prefs[Keys.GESTURE_MODE]?.let {
                runCatching { GestureMode.valueOf(it) }.getOrNull()
            } ?: GestureMode.TAP_TAP,
            developerDiagnosticsEnabled = prefs[Keys.DEV_DIAGNOSTICS] ?: false,
            overlayCompactDefault = prefs[Keys.OVERLAY_COMPACT] ?: true
        )
    }

    suspend fun setFeedbackMode(mode: FeedbackMode) {
        context.zephyrusDataStore.edit { it[Keys.FEEDBACK_MODE] = mode.name }
    }

    suspend fun setSpeechParams(rate: Float, pitch: Float, volume: Float) {
        context.zephyrusDataStore.edit {
            it[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.8f)
            it[Keys.SPEECH_PITCH] = pitch.coerceIn(0.6f, 1.6f)
            it[Keys.SPEECH_VOLUME] = volume.coerceIn(0.0f, 1.0f)
        }
    }

    suspend fun setMicSensitivity(threshold: Float) {
        context.zephyrusDataStore.edit { it[Keys.MIC_SENSITIVITY] = threshold.coerceIn(0.2f, 0.85f) }
    }

    suspend fun setGestureMode(mode: GestureMode) {
        context.zephyrusDataStore.edit { it[Keys.GESTURE_MODE] = mode.name }
    }

    suspend fun setDeveloperDiagnostics(enabled: Boolean) {
        context.zephyrusDataStore.edit { it[Keys.DEV_DIAGNOSTICS] = enabled }
    }

    suspend fun setOverlayCompactDefault(compact: Boolean) {
        context.zephyrusDataStore.edit { it[Keys.OVERLAY_COMPACT] = compact }
    }

    suspend fun resetAll() {
        context.zephyrusDataStore.edit { it.clear() }
    }
}
