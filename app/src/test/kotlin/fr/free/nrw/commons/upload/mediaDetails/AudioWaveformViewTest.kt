package fr.free.nrw.commons.upload.mediaDetails

import android.content.Context
import android.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class AudioWaveformViewTest {
    private lateinit var view: AudioWaveformView

    @Before
    fun setUp() {
        val context = ContextThemeWrapper(ApplicationProvider.getApplicationContext<Context>(), R.style.LightAppTheme)
        view = AudioWaveformView(context)
        view.bars = FloatArray(10) { 0.5f }
    }

    @Test
    fun nothingIsBlueBeforePlaying() {
        assertEquals(0, view.playedBarCount())
    }

    @Test
    fun theBarsThatHavePlayedAreBlue() {
        view.playedFraction = 0.35f

        assertEquals(3, view.playedBarCount())
    }

    @Test
    fun allBarsAreBlueAtTheEnd() {
        view.playedFraction = 1f

        assertEquals(10, view.playedBarCount())
    }

    @Test
    fun aPositionPastTheEndCountsAsTheEnd() {
        view.playedFraction = 1.5f

        assertEquals(1f, view.playedFraction, 0f)
        assertEquals(10, view.playedBarCount())
    }

    @Test
    fun aNegativePositionCountsAsTheStart() {
        view.playedFraction = -0.2f

        assertEquals(0f, view.playedFraction, 0f)
        assertEquals(0, view.playedBarCount())
    }

    @Test
    fun aViewWithNoBarsHasNothingBlue() {
        view.bars = FloatArray(0)
        view.playedFraction = 0.5f

        assertEquals(0, view.playedBarCount())
    }
}
