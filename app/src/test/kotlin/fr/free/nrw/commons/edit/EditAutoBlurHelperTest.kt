package fr.free.nrw.commons.edit

import android.graphics.Bitmap
import androidx.appcompat.app.AppCompatActivity
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.databinding.ActivityEditBinding
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast

/**
 * Unit tests for [EditAutoBlurHelper].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestCommonsApplication::class)
class EditAutoBlurHelperTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var activity: AppCompatActivity
    private lateinit var binding: ActivityEditBinding
    private lateinit var imagePath: String

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(AppCompatActivity::class.java).get()
        activity.setTheme(R.style.LightAppTheme)
        binding = ActivityEditBinding.inflate(activity.layoutInflater)
        val image = folder.newFile("image.jpg")
        image.outputStream().use { out ->
            Bitmap
                .createBitmap(100, 100, Bitmap.Config.ARGB_8888)
                .compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        imagePath = image.absolutePath
    }

    /**
     * The native libraries of commons-ml can't be loaded in unit tests, like on a 32-bit device.
     */
    @Test
    fun showsAMessageWhenTheDetectionLibraryCannotBeLoaded() {
        // Loading fails with a different error the second time, so try twice.
        repeat(2) {
            ShadowToast.reset()
            var enteredBlurMode = false

            runBlocking {
                EditAutoBlurHelper.runAutoBlur(activity, binding, imagePath) {
                    enteredBlurMode = true
                }
            }

            assertEquals(
                activity.getString(R.string.autoblur_not_available),
                ShadowToast.getTextOfLatestToast(),
            )
            assertFalse(ShadowDialog.getLatestDialog().isShowing)
            assertFalse(enteredBlurMode)
        }
    }
}
