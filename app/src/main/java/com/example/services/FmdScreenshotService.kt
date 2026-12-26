package com.example.services

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import androidx.annotation.RequiresApi
import com.example.data.fmdLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import java.util.concurrent.Executors

/**
 * Optional, minimal Accessibility Service solely for taking an on-demand
 * screenshot on Android 11+ (API 30+) when explicitly enabled by the owner.
 * It does NOT read screen text or retrieve window content.
 */
class FmdScreenshotService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        fmdLog().add("INFO", TAG, "Screenshot helper connected.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally unused — no UI event scraping.
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
        super.onDestroy()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun captureJpegBytes(): Result<ByteArray> {
        val deferred = CompletableDeferred<Result<ByteArray>>()
        val executor = Executors.newSingleThreadExecutor()
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                executor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        runCatching {
                            val hwBuffer = result.hardwareBuffer
                            val colorSpace = result.colorSpace
                            val rawBitmap = Bitmap.wrapHardwareBuffer(hwBuffer, colorSpace)
                                ?: error("Could not decode screenshot buffer.")
                            val softBitmap = rawBitmap.copy(Bitmap.Config.ARGB_8888, false)
                            hwBuffer.close()
                            val scaled = scaleBitmapDown(softBitmap, 1080)
                            val out = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 76, out)
                            if (scaled !== softBitmap) scaled.recycle()
                            softBitmap.recycle()
                            rawBitmap.recycle()
                            out.toByteArray()
                        }.onSuccess { bytes ->
                            deferred.complete(Result.success(bytes))
                        }.onFailure { err ->
                            deferred.complete(Result.failure(err))
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        deferred.complete(Result.failure(IllegalStateException("Screenshot failed (code $errorCode).")))
                    }
                }
            )
            return withTimeoutOrNull(8_000L) { deferred.await() }
                ?: Result.failure(IllegalStateException("Screenshot capture timed out."))
        } finally {
            executor.shutdown()
        }
    }

    private fun scaleBitmapDown(src: Bitmap, maxWidth: Int): Bitmap {
        if (src.width <= maxWidth) return src
        val ratio = maxWidth.toFloat() / src.width.toFloat()
        val newHeight = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, maxWidth, newHeight, true)
    }

    companion object {
        private const val TAG = "FmdScreenshot"
        @Volatile
        private var instanceRef: WeakReference<FmdScreenshotService>? = null

        fun isAvailable(): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && instanceRef?.get() != null

        suspend fun captureScreenshot(): Result<ByteArray> {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                return Result.failure(UnsupportedOperationException("Android 11+ required for Accessibility screenshot."))
            }
            val service = instanceRef?.get()
                ?: return Result.failure(
                    IllegalStateException("Screenshot Helper is not enabled in Android Accessibility Settings.")
                )
            return service.captureJpegBytes()
        }
    }
}
