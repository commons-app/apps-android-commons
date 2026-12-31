package fr.free.nrw.commons.utils

import android.app.ProgressDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.mwapi.OkHttpJsonApiClient
import io.reactivex.disposables.CompositeDisposable
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.io.File
import java.lang.reflect.Method

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class ImageUtilsTest {
    private lateinit var context: Context


    @Mock
    private lateinit var okHttpJsonApiClient: OkHttpJsonApiClient

    @Mock
    private lateinit var compositeDisposable: CompositeDisposable

    @Mock
    private lateinit var imageUri: Uri

    private lateinit var workManager: WorkManager

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        context = ApplicationProvider.getApplicationContext()

        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        workManager = WorkManager.getInstance(context)
    }

    @Test
    fun testCheckIfImageIsTooDarkCaseException() {
        Assert.assertEquals(ImageUtils.checkIfImageIsTooDark(""), ImageUtils.IMAGE_OK)
    }

    // Refer: testCheckIfImageIsTooDarkCaseException()
    @Test
    fun testCheckIfProperImageIsTooDark() {
        Assert.assertEquals(
            ImageUtils.checkIfImageIsTooDark("src/test/resources/ImageTest/ok1.jpg"),
            ImageUtils.IMAGE_OK,
        )
        Assert.assertEquals(
            ImageUtils.checkIfImageIsTooDark("src/test/resources/ImageTest/ok2.jpg"),
            ImageUtils.IMAGE_OK,
        )
        Assert.assertEquals(
            ImageUtils.checkIfImageIsTooDark("src/test/resources/ImageTest/ok3.jpg"),
            ImageUtils.IMAGE_OK,
        )
        Assert.assertEquals(
            ImageUtils.checkIfImageIsTooDark("src/test/resources/ImageTest/ok4.jpg"),
            ImageUtils.IMAGE_OK,
        )
    }

    // Refer: testCheckIfImageIsTooDarkCaseException()
    @Test
    fun testCheckIfDarkImageIsTooDark() {
        Assert.assertEquals(
            ImageUtils.checkIfImageIsTooDark("src/test/resources/ImageTest/dark1.jpg"),
            ImageUtils.IMAGE_DARK,
        )
        Assert.assertEquals(
            ImageUtils.checkIfImageIsTooDark("src/test/resources/ImageTest/dark2.jpg"),
            ImageUtils.IMAGE_DARK,
        )
    }

    @Test
    fun testCheckIfImageIsTooDark() {
        val tempFile = File.createTempFile("prefix", "suffix")
        ImageUtils.checkIfImageIsTooDark(tempFile.absolutePath)
    }

    @Test
    fun testSetWallpaper() {
        val mockImageUtils = mock(ImageUtils::class.java)
        val method: Method =
            ImageUtils::class.java.getDeclaredMethod(
                "enqueueSetWallpaperWork",
                Context::class.java,
                Uri::class.java,
            )
        method.isAccessible = true

        method.invoke(mockImageUtils, context, imageUri)
    }

    @Test
    fun testShowSettingAvatarProgressBar() {
        val mockImageUtils = mock(ImageUtils::class.java)
        val method: Method =
            ImageUtils::class.java.getDeclaredMethod(
                "showSettingAvatarProgressBar",
                Context::class.java,
            )
        method.isAccessible = true
        method.invoke(mockImageUtils, context)
    }

    @Test
    fun testGetErrorMessageForResultCase0() {
        ImageUtils.getErrorMessageForResult(context, 0)
    }

    @Test
    fun testGetErrorMessageForResultCaseIMAGE_DARK() {
        ImageUtils.getErrorMessageForResult(context, 1)
    }

    @Test
    fun testGetErrorMessageForResultCaseIMAGE_BLURRY() {
        ImageUtils.getErrorMessageForResult(context, 2)
    }

    @Test
    fun testGetErrorMessageForResultCaseIMAGE_DUPLICATE() {
        ImageUtils.getErrorMessageForResult(context, 4)
    }

    @Test
    fun testGetErrorMessageForDuplicatePicture() {
        Assert.assertEquals(
            "Potential problems with this image:\n - Image is already on Commons.\n\n" +
                "Do you still want to upload this picture?",
            ImageUtils.getErrorMessageForResult(context, ImageUtils.IMAGE_DUPLICATE),
        )
    }

    @Test
    fun testGetErrorMessageForDuplicateAudioSaysFile() {
        Assert.assertEquals(
            "Potential problems with this file:\n - File is already on Commons.\n\n" +
                "Do you still want to upload this file?",
            ImageUtils.getErrorMessageForResult(context, ImageUtils.IMAGE_DUPLICATE, isImage = false),
        )
    }

    @Test
    fun testGetErrorMessageForResultCaseIMAGE_GEOLOCATION_DIFFERENT() {
        ImageUtils.getErrorMessageForResult(context, 8)
    }

    @Test
    fun testGetErrorMessageForResultCaseFILE_FBMD() {
        ImageUtils.getErrorMessageForResult(context, 16)
    }

    @Test
    fun testGetErrorMessageForResultCaseFILE_NO_EXIF() {
        ImageUtils.getErrorMessageForResult(context, 32)
    }

    @Test
    fun testSetAvatarFromImageUrl() {
        ImageUtils.setAvatarFromImageUrl(
            context,
            "",
            "",
            okHttpJsonApiClient,
            compositeDisposable,
        )
    }

    @Test
    fun testCheckImageGeolocationIsDifferentCaseNull() {
        Assert.assertEquals(
            ImageUtils.checkImageGeolocationIsDifferent(
                "test",
                null,
            ),
            false,
        )
    }

    @Test
    fun testCheckImageGeolocationIsDifferent() {
        Assert.assertEquals(
            ImageUtils.checkImageGeolocationIsDifferent(
                "0.0|0.0",
                LatLng(0.0, 0.0, 0f),
            ),
            false,
        )
    }

    @Test
    fun testCheckIfImageIsDarkReturnsTrueForNullBitmap() {
        Assert.assertTrue(invokeCheckIfImageIsDark(null))
    }

    @Test
    fun testCheckIfImageIsDarkReturnsTrueForDarkBitmap() {
        Assert.assertTrue(invokeCheckIfImageIsDark(solidBitmap(Color.rgb(50, 50, 50))))
    }

    @Test
    fun testCheckIfImageIsDarkReturnsFalseForBrightBitmap() {
        Assert.assertFalse(invokeCheckIfImageIsDark(solidBitmap(Color.WHITE)))
    }

    @Test
    fun testCheckIfImageIsDarkReturnsFalseForMediumBrightnessBitmap() {
        Assert.assertFalse(invokeCheckIfImageIsDark(solidBitmap(Color.rgb(100, 100, 100))))
    }

    private fun invokeCheckIfImageIsDark(bitmap: Bitmap?): Boolean {
        val method: Method =
            ImageUtils::class.java.getDeclaredMethod(
                "checkIfImageIsDark",
                Bitmap::class.java,
            )
        method.isAccessible = true
        return method.invoke(ImageUtils, bitmap) as Boolean
    }

    private fun solidBitmap(color: Int): Bitmap =
        Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888).apply {
            eraseColor(color)
        }
}
