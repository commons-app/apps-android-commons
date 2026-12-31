package fr.free.nrw.commons.upload

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.AdapterView
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ListView
import android.widget.TextView
import androidx.activity.result.ActivityResultLauncher
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.times
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.recentlanguages.Language
import fr.free.nrw.commons.recentlanguages.RecentLanguagesAdapter
import fr.free.nrw.commons.recentlanguages.RecentLanguagesDao
import fr.free.nrw.commons.upload.mediaDetails.UploadMediaDetailFragment
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.Mockito.mock
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.lang.reflect.Field
import java.lang.reflect.Method

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class UploadMediaDetailAdapterUnitTest {
    private lateinit var adapter: UploadMediaDetailAdapter
    private lateinit var context: Context
    private lateinit var viewHolder: UploadMediaDetailAdapter.ViewHolder
    private lateinit var activity: UploadActivity
    private lateinit var uploadMediaDetails: List<UploadMediaDetail>

    @Mock
    private lateinit var uploadMediaDetail: UploadMediaDetail

    @Mock
    private lateinit var eventListener: UploadMediaDetailAdapter.EventListener

    @Mock
    private lateinit var recentLanguagesDao: RecentLanguagesDao

    @Mock
    private lateinit var textView: TextView

    @Mock
    private lateinit var fragment: UploadMediaDetailFragment

    @Mock
    private lateinit var view: View

    @Mock
    private lateinit var listView: ListView

    @Mock
    private lateinit var adapterView: AdapterView<RecentLanguagesAdapter>

    @Mock
    private lateinit var mockResultLauncher: ActivityResultLauncher<Intent>

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        uploadMediaDetails = mutableListOf(uploadMediaDetail, uploadMediaDetail)
        activity = Robolectric.buildActivity(UploadActivity::class.java).get()
        fragment = mock(UploadMediaDetailFragment::class.java)
        adapter = UploadMediaDetailAdapter(fragment, "", recentLanguagesDao, mockResultLauncher)
        context = ApplicationProvider.getApplicationContext()
        Whitebox.setInternalState(adapter, "uploadMediaDetails", uploadMediaDetails)
        Whitebox.setInternalState(adapter, "eventListener", eventListener)
        Whitebox.setInternalState(adapter, "recentLanguagesTextView", textView)
        Whitebox.setInternalState(adapter, "separator", view)
        Whitebox.setInternalState(adapter, "languageHistoryListView", listView)
        viewHolder = adapter.onCreateViewHolder(GridLayout(activity), 0)
    }

    @Test
    @Throws(Exception::class)
    fun checkAdapterNotNull() {
        Assert.assertNotNull(adapter)
    }

    @Test
    @Throws(Exception::class)
    fun testSetItems() {
        val list = mutableListOf(uploadMediaDetail)
        val uploadMediaDetails: Field =
            UploadMediaDetailAdapter::class.java.getDeclaredField("uploadMediaDetails")
        uploadMediaDetails.isAccessible = true
        val selectedLanguages: Field =
            UploadMediaDetailAdapter::class.java.getDeclaredField("selectedLanguages")
        selectedLanguages.isAccessible = true
        adapter.items = list
        Assert.assertEquals(uploadMediaDetails.get(adapter), list)
        val map: HashMap<Int, String> = selectedLanguages.get(adapter) as HashMap<Int, String>
        Assert.assertEquals(map.size, 0)
    }

    @Test
    @Throws(Exception::class)
    fun testGetItems() {
        val list = mutableListOf(uploadMediaDetail)
        val uploadMediaDetails: Field =
            UploadMediaDetailAdapter::class.java.getDeclaredField("uploadMediaDetails")
        uploadMediaDetails.isAccessible = true
        uploadMediaDetails.set(adapter, list)
        Assert.assertEquals(adapter.items, list)
    }

    @Test
    @Throws(Exception::class)
    fun testGetItemCount() {
        val list = mutableListOf(uploadMediaDetail)
        val uploadMediaDetails: Field =
            UploadMediaDetailAdapter::class.java.getDeclaredField("uploadMediaDetails")
        uploadMediaDetails.isAccessible = true
        uploadMediaDetails.set(adapter, list)
        Assert.assertEquals(adapter.itemCount, list.size)
    }

    @Test
    @Throws(Exception::class)
    fun testAddDescription() {
        val list = mutableListOf(uploadMediaDetail)
        val uploadMediaDetails: Field =
            UploadMediaDetailAdapter::class.java.getDeclaredField("uploadMediaDetails")
        uploadMediaDetails.isAccessible = true
        uploadMediaDetails.set(adapter, list)
        val selectedLanguages: Field =
            UploadMediaDetailAdapter::class.java.getDeclaredField("selectedLanguages")
        selectedLanguages.isAccessible = true
        selectedLanguages.set(adapter, hashMapOf<Int, String>())
        adapter.addDescription(uploadMediaDetail)
        val map: HashMap<Int, String> = selectedLanguages.get(adapter) as HashMap<Int, String>
        Assert.assertEquals(map[list.size], null)
        // Regression test for issue #6938: added rows must propagate to the UploadItem.
        verify(eventListener).onMediaDetailsChanged()
    }

    @Test
    @Throws(Exception::class)
    fun testAddDescriptionSyncsToBackingListAndFormatCaptions() {
        // Regression test for issue #6938: a caption added via "+" must reach
        // Contribution.formatCaptions, not just the adapter's own copy of the list.
        val realAdapter =
            UploadMediaDetailAdapter(fragment, "", recentLanguagesDao, mockResultLauncher)
        realAdapter.items = mutableListOf(UploadMediaDetail(languageCode = "en", captionText = "test"))
        var uploadItemMediaDetails: List<UploadMediaDetail> = emptyList()
        realAdapter.eventListener =
            object : UploadMediaDetailAdapter.EventListener {
                override fun onPrimaryCaptionTextChange(isNotEmpty: Boolean) = Unit

                override fun addLanguage() = Unit

                override fun onMediaDetailsChanged() {
                    uploadItemMediaDetails = realAdapter.items
                }
            }

        realAdapter.addDescription(UploadMediaDetail(languageCode = "ja", captionText = "テスト"))

        val captions =
            fr.free.nrw.commons.contributions.Contribution
                .formatCaptions(uploadItemMediaDetails)
        Assert.assertEquals(2, captions.size)
        Assert.assertEquals("test", captions["en"])
        Assert.assertEquals("テスト", captions["ja"])
    }

    @Test
    @Throws(Exception::class)
    fun testRemoveDescription() {
        val list = mutableListOf(uploadMediaDetail)
        val uploadMediaDetails: Field =
            UploadMediaDetailAdapter::class.java.getDeclaredField("uploadMediaDetails")
        uploadMediaDetails.isAccessible = true
        uploadMediaDetails.set(adapter, list)
        val selectedLanguages: Field =
            UploadMediaDetailAdapter::class.java.getDeclaredField("selectedLanguages")
        selectedLanguages.isAccessible = true
        selectedLanguages.set(adapter, hashMapOf<Int, String>())
        adapter.removeDescription(uploadMediaDetail, list.size)
        val map: HashMap<Int, String> = selectedLanguages.get(adapter) as HashMap<Int, String>
        Assert.assertEquals(map[list.size], null)
        verify(eventListener).onMediaDetailsChanged()
    }

    @Test
    fun testOnBindViewHolderPosition0() {
        Whitebox.setInternalState(adapter, "savedLanguageValue", "")
        whenever(uploadMediaDetail.isManuallyAdded).thenReturn(false)
        whenever(uploadMediaDetail.selectedLanguageIndex).thenReturn(-1)
        adapter.onBindViewHolder(viewHolder, 0)
        verify(eventListener).onPrimaryCaptionTextChange(false)
        verify(uploadMediaDetail).isManuallyAdded
    }

    @Test
    fun testOnBindViewHolderPosition1() {
        Whitebox.setInternalState(adapter, "savedLanguageValue", "en")
        whenever(uploadMediaDetail.isManuallyAdded).thenReturn(true)
        whenever(uploadMediaDetail.selectedLanguageIndex).thenReturn(1)
        adapter.onBindViewHolder(viewHolder, 1)
        verify(uploadMediaDetail).isManuallyAdded
    }

    /**
     * Binding another language row must not redirect the primary holder to that row's views.
     */
    @Test
    fun testRebindingPrimaryHolderKeepsItsOwnCaptionView() {
        adapter.items =
            listOf(
                UploadMediaDetail(languageCode = "en", captionText = "Primary caption"),
                UploadMediaDetail(languageCode = "fr", captionText = "Secondary caption"),
            )
        adapter.onBindViewHolder(viewHolder, 0)
        val secondaryHolder = adapter.onCreateViewHolder(GridLayout(activity), 0)
        adapter.onBindViewHolder(secondaryHolder, 1)
        adapter.onBindViewHolder(viewHolder, 0)

        Assert.assertEquals(
            "Primary caption",
            viewHolder.binding.captionItemEditText.text
                .toString(),
        )
        Assert.assertEquals(
            "Secondary caption",
            secondaryHolder.binding.captionItemEditText.text
                .toString(),
        )
    }

    /**
     * Rebinding must replace the previous caption listener rather than accumulate callbacks.
     */
    @Test
    fun testRebindingDoesNotDuplicatePrimaryCaptionCallbacks() {
        adapter.items = listOf(UploadMediaDetail(languageCode = "en", captionText = "Caption"))
        adapter.onBindViewHolder(viewHolder, 0)
        adapter.onBindViewHolder(viewHolder, 0)
        Mockito.clearInvocations(eventListener)

        viewHolder.binding.captionItemEditText.setText("")

        verify(eventListener, times(1)).onPrimaryCaptionTextChange(false)
    }

    /**
     * A holder reused for another language must stop reporting primary-caption changes.
     */
    @Test
    fun testRecycledSecondaryRowDoesNotChangePrimaryCaptionState() {
        adapter.items =
            listOf(
                UploadMediaDetail(languageCode = "en", captionText = "Primary caption"),
                UploadMediaDetail(languageCode = "fr", captionText = "Secondary caption"),
            )
        adapter.onBindViewHolder(viewHolder, 0)
        adapter.onBindViewHolder(viewHolder, 1)
        Mockito.clearInvocations(eventListener)

        viewHolder.binding.captionItemEditText.setText("")

        Mockito.verifyNoInteractions(eventListener)
        Assert.assertEquals("Primary caption", adapter.items[0].captionText)
    }

    @Test
    fun testHideRecentLanguagesSection() {
        val method: Method =
            UploadMediaDetailAdapter.ViewHolder::class.java.getDeclaredMethod(
                "hideRecentLanguagesSection",
            )
        method.isAccessible = true
        method.invoke(viewHolder)
        verify(listView, times(1)).visibility = View.GONE
        verify(view, times(1)).visibility = View.GONE
        verify(textView, times(1)).visibility = View.GONE
    }

    @Test
    fun `Test setUpRecentLanguagesSection when list is empty`() {
        val method: Method =
            UploadMediaDetailAdapter.ViewHolder::class.java.getDeclaredMethod(
                "setUpRecentLanguagesSection",
                List::class.java,
            )
        method.isAccessible = true
        method.invoke(viewHolder, emptyList<Language>())
        verify(listView, times(1)).visibility = View.GONE
        verify(view, times(1)).visibility = View.GONE
        verify(textView, times(1)).visibility = View.GONE
    }

    @Test
    fun `Test setUpRecentLanguagesSection when list is not empty`() {
        val method: Method =
            UploadMediaDetailAdapter.ViewHolder::class.java.getDeclaredMethod(
                "setUpRecentLanguagesSection",
                List::class.java,
            )
        method.isAccessible = true
        method.invoke(
            viewHolder,
            listOf(
                Language("Bengali", "bn"),
                Language("Bengali", "bn"),
                Language("Bengali", "bn"),
                Language("Bengali", "bn"),
                Language("Bengali", "bn"),
                Language("Bengali", "bn"),
            ),
        )
        verify(listView, times(1)).visibility = View.VISIBLE
        verify(view, times(1)).visibility = View.VISIBLE
        verify(textView, times(1)).visibility = View.VISIBLE
    }

    @Test
    @Throws(Exception::class)
    fun testOnRecentLanguageClicked() {
        whenever(recentLanguagesDao.findRecentLanguage(any()))
            .thenReturn(true)
        whenever(adapterView.adapter)
            .thenReturn(
                RecentLanguagesAdapter(
                    context,
                    listOf(Language("English", "en")),
                    mutableMapOf(),
                ),
            )
        val method: Method =
            UploadMediaDetailAdapter.ViewHolder::class.java.getDeclaredMethod(
                "onRecentLanguageClicked",
                Dialog::class.java,
                AdapterView::class.java,
                Int::class.java,
                UploadMediaDetail::class.java,
            )
        method.isAccessible = true
        method.invoke(
            viewHolder,
            Mockito.mock(Dialog::class.java),
            adapterView,
            0,
            Mockito.mock(UploadMediaDetail::class.java),
        )
        verify(recentLanguagesDao, times(1)).findRecentLanguage(any())
        verify(adapterView, times(3)).adapter
    }

    @Test
    fun testCaptionJapaneseCharacters() {
        val test1 = "テスト　テスト"
        val expected1 = "テスト テスト"
        Assert.assertEquals(expected1, viewHolder.convertIdeographicSpaceToLatinSpace(test1))
    }

    @Test
    fun testSpeechInputWithoutRecognizerDoesNotCrash() {
        val launcher = mock<ActivityResultLauncher<Intent>>()
        Mockito.`when`(launcher.launch(any<Intent>())).thenThrow(ActivityNotFoundException())
        Whitebox.setInternalState(adapter, "voiceInputResultLauncher", launcher)
        val method = UploadMediaDetailAdapter::class.java.getDeclaredMethod("startSpeechInput", String::class.java)
        method.isAccessible = true

        method.invoke(adapter, "en")

        verify(launcher).launch(any<Intent>())
    }

    @Test
    fun testRowKeepsItsOwnLanguageOverTheDefaultLanguage() {
        Whitebox.setInternalState(adapter, "savedLanguageValue", "de")
        adapter.items = listOf(UploadMediaDetail(languageCode = "fr"))

        adapter.onBindViewHolder(viewHolder, 0)

        Assert.assertEquals(
            "fr",
            viewHolder.binding.descriptionLanguages.text
                .toString(),
        )
        Assert.assertEquals("fr", adapter.items[0].languageCode)
        Assert.assertEquals("fr", selectedLanguages()[0])
    }

    @Test
    fun testRowWithoutLanguageGetsTheDefaultLanguage() {
        Whitebox.setInternalState(adapter, "savedLanguageValue", "de")
        adapter.items = listOf(UploadMediaDetail())

        adapter.onBindViewHolder(viewHolder, 0)

        Assert.assertEquals(
            "de",
            viewHolder.binding.descriptionLanguages.text
                .toString(),
        )
        Assert.assertEquals("de", adapter.items[0].languageCode)
        Assert.assertEquals("de", selectedLanguages()[0])
    }

    @Test
    fun testFirstRowWithoutAnyLanguageGetsTheDeviceLanguage() {
        Whitebox.setInternalState(adapter, "savedLanguageValue", "")
        adapter.items = listOf(UploadMediaDetail())
        val languages = LanguagesAdapter(context, mutableMapOf())
        val expected = languages.getLanguageCode(languages.getIndexOfUserDefaultLocale(context))

        adapter.onBindViewHolder(viewHolder, 0)

        Assert.assertEquals(
            expected,
            viewHolder.binding.descriptionLanguages.text
                .toString(),
        )
        Assert.assertEquals(expected, adapter.items[0].languageCode)
        Assert.assertEquals(expected, selectedLanguages()[0])
    }

    @Test
    fun testOtherRowWithoutAnyLanguageGetsTheFirstLanguageOfTheList() {
        Whitebox.setInternalState(adapter, "savedLanguageValue", "")
        adapter.items = listOf(UploadMediaDetail(languageCode = "en"), UploadMediaDetail())
        val expected = LanguagesAdapter(context, mutableMapOf()).getLanguageCode(0)

        adapter.onBindViewHolder(viewHolder, 1)

        Assert.assertEquals(
            expected,
            viewHolder.binding.descriptionLanguages.text
                .toString(),
        )
        Assert.assertEquals(expected, adapter.items[1].languageCode)
        Assert.assertEquals(expected, selectedLanguages()[1])
    }

    @Test
    fun testEmptyLanguageCopiedFromPreviousUploadIsKept() {
        Whitebox.setInternalState(adapter, "savedLanguageValue", "")
        adapter.items = listOf(UploadMediaDetail(languageCode = ""))

        adapter.onBindViewHolder(viewHolder, 0)

        Assert.assertEquals(
            "",
            viewHolder.binding.descriptionLanguages.text
                .toString(),
        )
        Assert.assertEquals("", adapter.items[0].languageCode)
        Assert.assertEquals("", selectedLanguages()[0])
    }

    @Test
    fun testPickedLanguageIsShownAgain() {
        Whitebox.setInternalState(adapter, "savedLanguageValue", "de")
        adapter.items = listOf(UploadMediaDetail(languageCode = "it").apply { selectedLanguageIndex = 3 })

        adapter.onBindViewHolder(viewHolder, 0)

        Assert.assertEquals(
            "it",
            viewHolder.binding.descriptionLanguages.text
                .toString(),
        )
        Assert.assertEquals("it", selectedLanguages()[0])
    }

    @Test
    fun testPickingALanguageFromTheListSetsItForThatRow() {
        val languages = LanguagesAdapter(context, mutableMapOf())
        val detail = UploadMediaDetail()
        val dialog = Mockito.mock(Dialog::class.java)
        val listView = Mockito.mock(AdapterView::class.java)
        whenever(listView.adapter).thenReturn(languages)
        val method =
            UploadMediaDetailAdapter.ViewHolder::class.java.getDeclaredMethod(
                "onLanguageClicked",
                Dialog::class.java,
                AdapterView::class.java,
                Int::class.java,
                Int::class.java,
                UploadMediaDetail::class.java,
            )
        method.isAccessible = true

        method.invoke(viewHolder, dialog, listView, 2, 1, detail)

        val code = languages.getLanguageCode(2)
        Assert.assertEquals(code, detail.languageCode)
        Assert.assertEquals(2, detail.selectedLanguageIndex)
        Assert.assertEquals(mapOf(1 to code), selectedLanguages())
        Assert.assertEquals(
            code,
            viewHolder.binding.descriptionLanguages.text
                .toString(),
        )
        verify(recentLanguagesDao).addRecentLanguage(Language(languages.getLanguageName(2), code))
        verify(dialog).dismiss()
    }

    private fun selectedLanguages(): Map<Int, String> {
        val field = UploadMediaDetailAdapter::class.java.getDeclaredField("selectedLanguages")
        field.isAccessible = true
        return field.get(adapter) as Map<Int, String>
    }

    @Test
    fun updateAddButtonVisibilityShowsAddOnlyForTheLastAttachedRow() {
        val details =
            mutableListOf(
                UploadMediaDetail(languageCode = "en", captionText = "First"),
                UploadMediaDetail(languageCode = "fr", captionText = "Second"),
            )
        val activityAdapter =
            UploadMediaDetailAdapter(
                activity,
                "",
                details,
                recentLanguagesDao,
                mockResultLauncher,
            )
        val descriptionsList =
            RecyclerView(activity).apply {
                id = R.id.rv_descriptions_captions
                layoutManager = LinearLayoutManager(activity)
                adapter = activityAdapter
            }
        activity.setContentView(descriptionsList)
        descriptionsList.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY),
        )
        descriptionsList.layout(0, 0, 1080, 2000)
        shadowOf(Looper.getMainLooper()).idle()

        invokeUpdateAddButtonVisibility(activityAdapter)

        val firstHolder =
            descriptionsList.findViewHolderForAdapterPosition(0) as UploadMediaDetailAdapter.ViewHolder
        val lastHolder =
            descriptionsList.findViewHolderForAdapterPosition(1) as UploadMediaDetailAdapter.ViewHolder
        Assert.assertEquals(View.GONE, firstHolder.addButton?.visibility)
        Assert.assertEquals(View.VISIBLE, lastHolder.addButton?.visibility)
    }

    @Test
    fun updateAddButtonVisibilityDoesNothingWhenFragmentHasNoView() {
        whenever(fragment.view).thenReturn(null)

        invokeUpdateAddButtonVisibility(adapter)
    }

    @Test
    fun updateAddButtonVisibilityLooksUpTheFragmentDescriptionsList() {
        val descriptionsList =
            RecyclerView(activity).apply {
                id = R.id.rv_descriptions
            }
        val fragmentRoot =
            FrameLayout(activity).apply {
                addView(descriptionsList)
            }
        whenever(fragment.view).thenReturn(fragmentRoot)

        invokeUpdateAddButtonVisibility(adapter)
    }

    private fun invokeUpdateAddButtonVisibility(target: UploadMediaDetailAdapter) {
        val method =
            UploadMediaDetailAdapter::class.java.getDeclaredMethod("updateAddButtonVisibility")
        method.isAccessible = true
        method.invoke(target)
    }
}
