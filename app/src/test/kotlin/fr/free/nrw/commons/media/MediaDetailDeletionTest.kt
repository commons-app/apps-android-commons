package fr.free.nrw.commons.media

import android.view.LayoutInflater
import android.view.View
import android.widget.Spinner
import androidx.test.core.app.ApplicationProvider
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.soloader.SoLoader
import com.nhaarman.mockitokotlin2.anyOrNull
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.databinding.FragmentMediaDetailBinding
import fr.free.nrw.commons.delete.DeleteHelper
import fr.free.nrw.commons.delete.ReasonBuilder
import fr.free.nrw.commons.explore.SearchActivity
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.wikidata.GsonUtil
import fr.free.nrw.commons.wikidata.model.edit.Edit
import fr.free.nrw.commons.wikidata.mwapi.MwException
import io.reactivex.Single
import io.reactivex.android.plugins.RxAndroidPlugins
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class MediaDetailDeletionTest {
    private lateinit var fragment: MediaDetailFragment
    private lateinit var applicationKvStore: JsonKvStore
    private lateinit var reasonBuilder: ReasonBuilder
    private lateinit var deleteHelper: DeleteHelper
    private val media: Media = mock()

    @Before
    fun setUp() {
        OkHttpConnectionFactory.CLIENT = createTestClient()
        SoLoader.setInTestMode()
        Fresco.initialize(ApplicationProvider.getApplicationContext())
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        RxAndroidPlugins.setInitMainThreadSchedulerHandler { Schedulers.trampoline() }
        RxAndroidPlugins.setMainThreadSchedulerHandler { Schedulers.trampoline() }

        val activity = Robolectric.buildActivity(SearchActivity::class.java).create().get()
        fragment = MediaDetailFragment()
        activity.supportFragmentManager
            .beginTransaction()
            .add(fragment, null)
            .commitNowAllowingStateLoss()

        val binding = FragmentMediaDetailBinding.inflate(LayoutInflater.from(activity))
        Whitebox.setInternalState(fragment, "_binding", binding)

        applicationKvStore = mock()
        reasonBuilder = mock()
        deleteHelper = mock()

        fragment.media = media
        fragment.applicationKvStore = applicationKvStore
        fragment.reasonBuilder = reasonBuilder
        fragment.deleteHelper = deleteHelper

        whenever(media.imageUrl).thenReturn("https://example.org/test.jpg")
    }

    @After
    fun tearDown() {
        RxJavaPlugins.reset()
        RxAndroidPlugins.reset()
    }

    @Test
    fun concurrentNominationShowsExistingRequest() {
        val error =
            assertThrows(MwException::class.java) {
                GsonUtil.defaultGson.fromJson(
                    """{"errors":[{"code":"articleexists","text":"The page already exists."}]}""",
                    Edit::class.java,
                )
            }

        fragment.handleDeletionError(error)

        assertTrue(fragment.isNominatedForDeletion)
        assertEquals(View.GONE, fragment.binding.nominateDeletion.visibility)
        assertEquals(View.VISIBLE, fragment.binding.nominatedDeletionBanner.visibility)
    }

    @Test
    fun onDeleteClickedPassesBuiltReasonToDeleteHelper() {
        val spinner = mock<Spinner>()
        val baseReason = "I uploaded it by mistake"
        val enrichedReason = "$baseReason. Uploaded by myself on 16 Sep 2024, used in at least 2 articles."
        fragment.reasonListEnglishMappings = arrayListOf(baseReason)
        whenever(spinner.selectedItemPosition).thenReturn(0)
        whenever(reasonBuilder.getReason(media, baseReason)).thenReturn(Single.just(enrichedReason))
        whenever(deleteHelper.makeDeletion(anyOrNull(), eq(media), eq(enrichedReason)))
            .thenReturn(Single.just(false))

        fragment.onDeleteClicked(spinner)

        verify(deleteHelper).makeDeletion(anyOrNull(), eq(media), eq(enrichedReason))
    }

    @Test
    fun onDeleteClickedDialogTextPassesBuiltReasonToDeleteHelper() {
        val baseReason = "Violates copyright"
        val enrichedReason = "$baseReason. Uploaded by Alice on 16 Sep 2024, used in at least 1 article."
        whenever(reasonBuilder.getReason(media, baseReason)).thenReturn(Single.just(enrichedReason))
        whenever(deleteHelper.makeDeletion(anyOrNull(), eq(media), eq(enrichedReason)))
            .thenReturn(Single.just(false))

        fragment.onDeleteClickedDialogText(baseReason)

        verify(deleteHelper).makeDeletion(anyOrNull(), eq(media), eq(enrichedReason))
    }

    @Test
    fun onDeleteClickedSkipsDeletionWhenBuiltReasonIsBlank() {
        val spinner = mock<Spinner>()
        val baseReason = "I uploaded it by mistake"
        fragment.reasonListEnglishMappings = arrayListOf(baseReason)
        whenever(spinner.selectedItemPosition).thenReturn(0)
        whenever(reasonBuilder.getReason(media, baseReason)).thenReturn(Single.just(""))

        fragment.onDeleteClicked(spinner)

        verify(deleteHelper, never()).makeDeletion(anyOrNull(), anyOrNull(), anyOrNull())
    }

    @Test
    fun onDeleteClickedDialogTextSkipsDeletionWhenBuiltReasonIsBlank() {
        val baseReason = "Violates copyright"
        whenever(reasonBuilder.getReason(media, baseReason)).thenReturn(Single.just(""))

        fragment.onDeleteClickedDialogText(baseReason)

        verify(deleteHelper, never()).makeDeletion(anyOrNull(), anyOrNull(), anyOrNull())
    }
}
