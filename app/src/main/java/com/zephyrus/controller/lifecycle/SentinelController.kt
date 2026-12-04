package com.zephyrus.controller.lifecycle

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.zephyrus.controller.MainActivity
import com.zephyrus.controller.accessibility.ZephyrusAccessibilityService
import com.zephyrus.controller.capture.ScreenCaptureService
import com.zephyrus.controller.command.CommandRouter
import com.zephyrus.controller.detection.HandDetector
import com.zephyrus.controller.nativecore.LifecycleState
import com.zephyrus.controller.nativecore.PermissionSnapshot
import com.zephyrus.controller.nativecore.SessionSnapshot
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.overlay.OverlayManager
import com.zephyrus.controller.speech.SpeechService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Central event-driven lifecycle orchestrator (Sentinel + Session + Guardian).
 * Delegates deterministic state transitions and session tokens to Rust zephyrus-core.
 */
object SentinelController {

    private const val TAG = "ZephyrusSentinel"
    const val CLASH_ROYALE_PACKAGE = "com.supercell.clashroyale"
    const val ACTION_EMERGENCY_STOP = "com.zephyrus.controller.ACTION_EMERGENCY_STOP"

    private val mainHandler = Handler(Looper.getMainLooper())

    private val _snapshot = MutableStateFlow(SessionSnapshot())
    val snapshot: StateFlow<SessionSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var initialized = false

    private var overlayManager: OverlayManager? = null

    private var onSpeakCallback: ((String, Boolean) -> Unit)? = null
    private var onStopSpeechCallback: (() -> Unit)? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    Log.i(TAG, "Screen locked — suspending companion")
                    applySnapshot(ZephyrusNative.onScreenLock(true))
                }
                Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> {
                    Log.i(TAG, "Screen unlocked — re-evaluating eligibility")
                    applySnapshot(ZephyrusNative.onScreenLock(false))
                }
                ACTION_EMERGENCY_STOP -> {
                    Log.w(TAG, "Emergency stop triggered")
                    emergencyStop()
                }
            }
        }
    }

    fun init(context: Context) {
        if (initialized) return
        val app = context.applicationContext
        appContext = app
        ZephyrusNative.initEngine()
        refreshPermissions(app)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(ACTION_EMERGENCY_STOP)
        }
        ContextCompat.registerReceiver(app, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        ZephyrusAccessibilityService.onForegroundPackageChanged = { pkg ->
            mainHandler.post { onForegroundPackageChanged(pkg) }
        }
        ZephyrusAccessibilityService.currentForegroundPackage?.let { pkg ->
            onForegroundPackageChanged(pkg)
        }

        initialized = true
        Log.i(TAG, "SentinelController initialized (state=${_snapshot.value.state})")
    }

    fun registerSpeechCallbacks(
        onSpeak: (text: String, urgent: Boolean) -> Unit,
        onStopSpeech: () -> Unit
    ) {
        onSpeakCallback = onSpeak
        onStopSpeechCallback = onStopSpeech
    }

    fun setMasterToggle(enabled: Boolean) {
        val ctx = appContext
        if (ctx != null) refreshPermissions(ctx)
        val snap = ZephyrusNative.setMasterToggle(enabled)
        applySnapshot(snap)
    }

    fun setManualPause(paused: Boolean) {
        applySnapshot(ZephyrusNative.setManualPause(paused))
    }

    fun setPracticeMode(enabled: Boolean) {
        val ctx = appContext ?: return
        refreshPermissions(ctx)
        if (enabled) {
            ZephyrusNative.onForegroundPackage(ctx.packageName)
        }
        applySnapshot(ZephyrusNative.setPracticeMode(enabled))
    }

    fun setBattleActive(active: Boolean) {
        applySnapshot(ZephyrusNative.setBattleActive(active))
    }

    fun onForegroundPackageChanged(packageName: String) {
        val ctx = appContext
        if (ctx != null) refreshPermissions(ctx)
        val snap = ZephyrusNative.onForegroundPackage(packageName)
        applySnapshot(snap)
    }

    fun emergencyStop() {
        applySnapshot(ZephyrusNative.setMasterToggle(false))
    }

    fun refreshPermissions(context: Context): PermissionSnapshot {
        val perms = readPermissions(context)
        val snap = ZephyrusNative.setPermissions(
            microphone = perms.microphone,
            overlay = perms.overlay,
            accessibility = perms.accessibility,
            projectionConsent = perms.projectionConsent,
            notifications = perms.notifications
        )
        applySnapshot(snap)
        return perms
    }

    fun readPermissions(context: Context): PermissionSnapshot {
        val mic = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val overlay = Settings.canDrawOverlays(context)
        val acc = isAccessibilityEnabled(context)
        val proj = ScreenCaptureService.instance != null && ScreenCaptureService.instance?.isProjectionActive() == true
        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return PermissionSnapshot(
            microphone = mic,
            overlay = overlay,
            accessibility = acc,
            projectionConsent = proj,
            notifications = notif
        )
    }

    private fun isAccessibilityEnabled(context: Context): Boolean {
        if (ZephyrusAccessibilityService.instance != null) return true
        val enabledServices = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.contains(context.packageName)
    }

    private fun applySnapshot(next: SessionSnapshot) {
        val prev = _snapshot.value
        _snapshot.value = next

        val activeNow = isGameplayOrPracticeActive(next)
        val activeBefore = isGameplayOrPracticeActive(prev)

        if (!activeNow) {
            suspendAllRuntimeWork(stopCaptureService = next.state == LifecycleState.DISABLED)
            return
        }

        val ctx = appContext ?: return
        // Eligible Clash Royale session (or explicit Practice Simulator)
        val showOverlay = next.foregroundPackage == CLASH_ROYALE_PACKAGE && next.permissions.overlay
        if (showOverlay) {
            ensureOverlayShown(ctx)
        } else {
            overlayManager?.hide()
        }

        // Start/resume speech ONLY if Rust Guardian permits audio capture
        if (ZephyrusNative.isAudioAllowed()) {
            ensureSpeechListening(ctx, announceWelcome = !activeBefore && !next.practiceMode)
        } else {
            stopSpeechCapture()
        }

        // Resume MediaProjection frame stream ONLY when inside Clash Royale
        if (next.foregroundPackage == CLASH_ROYALE_PACKAGE && ScreenCaptureService.instance != null) {
            ScreenCaptureService.isPaused = false
            if (!HandDetector.isScanning) {
                HandDetector.startScanning(CommandRouter.deckCards, ctx) { hand ->
                    mainHandler.post {
                        overlayManager?.updateHandDisplay(hand)
                        CommandRouter.checkQueue()
                    }
                }
            }
        }
    }

    private fun isGameplayOrPracticeActive(snap: SessionSnapshot): Boolean {
        return snap.state == LifecycleState.ACTIVATING ||
            snap.state == LifecycleState.GAME_LOBBY ||
            snap.state == LifecycleState.BATTLE_ACTIVE
    }

    private fun suspendAllRuntimeWork(stopCaptureService: Boolean) {
        stopSpeechCapture()
        onStopSpeechCallback?.invoke()
        CommandRouter.invalidateSession()
        HandDetector.stopScanning()
        ScreenCaptureService.isPaused = true
        ScreenCaptureService.instance?.clearFrames()
        overlayManager?.hide()

        val ctx = appContext ?: return
        if (stopCaptureService && ScreenCaptureService.instance != null) {
            ctx.stopService(Intent(ctx, ScreenCaptureService::class.java))
        }
    }

    private fun ensureOverlayShown(ctx: Context) {
        if (overlayManager == null) {
            overlayManager = OverlayManager(ctx)
        }
        overlayManager?.show()
    }

    private fun ensureSpeechListening(ctx: Context, announceWelcome: Boolean) {
        val svc = SpeechService.instance
        if (svc == null) {
            ctx.startForegroundService(Intent(ctx, SpeechService::class.java))
            mainHandler.postDelayed({
                if (ZephyrusNative.isAudioAllowed()) {
                    SpeechService.instance?.let { readySvc ->
                        readySvc.onRecognitionEvent = { ev ->
                            CommandRouter.handleRecognitionEvent(ev)
                        }
                        readySvc.onTranscript = { text, latencyMs ->
                            CommandRouter.handleTranscript(text, latencyMs)
                        }
                        if (readySvc.isReady()) {
                            readySvc.startListening()
                        }
                    }
                }
            }, 600)
        } else {
            svc.onRecognitionEvent = { ev ->
                CommandRouter.handleRecognitionEvent(ev)
            }
            svc.onTranscript = { text, latencyMs ->
                CommandRouter.handleTranscript(text, latencyMs)
            }
            if (svc.isReady()) {
                svc.startListening()
            }
        }
        if (announceWelcome) {
            onSpeakCallback?.invoke("ZEPHYRUS is ready. I am listening.", false)
        }
    }

    private fun stopSpeechCapture() {
        SpeechService.instance?.stopListening()
        val ctx = appContext ?: return
        if (SpeechService.instance != null) {
            ctx.stopService(Intent(ctx, SpeechService::class.java))
        }
    }

    fun requestScreenCaptureConsentFromOverlay() {
        val ctx = appContext ?: return
        val intent = Intent(ctx, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_REQUEST_PROJECTION, true)
        }
        ctx.startActivity(intent)
    }
}
