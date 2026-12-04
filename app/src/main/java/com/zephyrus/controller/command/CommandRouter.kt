package com.zephyrus.controller.command

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.zephyrus.controller.accessibility.ZephyrusAccessibilityService
import com.zephyrus.controller.data.FeedbackMode
import com.zephyrus.controller.data.GestureMode
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.overlay.OverlayManager
import com.zephyrus.controller.speech.EchoPriority
import com.zephyrus.controller.speech.EchoSpeechManager
import com.zephyrus.controller.speech.SpeechRecognitionEvent
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Immutable runtime state snapshot displayed in the Practice screen and overlay HUD. */
@Immutable
data class HudRuntimeState(
    val lastTranscript: String = "",
    val commandStatus: String = "Standby",
    val pendingCount: Int = 0,
    val lastSpeechToActionMs: Long? = null,
    val lastSpeechToVerifiedMs: Long? = null,
    val lastOutcomeOk: Boolean? = null
)

/**
 * Unified command orchestration gateway bridging speech recognition events
 * to the Rust IntentParser, Validator, Scheduler, Verifier, and ActionAdapters.
 */
object CommandRouter {

    private const val TAG = "ZephyrusRouter"

    // No publisher authorization has been supplied. This is deliberately not a user setting.
    const val hasVerifiedPublisherAuthorization = false
    const val LIVE_ACTION_BLOCK_REASON =
        "Live game control is disabled: publisher authorization has not been verified. Use Practice."

    var overlay: OverlayManager? = null

    @Volatile
    var gestureMode: GestureMode = GestureMode.TAP_TAP

    @Volatile
    var onFeedbackModeVoiceChange: ((FeedbackMode) -> Unit)? = null

    @Volatile
    var deckCards = listOf(
        "Knight", "Archers", "Minions", "Arrows",
        "Fireball", "Giant", "Musketeer", "Mini P.E.K.K.A"
    )

    private val _hudState = MutableStateFlow(HudRuntimeState())
    val hudState: StateFlow<HudRuntimeState> = _hudState.asStateFlow()

    private val handler = Handler(Looper.getMainLooper())

    fun handleRecognitionEvent(event: SpeechRecognitionEvent) {
        if (event.isPartial || !SentinelController.isSessionCurrent(event.sessionId) ||
            !ZephyrusNative.isAudioAllowed()) return
        val nowMs = SystemClock.elapsedRealtime()
        val recognitionMs = (event.recognitionDoneMs - event.endpointMs).coerceAtLeast(1L)
        val json = ZephyrusNative.handleTranscriptJson(
            transcript = event.text,
            deckCards = deckCards,
            speechOnsetMs = event.onsetMs,
            speechEndpointMs = event.endpointMs,
            recognitionMs = recognitionMs,
            nowMs = nowMs,
            sourceSessionId = event.sessionId,
            requireAudio = true
        )
        processOrchestrationResponse(event.text, json)
    }

    fun handleTranscript(transcript: String, sttLatencyMs: Long, sourceSessionId: Long) {
        val nowMs = SystemClock.elapsedRealtime()
        val endpointMs = (nowMs - sttLatencyMs).coerceAtLeast(1L)
        handleRecognitionEvent(
            SpeechRecognitionEvent(
                text = transcript,
                onsetMs = endpointMs,
                endpointMs = endpointMs,
                recognitionDoneMs = nowMs,
                isPartial = false,
                sessionId = sourceSessionId
            )
        )
    }

    fun handleTypedTranscript(transcript: String) {
        val snapshot = SentinelController.snapshot.value
        if (!snapshot.practiceMode || snapshot.foregroundPackage != "com.zephyrus.controller" ||
            !SentinelController.isSessionCurrent(snapshot.sessionId) || transcript.isBlank()) return
        processOrchestrationResponse(
            transcript,
            ZephyrusNative.handleTranscriptJson(
                transcript, deckCards, 0L, 0L, 0L, SystemClock.elapsedRealtime(),
                sourceSessionId = snapshot.sessionId, requireAudio = false
            )
        )
    }

    fun checkQueue() {
        if (!SentinelController.isSessionCurrent(ZephyrusNative.currentSessionId())) return
        val nowMs = SystemClock.elapsedRealtime()
        val json = ZephyrusNative.tickQueueJson(nowMs)
        processQueueTickResponse(json)
    }

    fun clearQueue() {
        ZephyrusNative.handleTranscriptJson("cancel", deckCards, 0L, 0L, 0L, SystemClock.elapsedRealtime(),
            sourceSessionId = ZephyrusNative.currentSessionId(), requireAudio = false)
        _hudState.value = _hudState.value.copy(pendingCount = 0, commandStatus = "Queue cleared")
    }

    fun invalidateSession() {
        handler.removeCallbacksAndMessages(null)
        overlay?.setPassthrough(false)
        _hudState.value = _hudState.value.copy(pendingCount = 0, commandStatus = "Session suspended")
    }

    fun resetPracticeStatus() {
        _hudState.value = HudRuntimeState(commandStatus = "Practice simulator ready")
    }

    fun getQueueDisplay(): String = ZephyrusNative.getPendingQueueJson()

    private fun processOrchestrationResponse(rawTranscript: String, json: String) {
        val obj = runCatching { JsonParser.parseString(json).asJsonObject }.getOrNull() ?: return
        val uiStatus = obj.get("ui_status")?.asString ?: "Processed"

        obj.get("control_action")?.takeIf { !it.isJsonNull }?.asString?.let { act ->
            handleControlAction(act)
        }

        val planObj = obj.get("dispatched_plan")?.takeIf { !it.isJsonNull }?.asJsonObject
        val cmdId = obj.get("dispatched_command_id")?.takeIf { !it.isJsonNull }?.asLong
        val useSim = obj.get("use_simulator")?.asBoolean ?: false

        if (planObj == null || useSim || hasVerifiedPublisherAuthorization) {
            speakObj(obj.get("speech")?.takeIf { !it.isJsonNull }?.asJsonObject)
        }

        val verified = obj.get("verified_update")?.takeIf { !it.isJsonNull }?.asJsonObject
        val outcomeOk = verified?.get("status")?.asString?.let { it == "VERIFIED" }
        updateHudAndTelemetry(transcript = rawTranscript, status = uiStatus, outcomeOk = outcomeOk)
        overlay?.updateStatus(uiStatus)

        if (planObj != null && cmdId != null && !useSim) {
            executeLiveAccessibilityPlan(cmdId, planObj)
        }
    }

    private fun processQueueTickResponse(json: String) {
        val obj = runCatching { JsonParser.parseString(json).asJsonObject }.getOrNull() ?: return
        val uiStatus = obj.get("ui_status")?.takeIf { !it.isJsonNull }?.asString
        val planObj = obj.get("dispatched_plan")?.takeIf { !it.isJsonNull }?.asJsonObject
        val cmdId = obj.get("dispatched_command_id")?.takeIf { !it.isJsonNull }?.asLong
        val useSim = obj.get("use_simulator")?.asBoolean ?: false
        if (planObj == null || useSim || hasVerifiedPublisherAuthorization) {
            speakObj(obj.get("speech")?.takeIf { !it.isJsonNull }?.asJsonObject)
        }

        val verified = obj.get("verified_update")?.takeIf { !it.isJsonNull }?.asJsonObject
        if (verified != null) {
            val statusStr = verified.get("status")?.asString ?: ""
            val ok = statusStr == "VERIFIED"
            updateHudAndTelemetry(
                transcript = _hudState.value.lastTranscript,
                status = verified.get("status_reason")?.asString ?: uiStatus ?: statusStr,
                outcomeOk = ok
            )
        } else if (!uiStatus.isNullOrBlank()) {
            updateHudAndTelemetry(
                transcript = _hudState.value.lastTranscript,
                status = uiStatus,
                outcomeOk = _hudState.value.lastOutcomeOk
            )
            overlay?.updateStatus(uiStatus)
        }

        if (planObj != null && cmdId != null && !useSim) {
            executeLiveAccessibilityPlan(cmdId, planObj)
        }
    }

    private fun executeLiveAccessibilityPlan(cmdId: Long, plan: JsonObject) {
        if (!hasVerifiedPublisherAuthorization) {
            ZephyrusNative.reportGestureResultJson(cmdId, false, SystemClock.elapsedRealtime())
            ZephyrusNative.handleTranscriptJson("cancel", deckCards, 0L, 0L, 0L, SystemClock.elapsedRealtime(),
                sourceSessionId = ZephyrusNative.currentSessionId(), requireAudio = false)
            _hudState.value = _hudState.value.copy(
                commandStatus = LIVE_ACTION_BLOCK_REASON, pendingCount = 0, lastOutcomeOk = false
            )
            overlay?.updateStatus(LIVE_ACTION_BLOCK_REASON)
            return
        }
        val sessionId = ZephyrusNative.currentSessionId()
        if (!SentinelController.isSessionCurrent(sessionId)) return
        val acc = ZephyrusAccessibilityService.instance
        if (acc == null) {
            ZephyrusNative.reportGestureResultJson(cmdId, false, SystemClock.elapsedRealtime())
            overlay?.updateStatus("ERROR: Accessibility service disabled")
            EchoSpeechManager.speak(
                "Accessibility service is not enabled.",
                EchoPriority.URGENT,
                "acc_missing"
            )
            return
        }

        val slotX = plan.get("slot_x")?.asFloat ?: return
        val slotY = plan.get("slot_y")?.asFloat ?: return
        val zoneX = plan.get("zone_x")?.asFloat ?: return
        val zoneY = plan.get("zone_y")?.asFloat ?: return
        val card = plan.get("card")?.asString ?: "Card"

        overlay?.setPassthrough(true)
        acc.playCard(slotX, slotY, zoneX, zoneY, gestureMode) { ok ->
            handler.post {
                if (!SentinelController.isSessionCurrent(sessionId)) return@post
                overlay?.setPassthrough(false)
                ZephyrusNative.reportGestureResultJson(cmdId, ok, SystemClock.elapsedRealtime())
                if (!ok) {
                    val msg = "Gesture cancelled for $card"
                    updateHudAndTelemetry(_hudState.value.lastTranscript, msg, false)
                    overlay?.updateStatus("ERROR: $msg")
                } else {
                    // Schedule verification checks over the next 1.6s window
                    listOf(350L, 900L, 1650L).forEach { delayMs ->
                        handler.postDelayed({
                            if (SentinelController.isSessionCurrent(sessionId)) checkQueue()
                        }, delayMs)
                    }
                }
            }
        }
    }

    private fun handleControlAction(action: String) {
        when {
            action == "PAUSE" -> SentinelController.setManualPause(true)
            action == "RESUME" -> SentinelController.setManualPause(false)
            action == "STOP_COMPANION" -> SentinelController.setMasterToggle(false)
            action.startsWith("SET_MODE:") -> {
                val modeName = action.removePrefix("SET_MODE:").uppercase()
                runCatching { FeedbackMode.valueOf(modeName) }.getOrNull()?.let { mode ->
                    onFeedbackModeVoiceChange?.invoke(mode)
                }
            }
        }
    }

    private fun speakObj(speechObj: JsonObject?) {
        if (!SentinelController.isSessionCurrent(ZephyrusNative.currentSessionId())) return
        if (speechObj == null) return
        val text = speechObj.get("text")?.asString ?: return
        val prioStr = speechObj.get("priority")?.asString ?: "NORMAL"
        val dedupe = speechObj.get("dedupe_key")?.asString ?: text
        val ttl = speechObj.get("ttl_ms")?.asLong ?: 4500L
        val prio = when (prioStr) {
            "URGENT" -> EchoPriority.URGENT
            "INFO" -> EchoPriority.INFO
            else -> EchoPriority.NORMAL
        }
        EchoSpeechManager.speak(text, prio, dedupe, ttl)
    }

    private fun updateHudAndTelemetry(transcript: String, status: String, outcomeOk: Boolean?) {
        val health = runCatching { JsonParser.parseString(ZephyrusNative.getHealthJson()).asJsonObject }.getOrNull()
        val tel = health?.getAsJsonObject("telemetry")
        val actionMs = tel?.get("last_speech_to_action_ms")?.takeIf { !it.isJsonNull }?.asLong
        val verifiedMs = tel?.get("last_speech_to_verified_ms")?.takeIf { !it.isJsonNull }?.asLong
        val pendingLen = runCatching {
            JsonParser.parseString(ZephyrusNative.getPendingQueueJson()).asJsonArray.size()
        }.getOrDefault(0)

        _hudState.value = HudRuntimeState(
            lastTranscript = transcript,
            commandStatus = status,
            pendingCount = pendingLen,
            lastSpeechToActionMs = actionMs,
            lastSpeechToVerifiedMs = verifiedMs,
            lastOutcomeOk = outcomeOk
        )
        Log.d(TAG, "HUD status='$status' pending=$pendingLen actionMs=$actionMs verifiedMs=$verifiedMs")
    }
}
