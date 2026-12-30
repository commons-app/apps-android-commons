package fr.free.nrw.commons.filepicker

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import android.view.View
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.ActivityRecordVideoBinding
import fr.free.nrw.commons.utils.ViewUtil.showLongToast
import java.io.File
import java.util.Locale

/**
 * In-app video recorder activity that records WebM videos directly for Wikimedia Commons upload.
 */
class RecordVideoActivity : AppCompatActivity() {
    private lateinit var binding: ActivityRecordVideoBinding
    private lateinit var recorder: WebmVideoRecorder
    private var isRecording = false
    private var elapsedSeconds = 0
    private val timerHandler = Handler(Looper.getMainLooper())
    private val timerRunnable =
        object : Runnable {
            override fun run() {
                elapsedSeconds++
                binding.tvRecordingTimer.text = formatDuration(elapsedSeconds)
                timerHandler.postDelayed(this, TIMER_INTERVAL_MS)
            }
        }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            if (!results.values.all { it }) {
                showLongToast(this, R.string.video_camera_permission_rationale)
                cancelAndFinish()
            }
            // When granted, onResume() runs immediately after the permission dialog and opens the camera once.
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRecordVideoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        recorder =
            WebmVideoRecorder(this, binding.textureView) {
                runOnUiThread {
                    showLongToast(this, R.string.video_recording_failed)
                    cancelAndFinish()
                }
            }

        binding.btnClose.setOnClickListener { cancelAndFinish() }
        binding.btnSwitchCamera.setOnClickListener {
            if (!isRecording && binding.textureView.isAvailable) {
                recorder.switchCamera(currentDisplayRotation())
            }
        }
        binding.btnRecord.setOnClickListener {
            if (isRecording) {
                stopAndReturnVideo()
            } else {
                startRecording()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        recorder.startBackgroundThread()
        if (hasRequiredPermissions()) {
            openCameraWhenReady()
        } else {
            permissionLauncher.launch(REQUIRED_PERMISSIONS)
        }
    }

    override fun onPause() {
        timerHandler.removeCallbacks(timerRunnable)
        if (isRecording) {
            recorder.stopRecording()
            recorder.deleteOutputFile()
            isRecording = false
        }
        recorder.release()
        super.onPause()
    }

    private fun openCameraWhenReady() {
        recorder.startBackgroundThread()
        if (binding.textureView.isAvailable) {
            recorder.openCamera(currentDisplayRotation())
            return
        }
        binding.textureView.surfaceTextureListener =
            object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(
                    surface: SurfaceTexture,
                    width: Int,
                    height: Int,
                ) {
                    recorder.openCamera(currentDisplayRotation())
                }

                override fun onSurfaceTextureSizeChanged(
                    surface: SurfaceTexture,
                    width: Int,
                    height: Int,
                ) {
                    recorder.configureTransform(width, height, currentDisplayRotation())
                }

                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = true

                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
            }
    }

    private fun startRecording() {
        if (!recorder.startRecording(currentDisplayRotation())) {
            showLongToast(this, R.string.video_recording_failed)
            return
        }
        isRecording = true
        elapsedSeconds = 0
        binding.btnSwitchCamera.visibility = View.INVISIBLE
        binding.tvRecordingTimer.visibility = View.VISIBLE
        binding.tvRecordingTimer.text = formatDuration(0)
        binding.btnRecord.setBackgroundResource(R.drawable.stop_recording_button_bg)
        binding.btnRecord.contentDescription = getString(R.string.stop_recording)
        timerHandler.postDelayed(timerRunnable, TIMER_INTERVAL_MS)
    }

    private fun stopAndReturnVideo() {
        timerHandler.removeCallbacks(timerRunnable)
        isRecording = false
        val videoFile = recorder.stopRecording()
        if (videoFile == null || !videoFile.exists()) {
            showLongToast(this, R.string.video_recording_failed)
            cancelAndFinish()
            return
        }
        val resultIntent = Intent().putExtra(EXTRA_VIDEO_PATH, videoFile.absolutePath)
        setResult(Activity.RESULT_OK, resultIntent)
        finish()
    }

    private fun cancelAndFinish() {
        timerHandler.removeCallbacks(timerRunnable)
        if (isRecording) {
            recorder.stopRecording()
            isRecording = false
        }
        recorder.deleteOutputFile()
        setResult(Activity.RESULT_CANCELED)
        finish()
    }

    private fun hasRequiredPermissions(): Boolean =
        REQUIRED_PERMISSIONS.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

    @Suppress("DEPRECATION")
    private fun currentDisplayRotation(): Int =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            display?.rotation ?: 0
        } else {
            windowManager.defaultDisplay.rotation
        }

    companion object {
        const val EXTRA_VIDEO_PATH = "extra_video_path"
        private const val TIMER_INTERVAL_MS = 1000L
        private const val SECONDS_PER_MINUTE = 60
        private val REQUIRED_PERMISSIONS =
            arrayOf(
                Manifest.permission.CAMERA,
                Manifest.permission.RECORD_AUDIO,
            )

        /**
         * Launches [RecordVideoActivity] for an in-app WebM video recording.
         */
        @JvmStatic
        fun openCameraForVideo(
            activity: Activity,
            resultLauncher: ActivityResultLauncher<Intent>,
            type: Int,
        ) {
            val intent = FilePickerIntents.createVideoRecordIntent(activity, type)
            resultLauncher.launch(intent)
        }

        /**
         * Handles the result from [RecordVideoActivity] and forwards the recorded WebM file.
         */
        @JvmStatic
        fun onVideoRecordedFromCamera(
            activityResult: ActivityResult,
            activity: Activity,
            callbacks: FilePicker.Callbacks,
        ) {
            val type = PickedFilesResolver.restoreType(activity)
            val path = activityResult.data?.getStringExtra(EXTRA_VIDEO_PATH)
            if (activityResult.resultCode != Activity.RESULT_OK || path.isNullOrBlank()) {
                callbacks.onCanceled(FilePicker.ImageSource.CAMERA_IMAGE, type)
            } else {
                val file = File(path)
                if (!file.exists()) {
                    callbacks.onImagePickerError(
                        IllegalStateException("Recorded video file does not exist"),
                        FilePicker.ImageSource.CAMERA_IMAGE,
                        type,
                    )
                } else {
                    callbacks.onImagesPicked(listOf(UploadableFile(file)), FilePicker.ImageSource.CAMERA_IMAGE, type)
                }
            }
        }

        /**
         * Formats elapsed recording seconds as MM:SS.
         */
        fun formatDuration(totalSeconds: Int): String {
            val minutes = totalSeconds / SECONDS_PER_MINUTE
            val seconds = totalSeconds % SECONDS_PER_MINUTE
            return String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
