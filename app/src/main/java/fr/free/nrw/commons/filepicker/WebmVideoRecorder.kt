package fr.free.nrw.commons.filepicker

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Matrix
import android.graphics.RectF
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import android.view.Surface
import android.view.TextureView
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Manages Camera2 preview and MediaRecorder WebM (VP8 + Opus/Vorbis) video recording.
 */
@Suppress("TooManyFunctions")
internal class WebmVideoRecorder(
    private val context: Context,
    private val textureView: TextureView,
    private val onError: () -> Unit,
) {
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private var backgroundThread: HandlerThread? = null
    private var backgroundHandler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var mediaRecorder: MediaRecorder? = null
    private var videoSize: Size = Size(TARGET_WIDTH, TARGET_HEIGHT)
    private var sensorOrientation = 0
    private var useFrontCamera = false
    var outputFile: File? = null
        private set

    fun startBackgroundThread() {
        if (backgroundThread?.isAlive == true) return
        backgroundThread =
            HandlerThread(THREAD_NAME).also {
                it.start()
                backgroundHandler = Handler(it.looper)
            }
    }

    @SuppressLint("MissingPermission")
    fun openCamera(displayRotation: Int) {
        if (cameraDevice != null) return
        startBackgroundThread()
        val cameraId = selectCameraId() ?: return onError()
        val characteristics = cameraManager.getCameraCharacteristics(cameraId)
        sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
        val map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        videoSize =
            map
                ?.getOutputSizes(MediaRecorder::class.java)
                ?.let { chooseVideoSize(it) }
                ?: Size(TARGET_WIDTH, TARGET_HEIGHT)

        textureView.post {
            configureTransform(textureView.width, textureView.height, displayRotation)
        }

        try {
            cameraManager.openCamera(
                cameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        cameraDevice = camera
                        startPreview()
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        camera.close()
                        cameraDevice = null
                    }

                    override fun onError(
                        camera: CameraDevice,
                        error: Int,
                    ) {
                        camera.close()
                        cameraDevice = null
                        onError()
                    }
                },
                backgroundHandler,
            )
        } catch (e: CameraAccessException) {
            Timber.e(e, "Failed to open camera for video recording")
            onError()
        } catch (e: SecurityException) {
            Timber.e(e, "Missing camera permission")
            onError()
        }
    }

    fun switchCamera(displayRotation: Int) {
        useFrontCamera = !useFrontCamera
        closeCamera()
        openCamera(displayRotation)
    }

    fun configureTransform(
        viewWidth: Int,
        viewHeight: Int,
        displayRotation: Int,
    ) {
        if (viewWidth == 0 || viewHeight == 0) return
        val matrix =
            computePreviewTransform(
                viewWidth = viewWidth,
                viewHeight = viewHeight,
                bufferWidth = videoSize.width,
                bufferHeight = videoSize.height,
                displayRotation = displayRotation,
            )
        textureView.setTransform(matrix)
    }

    fun startRecording(displayRotation: Int): Boolean {
        val camera = cameraDevice
        val texture = textureView.surfaceTexture
        var started = false
        if (camera != null && texture != null) {
            started =
                try {
                    val file = createVideoOutputFile(context)
                    outputFile = file
                    val recorder = createConfiguredRecorder(file, displayRotation)
                    mediaRecorder = recorder
                    closeSession()
                    texture.setDefaultBufferSize(videoSize.width, videoSize.height)
                    val previewSurface = Surface(texture)
                    val recorderSurface = recorder.surface
                    val requestBuilder =
                        camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                            addTarget(previewSurface)
                            addTarget(recorderSurface)
                        }
                    createSession(camera, listOf(previewSurface, recorderSurface), requestBuilder) {
                        recorder.start()
                    }
                    true
                } catch (e: IOException) {
                    Timber.e(e, "Failed to start WebM recording")
                    cleanupFailedRecording()
                    false
                } catch (e: IllegalStateException) {
                    Timber.e(e, "MediaRecorder in invalid state")
                    cleanupFailedRecording()
                    false
                } catch (e: CameraAccessException) {
                    Timber.e(e, "Camera access failed when starting recording")
                    cleanupFailedRecording()
                    false
                }
        }
        return started
    }

    @Suppress("TooGenericExceptionCaught") // MediaRecorder.stop() throws RuntimeException if recording is too short.
    fun stopRecording(): File? =
        try {
            mediaRecorder?.apply {
                stop()
                reset()
                release()
            }
            mediaRecorder = null
            outputFile
        } catch (e: IllegalStateException) {
            Timber.e(e, "Failed to stop MediaRecorder cleanly")
            deleteOutputFile()
            null
        } catch (e: RuntimeException) {
            Timber.e(e, "Recording was too short or failed to finalize")
            deleteOutputFile()
            null
        }

    fun release() {
        closeCamera()
        mediaRecorder?.release()
        mediaRecorder = null
        backgroundThread?.quitSafely()
        try {
            backgroundThread?.join()
        } catch (e: InterruptedException) {
            Timber.w(e, "Interrupted while stopping camera thread")
        }
        backgroundThread = null
        backgroundHandler = null
    }

    fun deleteOutputFile() {
        outputFile?.takeIf { it.exists() }?.delete()
        outputFile = null
    }

    private fun cleanupFailedRecording() {
        mediaRecorder?.release()
        mediaRecorder = null
        deleteOutputFile()
    }

    private fun startPreview() {
        val camera = cameraDevice ?: return
        val texture = textureView.surfaceTexture ?: return
        texture.setDefaultBufferSize(videoSize.width, videoSize.height)
        val previewSurface = Surface(texture)
        try {
            val requestBuilder =
                camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                    addTarget(previewSurface)
                }
            createSession(camera, listOf(previewSurface), requestBuilder, null)
        } catch (e: CameraAccessException) {
            Timber.e(e, "Failed to start camera preview")
            onError()
        }
    }

    @Suppress("DEPRECATION")
    private fun createSession(
        camera: CameraDevice,
        surfaces: List<Surface>,
        requestBuilder: CaptureRequest.Builder,
        onConfiguredCallback: (() -> Unit)?,
    ) {
        camera.createCaptureSession(
            surfaces,
            object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    if (camera != cameraDevice) return
                    captureSession = session
                    requestBuilder.set(
                        CaptureRequest.CONTROL_MODE,
                        CaptureRequest.CONTROL_MODE_AUTO,
                    )
                    try {
                        session.setRepeatingRequest(requestBuilder.build(), null, backgroundHandler)
                        onConfiguredCallback?.invoke()
                    } catch (e: CameraAccessException) {
                        Timber.e(e, "Failed to update camera preview")
                    } catch (e: IllegalStateException) {
                        Timber.w(e, "Camera session closed before repeating request")
                    }
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    onError()
                }
            },
            backgroundHandler,
        )
    }

    @Suppress("DEPRECATION")
    private fun createConfiguredRecorder(
        file: File,
        displayRotation: Int,
    ): MediaRecorder {
        val recorder =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }
        val audioEncoder =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaRecorder.AudioEncoder.OPUS
            } else {
                MediaRecorder.AudioEncoder.VORBIS
            }
        return recorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setVideoSource(MediaRecorder.VideoSource.SURFACE)
            setOutputFormat(MediaRecorder.OutputFormat.WEBM)
            setVideoEncodingBitRate(DEFAULT_VIDEO_BIT_RATE)
            setVideoFrameRate(DEFAULT_FRAME_RATE)
            setVideoSize(videoSize.width, videoSize.height)
            setVideoEncoder(MediaRecorder.VideoEncoder.VP8)
            setAudioEncoder(audioEncoder)
            setOutputFile(file.absolutePath)
            setOrientationHint(computeOrientationHint(sensorOrientation, displayRotation, useFrontCamera))
            prepare()
        }
    }

    private fun selectCameraId(): String? {
        val targetFacing =
            if (useFrontCamera) {
                CameraCharacteristics.LENS_FACING_FRONT
            } else {
                CameraCharacteristics.LENS_FACING_BACK
            }
        val ids = cameraManager.cameraIdList
        return ids.firstOrNull { id ->
            cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == targetFacing
        } ?: ids.firstOrNull()
    }

    private fun closeSession() {
        captureSession?.close()
        captureSession = null
    }

    private fun closeCamera() {
        closeSession()
        cameraDevice?.close()
        cameraDevice = null
    }

    companion object {
        private const val THREAD_NAME = "WebmVideoRecorder"
        private const val TARGET_WIDTH = 1280
        private const val TARGET_HEIGHT = 720
        private const val MAX_VIDEO_WIDTH = 1920
        private const val DEFAULT_VIDEO_BIT_RATE = 5_000_000
        private const val DEFAULT_FRAME_RATE = 30
        private const val FULL_CIRCLE_DEGREES = 360
        private const val RIGHT_ANGLE_DEGREES = 90
        private const val HALF_CIRCLE_DEGREES = 180
        private const val THREE_QUARTER_CIRCLE_DEGREES = 270
        private const val UUID_PREFIX_LENGTH = 8

        /**
         * Creates a unique WebM file in the app's non-backed-up media directory.
         */
        fun createVideoOutputFile(context: Context): File {
            val dir = PickedFiles.tempImageDirectory(context)
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val suffix = UUID.randomUUID().toString().take(UUID_PREFIX_LENGTH)
            return File(dir, "VID_${timestamp}_$suffix.webm")
        }

        /**
         * Chooses a standard video size up to 1080p, preferring 1280x720.
         */
        fun chooseVideoSize(choices: Array<Size>): Size {
            val exact720p = choices.firstOrNull { it.width == TARGET_WIDTH && it.height == TARGET_HEIGHT }
            return exact720p
                ?: choices
                    .filter { it.width <= MAX_VIDEO_WIDTH && it.width > it.height }
                    .maxByOrNull { it.width * it.height }
                ?: choices.firstOrNull()
                ?: Size(TARGET_WIDTH, TARGET_HEIGHT)
        }

        /**
         * Computes the TextureView transform matrix to preserve aspect ratio and display rotation.
         */
        fun computePreviewTransform(
            viewWidth: Int,
            viewHeight: Int,
            bufferWidth: Int,
            bufferHeight: Int,
            displayRotation: Int,
        ): Matrix {
            val matrix = Matrix()
            val viewRect = RectF(0f, 0f, viewWidth.toFloat(), viewHeight.toFloat())
            val bufferRect = RectF(0f, 0f, bufferHeight.toFloat(), bufferWidth.toFloat())
            val centerX = viewRect.centerX()
            val centerY = viewRect.centerY()

            if (displayRotation == Surface.ROTATION_90 || displayRotation == Surface.ROTATION_270) {
                bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY())
                matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
                val scale =
                    maxOf(
                        viewHeight.toFloat() / bufferHeight,
                        viewWidth.toFloat() / bufferWidth,
                    )
                matrix.postScale(scale, scale, centerX, centerY)
                matrix.postRotate(
                    RIGHT_ANGLE_DEGREES * (displayRotation - 2).toFloat(),
                    centerX,
                    centerY,
                )
            } else {
                val scaleX = viewWidth.toFloat() / bufferHeight
                val scaleY = viewHeight.toFloat() / bufferWidth
                val scale = maxOf(scaleX, scaleY)
                matrix.setScale(scale / scaleX, scale / scaleY, centerX, centerY)
                if (displayRotation == Surface.ROTATION_180) {
                    matrix.postRotate(HALF_CIRCLE_DEGREES.toFloat(), centerX, centerY)
                }
            }
            return matrix
        }

        /**
         * Computes MediaRecorder orientation hint in degrees.
         */
        fun computeOrientationHint(
            sensorOrientation: Int,
            displayRotation: Int,
            isFrontFacing: Boolean,
        ): Int {
            val displayDegrees =
                when (displayRotation) {
                    Surface.ROTATION_0 -> 0
                    Surface.ROTATION_90 -> RIGHT_ANGLE_DEGREES
                    Surface.ROTATION_180 -> HALF_CIRCLE_DEGREES
                    Surface.ROTATION_270 -> THREE_QUARTER_CIRCLE_DEGREES
                    else -> 0
                }
            return if (isFrontFacing) {
                (sensorOrientation + displayDegrees) % FULL_CIRCLE_DEGREES
            } else {
                (sensorOrientation - displayDegrees + FULL_CIRCLE_DEGREES) % FULL_CIRCLE_DEGREES
            }
        }
    }
}
