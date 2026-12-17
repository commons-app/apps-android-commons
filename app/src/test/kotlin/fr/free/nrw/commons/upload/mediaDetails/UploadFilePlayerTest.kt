package fr.free.nrw.commons.upload.mediaDetails

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.core.app.ApplicationProvider
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.databinding.FragmentUploadMediaDetailFragmentBinding
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class UploadFilePlayerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var binding: FragmentUploadMediaDetailFragmentBinding
    private lateinit var filePlayer: UploadFilePlayer

    @Before
    fun setUp() {
        context = ContextThemeWrapper(ApplicationProvider.getApplicationContext<Context>(), R.style.LightAppTheme)
        binding = FragmentUploadMediaDetailFragmentBinding.inflate(LayoutInflater.from(context))
        filePlayer = UploadFilePlayer({ context }, { binding }, { OkHttpClient() })
    }

    @After
    fun tearDown() {
        filePlayer.release()
    }

    @Test
    fun playShowsThePlayerInPlaceOfTheIconAndPlayButton() {
        binding.ivFileType.visibility = View.VISIBLE
        binding.btnPlayFile.visibility = View.VISIBLE
        val file = folder.newFile("talk.webm")

        filePlayer.play(file.path, "video/webm", isAudio = false)

        assertEquals(View.VISIBLE, binding.pvFilePlayer.visibility)
        assertEquals(View.GONE, binding.ivFileType.visibility)
        assertEquals(View.GONE, binding.ivVideoFrame.visibility)
        assertEquals(View.GONE, binding.btnPlayFile.visibility)
        assertNotNull(binding.pvFilePlayer.player)
    }

    @Test
    fun playingASoundPutsTheControlsUnderTheWaveform() {
        binding.flAudioWaveform.visibility = View.VISIBLE
        binding.btnPlayFile.visibility = View.VISIBLE

        filePlayer.play(folder.newFile("song.ogg").path, "audio/ogg", isAudio = true)

        assertEquals(View.VISIBLE, binding.flAudioWaveform.visibility)
        assertEquals(View.VISIBLE, binding.pvSoundPlayer.visibility)
        assertEquals(View.GONE, binding.pvFilePlayer.visibility)
        assertEquals(View.GONE, binding.btnPlayFile.visibility)
        assertNotNull(binding.pvSoundPlayer.player)
        val params = binding.pvSoundPlayer.layoutParams as FrameLayout.LayoutParams
        // The waveform takes the icon's height, so the controls go under either at the same place
        assertEquals(context.resources.getDimensionPixelSize(R.dimen.big_height), params.topMargin)
        // Nothing to cover, so the controls stay
        assertEquals(0, binding.pvSoundPlayer.controllerShowTimeoutMs)
    }

    @Test
    fun playingASoundWithoutAWaveformPutsTheControlsUnderTheIcon() {
        binding.ivFileType.visibility = View.VISIBLE
        binding.flAudioWaveform.visibility = View.GONE

        filePlayer.play(folder.newFile("song.ogg").path, "audio/ogg", isAudio = true)

        assertEquals(View.VISIBLE, binding.ivFileType.visibility)
        val params = binding.pvSoundPlayer.layoutParams as FrameLayout.LayoutParams
        // The controls must not start inside the icon
        assertEquals(context.resources.getDimensionPixelSize(R.dimen.big_height), params.topMargin)
    }

    @Test
    fun aSoundThatCannotPlayGoesBackToTheIconWithPlayGreyedOut() {
        binding.flAudioWaveform.visibility = View.VISIBLE
        binding.btnPlayFile.visibility = View.VISIBLE
        filePlayer.play(folder.newFile("song.ogg").path, "audio/ogg", isAudio = true)

        filePlayer.onCannotPlay()

        assertEquals(View.VISIBLE, binding.ivFileType.visibility)
        assertEquals(View.GONE, binding.flAudioWaveform.visibility)
        assertEquals(View.GONE, binding.pvSoundPlayer.visibility)
        assertEquals(View.VISIBLE, binding.btnPlayFile.visibility)
        assertFalse(binding.btnPlayFile.isEnabled)
        assertEquals(View.VISIBLE, binding.tvCannotPreview.visibility)
    }

    @Test
    fun aFileThatCannotPlayKeepsPlayButGreyedOutWithTheMessage() {
        binding.btnPlayFile.visibility = View.VISIBLE

        binding.showCannotPreview()

        // Still there, so the layout is the same as for files that play
        assertEquals(View.VISIBLE, binding.btnPlayFile.visibility)
        assertFalse(binding.btnPlayFile.isEnabled)
        assertEquals(DISABLED_ALPHA, binding.btnPlayFile.alpha, 0f)
        assertEquals(View.VISIBLE, binding.tvCannotPreview.visibility)
    }

    @Test
    fun releaseDetachesThePlayer() {
        filePlayer.play(folder.newFile("talk.webm").path, "video/webm", isAudio = false)

        filePlayer.release()

        assertNull(binding.pvFilePlayer.player)
    }

    @Test
    fun releaseDetachesTheSoundPlayer() {
        filePlayer.play(folder.newFile("song.ogg").path, "audio/ogg", isAudio = true)

        filePlayer.release()

        assertNull(binding.pvSoundPlayer.player)
    }

    @Test
    fun closingTheScreenReleasesThePlayer() {
        filePlayer.play(folder.newFile("talk.webm").path, "video/webm", isAudio = false)
        val screen =
            object : LifecycleOwner {
                override val lifecycle = LifecycleRegistry(this)
            }

        filePlayer.onDestroy(screen)

        assertNull(binding.pvFilePlayer.player)
    }

    @Test
    fun pauseAndReleaseBeforePlayDoNothing() {
        filePlayer.pause()
        filePlayer.release()

        assertNull(binding.pvFilePlayer.player)
    }

    @Test
    fun fillingTheSpacePutsThePlayButtonInTheMiddle() {
        binding.fillFilePreviewSpace(true)

        val preview = binding.flFilePreview.layoutParams as LinearLayout.LayoutParams
        assertEquals(0, preview.height)
        assertEquals(1f, preview.weight)
        assertEquals(Gravity.CENTER, (binding.btnPlayFile.layoutParams as FrameLayout.LayoutParams).gravity)
    }

    @Test
    fun notFillingTheSpacePutsThePlayButtonUnderTheIcon() {
        binding.fillFilePreviewSpace(true)

        binding.fillFilePreviewSpace(false)

        val preview = binding.flFilePreview.layoutParams as LinearLayout.LayoutParams
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, preview.height)
        assertEquals(0f, preview.weight)
        assertEquals(
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            (binding.btnPlayFile.layoutParams as FrameLayout.LayoutParams).gravity,
        )
    }
}
