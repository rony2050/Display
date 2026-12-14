package com.display.signage.server

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.PixelCopy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import kotlin.coroutines.resume

class ScreenCaptureManager {

    @Volatile
    private var activityRef: WeakReference<Activity>? = null

    private val pixelCopyThread = HandlerThread("DisplayTV-PixelCopy").apply { start() }
    private val pixelCopyHandler = Handler(pixelCopyThread.looper)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun attach(activity: Activity) {
        activityRef = WeakReference(activity)
    }

    fun detach(activity: Activity) {
        if (activityRef?.get() === activity) {
            activityRef = null
        }
    }

    suspend fun captureJpeg(maxWidth: Int = 960, quality: Int = 82): ByteArray? {
        val activity = activityRef?.get() ?: return null
        if (activity.isFinishing || activity.isDestroyed) return null

        val rawBitmap = withTimeoutOrNull(3_000L) {
            captureWindowBitmap(activity)
        } ?: return null

        return withContext(Dispatchers.Default) {
            try {
                val outputBitmap = downscaleIfNeeded(rawBitmap, maxWidth)
                try {
                    ByteArrayOutputStream().use { out ->
                        outputBitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 95), out)
                        out.toByteArray()
                    }
                } finally {
                    if (outputBitmap !== rawBitmap) {
                        outputBitmap.recycle()
                    }
                }
            } finally {
                rawBitmap.recycle()
            }
        }
    }

    private suspend fun captureWindowBitmap(activity: Activity): Bitmap? =
        suspendCancellableCoroutine { cont ->
            mainHandler.post {
                val window = activity.window
                val decor = window?.decorView
                val width = decor?.width ?: 0
                val height = decor?.height ?: 0
                if (window == null || decor == null || width <= 0 || height <= 0) {
                    if (cont.isActive) cont.resume(null)
                    return@post
                }

                val bitmap = runCatching {
                    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                }.getOrNull()

                if (bitmap == null) {
                    if (cont.isActive) cont.resume(null)
                    return@post
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    try {
                        PixelCopy.request(
                            window,
                            bitmap,
                            { result ->
                                if (result == PixelCopy.SUCCESS) {
                                    if (cont.isActive) cont.resume(bitmap) else bitmap.recycle()
                                } else {
                                    bitmap.recycle()
                                    if (cont.isActive) cont.resume(null)
                                }
                            },
                            pixelCopyHandler
                        )
                    } catch (_: Exception) {
                        bitmap.recycle()
                        if (cont.isActive) cont.resume(null)
                    }
                } else {
                    try {
                        val canvas = Canvas(bitmap)
                        decor.draw(canvas)
                        if (cont.isActive) cont.resume(bitmap) else bitmap.recycle()
                    } catch (_: Exception) {
                        bitmap.recycle()
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }

    private fun downscaleIfNeeded(source: Bitmap, maxWidth: Int): Bitmap {
        if (source.width <= maxWidth || maxWidth <= 0) return source
        val scale = maxWidth.toFloat() / source.width.toFloat()
        val targetHeight = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, maxWidth, targetHeight, true)
    }
}
