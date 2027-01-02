package fr.free.nrw.commons.category

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.actions.PageEditClient
import fr.free.nrw.commons.actions.PageWikiText
import fr.free.nrw.commons.media.parseCategories
import fr.free.nrw.commons.notification.NotificationHelper
import fr.free.nrw.commons.utils.ViewUtilWrapper
import io.reactivex.Observable
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class CategoryEditHelperUnitTests {
    private lateinit var context: Context
    private lateinit var helper: CategoryEditHelper

    @Mock
    private lateinit var notificationHelper: NotificationHelper

    @Mock
    private lateinit var pageEditClient: PageEditClient

    @Mock
    private lateinit var viewUtilWrapper: ViewUtilWrapper

    @Mock
    private lateinit var media: Media

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        context = ApplicationProvider.getApplicationContext()
        helper =
            CategoryEditHelper(
                notificationHelper,
                pageEditClient,
                viewUtilWrapper,
                "",
            )
        Mockito.`when`(media.filename).thenReturn("File:Example.jpg")
        Mockito
            .`when`(
                pageEditClient.editFromRevision(
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyLong(),
                ),
            ).thenReturn(Observable.just(true))
    }

    @Test
    @Throws(Exception::class)
    fun checkNotNull() {
        Assert.assertNotNull(helper)
    }

    @Test
    @Throws(Exception::class)
    fun testMakeCategoryEdit() {
        helper.makeCategoryEdit(context, media, listOf("Test"), PageWikiText("[[Category:Test]]", 42L))
        Mockito.verify(viewUtilWrapper, Mockito.times(1)).showShortToast(
            context,
            context.getString(R.string.category_edit_helper_make_edit_toast),
        )
        Mockito.verify(pageEditClient, Mockito.times(1)).editFromRevision(
            ArgumentMatchers.anyString(),
            ArgumentMatchers.anyString(),
            ArgumentMatchers.anyString(),
            ArgumentMatchers.anyLong(),
        )
    }

    @Test
    @Throws(Exception::class)
    fun testMakeUnCategoryEdit() {
        helper.makeCategoryEdit(
            context,
            media,
            listOf("Test"),
            PageWikiText(
                "== {{int:filedesc}} ==\n" +
                    "{{Information\n" +
                    "|description=\n" +
                    "|source={{own}}\n" +
                    "|author=[[User:UserForthBeta|UserForthBeta]]\n" +
                    "|date={{According to Exif data|2022-03-06}}\n" +
                    "}}\n" +
                    "{{Location|22.538830555555556|114.08847222222222}}\n" +
                    "\n" +
                    "== {{int:license-header}} ==\n" +
                    "{{self|cc-zero}}\n" +
                    "\n" +
                    "{{Uploaded from Mobile|platform=Android|version=3.1.1-debug-master~e7a9ba9ad}}\n" +
                    "{{Uncategorized|year=2022|month=April|day=23}}",
                42L,
            ),
        )
        Mockito.verify(viewUtilWrapper, Mockito.times(1)).showShortToast(
            context,
            context.getString(R.string.category_edit_helper_make_edit_toast),
        )
        Mockito.verify(pageEditClient, Mockito.times(1)).editFromRevision(
            ArgumentMatchers.anyString(),
            ArgumentMatchers.anyString(),
            ArgumentMatchers.anyString(),
            ArgumentMatchers.anyLong(),
        )
    }

    @Test
    fun categoryEditKeepsSortKeys() {
        val wikiText = "{{Information}}\n[[Category:Choir stalls in Tarn|Albi]]\n"
        helper.makeCategoryEdit(context, media, parseCategories(wikiText) + "Bridges", PageWikiText(wikiText, 42L))
        Mockito.verify(pageEditClient).editFromRevision(
            "File:Example.jpg",
            "{{Information}}\n[[Category:Choir stalls in Tarn|Albi]]\n[[Category:Bridges]]\n\n",
            "Adding categories",
            42L,
        )
    }

    @Test
    fun categoryEditDoesNotRepeatLowercaseCategoryLinks() {
        val wikiText = "{{Information}}\n[[category:Bridges]]\n[[Category:Rivers]]\n"
        helper.makeCategoryEdit(context, media, parseCategories(wikiText), PageWikiText(wikiText, 42L))
        Mockito.verify(pageEditClient).editFromRevision(
            "File:Example.jpg",
            "{{Information}}\n[[Category:Bridges]]\n[[Category:Rivers]]\n\n",
            "Adding categories",
            42L,
        )
    }

    @Test
    fun categoryEditKeepsAPageWithoutCategoryLinks() {
        val wikiText = "{{Information|description={{en|A bridge}}}}\n{{self|cc-by-sa-4.0}}"
        helper.makeCategoryEdit(context, media, listOf("Bridges"), PageWikiText(wikiText, 42L))
        Mockito.verify(pageEditClient).editFromRevision(
            "File:Example.jpg",
            "{{Information|description={{en|A bridge}}}}\n{{self|cc-by-sa-4.0}}\n[[Category:Bridges]]\n\n",
            "Adding categories",
            42L,
        )
    }

    @Test
    fun categoryEditReplacesALowercaseUncategorizedTemplate() {
        val wikiText = "{{Information}}\n{{self|cc-by-sa-4.0}}\n{{uncategorized|year=2026}}\n"
        helper.makeCategoryEdit(context, media, listOf("Bridges"), PageWikiText(wikiText, 42L))
        Mockito.verify(pageEditClient).editFromRevision(
            "File:Example.jpg",
            "{{Information}}\n{{self|cc-by-sa-4.0}}\n[[Category:Bridges]]\n\n",
            "Adding categories",
            42L,
        )
    }

    @Test
    fun categoryEditIgnoresTheWordUncategorizedInTheDescription() {
        val wikiText = "{{Information|description={{en|Uncategorized books}}}}\n[[Category:Libraries]]\n"
        helper.makeCategoryEdit(context, media, listOf("Libraries", "Books"), PageWikiText(wikiText, 42L))
        Mockito.verify(pageEditClient).editFromRevision(
            "File:Example.jpg",
            "{{Information|description={{en|Uncategorized books}}}}\n[[Category:Libraries]]\n[[Category:Books]]\n\n",
            "Adding categories",
            42L,
        )
    }
}
