package com.zephyrus.controller

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.media.projection.MediaProjectionConfig
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.zephyrus.controller.capture.ScreenCaptureService
import com.zephyrus.controller.data.SettingsRepository
import com.zephyrus.controller.deck.DeckManager
import com.zephyrus.controller.detection.CardClassifier
import com.zephyrus.controller.detection.HandDetector
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.overlay.OverlayManager
import com.zephyrus.controller.speech.EchoPriority
import com.zephyrus.controller.speech.EchoSpeechManager
import com.zephyrus.controller.speech.SpeechService
import com.zephyrus.controller.ui.ZephyrusAppShell
import com.zephyrus.controller.ui.theme.ZephyrusTheme
import com.zephyrus.controller.util.Coordinates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "Zephyrus"
        private const val REQUEST_PERMISSIONS = 100
        const val CLASH_ROYALE_PACKAGE = "com.supercell.clashroyale"
        const val EXTRA_REQUEST_PROJECTION = "extra_request_projection"
    }

    val lifecycleSnapshot get() = SentinelController.snapshot

    val masterEnabled = mutableStateOf(false)
    val overlayGranted = mutableStateOf(false)
    val accessibilityEnabled = mutableStateOf(false)
    val micGranted = mutableStateOf(false)
    val notificationGranted = mutableStateOf(true)
    val captureRunning = mutableStateOf(false)
    val speechReady = mutableStateOf(false)
    val speechLoading = mutableStateOf(false)
    val deckCards = mutableStateOf<List<DeckManager.CardInfo>>(emptyList())
    val deckModelWarning = mutableStateOf<String?>(null)
    val clashRoyaleInstalled = mutableStateOf(false)
    val rustCoreVersion = mutableStateOf("uninitialized")

    private var overlayManager: OverlayManager? = null
    private lateinit var mediaProjectionLauncher: ActivityResultLauncher<Intent>
    private lateinit var settingsRepo: SettingsRepository
    private val appScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val controllerFocusOwner = Any()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        settingsRepo = SettingsRepository(applicationContext)
        appScope.launch {
            settingsRepo.settingsFlow.collect { s ->
                EchoSpeechManager.updateSettings(s)
                ZephyrusNative.setFeedbackMode(s.feedbackMode.name)
                OverlayManager.defaultExpanded = !s.overlayCompactDefault
                com.zephyrus.controller.command.CommandRouter.gestureMode = s.gestureMode
                SpeechService.vadThreshold = s.micSensitivity
            }
        }
        com.zephyrus.controller.command.CommandRouter.onFeedbackModeVoiceChange = { mode ->
            appScope.launch { settingsRepo.setFeedbackMode(mode) }
        }

        SentinelController.init(this)
        EchoSpeechManager.init(this)
        SentinelController.registerSpeechCallbacks(
            onSpeak = { text, urgent ->
                EchoSpeechManager.speak(
                    text = text,
                    priority = if (urgent) EchoPriority.URGENT else EchoPriority.NORMAL
                )
            },
            onStopSpeech = { EchoSpeechManager.stopSpeaking() }
        )
        rustCoreVersion.value = ZephyrusNative.safeVersion()
        Coordinates.init(this)
        DeckManager.loadCardDatabase(assets)
        CardClassifier.loadMetadata(this)

        mediaProjectionLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
                    putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                    putExtra(ScreenCaptureService.EXTRA_DATA, result.data)
                }
                startForegroundService(serviceIntent)
                captureRunning.value = true
            }
        }

        if (DeckManager.loadSavedDeck(this)) {
            deckCards.value = DeckManager.currentDeck
            updateDeckModelWarning(DeckManager.currentDeck)
        } else {
            val practiceDeck = DeckManager.loadDefaultPracticeDeck()
            if (practiceDeck.isNotEmpty()) {
                DeckManager.setDeck(practiceDeck, this)
                deckCards.value = practiceDeck
                updateDeckModelWarning(practiceDeck)
            }
        }

        handleDeckIntent(intent)
        refreshPermissionStates()
        SentinelController.onForegroundPackageChanged(packageName)

        if (intent?.getBooleanExtra(EXTRA_REQUEST_PROJECTION, false) == true) {
            startScreenCapture()
        }

        setContent {
            ZephyrusTheme {
                ZephyrusAppShell(activity = this, settingsRepo = settingsRepo)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeckIntent(intent)
        if (intent.getBooleanExtra(EXTRA_REQUEST_PROJECTION, false)) {
            startScreenCapture()
        }
    }

    override fun onResume() {
        super.onResume()
        SentinelController.onControllerWindowFocusChanged(controllerFocusOwner, hasWindowFocus())
        refreshPermissionStates()
        SentinelController.onForegroundPackageChanged(packageName)
    }

    override fun onStop() {
        super.onStop()
        SentinelController.onControllerWindowFocusChanged(controllerFocusOwner, false)
        // Practice may run without Accessibility. Revoke it when our activity leaves.
        if (!isChangingConfigurations && SentinelController.snapshot.value.foregroundPackage == packageName) {
            SentinelController.onForegroundPackageChanged("")
        }
    }

    override fun onPause() {
        SentinelController.onControllerWindowFocusChanged(controllerFocusOwner, false)
        suspendVisiblePractice()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        SentinelController.onControllerWindowFocusChanged(
            controllerFocusOwner,
            hasFocus && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        )
        if (!hasFocus) suspendVisiblePractice()
    }

    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            super.onTopResumedActivityChanged(isTopResumedActivity)
        }
        SentinelController.onControllerWindowFocusChanged(controllerFocusOwner,
            isTopResumedActivity && hasWindowFocus() &&
                lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
        if (!isTopResumedActivity) suspendVisiblePractice()
    }

    private fun suspendVisiblePractice() {
        if (SentinelController.snapshot.value.practiceMode) {
            SentinelController.onForegroundPackageChanged("")
        }
    }

    fun refreshPermissionStates() {
        val perms = SentinelController.refreshPermissions(this)
        overlayGranted.value = perms.overlay
        accessibilityEnabled.value = perms.accessibility
        micGranted.value = perms.microphone
        notificationGranted.value = perms.notifications
        captureRunning.value = perms.projectionConsent
        val svc = SpeechService.instance
        speechReady.value = svc?.isReady() == true
        speechLoading.value = svc != null && !speechReady.value
        clashRoyaleInstalled.value = isClashRoyaleInstalled()
        masterEnabled.value = SentinelController.snapshot.value.masterEnabled
    }

    private fun isClashRoyaleInstalled(): Boolean {
        return try {
            packageManager.getPackageInfo(CLASH_ROYALE_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun toggleMaster(enabled: Boolean) {
        SentinelController.setMasterToggle(enabled)
        masterEnabled.value = SentinelController.snapshot.value.masterEnabled
    }

    fun openClashRoyale() {
        val launchIntent = packageManager.getLaunchIntentForPackage(CLASH_ROYALE_PACKAGE)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launchIntent)
        }
    }

    fun requestOverlayPermission() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        }
    }

    fun requestAccessibility() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun requestRuntimePermissions() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), REQUEST_PERMISSIONS)
        }
    }

    fun startScreenCapture() {
        if (ScreenCaptureService.instance != null) return
        val pm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        // Foreground ownership identifies a full-display source. An arbitrary app-window
        // source has no public package-identity API and may keep showing a different app.
        val consent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            pm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else pm.createScreenCaptureIntent()
        mediaProjectionLauncher.launch(consent)
    }

    fun startSpeechService() {
        if (SpeechService.instance != null) return
        if (!micGranted.value) return
        if (!ZephyrusNative.isAudioAllowed()) return
        startForegroundService(Intent(this, SpeechService::class.java))
        speechLoading.value = true
    }

    fun launchOverlay() {
        if (!overlayGranted.value || !accessibilityEnabled.value) return
        val snapshot = SentinelController.snapshot.value
        if (snapshot.foregroundPackage != CLASH_ROYALE_PACKAGE ||
            !ZephyrusNative.isSessionEligible(snapshot.sessionId)) return
        if (overlayManager == null) {
            overlayManager = OverlayManager(applicationContext)
        }
        overlayManager?.show()
    }

    private fun handleDeckIntent(intent: Intent?) {
        if (intent == null) return
        val cards = when (intent.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.let {
                        it.getItemAt(0).text?.toString() ?: it.getItemAt(0).uri?.toString()
                    }
                text?.let { DeckManager.parseDeckFromText(it) }
            }
            Intent.ACTION_VIEW -> intent.data?.toString()?.let { DeckManager.parseDeckUrl(it) }
            else -> null
        }
        if (!cards.isNullOrEmpty()) {
            applyImportedDeck(cards)
            Log.i(TAG, "DECK: Loaded ${cards.size} cards")
        }
    }

    fun applyImportedDeck(cards: List<DeckManager.CardInfo>) {
        DeckManager.setDeck(cards, this)
        deckCards.value = cards
        updateDeckModelWarning(cards)
        SpeechService.instance?.reloadHotwords()
    }

    private fun updateDeckModelWarning(cards: List<DeckManager.CardInfo>) {
        val unsupported = CardClassifier.unsupportedDeckCards(cards)
        deckModelWarning.value = if (unsupported.isEmpty()) null else {
            "Classifier coverage warning: ${unsupported.joinToString(", ") { it.name }}"
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val enabledServices = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.contains(packageName)
    }

    override fun onDestroy() {
        SentinelController.onControllerWindowFocusChanged(controllerFocusOwner, false)
        super.onDestroy()
        overlayManager?.hide()
        HandDetector.stopScanning()
        appScope.cancel()
    }
}
