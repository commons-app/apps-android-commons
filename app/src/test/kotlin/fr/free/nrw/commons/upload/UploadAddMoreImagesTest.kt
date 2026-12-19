package fr.free.nrw.commons.upload

import android.content.Context
import android.content.Intent
import android.view.View
import android.webkit.MimeTypeMap
import android.widget.TextView
import androidx.appcompat.widget.AppCompatButton
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.contributions.ContributionController
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.customselector.helper.CustomSelectorConstants.MAX_IMAGE_COUNT
import fr.free.nrw.commons.databinding.FragmentUploadMediaDetailFragmentBinding
import fr.free.nrw.commons.filepicker.UploadableFile
import fr.free.nrw.commons.upload.categories.UploadCategoriesFragment
import fr.free.nrw.commons.upload.depicts.DepictsFragment
import fr.free.nrw.commons.upload.license.MediaLicenseFragment
import fr.free.nrw.commons.upload.mediaDetails.UploadMediaDetailFragment
import fr.free.nrw.commons.upload.mediaDetails.refreshStepHeader
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class UploadAddMoreImagesTest {
    private lateinit var activity: UploadActivity
    private lateinit var uploadView: UploadActivityView
    private lateinit var context: Context

    @Mock
    private lateinit var uploadBaseFragment: UploadBaseFragment

    @Mock
    private lateinit var uploadableFile: UploadableFile

    @Mock
    private lateinit var presenter: UploadContract.UserActionListener

    @Mock
    private lateinit var contributionController: ContributionController

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        OkHttpConnectionFactory.CLIENT = createTestClient()
        val intent = Intent()
        val list = ArrayList<UploadableFile>()
        list.add(uploadableFile)
        intent.putParcelableArrayListExtra(UploadActivity.EXTRA_FILES, list)
        activity = Robolectric.buildActivity(UploadActivity::class.java, intent).create().get()
        uploadView = Whitebox.getInternalState(activity, "uploadView")
        context = ApplicationProvider.getApplicationContext()

        Whitebox.setInternalState(uploadView, "fragments", mutableListOf(uploadBaseFragment))
        Whitebox.setInternalState(activity, "presenter", presenter)
        Whitebox.setInternalState(activity, "contributionController", contributionController)

        val config: Configuration = Configuration.Builder().build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
    }

    @Test
    fun testAddMoreFilesAppendsMediaDetailsShowsThumbnailsAndRefreshesHeader() {
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("jpg", "image/jpeg")
        val fileOne = UploadableFile(File("one.jpg"))
        val fileTwo = UploadableFile(File("two.jpg"))
        val existingMedia = mock(UploadMediaDetailFragment::class.java)
        val depicts = mock(DepictsFragment::class.java)
        val categories = mock(UploadCategoriesFragment::class.java)
        val license = mock(MediaLicenseFragment::class.java)
        uploadView.uploadableFiles = mutableListOf(fileOne)
        uploadView.fragments = mutableListOf(existingMedia, depicts, categories, license)
        uploadView.isMultipleFilesSelected = false
        uploadView.showHideTopCard(false)

        uploadView.steps.addMoreFiles(listOf(UploadableFile(File("one.jpg")), fileTwo))

        Assert.assertEquals(2, uploadView.uploadableFiles.size)
        Assert.assertTrue(uploadView.isMultipleFilesSelected)
        Assert.assertEquals(5, uploadView.fragments!!.size)
        Assert.assertTrue(uploadView.fragments!![1] is UploadMediaDetailFragment)
        Assert.assertEquals(depicts, uploadView.fragments!![2])
        Assert.assertEquals(View.VISIBLE, activity.binding.llContainerTopCard.visibility)
        Assert.assertEquals(View.VISIBLE, activity.binding.ibToggleTopCard.visibility)
        Assert.assertEquals(View.VISIBLE, activity.binding.ibAddMoreImages.visibility)
        Assert.assertEquals(2, uploadView.thumbnailsAdapter?.uploadableFiles?.size)
    }

    @Test
    fun testAddMoreFilesHidesAddButtonWhenMaxLimitReached() {
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("jpg", "image/jpeg")
        val existingFiles =
            MutableList(MAX_IMAGE_COUNT - 1) { index ->
                UploadableFile(File("existing_$index.jpg"))
            }
        uploadView.uploadableFiles = existingFiles
        uploadView.fragments =
            MutableList(MAX_IMAGE_COUNT - 1) {
                mock(UploadMediaDetailFragment::class.java) as UploadBaseFragment
            }.apply {
                add(mock(DepictsFragment::class.java))
                add(mock(UploadCategoriesFragment::class.java))
                add(mock(MediaLicenseFragment::class.java))
            }

        uploadView.steps.addMoreFiles(listOf(UploadableFile(File("last.jpg"))))

        Assert.assertEquals(MAX_IMAGE_COUNT, uploadView.uploadableFiles.size)
        Assert.assertEquals(View.GONE, activity.binding.ibAddMoreImages.visibility)
    }

    @Test
    fun testRefreshStepHeaderUpdatesTitleAndCopyButtonVisibility() {
        val fragment = mock(UploadMediaDetailFragment::class.java)
        val fragmentBinding = mock(FragmentUploadMediaDetailFragmentBinding::class.java)
        val tvTitle = mock(TextView::class.java)
        val copyButton = mock(AppCompatButton::class.java)
        val callback = mock(UploadMediaDetailFragment.UploadMediaDetailFragmentCallback::class.java)
        Whitebox.setInternalState(fragmentBinding, "tvTitle", tvTitle)
        Whitebox.setInternalState(fragmentBinding, "btnCopySubsequentMedia", copyButton)
        `when`(fragment.headerBinding).thenReturn(fragmentBinding)
        `when`(fragment.fragmentCallback).thenReturn(callback)
        `when`(fragment.indexOfFragment).thenReturn(0)
        `when`(callback.totalNumberOfSteps).thenReturn(5)
        `when`(fragment.getString(R.string.media_detail_step_title)).thenReturn("Media details")
        `when`(fragment.getString(R.string.step_count, 1, 5, "Media details"))
            .thenReturn("Step 1 of 5: Media details")

        fragment.refreshStepHeader()

        verify(tvTitle).text = "Step 1 of 5: Media details"
        verify(copyButton).visibility = View.VISIBLE
    }

    @Test
    fun testOnUploadMediaDeletedBackToSingleImageKeepsAddButtonVisible() {
        val media0 = mock(UploadMediaDetailFragment::class.java)
        val media1 = mock(UploadMediaDetailFragment::class.java)
        uploadView.uploadableFiles =
            mutableListOf(
                UploadableFile(File("one.jpg")),
                UploadableFile(File("two.jpg")),
            )
        uploadView.fragments =
            mutableListOf(
                media0,
                media1,
                mock(DepictsFragment::class.java),
                mock(UploadCategoriesFragment::class.java),
                mock(MediaLicenseFragment::class.java),
            )
        uploadView.currentSelectedPosition = 0
        uploadView.syncTopCardState()

        uploadView.onUploadMediaDeleted(1)

        Assert.assertEquals(1, uploadView.uploadableFiles.size)
        Assert.assertFalse(uploadView.isMultipleFilesSelected)
        Assert.assertEquals(View.VISIBLE, activity.binding.llContainerTopCard.visibility)
        Assert.assertEquals(View.VISIBLE, activity.binding.ibAddMoreImages.visibility)
        Assert.assertEquals(View.GONE, activity.binding.rvThumbnails.visibility)
        Assert.assertEquals(View.GONE, activity.binding.ibToggleTopCard.visibility)
        Assert.assertFalse(activity.binding.rlContainerTitle.isClickable)
    }

    @Test
    fun testOnUploadMediaDeletedAtMaxLimitReShowsAddButton() {
        uploadView.uploadableFiles =
            MutableList(MAX_IMAGE_COUNT) { index ->
                UploadableFile(File("img_$index.jpg"))
            }
        uploadView.fragments =
            MutableList(MAX_IMAGE_COUNT) {
                mock(UploadMediaDetailFragment::class.java) as UploadBaseFragment
            }.apply {
                add(mock(DepictsFragment::class.java))
                add(mock(UploadCategoriesFragment::class.java))
                add(mock(MediaLicenseFragment::class.java))
            }
        uploadView.currentSelectedPosition = 0
        uploadView.syncTopCardState()
        Assert.assertEquals(View.GONE, activity.binding.ibAddMoreImages.visibility)

        uploadView.onUploadMediaDeleted(1)

        Assert.assertEquals(MAX_IMAGE_COUNT - 1, uploadView.uploadableFiles.size)
        Assert.assertEquals(View.VISIBLE, activity.binding.ibAddMoreImages.visibility)
    }
}
