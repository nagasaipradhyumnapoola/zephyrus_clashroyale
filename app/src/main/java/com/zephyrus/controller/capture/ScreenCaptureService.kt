package com.zephyrus.controller.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import com.zephyrus.controller.R
import com.zephyrus.controller.lifecycle.SentinelController
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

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
        var isPaused: Boolean = false

        private val latestFrameTimestampMs = AtomicLong(0L)

        fun getLatestFrame(): Bitmap? {
            if (isPaused) return null
            return instance?.latestFrame?.get()
        }

        fun getLatestFrameTimestampMs(): Long = latestFrameTimestampMs.get()
    }

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private val latestFrame = AtomicReference<Bitmap?>(null)
    private var previousFrame: Bitmap? = null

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
        startForeground(NOTIFICATION_ID, buildNotification())

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_DATA)
        }

        if (data == null) {
            Log.e(TAG, "ScreenCapture: no MediaProjection consent data")
            stopSelf()
            return START_NOT_STICKY
        }

        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjection = projectionManager.getMediaProjection(resultCode, data)

        if (mediaProjection == null) {
            Log.e(TAG, "ScreenCapture: MediaProjection is null")
            stopSelf()
            return START_NOT_STICKY
        }

        mediaProjection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                Log.i(TAG, "MediaProjection stopped by system")
                clearFrames()
                mediaProjection = null
                SentinelController.refreshPermissions(applicationContext)
                stopSelf()
            }
        }, Handler(Looper.getMainLooper()))

        startCapture()
        SentinelController.refreshPermissions(applicationContext)
        return START_NOT_STICKY
    }

    fun clearFrames() {
        previousFrame?.recycle()
        previousFrame = null
        latestFrame.getAndSet(null)?.recycle()
        latestFrameTimestampMs.set(0L)
    }

    private fun startCapture() {
        imageReader = ImageReader.newInstance(
            screenWidth, screenHeight,
            PixelFormat.RGBA_8888, 2
        )

        imageReader?.setOnImageAvailableListener({ reader ->
            val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                if (isPaused) {
                    return@setOnImageAvailableListener
                }
                val plane = image.planes[0]
                val buffer = plane.buffer
                val rowStride = plane.rowStride
                val pixelStride = plane.pixelStride
                val rowPadding = rowStride - pixelStride * screenWidth

                val bitmapWidth = screenWidth + rowPadding / pixelStride
                val bitmap = Bitmap.createBitmap(bitmapWidth, screenHeight, Bitmap.Config.ARGB_8888)
                bitmap.copyPixelsFromBuffer(buffer)

                val cropped = if (bitmapWidth != screenWidth) {
                    Bitmap.createBitmap(bitmap, 0, 0, screenWidth, screenHeight).also {
                        bitmap.recycle()
                    }
                } else {
                    bitmap
                }

                val oldPrevious = previousFrame
                previousFrame = latestFrame.getAndSet(cropped)
                latestFrameTimestampMs.set(android.os.SystemClock.elapsedRealtime())
                oldPrevious?.recycle()
            } catch (e: Exception) {
                Log.e(TAG, "ScreenCapture frame error: ${e.message}")
            } finally {
                image.close()
            }
        }, null)

        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "ZephyrusCapture",
            screenWidth, screenHeight, screenDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface, null, null
        )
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
        super.onDestroy()
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        mediaProjection?.stop()
        mediaProjection = null
        clearFrames()
        instance = null
        SentinelController.refreshPermissions(applicationContext)
        Log.i(TAG, "ScreenCaptureService destroyed")
    }
}
