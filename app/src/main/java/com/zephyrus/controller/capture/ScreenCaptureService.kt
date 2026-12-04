package com.zephyrus.controller.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import com.zephyrus.controller.R
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.nativecore.ZephyrusNative
import java.util.concurrent.atomic.AtomicLong

data class CapturedPixels(val pixels: IntArray, val width: Int, val height: Int,
    val capturedAtMs: Long, val sessionId: Long)

class ScreenCaptureService : Service() {

    companion object {
        private const val TAG = "Zephyrus"
        private const val CHANNEL_ID = "zephyrus_capture"
        private const val NOTIFICATION_ID = 1001
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_DATA = "data"

        @Volatile
        var instance: ScreenCaptureService? = null
            private set

        @Volatile
        var isPaused: Boolean = true
            set(value) {
                if (field == value) return
                field = true
                // Stop rendering into the reader while suspended; retain only the consent session.
                runCatching { instance?.virtualDisplay?.surface = null }
                instance?.clearFrames()
                if (!value) {
                    instance?.discardQueuedImages()
                    instance?.resumeAfterNanos = System.nanoTime()
                    field = false
                    val service = instance
                    if (service != null && service.frameAllowed(ZephyrusNative.currentSessionId())) {
                        runCatching { service.virtualDisplay?.surface = service.imageReader?.surface }
                    }
                }
            }

        private val latestFrameTimestampMs = AtomicLong(0L)

        /** Copy under the producer lock; a Bitmap must never escape while it can be recycled. */
        fun copyLatestFrame(reuse: IntArray): CapturedPixels? = instance?.copyFrame(reuse)
        fun getLatestFrameTimestampMs(): Long = latestFrameTimestampMs.get()
    }

    private val frameLock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val captureEpoch = AtomicLong(0L)
    private var mediaProjection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var latestFrame: Bitmap? = null
    private var spareFrame: Bitmap? = null
    private var paddedScratch: Bitmap? = null
    private var paddedCanvas: Canvas? = null
    private var reuseSrcRect = Rect()
    private var reuseDstRect = Rect()
    private var latestFrameSessionId = 0L
    private var resumeAfterNanos = Long.MAX_VALUE

    private fun frameAllowed(sessionId: Long): Boolean = !isPaused &&
        ZephyrusNative.isSessionEligible(sessionId) &&
        SentinelController.snapshot.value.foregroundPackage == SentinelController.CLASH_ROYALE_PACKAGE &&
        !SentinelController.snapshot.value.practiceMode

    private fun copyFrame(reuse: IntArray): CapturedPixels? = synchronized(frameLock) {
        val frame = latestFrame ?: return@synchronized null
        val sessionId = latestFrameSessionId
        val timestamp = latestFrameTimestampMs.get()
        val age = SystemClock.elapsedRealtime() - timestamp
        if (!frameAllowed(sessionId) || age !in 0L..1200L) return@synchronized null
        val pixels = if (reuse.size == frame.width * frame.height) reuse else IntArray(frame.width * frame.height)
        frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
        CapturedPixels(pixels, frame.width, frame.height, timestamp, sessionId)
    }

    private var screenWidth = 0
    private var screenHeight = 0
    private var screenDensity = 0

    fun isProjectionActive(): Boolean = mediaProjection != null && virtualDisplay != null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        screenWidth = metrics.widthPixels
        screenHeight = metrics.heightPixels
        screenDensity = metrics.densityDpi
        Log.i(TAG, "ScreenCaptureService created: ${screenWidth}x${screenHeight} @ ${screenDensity}dpi")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        try {
            startForeground(NOTIFICATION_ID, buildNotification())
            // One projection and virtual display per fresh consent token. Repeated service starts
            // must never reuse an already-consumed token or leave an older projection running.
            if (mediaProjection != null) return START_NOT_STICKY
            val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
            val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent?.getParcelableExtra(EXTRA_DATA)
            }
            if (resultCode != android.app.Activity.RESULT_OK || data == null) {
                stopSelf()
                return START_NOT_STICKY
            }
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = manager.getMediaProjection(resultCode, data) ?: error("Projection unavailable")
            mediaProjection = projection
            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    if (mediaProjection !== projection) return
                    releaseProjection(stopProjection = false)
                    SentinelController.refreshPermissions(applicationContext)
                    stopSelf()
                }

                override fun onCapturedContentResize(width: Int, height: Int) {
                    if (mediaProjection !== projection || width <= 0 || height <= 0) return
                    if (width == screenWidth && height == screenHeight) return
                    mainHandler.post {
                        if (mediaProjection !== projection) return@post
                        resizeCapture(width, height)
                    }
                }

                override fun onCapturedContentVisibilityChanged(isVisible: Boolean) {
                    if (mediaProjection !== projection) return
                    if (!isVisible) clearFrames()
                }
            }
            projectionCallback = callback
            projection.registerCallback(callback, mainHandler)
            startCapture(projection)
            SentinelController.refreshPermissions(applicationContext)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Screen capture requires fresh system consent: ${e.javaClass.simpleName}")
            releaseProjection(stopProjection = true)
            SentinelController.refreshPermissions(applicationContext)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    fun clearFrames() {
        captureEpoch.incrementAndGet()
        synchronized(frameLock) {
            latestFrame?.recycle()
            latestFrame = null
            spareFrame?.recycle()
            spareFrame = null
            latestFrameSessionId = 0L
            latestFrameTimestampMs.set(0L)
        }
        paddedCanvas = null
        paddedScratch?.recycle()
        paddedScratch = null
    }

    private fun discardQueuedImages() {
        runCatching { imageReader?.acquireLatestImage()?.close() }
    }

    private fun releaseProjection(stopProjection: Boolean) {
        isPaused = true
        clearFrames()
        val projection = mediaProjection
        mediaProjection = null
        projectionCallback?.let { callback -> runCatching { projection?.unregisterCallback(callback) } }
        projectionCallback = null
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.setOnImageAvailableListener(null, null)
        imageReader?.close()
        imageReader = null
        if (stopProjection) runCatching { projection?.stop() }
    }

    private fun resizeCapture(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        clearFrames()
        screenWidth = width
        screenHeight = height
        val oldReader = imageReader
        val newReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        attachReaderListener(newReader)
        imageReader = newReader
        virtualDisplay?.resize(width, height, screenDensity)
        virtualDisplay?.surface = if (isPaused) null else newReader.surface
        oldReader?.setOnImageAvailableListener(null, null)
        oldReader?.close()
    }

    private fun startCapture(projection: MediaProjection) {
        val reader = ImageReader.newInstance(screenWidth, screenHeight, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        attachReaderListener(reader)
        virtualDisplay = projection.createVirtualDisplay("ZephyrusCapture",
            screenWidth, screenHeight, screenDensity, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            if (isPaused) null else reader.surface, null, mainHandler)
    }

    private fun attachReaderListener(reader: ImageReader) {
        reader.setOnImageAvailableListener({ source ->
            if (source !== imageReader) return@setOnImageAvailableListener
            val image = runCatching { source.acquireLatestImage() }.getOrNull()
                ?: return@setOnImageAvailableListener
            var bitmap: Bitmap? = null
            try {
                val sessionId = ZephyrusNative.currentSessionId()
                val epoch = captureEpoch.get()
                if (!frameAllowed(sessionId)) return@setOnImageAvailableListener
                val nowNanos = System.nanoTime()
                // Buffer provenance comes from the source image, not the callback delivery time.
                // Discard images rendered before resume and delayed/future source buffers.
                val sourceNanos = image.timestamp
                val ageNanos = nowNanos - sourceNanos
                if (sourceNanos < resumeAfterNanos || ageNanos !in 0L..1_200_000_000L) {
                    return@setOnImageAvailableListener
                }
                val capturedAtMs = SystemClock.elapsedRealtime() - ageNanos / 1_000_000L
                val plane = image.planes[0]
                val pixelStride = plane.pixelStride
                val bitmapWidth = plane.rowStride / pixelStride
                val reusableTarget = synchronized(frameLock) {
                    val candidate = spareFrame
                    spareFrame = null
                    candidate
                }?.takeIf { !it.isRecycled && it.width == screenWidth && it.height == screenHeight }
                val target = reusableTarget
                    ?: Bitmap.createBitmap(screenWidth, screenHeight, Bitmap.Config.ARGB_8888)
                bitmap = target
                if (bitmapWidth == screenWidth) {
                    target.copyPixelsFromBuffer(plane.buffer)
                } else {
                    val existingScratch = paddedScratch
                    val scratch = if (existingScratch != null && !existingScratch.isRecycled &&
                        existingScratch.width == bitmapWidth && existingScratch.height == screenHeight
                    ) {
                        existingScratch
                    } else {
                        existingScratch?.recycle()
                        Bitmap.createBitmap(bitmapWidth, screenHeight, Bitmap.Config.ARGB_8888)
                            .also { paddedScratch = it }
                    }
                    scratch.copyPixelsFromBuffer(plane.buffer)
                    val canvas = paddedCanvas?.also { it.setBitmap(target) }
                        ?: Canvas(target).also { paddedCanvas = it }
                    reuseSrcRect.set(0, 0, screenWidth, screenHeight)
                    reuseDstRect.set(0, 0, screenWidth, screenHeight)
                    canvas.drawBitmap(scratch, reuseSrcRect, reuseDstRect, null)
                }
                synchronized(frameLock) {
                    if (epoch != captureEpoch.get() || !frameAllowed(sessionId)) return@synchronized
                    val evicted = latestFrame
                    latestFrame = target
                    bitmap = null
                    if (evicted != null && !evicted.isRecycled &&
                        evicted.width == screenWidth && evicted.height == screenHeight
                    ) {
                        spareFrame?.recycle()
                        spareFrame = evicted
                    } else {
                        evicted?.recycle()
                    }
                    latestFrameSessionId = sessionId
                    latestFrameTimestampMs.set(capturedAtMs)
                }
            } catch (e: RuntimeException) {
                Log.w(TAG, "Screen frame discarded: ${e.javaClass.simpleName}")
            } finally {
                bitmap?.recycle()
                image.close()
            }
        }, mainHandler)
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "ZEPHYRUS Vision Capture",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Game-scoped screen perception while Clash Royale is active"
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(SentinelController.ACTION_EMERGENCY_STOP).setPackage(packageName)
        val stopPending = PendingIntent.getBroadcast(
            this,
            2001,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Game-scoped vision active")
            .setSmallIcon(R.drawable.ic_zephyrus_notification)
            .addAction(
                Notification.Action.Builder(
                    null,
                    "Emergency Stop",
                    stopPending
                ).build()
            )
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        releaseProjection(stopProjection = true)
        if (instance === this) instance = null
        SentinelController.refreshPermissions(applicationContext)
        super.onDestroy()
        Log.i(TAG, "ScreenCaptureService destroyed")
    }
}
