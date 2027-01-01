package fr.free.nrw.commons.upload.mediaDetails

import android.content.Context
import android.view.View
import android.view.View.MeasureSpec
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class MediaDetailCardViewTest {
    private fun limitedCardHeight(): Int {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val card = MediaDetailCardView(context, null)
        card.limitHeight = true
        card.addView(View(context), 100, 2000)
        card.measure(
            MeasureSpec.makeMeasureSpec(500, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(1000, MeasureSpec.AT_MOST),
        )
        return card.measuredHeight
    }

    @Test
    @Config(qualifiers = "port")
    fun leavesRoomAboveInPortrait() {
        assertEquals(450, limitedCardHeight())
    }

    @Test
    @Config(qualifiers = "land")
    fun takesWhatItNeedsInLandscape() {
        assertEquals(1000, limitedCardHeight())
    }
}
