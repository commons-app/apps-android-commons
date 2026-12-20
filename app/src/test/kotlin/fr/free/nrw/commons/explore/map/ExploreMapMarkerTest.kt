package fr.free.nrw.commons.explore.map

import android.graphics.Bitmap
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = TestCommonsApplication::class)
class ExploreMapMarkerTest {
    @Test
    fun landscapeAndPortraitImagesProduceSquareMarkers() {
        listOf(192 to 96, 96 to 192, 48 to 48).forEach { (width, height) ->
            val marker = cropMarkerImage(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888))
            assertEquals(96, marker.width)
            assertEquals(96, marker.height)
        }
    }
}
