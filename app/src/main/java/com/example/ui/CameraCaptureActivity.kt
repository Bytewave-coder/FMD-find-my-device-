package com.example.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.SettingsRepository
import com.example.data.fmdLog
import com.example.net.CustomServerRepository
import com.example.permissions.FmdAppPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Brief camera capture activity using Camera2 API to take a single photo from
 * the front or back camera and upload it to the user's self-hosted Command Control Dashboard.
 */
class CameraCaptureActivity : ComponentActivity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var bgThread: HandlerThread? = null
    private var bgHandler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private val capturedOnce = AtomicBoolean(false)
    private val finishedOnce = AtomicBoolean(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )

        val lens = intent.getStringExtra(EXTRA_LENS)?.lowercase() ?: "back"
        val commandId = intent.getStringExtra(EXTRA_COMMAND_ID).orEmpty()

        setContent {
            Box(
                modifier = Modifier.background(Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.72f)
                ) {
                    Text(
                        text = "Capturing $lens camera image...",
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }

        if (!FmdAppPermission.CAMERA.isGranted(this)) {
            reportAndFinish(commandId, false, "CAMERA permission not granted.")
            return
        }

        if (!SettingsRepository.getInstance(this).isCustomServerConfigured()) {
            reportAndFinish(commandId, false, "Custom Command Server not configured.")
            return
        }

        startBackgroundThread()
        openAndSnap(lens, commandId)

        // Safety timeout so the activity never lingers
        bgHandler?.postDelayed({
            if (!finishedOnce.get()) {
                reportAndFinish(commandId, false, "Camera capture timed out.")
            }
        }, 12_000L)
    }

    private fun startBackgroundThread() {
        bgThread = HandlerThread("FmdCameraCapture").also { it.start() }
        bgHandler = Handler(bgThread!!.looper)
    }

    @SuppressLint("MissingPermission")
    private fun openAndSnap(lens: String, commandId: String) {
        val cm = getSystemService(CameraManager::class.java)
        if (cm == null) {
            reportAndFinish(commandId, false, "CameraManager unavailable.")
            return
        }
        val targetFacing = if (lens == "front") {
            CameraCharacteristics.LENS_FACING_FRONT
        } else {
            CameraCharacteristics.LENS_FACING_BACK
        }
        val camId = cm.cameraIdList.firstOrNull { id ->
            runCatching {
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == targetFacing
            }.getOrDefault(false)
        } ?: cm.cameraIdList.firstOrNull()

        if (camId == null) {
            reportAndFinish(commandId, false, "No camera found on this device.")
            return
        }

        val characteristics = cm.getCameraCharacteristics(camId)
        val sizes = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?.getOutputSizes(ImageFormat.JPEG)
            ?.sortedByDescending { it.width * it.height }
        val chosen = sizes?.firstOrNull { it.width in 640..1280 } ?: sizes?.lastOrNull()
        val width = chosen?.width ?: 640
        val height = chosen?.height ?: 480

        imageReader = ImageReader.newInstance(width, height, ImageFormat.JPEG, 2).apply {
            setOnImageAvailableListener({ reader ->
                val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
                if (!capturedOnce.compareAndSet(false, true)) {
                    image.close()
                    return@setOnImageAvailableListener
                }
                val bytes = runCatching {
                    val buf = image.planes[0].buffer
                    ByteArray(buf.remaining()).also { buf.get(it) }
                }.getOrNull()
                image.close()
                if (bytes == null || bytes.isEmpty()) {
                    reportAndFinish(commandId, false, "Captured image was empty.")
                    return@setOnImageAvailableListener
                }
                val resized = compressJpeg(bytes, 1024, 75)
                val mediaType = if (lens == "front") "camera_front" else "camera_back"
                scope.launch {
                    val uploadRes = CustomServerRepository(this@CameraCaptureActivity)
                        .uploadMedia(mediaType, resized, "Captured via $lens camera")
                    if (uploadRes.isSuccess) {
                        reportAndFinish(commandId, true, "Uploaded $lens camera photo (${resized.size / 1024} KB).")
                    } else {
                        reportAndFinish(commandId, false, "Upload failed: ${uploadRes.exceptionOrNull()?.message}")
                    }
                }
            }, bgHandler)
        }

        runCatching {
            cm.openCamera(camId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera
                    val surface = imageReader?.surface ?: run {
                        reportAndFinish(commandId, false, "Image surface unavailable.")
                        return
                    }
                    runCatching {
                        @Suppress("DEPRECATION")
                        camera.createCaptureSession(
                            listOf(surface),
                            object : CameraCaptureSession.StateCallback() {
                                override fun onConfigured(session: CameraCaptureSession) {
                                    captureSession = session
                                    runCatching {
                                        val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                                            addTarget(surface)
                                            set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                            set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                                        }.build()
                                        session.capture(req, null, bgHandler)
                                    }.onFailure {
                                        reportAndFinish(commandId, false, "Capture failed: ${it.message}")
                                    }
                                }

                                override fun onConfigureFailed(session: CameraCaptureSession) {
                                    reportAndFinish(commandId, false, "Camera session configuration failed.")
                                }
                            },
                            bgHandler
                        )
                    }.onFailure {
                        reportAndFinish(commandId, false, "Unable to start camera session: ${it.message}")
                    }
                }

                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    reportAndFinish(commandId, false, "Camera disconnected.")
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    reportAndFinish(commandId, false, "Camera error code $error.")
                }
            }, bgHandler)
        }.onFailure {
            reportAndFinish(commandId, false, "Could not open camera: ${it.message}")
        }
    }

    private fun compressJpeg(raw: ByteArray, maxWidth: Int, quality: Int): ByteArray = runCatching {
        val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return raw
        val scaled = if (decoded.width > maxWidth) {
            val ratio = maxWidth.toFloat() / decoded.width.toFloat()
            Bitmap.createScaledBitmap(decoded, maxWidth, (decoded.height * ratio).toInt().coerceAtLeast(1), true)
        } else {
            decoded
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()
        out.toByteArray()
    }.getOrDefault(raw)

    private fun reportAndFinish(commandId: String, ok: Boolean, message: String) {
        if (!finishedOnce.compareAndSet(false, true)) return
        fmdLog().add(if (ok) "INFO" else "WARN", TAG, message)
        scope.launch {
            if (commandId.isNotBlank()) {
                CustomServerRepository(this@CameraCaptureActivity)
                    .reportCommandResult(commandId, if (ok) "completed" else "error", message)
            }
            runOnUiThread {
                cleanupCamera()
                finish()
            }
        }
    }

    private fun cleanupCamera() {
        runCatching { captureSession?.close() }
        captureSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { bgThread?.quitSafely() }
        bgThread = null
        bgHandler = null
    }

    override fun onDestroy() {
        cleanupCamera()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "CameraCapture"
        const val EXTRA_LENS = "lens"
        const val EXTRA_COMMAND_ID = "command_id"

        fun launch(context: Context, lens: String, commandId: String = "") {
            val intent = Intent(context, CameraCaptureActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                putExtra(EXTRA_LENS, lens)
                putExtra(EXTRA_COMMAND_ID, commandId)
            }
            runCatching { context.startActivity(intent) }
        }
    }
}
