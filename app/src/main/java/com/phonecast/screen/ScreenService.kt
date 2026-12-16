package com.phonecast.screen

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.drawable.Icon
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import java.io.ByteArrayOutputStream
import java.security.SecureRandom

class ScreenService : Service() {

    companion object {
        const val ACTION_STOP = "com.phonecast.screen.STOP"
        private const val CHANNEL = "cast"

        @Volatile var running = false
        @Volatile var port = 0
        @Volatile var key = ""
        @Volatile var clients = 0
        @Volatile var error: String? = null
    }

    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var server: StreamServer? = null
    private var bitmap: Bitmap? = null
    private val out = ByteArrayOutputStream(256 * 1024)

    private lateinit var dm: DisplayManager
    private lateinit var bgThread: HandlerThread
    private lateinit var bg: Handler

    private var maxSide = 1280
    private var jpegQuality = 65
    private var curW = 0
    private var curH = 0
    private var lastEncode = 0L
    private var pending = false
    private var stopped = false

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) {
                bg.post { if (running) buildCapture(false) }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        dm = getSystemService(DisplayManager::class.java)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopEverything()
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY

        showNotification()

        val code = intent?.getIntExtra("code", 0) ?: 0
        @Suppress("DEPRECATION")
        val data = intent?.getParcelableExtra<Intent>("data")
        if (data == null) {
            fail("Screen capture permission was missing")
            return START_NOT_STICKY
        }

        when (intent?.getIntExtra("quality", 1) ?: 1) {
            0 -> { maxSide = 960; jpegQuality = 55 }
            2 -> { maxSide = 1920; jpegQuality = 75 }
            else -> { maxSide = 1280; jpegQuality = 65 }
        }

        stopped = false
        error = null
        bgThread = HandlerThread("phonecast")
        bgThread.start()
        bg = Handler(bgThread.looper)

        try {
            val mpm = getSystemService(MediaProjectionManager::class.java)
            val p = mpm.getMediaProjection(code, data)
            projection = p
            p.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopEverything()
                }
            }, bg)

            val k = makeKey()
            val s = StreamServer(k) { n -> clients = n }
            if (!s.start()) {
                fail("Could not open a network port")
                return START_NOT_STICKY
            }
            server = s
            key = k
            port = s.port

            buildCapture(true)
            dm.registerDisplayListener(displayListener, bg)
            clients = 0
            running = true
        } catch (e: Exception) {
            fail("Could not start capture: " + (e.message ?: e.javaClass.simpleName))
        }
        return START_NOT_STICKY
    }

    private fun showNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Screen sharing", NotificationManager.IMPORTANCE_LOW)
        )
        val stopPi = PendingIntent.getService(
            this, 0,
            Intent(this, ScreenService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val openPi = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_cast)
            .setContentTitle("PhoneCast is sharing your screen")
            .setContentText("Tap to open, or stop sharing")
            .setContentIntent(openPi)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_stat_cast), "Stop", stopPi
                ).build()
            )
            .build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
    }

    private fun makeKey(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val r = SecureRandom()
        return (1..6).map { chars[r.nextInt(chars.length)] }.joinToString("")
    }

    private fun screenSize(): Pair<Int, Int> {
        val m = DisplayMetrics()
        @Suppress("DEPRECATION")
        dm.getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m)
        return Pair(m.widthPixels, m.heightPixels)
    }

    private fun buildCapture(first: Boolean) {
        val (w, h) = screenSize()
        val scale = minOf(1f, maxSide.toFloat() / maxOf(w, h))
        val tw = maxOf(2, (w * scale).toInt() and 1.inv())
        val th = maxOf(2, (h * scale).toInt() and 1.inv())
        if (!first && tw == curW && th == curH) return
        curW = tw
        curH = th

        val dpi = resources.displayMetrics.densityDpi
        val old = reader
        val r = ImageReader.newInstance(tw, th, PixelFormat.RGBA_8888, 2)
        r.setOnImageAvailableListener({ rd -> onFrame(rd) }, bg)
        reader = r
        bitmap?.recycle()
        bitmap = null

        if (first) {
            display = projection!!.createVirtualDisplay(
                "PhoneCast", tw, th, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                r.surface, null, bg
            )
        } else {
            display?.resize(tw, th, dpi)
            display?.surface = r.surface
        }
        try {
            old?.close()
        } catch (_: Exception) {
        }
    }

    private fun onFrame(r: ImageReader) {
        val wait = 66 - (SystemClock.elapsedRealtime() - lastEncode)
        if (wait > 0) {
            if (!pending) {
                pending = true
                bg.postDelayed({ pending = false; onFrame(r) }, wait)
            }
            return
        }
        val img = try {
            r.acquireLatestImage()
        } catch (_: Exception) {
            null
        } ?: return
        try {
            lastEncode = SystemClock.elapsedRealtime()
            val plane = img.planes[0]
            val pixelStride = plane.pixelStride
            val rowPadding = plane.rowStride - pixelStride * img.width
            val bw = img.width + rowPadding / pixelStride

            var bmp = bitmap
            if (bmp == null || bmp.width != bw || bmp.height != img.height) {
                bmp?.recycle()
                bmp = Bitmap.createBitmap(bw, img.height, Bitmap.Config.ARGB_8888)
                bitmap = bmp
            }
            bmp!!.copyPixelsFromBuffer(plane.buffer)

            val src = if (rowPadding == 0) bmp else Bitmap.createBitmap(bmp, 0, 0, img.width, img.height)
            out.reset()
            src.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
            if (src !== bmp) src.recycle()
            server?.publish(out.toByteArray())
        } catch (_: Exception) {
        } finally {
            img.close()
        }
    }

    private fun fail(msg: String) {
        error = msg
        stopEverything()
    }

    @Synchronized
    private fun stopEverything() {
        if (stopped) return
        stopped = true
        running = false
        port = 0
        clients = 0
        try { dm.unregisterDisplayListener(displayListener) } catch (_: Exception) {}
        try { server?.stop() } catch (_: Exception) {}
        server = null
        try { display?.release() } catch (_: Exception) {}
        display = null
        try { reader?.close() } catch (_: Exception) {}
        reader = null
        try { projection?.stop() } catch (_: Exception) {}
        projection = null
        try { bitmap?.recycle() } catch (_: Exception) {}
        bitmap = null
        if (::bgThread.isInitialized) bgThread.quitSafely()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopEverything()
        super.onDestroy()
    }
}
