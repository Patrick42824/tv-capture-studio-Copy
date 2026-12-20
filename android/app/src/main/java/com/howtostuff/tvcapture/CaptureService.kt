
package com.howtostuff.tvcapture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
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
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

class CaptureService : Service() {

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_HOST = "host"
        const val ACTION_STOP = "com.howtostuff.tvcapture.STOP"

        private const val PORT = 8765
        private const val CHANNEL = "tv_capture_channel"
        private const val TAG = "TVCapture"
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var socket: Socket? = null
    private var output: DataOutputStream? = null

    private var frameThread: HandlerThread? = null
    private var frameHandler: Handler? = null

    private val running = AtomicBoolean(false)
    private var lastFrameAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        if (intent?.action == ACTION_STOP) {
            stopCapture()
            stopSelf()
            return START_NOT_STICKY
        }

        createNotificationChannel()
        startForeground(7, buildNotification())

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val resultData = getResultData(intent)
        val host = intent?.getStringExtra(EXTRA_HOST).orEmpty()

        if (resultCode == 0 || resultData == null || host.isBlank()) {
            Log.e(TAG, "Missing capture permission or laptop address")
            stopSelf()
            return START_NOT_STICKY
        }

        Thread {
            startStreaming(resultCode, resultData, host)
        }.start()

        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun getResultData(intent: Intent?): Intent? {
        return intent?.getParcelableExtra(EXTRA_RESULT_DATA)
    }

    private fun startStreaming(
        resultCode: Int,
        data: Intent,
        host: String
    ) {
        try {
            Log.i(TAG, "Connecting to $host:$PORT")

            val s = Socket(host, PORT)
            s.tcpNoDelay = true
            socket = s

            output = DataOutputStream(
                BufferedOutputStream(s.getOutputStream(), 1024 * 1024)
            )

            Log.i(TAG, "Socket connected successfully")

            val metrics = DisplayMetrics()

            @Suppress("DEPRECATION")
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager)
                .defaultDisplay.getRealMetrics(metrics)

            val scale = minOf(
                1f,
                1280f / metrics.widthPixels.toFloat()
            )

            val width = (metrics.widthPixels * scale)
                .toInt().coerceAtLeast(640)

            val height = (metrics.heightPixels * scale)
                .toInt().coerceAtLeast(360)

            val manager =
                getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

            projection = manager.getMediaProjection(resultCode, data)

            // Dedicated thread for receiving screen images.
            frameThread = HandlerThread("TVCaptureFrames").also {
                it.start()
            }

            frameHandler = Handler(frameThread!!.looper)

            reader = ImageReader.newInstance(
                width,
                height,
                PixelFormat.RGBA_8888,
                2
            )

            running.set(true)

            reader?.setOnImageAvailableListener({ imageReader ->

                if (!running.get()) return@setOnImageAvailableListener

                val now = System.currentTimeMillis()

                if (now - lastFrameAt < 90) {
                    imageReader.acquireLatestImage()?.close()
                    return@setOnImageAvailableListener
                }

                val image = imageReader.acquireLatestImage()
                    ?: return@setOnImageAvailableListener

                var bitmap: Bitmap? = null
                var cropped: Bitmap? = null

                try {
                    val plane = image.planes[0]
                    val buffer = plane.buffer

                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = rowStride - pixelStride * width

                    val paddedWidth = width + rowPadding / pixelStride

                    bitmap = Bitmap.createBitmap(
                        paddedWidth,
                        height,
                        Bitmap.Config.ARGB_8888
                    )

                    bitmap.copyPixelsFromBuffer(buffer)

                    cropped = if (paddedWidth != width) {
                        Bitmap.createBitmap(bitmap, 0, 0, width, height)
                    } else {
                        bitmap
                    }

                    val bytes = java.io.ByteArrayOutputStream().use { stream ->
                        cropped.compress(Bitmap.CompressFormat.JPEG, 55, stream)
                        stream.toByteArray()
                    }

                    synchronized(this) {
                        output?.writeInt(bytes.size)
                        output?.write(bytes)
                        output?.flush()
                    }

                    lastFrameAt = now

                } catch (e: Exception) {
                    Log.e(TAG, "Frame sending error", e)
                    running.set(false)

                } finally {
                    if (cropped != null && cropped !== bitmap) {
                        cropped.recycle()
                    }

                    bitmap?.recycle()
                    image.close()
                }

            }, frameHandler)

            virtualDisplay = projection?.createVirtualDisplay(
                "TVCaptureStudio",
                width,
                height,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader?.surface,
                null,
                null
            )

            Log.i(TAG, "Screen capture started: ${width}x${height}")

            while (running.get() && !s.isClosed) {
                Thread.sleep(500)
            }

        } catch (e: Exception) {
            Log.e(TAG, "Streaming failed", e)

        } finally {
            stopCapture()
            stopSelf()
        }
    }

    private fun stopCapture() {
        running.set(false)

        try {
            virtualDisplay?.release()
        } catch (_: Exception) {}

        try {
            reader?.close()
        } catch (_: Exception) {}

        try {
            projection?.stop()
        } catch (_: Exception) {}

        try {
            socket?.close()
        } catch (_: Exception) {}

        frameThread?.quitSafely()

        virtualDisplay = null
        reader = null
        projection = null
        socket = null
        output = null
        frameHandler = null
        frameThread = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL,
                "TV screen capture",
                NotificationManager.IMPORTANCE_LOW
            )

            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL)
        } else {
            Notification.Builder(this)
        }

        return builder
            .setContentTitle("TV Capture Studio")
            .setContentText("Screen sharing is active")
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        stopCapture()
        super.onDestroy()
    }
}
