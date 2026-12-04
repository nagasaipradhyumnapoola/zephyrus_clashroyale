package com.zephyrus.controller.lifecycle

import android.Manifest
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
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
import com.zephyrus.controller.speech.EchoSpeechManager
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

    @Volatile
    private var permissionMonitoringReady = false

    private var overlayManager: OverlayManager? = null

    private var onSpeakCallback: ((String, Boolean) -> Unit)? = null
    private var onStopSpeechCallback: (() -> Unit)? = null
    private var pendingSpeechSessionId: Long? = null
    private val _practiceMicActive = MutableStateFlow(false)
    val practiceMicActive: StateFlow<Boolean> = _practiceMicActive.asStateFlow()

    @Volatile
    private var practiceMicrophoneEnabled = false

    @Volatile
    private var focusedControllerOwner: Any? = null

    /** Activity focus proves ownership for local Practice; never authorizes the game. */
    fun onControllerWindowFocusChanged(owner: Any, focused: Boolean) {
        if (focused) focusedControllerOwner = owner
        else if (focusedControllerOwner === owner) focusedControllerOwner = null
    }

    fun hasFocusedPracticeWindow(): Boolean = focusedControllerOwner != null &&
        _snapshot.value.practiceMode &&
        _snapshot.value.foregroundPackage == appContext?.packageName

    private fun updatePracticeMicState(enabled: Boolean) {
        practiceMicrophoneEnabled = enabled
        _practiceMicActive.value = enabled
    }

    private val appOpsListener = AppOpsManager.OnOpChangedListener { _, packageName ->
        val app = appContext
        if (app != null && (packageName == null || packageName == app.packageName)) {
            onSensitivePermissionStateChanged()
        }
    }

    private val accessibilitySettingsObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) = onSensitivePermissionStateChanged()
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    Log.i(TAG, "Screen locked — suspending companion")
                    // Do not trust the last app owner after lock/unlock.
                    ZephyrusNative.onForegroundPackage("")
                    applySnapshot(ZephyrusNative.onScreenLock(true))
                }
                Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> {
                    // SCREEN_ON does not imply that the keyguard was dismissed.
                    appContext?.let { refreshPermissions(it) }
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
        ZephyrusNative.onForegroundPackage(ZephyrusAccessibilityService.currentForegroundPackage.orEmpty())
        refreshPermissions(app)
        registerPermissionObservers(app)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(ACTION_EMERGENCY_STOP)
        }
        ContextCompat.registerReceiver(app, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        ZephyrusAccessibilityService.onForegroundPackageChanged = { pkg ->
            if (Looper.myLooper() == Looper.getMainLooper()) {
                onForegroundPackageChanged(pkg)
            } else {
                mainHandler.post { onForegroundPackageChanged(pkg) }
            }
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
        applySnapshot(snap, stopCaptureOnDisable = !enabled)
    }

    fun setManualPause(paused: Boolean) {
        applySnapshot(ZephyrusNative.setManualPause(paused))
    }

    fun setPracticeMode(enabled: Boolean, enableMicrophone: Boolean = false) {
        val ctx = appContext ?: return
        refreshPermissions(ctx)
        updatePracticeMicState(enabled && enableMicrophone)
        if (enabled) {
            ZephyrusNative.onForegroundPackage(ctx.packageName)
        }
        applySnapshot(ZephyrusNative.setPracticeMode(enabled))
    }

    fun setPracticeMicrophoneEnabled(enabled: Boolean) {
        updatePracticeMicState(enabled && _snapshot.value.practiceMode)
        appContext?.let { refreshPermissions(it) }
    }

    fun setBattleActive(active: Boolean) {
        applySnapshot(ZephyrusNative.setBattleActive(active))
    }

    fun onForegroundPackageChanged(packageName: String) {
        // Revoke stale ownership before permission refresh can activate runtime work.
        val snap = ZephyrusNative.onForegroundPackage(packageName)
        val ctx = appContext
        if (ctx != null) refreshPermissions(ctx) else applySnapshot(snap)
    }

    fun onAccessibilityUnavailable() {
        ZephyrusNative.onForegroundPackage("")
        val permissions = _snapshot.value.permissions
        applySnapshot(ZephyrusNative.setPermissions(
            permissions.microphone, permissions.overlay, false,
            permissions.projectionConsent, permissions.notifications
        ))
    }

    fun isSessionCurrent(sessionId: Long): Boolean =
        sessionId != 0L && sessionId == _snapshot.value.sessionId &&
            isGameplayOrPracticeActive(_snapshot.value) &&
            ZephyrusNative.isSessionEligible(sessionId)

    private fun isAudioSessionCurrent(sessionId: Long): Boolean =
        isSessionCurrent(sessionId) && ZephyrusNative.isAudioAllowed() &&
            (!_snapshot.value.practiceMode || practiceMicrophoneEnabled)

    fun onSpeechServiceCreated(service: SpeechService) {
        val sessionId = pendingSpeechSessionId
        if (sessionId == null || !isAudioSessionCurrent(sessionId)) {
            service.stopListening()
            return
        }
        configureSpeechService(service, sessionId)
    }

    fun onSpeechServiceError(detail: String) {
        applySnapshot(ZephyrusNative.reportSubsystemError(detail))
    }

    fun onSpeechServiceDestroyed() {
        // A rapid exit/re-entry can configure an instance already awaiting destruction.
        // Replace it only for the still-authorized session that requested listening.
        val sessionId = pendingSpeechSessionId ?: return
        val ctx = appContext ?: return
        if (isAudioSessionCurrent(sessionId)) {
            pendingSpeechSessionId = null
            ensureSpeechListening(ctx, announceWelcome = false)
        }
    }

    fun emergencyStop() {
        applySnapshot(ZephyrusNative.setMasterToggle(false), stopCaptureOnDisable = true)
    }

    fun refreshPermissions(context: Context): PermissionSnapshot {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        val power = context.getSystemService(PowerManager::class.java)
        ZephyrusNative.onScreenLock(keyguard?.isKeyguardLocked != false || power?.isInteractive != true)
        val perms = readPermissions(context)
        val previous = _snapshot.value
        if (runtimePermissionWasRevoked(previous, perms) && previous.practiceMode) {
            // Revoking microphone consent ends voice opt-in; typed Practice stays available.
            updatePracticeMicState(false)
            EchoSpeechManager.stopSpeaking()
        }
        var snap = ZephyrusNative.setPermissions(
            microphone = perms.microphone,
            overlay = perms.overlay,
            accessibility = perms.accessibility,
            projectionConsent = perms.projectionConsent,
            notifications = perms.notifications
        )
        if (runtimePermissionWasRevoked(previous, perms) && !previous.practiceMode &&
            isGameplayOrPracticeActive(snap)) {
            // Projection/notification changes may not affect Rust core_ready(), but still end capture.
            snap = ZephyrusNative.reportSubsystemError(
                "Permission revoked. Review Setup, then turn the controller off and on."
            )
        }
        applySnapshot(snap)
        return perms
    }

    fun readPermissions(context: Context): PermissionSnapshot {
        val mic = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED && recordAudioAppOpAllowed(context)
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

    private fun registerPermissionObservers(context: Context) {
        try {
            val appOps = context.getSystemService(AppOpsManager::class.java)
                ?: throw IllegalStateException("AppOps unavailable")
            listOf(AppOpsManager.OPSTR_RECORD_AUDIO, AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW).forEach { op ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    appOps.startWatchingMode(op, context.packageName, AppOpsManager.WATCH_FOREGROUND_CHANGES, appOpsListener)
                } else {
                    appOps.startWatchingMode(op, context.packageName, appOpsListener)
                }
            }
            context.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
                false, accessibilitySettingsObserver
            )
            context.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.ACCESSIBILITY_ENABLED),
                false, accessibilitySettingsObserver
            )
            permissionMonitoringReady = true
        } catch (error: RuntimeException) {
            permissionMonitoringReady = false
            Log.w(TAG, "Sensitive permission monitoring unavailable", error)
            onSpeechServiceError("Permission monitoring unavailable. Voice and screen capture are suspended.")
        }
    }

    private fun onSensitivePermissionStateChanged() {
        val context = appContext ?: return
        val permissions = runCatching { readPermissions(context) }.getOrElse { PermissionSnapshot() }
        val previous = _snapshot.value
        if (runtimePermissionWasRevoked(previous, permissions)) {
            if (previous.practiceMode) updatePracticeMicState(false)
            val next = ZephyrusNative.setPermissions(
                permissions.microphone, permissions.overlay, permissions.accessibility,
                permissions.projectionConsent, permissions.notifications
            )
            if (!previous.practiceMode && isGameplayOrPracticeActive(next)) {
                ZephyrusNative.reportSubsystemError(
                    "Permission revoked. Review Setup, then turn the controller off and on."
                )
            }
            // Invalidate native eligibility and stop resource use on the delivered callback,
            // before posting UI reconciliation or allowing any recovery path to run.
            SpeechService.instance?.stopListening()
            EchoSpeechManager.stopSpeaking()
            ScreenCaptureService.isPaused = true
            HandDetector.stopScanning()
            ScreenCaptureService.instance?.clearFrames()
            ZephyrusAccessibilityService.instance?.cancelPendingGestures()
            CommandRouter.invalidateSession()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            refreshPermissions(context)
        } else {
            mainHandler.postAtFrontOfQueue { refreshPermissions(context) }
        }
    }

    private fun runtimePermissionWasRevoked(previous: SessionSnapshot, next: PermissionSnapshot): Boolean {
        if (!isGameplayOrPracticeActive(previous)) return false
        val old = previous.permissions
        if (previous.practiceMode) return practiceMicrophoneEnabled && old.microphone && !next.microphone
        return (old.microphone && !next.microphone) || (old.overlay && !next.overlay) ||
            (old.accessibility && !next.accessibility) || (old.projectionConsent && !next.projectionConsent) ||
            (old.notifications && !next.notifications)
    }

    @Suppress("DEPRECATION")
    private fun recordAudioAppOpAllowed(context: Context): Boolean {
        if (initialized && !permissionMonitoringReady) return false
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        return when (appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_RECORD_AUDIO, context.applicationInfo.uid, context.packageName
        )) {
            AppOpsManager.MODE_ALLOWED, AppOpsManager.MODE_DEFAULT -> true
            AppOpsManager.MODE_FOREGROUND ->
                _snapshot.value.foregroundPackage == context.packageName ||
                    SpeechService.instance?.isActivelyListening() == true
            else -> false
        }
    }

    private fun isAccessibilityEnabled(context: Context): Boolean {
        if (ZephyrusAccessibilityService.instance == null) return false
        val enabledServices = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val component = android.content.ComponentName(context, ZephyrusAccessibilityService::class.java)
        return enabledServices.split(':').any {
            android.content.ComponentName.unflattenFromString(it) == component
        }
    }

    private fun applySnapshot(next: SessionSnapshot, stopCaptureOnDisable: Boolean = false) {
        val prev = _snapshot.value
        _snapshot.value = next
        if (!next.practiceMode) updatePracticeMicState(false)

        val activeNow = isGameplayOrPracticeActive(next)
        val activeBefore = isGameplayOrPracticeActive(prev)

        if (!activeNow) {
            suspendAllRuntimeWork(stopCaptureService = stopCaptureOnDisable && next.state == LifecycleState.DISABLED)
            return
        }

        val ctx = appContext ?: return
        if (next.sessionId != prev.sessionId) {
            CommandRouter.invalidateSession()
            ZephyrusAccessibilityService.instance?.cancelPendingGestures()
        }
        // Eligible Clash Royale session (or explicit Practice Simulator)
        val showOverlay = next.foregroundPackage == CLASH_ROYALE_PACKAGE && next.permissions.overlay
        if (showOverlay) {
            ensureOverlayShown(ctx)
        } else {
            overlayManager?.hide()
        }

        // Start/resume speech ONLY if Rust Guardian permits audio capture
        if (isAudioSessionCurrent(next.sessionId)) {
            ensureSpeechListening(ctx, announceWelcome = !activeBefore && !next.practiceMode)
        } else {
            stopSpeechCapture()
        }

        // Resume MediaProjection frame stream ONLY when inside Clash Royale
        if (!next.practiceMode && next.foregroundPackage == CLASH_ROYALE_PACKAGE &&
            next.permissions.projectionConsent && ScreenCaptureService.instance != null) {
            ScreenCaptureService.isPaused = false
            if (!HandDetector.isScanning) {
                HandDetector.startScanning(CommandRouter.deckCards, ctx) { hand ->
                    mainHandler.post {
                        if (!isSessionCurrent(next.sessionId)) return@post
                        overlayManager?.updateHandDisplay(hand)
                        CommandRouter.checkQueue()
                    }
                }
            }
        } else {
            HandDetector.stopScanning()
            ScreenCaptureService.isPaused = true
            ScreenCaptureService.instance?.clearFrames()
        }
    }

    private fun isGameplayOrPracticeActive(snap: SessionSnapshot): Boolean {
        return snap.state == LifecycleState.ACTIVATING ||
            snap.state == LifecycleState.GAME_LOBBY ||
            snap.state == LifecycleState.BATTLE_ACTIVE
    }

    private fun suspendAllRuntimeWork(stopCaptureService: Boolean) {
        stopSpeechCapture()
        EchoSpeechManager.stopSpeaking()
        onStopSpeechCallback?.invoke()
        CommandRouter.invalidateSession()
        ZephyrusAccessibilityService.instance?.cancelPendingGestures()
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
        val sessionId = _snapshot.value.sessionId
        if (!isAudioSessionCurrent(sessionId)) return
        val svc = SpeechService.instance
        if (svc == null) {
            if (pendingSpeechSessionId == sessionId) return
            pendingSpeechSessionId = sessionId
            try {
                ctx.startForegroundService(Intent(ctx, SpeechService::class.java))
            } catch (error: SecurityException) {
                Log.w(TAG, "Microphone service requires user activation", error)
                onSpeechServiceError("Microphone start blocked. Open ZEPHYRUS and start Practice again.")
                return
            } catch (error: IllegalStateException) {
                Log.w(TAG, "Foreground service start blocked", error)
                onSpeechServiceError("Background microphone start blocked. Open ZEPHYRUS to activate it.")
                return
            }
        } else {
            pendingSpeechSessionId = sessionId
            configureSpeechService(svc, sessionId)
        }
        if (announceWelcome && svc?.isReady() == true) {
            onSpeakCallback?.invoke("ZEPHYRUS is ready. I am listening.", false)
        }
    }

    private fun configureSpeechService(service: SpeechService, sessionId: Long) {
        service.onRecognitionEvent = { event ->
            if (event.sessionId == sessionId && isAudioSessionCurrent(sessionId)) {
                CommandRouter.handleRecognitionEvent(event)
            }
        }
        // SpeechService emits both forms for compatibility; route each endpoint once.
        service.onTranscript = null
        service.onReady = {
            if (isAudioSessionCurrent(sessionId)) service.startListening()
        }
    }

    private fun stopSpeechCapture() {
        pendingSpeechSessionId = null
        SpeechService.instance?.let { service ->
            service.onReady = null
            service.onRecognitionEvent = null
            service.onTranscript = null
            service.stopListening()
        }
        val ctx = appContext ?: return
        // Also cancel a queued start whose onCreate has not run yet.
        ctx.stopService(Intent(ctx, SpeechService::class.java))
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
