package com.zephyrus.controller.nativecore

import android.os.SystemClock
import android.util.Log

/**
 * Typed JNI gateway to the Rust zephyrus-core native library (libzephyrus_core.so).
 */
object ZephyrusNative {

    private const val TAG = "ZephyrusNative"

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

    fun safeVersion(): String = if (isLoaded) nativeVersion() else "unavailable"

    fun initEngine(nowMs: Long = SystemClock.elapsedRealtime()): String =
        if (isLoaded) nativeInit(nowMs) else "{}"

    fun setMasterToggle(enabled: Boolean, nowMs: Long = SystemClock.elapsedRealtime()): String =
        if (isLoaded) nativeSetMasterToggle(enabled, nowMs) else "{}"

    fun onForegroundPackage(packageName: String, nowMs: Long = SystemClock.elapsedRealtime()): String =
        if (isLoaded) nativeOnForegroundPackage(packageName, nowMs) else "{}"

    fun setPermissions(
        microphone: Boolean,
        overlay: Boolean,
        accessibility: Boolean,
        projectionConsent: Boolean,
        notifications: Boolean,
        nowMs: Long = SystemClock.elapsedRealtime()
    ): String = if (isLoaded) {
        nativeSetPermissions(
            microphone, overlay, accessibility, projectionConsent, notifications, nowMs
        )
    } else {
        "{}"
    }

    fun isAudioAllowed(): Boolean = isLoaded && nativeIsAudioAllowed()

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
    @JvmStatic private external fun nativeIsAudioAllowed(): Boolean
    @JvmStatic private external fun nativeGetHealthJson(): String
}
