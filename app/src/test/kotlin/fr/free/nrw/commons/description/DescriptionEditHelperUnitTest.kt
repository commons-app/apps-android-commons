package fr.free.nrw.commons.description

import android.content.Context
import com.nhaarman.mockitokotlin2.any as anyNonNull
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.eq as eqNonNull
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.actions.PageEditClient
import fr.free.nrw.commons.notification.NotificationHelper
import fr.free.nrw.commons.wikidata.GsonUtil
import fr.free.nrw.commons.wikidata.mwapi.MwException
import fr.free.nrw.commons.wikidata.mwapi.MwServiceError
import io.reactivex.Observable
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mock
import fr.free.nrw.commons.R
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import java.lang.reflect.Method

class DescriptionEditHelperUnitTest {
    private lateinit var helper: DescriptionEditHelper

    @Mock
    private lateinit var context: Context

    @Mock
    private lateinit var notificationHelper: NotificationHelper

    @Mock
    private lateinit var pageEditClient: PageEditClient

    @Mock
    private lateinit var media: Media

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        helper = DescriptionEditHelper(notificationHelper, pageEditClient)
    }

    @Test
    fun testAddDescription() {
        `when`(media.filename).thenReturn("")
        `when`(pageEditClient.editFromRevision("", "test", "Updating Description", 42L))
            .thenReturn(Observable.just(true))
        helper.addDescription(context, media, "test", 42L)
        verify(pageEditClient).editFromRevision("", "test", "Updating Description", 42L)
    }

    @Test
    fun addDescriptionTellsTheUserAboutAnEditConflict() {
        val error = GsonUtil.defaultGson.fromJson("{\"code\":\"editconflict\"}", MwServiceError::class.java)
        val conflict = MwException(error, null)
        `when`(media.filename).thenReturn("File:Example.jpg")
        `when`(context.getString(R.string.description_edit_helper_edit_message_else)).thenReturn("Title")
        `when`(context.getString(R.string.edit_conflict_message)).thenReturn("Conflict")
        `when`(pageEditClient.editFromRevision("File:Example.jpg", "test", "Updating Description", 42L))
            .thenReturn(Observable.error(conflict))

        helper.addDescription(context, media, "test", 42L).test().assertError(conflict)

        verify(notificationHelper).showNotification(
            anyNonNull(),
            eqNonNull("Title"),
            eqNonNull("Conflict"),
            eqNonNull(NotificationHelper.NOTIFICATION_EDIT_CONFLICT),
            anyNonNull(),
        )
    }

    @Test
    fun captionNotificationDoesNotReplaceTheEditConflictNotification() {
        val error = GsonUtil.defaultGson.fromJson("{\"code\":\"editconflict\"}", MwServiceError::class.java)
        `when`(media.filename).thenReturn("File:Example.jpg")
        `when`(media.pageId).thenReturn("12345")
        `when`(context.getString(anyInt())).thenReturn("Other")
        `when`(context.getString(R.string.edit_conflict_message)).thenReturn("Conflict")
        `when`(pageEditClient.editFromRevision("File:Example.jpg", "test", "Updating Description", 42L))
            .thenReturn(Observable.error(MwException(error, null)))
        `when`(pageEditClient.setCaptions("Updating Caption", "File:Example.jpg", "en", "caption", "M12345"))
            .thenReturn(Observable.just(1))

        helper.addDescription(context, media, "test", 42L).onErrorReturnItem(false).test().assertValue(false)
        helper.addCaption(context, media, "en", "caption").test().assertValue(true)

        val messages = argumentCaptor<String>()
        val ids = argumentCaptor<Int>()
        verify(notificationHelper, times(2))
            .showNotification(anyNonNull(), anyNonNull(), messages.capture(), ids.capture(), anyNonNull())
        // A later notification replaces an earlier one that has the same id
        val visible = ids.allValues.zip(messages.allValues).toMap()
        assertEquals(setOf("Conflict", "Other"), visible.values.toSet())
    }

    @Test
    fun testAddCaption() {
        `when`(media.filename).thenReturn("File:Example.jpg")
        `when`(media.pageId).thenReturn("12345")
        `when`(
            pageEditClient.setCaptions(
                anyString(),
                anyString(),
                anyString(),
                anyString(),
                anyString(),
            ),
        ).thenReturn(Observable.just(0))
        helper.addCaption(context, media, "test", "test")
        verify(pageEditClient, times(1)).setCaptions(
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            eq("M12345"),
        )
    }

    @Test
    fun testShowCaptionEditNotificationCaseFalse() {
        `when`(context.getString(R.string.caption_edit_helper_show_edit_title))
            .thenReturn("Edit Caption")
        `when`(context.getString(R.string.coordinates_edit_helper_show_edit_title_success))
            .thenReturn("Success")
        `when`(context.getString(R.string.caption_edit_helper_show_edit_message))
            .thenReturn("Edit caption was successful")
        `when`(context.getString(R.string.caption_edit_helper_edit_message_else))
            .thenReturn("Edit caption failed")

        val method: Method =
            DescriptionEditHelper::class.java.getDeclaredMethod(
                "showCaptionEditNotification",
                Context::class.java,
                Media::class.java,
                Int::class.java,
            )
        method.isAccessible = true
        assertEquals(method.invoke(helper, context, media, 0), false)
    }

    @Test
    fun testShowCaptionEditNotificationCaseTrue() {
        `when`(context.getString(R.string.caption_edit_helper_show_edit_title))
            .thenReturn("Edit Caption")
        `when`(context.getString(R.string.coordinates_edit_helper_show_edit_title_success))
            .thenReturn("Success")
        `when`(context.getString(R.string.caption_edit_helper_show_edit_message))
            .thenReturn("Edit caption was successful")
        `when`(context.getString(R.string.caption_edit_helper_edit_message_else))
            .thenReturn("Edit caption failed")

        val method: Method =
            DescriptionEditHelper::class.java.getDeclaredMethod(
                "showCaptionEditNotification",
                Context::class.java,
                Media::class.java,
                Int::class.java,
            )
        method.isAccessible = true
        assertEquals(method.invoke(helper, context, media, 1), true)
    }

    @Test
    fun testShowDescriptionEditNotificationCaseFalse() {
        `when`(context.getString(R.string.description_edit_helper_show_edit_title))
            .thenReturn("Edit Description")
        `when`(context.getString(R.string.coordinates_edit_helper_show_edit_title_success))
            .thenReturn("Success")
        `when`(context.getString(R.string.description_edit_helper_show_edit_message))
            .thenReturn("Edit message")
        `when`(context.getString(R.string.description_edit_helper_edit_message_else))
            .thenReturn("Edit failed")

        val method: Method =
            DescriptionEditHelper::class.java.getDeclaredMethod(
                "showDescriptionEditNotification",
                Context::class.java,
                Media::class.java,
                Boolean::class.java,
            )
        method.isAccessible = true
        assertEquals(method.invoke(helper, context, media, false), false)
    }

    @Test
    fun testShowDescriptionEditNotificationCaseTrue() {
        `when`(context.getString(R.string.description_edit_helper_show_edit_title))
            .thenReturn("Edit Description")
        `when`(context.getString(R.string.coordinates_edit_helper_show_edit_title_success))
            .thenReturn("Success")
        `when`(context.getString(R.string.description_edit_helper_show_edit_message))
            .thenReturn("Edit message")
        `when`(context.getString(R.string.description_edit_helper_edit_message_else))
            .thenReturn("Edit failed")

        val method: Method =
            DescriptionEditHelper::class.java.getDeclaredMethod(
                "showDescriptionEditNotification",
                Context::class.java,
                Media::class.java,
                Boolean::class.java,
            )
        method.isAccessible = true
        assertEquals(method.invoke(helper, context, media, true), true)
    }
}
