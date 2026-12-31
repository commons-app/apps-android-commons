package fr.free.nrw.commons.edit

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.view.View
import android.widget.ImageView
import androidx.test.core.app.ApplicationProvider
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.databinding.ActivityEditBinding
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.io.File
import java.io.FileOutputStream

/**
 * Unit tests for [EditActivity] setup and rotation animation integration.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class EditActivityUnitTest {
    private lateinit var activity: EditActivity
    private lateinit var binding: ActivityEditBinding
    private lateinit var vm: EditViewModel
    private lateinit var tempImageFile: File

    @Before
    fun setUp() {
        tempImageFile = File.createTempFile("edit_test_", ".jpg")
        Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).let { bmp ->
            FileOutputStream(tempImageFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
        }
        val intent =
            Intent(ApplicationProvider.getApplicationContext(), EditActivity::class.java).apply {
                putExtra("image", tempImageFile.absolutePath)
            }
        activity = Robolectric.buildActivity(EditActivity::class.java, intent).create().get()
        binding = Whitebox.getInternalState(activity, "binding")
        vm = Whitebox.getInternalState(activity, "vm")
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun testInitConfiguresImageViewAndEditModeButtons() {
        assertEquals(ImageView.ScaleType.MATRIX, binding.iv.scaleType)

        binding.cropBtn.performClick()
        assertEquals(View.VISIBLE, binding.cropOverlay.visibility)

        binding.editCancelBtn.performClick()
        assertEquals(View.GONE, binding.cropOverlay.visibility)

        binding.blurBtn.performClick()
        assertEquals(View.VISIBLE, binding.blurOverlay.visibility)
        assertEquals(View.GONE, binding.cropOverlay.visibility)
    }

    @Test
    fun testRotateButtonStartsAnimationAndUpdatesRotation() {
        val drawable =
            BitmapDrawable(
                activity.resources,
                Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888),
            )
        binding.iv.setImageDrawable(drawable)
        binding.iv.measure(
            View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY),
        )
        binding.iv.layout(0, 0, 200, 200)
        Whitebox.setInternalState(activity, "maxAvailableHeight", 200f)

        binding.rotateBtn.performClick()

        assertEquals(90, vm.imageRotation)
    }
}
