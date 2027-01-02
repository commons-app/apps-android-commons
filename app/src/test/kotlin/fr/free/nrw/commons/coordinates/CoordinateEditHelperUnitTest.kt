package fr.free.nrw.commons.coordinates

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.actions.PageEditClient
import fr.free.nrw.commons.actions.PageWikiText
import fr.free.nrw.commons.notification.NotificationHelper
import fr.free.nrw.commons.utils.ViewUtilWrapper
import io.reactivex.Observable
import io.reactivex.Single
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.lang.reflect.Method

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class CoordinateEditHelperUnitTest {
    private lateinit var context: Context
    private lateinit var helper: CoordinateEditHelper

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
        MockitoAnnotations.initMocks(this)
        context = ApplicationProvider.getApplicationContext()
        helper = CoordinateEditHelper(notificationHelper, pageEditClient, viewUtilWrapper)
        `when`(media.filename).thenReturn("")
        `when`(pageEditClient.getCurrentPage(anyString())).thenReturn(Single.just(PageWikiText("", 42L)))
        `when`(
            pageEditClient.editFromRevision(
                anyString(),
                anyString(),
                anyString(),
                anyLong(),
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
    fun testMakeCoordinatesEdit() {
        helper.makeCoordinatesEdit(context, media, "0.0", "0.0", "0.0F")
        verify(viewUtilWrapper, times(1)).showShortToast(
            context,
            context.getString(R.string.coordinates_edit_helper_make_edit_toast),
        )
        verify(pageEditClient, times(1)).getCurrentPage(anyString())
        verify(pageEditClient, times(1)).editFromRevision(
            "",
            "== {{int:filedesc}} ==\n{{Location|0.0|0.0|0.0F}}",
            "Adding Coordinates",
            42L,
        )
    }

    @Test
    @Throws(Exception::class)
    fun testGetFormattedWikiTextCaseNewLineContainsLocation() {
        val method: Method =
            CoordinateEditHelper::class.java.getDeclaredMethod(
                "getFormattedWikiText",
                String::class.java,
                String::class.java,
            )
        method.isAccessible = true
        assertEquals(
            method.invoke(
                helper,
                "== {{int:filedesc}} == {{user|Test}} == \n{{Location|0.0|0.0|0.0F}}",
                "{{Location|0.1|0.1|0.1F}}",
            ),
            "== {{int:filedesc}} == {{user|Test}} == \n" +
                "{Location|0.1|0.1|0.1F}}\n",
        )
    }

    @Test
    @Throws(Exception::class)
    fun testGetFormattedWikiTextCaseContainsLocation() {
        val method: Method =
            CoordinateEditHelper::class.java.getDeclaredMethod(
                "getFormattedWikiText",
                String::class.java,
                String::class.java,
            )
        method.isAccessible = true
        assertEquals(
            method.invoke(
                helper,
                "== {{int:filedesc}} == {{Location|0.0|0.0|0.0F}}",
                "{{Location|0.1|0.1|0.1F}}",
            ),
            "== {{int:filedesc}} == {{Location|0.1|0.1|0.1F}}",
        )
    }

    @Test
    @Throws(Exception::class)
    fun testGetFormattedWikiTextCaseDoesContainsLocationHasSubString() {
        val method: Method =
            CoordinateEditHelper::class.java.getDeclaredMethod(
                "getFormattedWikiText",
                String::class.java,
                String::class.java,
            )
        method.isAccessible = true
        assertEquals(
            method.invoke(
                helper,
                "== {{int:filedesc}} == {{user|Test}} == {{int:license-header}} ==",
                "{{Location|0.1|0.1|0.1F}}",
            ),
            "== {{int:filedesc}} == {{user|Test}} {Location|0.1|0.1|0.1F}}\n" +
                "== {{int:license-header}} ==",
        )
    }

    @Test
    @Throws(Exception::class)
    fun testGetFormattedWikiTextCaseDoesContainsLocationDoesNotHaveSubString() {
        val method: Method =
            CoordinateEditHelper::class.java.getDeclaredMethod(
                "getFormattedWikiText",
                String::class.java,
                String::class.java,
            )
        method.isAccessible = true
        assertEquals(
            method.invoke(
                helper,
                "== {{int:filedesc}} {{int:license-header}} ==",
                "{{Location|0.1|0.1|0.1F}}",
            ),
            "== {{int:filedesc}} {{int:license-header}} =={{Location|0.1|0.1|0.1F}}",
        )
    }

    @Test
    @Throws(Exception::class)
    fun testGetFormattedWikiTextCaseDoesNotContainFileDesc() {
        val method: Method =
            CoordinateEditHelper::class.java.getDeclaredMethod(
                "getFormattedWikiText",
                String::class.java,
                String::class.java,
            )
        method.isAccessible = true
        assertEquals(
            method.invoke(
                helper,
                "{{Location|0.0|0.0|0.0F}}",
                "{{Location|0.1|0.1|0.1F}}",
            ),
            "== {{int:filedesc}} =={{Location|0.1|0.1|0.1F}}{{Location|0.0|0.0|0.0F}}",
        )
    }

    private fun formatWikiText(
        wikiText: String,
        editedLocation: String,
    ): Any? {
        val method: Method =
            CoordinateEditHelper::class.java.getDeclaredMethod(
                "getFormattedWikiText",
                String::class.java,
                String::class.java,
            )
        method.isAccessible = true
        return method.invoke(helper, wikiText, editedLocation)
    }

    @Test
    fun testGetFormattedWikiTextWordLocationWithoutTemplate() {
        assertEquals(
            "== {{int:filedesc}} ==\n{{Information|description=Location: the old harbour}}\n" +
                "{{Location|0.1|0.1}}\n== {{int:license-header}} ==",
            formatWikiText(
                "== {{int:filedesc}} ==\n{{Information|description=Location: the old harbour}}\n" +
                    "== {{int:license-header}} ==",
                "\n{{Location|0.1|0.1}}",
            ),
        )
    }

    @Test
    fun testGetFormattedWikiTextLowercaseLocationTemplate() {
        assertEquals(
            "== {{int:filedesc}} ==\n{{Information|description=Harbour}}\n" +
                "{{Location|0.1|0.1}}\n== {{int:license-header}} ==",
            formatWikiText(
                "== {{int:filedesc}} ==\n{{Information|description=Harbour}}\n" +
                    "{{location|1.0|2.0}}\n== {{int:license-header}} ==",
                "\n{{Location|0.1|0.1}}",
            ),
        )
    }

    @Test
    fun testGetFormattedWikiTextLocationTemplateWithSpaces() {
        listOf("{{ Location |1.0|2.0}}", "{{Location |1.0|2.0}}", "{{Location_dec|1.0|2.0}}")
            .forEach { template ->
                assertEquals(
                    "== {{int:filedesc}} ==\n{{Information|description=Harbour}}\n" +
                        "{{Location|0.1|0.1}}\n== {{int:license-header}} ==",
                    formatWikiText(
                        "== {{int:filedesc}} ==\n{{Information|description=Harbour}}\n" +
                            "$template\n== {{int:license-header}} ==",
                        "\n{{Location|0.1|0.1}}",
                    ),
                )
            }
    }

    @Test
    fun testGetFormattedWikiTextKeepsObjectLocation() {
        assertEquals(
            "== {{int:filedesc}} ==\n{{Object location|1.0|2.0}}\n" +
                "{{Location|0.1|0.1}}\n== {{int:license-header}} ==",
            formatWikiText(
                "== {{int:filedesc}} ==\n{{Object location|1.0|2.0}}\n== {{int:license-header}} ==",
                "\n{{Location|0.1|0.1}}",
            ),
        )
    }

    @Test
    @Throws(Exception::class)
    fun testShowCoordinatesEditNotificationCaseTrue() {
        val method: Method =
            CoordinateEditHelper::class.java.getDeclaredMethod(
                "showCoordinatesEditNotification",
                Context::class.java,
                Media::class.java,
                CoordinatesInfo::class.java,
                Boolean::class.java,
            )
        method.isAccessible = true
        val info = CoordinatesInfo("0.0", "0.0", "0.0F")
        assertEquals(method.invoke(helper, context, media, info, true), true)
    }

    @Test
    @Throws(Exception::class)
    fun testShowCoordinatesEditNotificationCaseFalse() {
        val method: Method =
            CoordinateEditHelper::class.java.getDeclaredMethod(
                "showCoordinatesEditNotification",
                Context::class.java,
                Media::class.java,
                CoordinatesInfo::class.java,
                Boolean::class.java,
            )
        method.isAccessible = true
        val info = CoordinatesInfo("0.0", "0.0", "0.0F")
        assertEquals(method.invoke(helper, context, media, info, false), false)
    }
}
