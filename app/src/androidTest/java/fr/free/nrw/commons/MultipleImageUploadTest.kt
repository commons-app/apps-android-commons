package fr.free.nrw.commons

import android.Manifest
import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra
import androidx.test.espresso.intent.matcher.IntentMatchers.hasType
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.rule.ActivityTestRule
import androidx.test.rule.GrantPermissionRule
import fr.free.nrw.commons.contributions.MainActivity
import fr.free.nrw.commons.filepicker.UploadableFile
import fr.free.nrw.commons.upload.UploadActivity
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@LargeTest
@RunWith(AndroidJUnit4::class)
class MultipleImageUploadTest {
    @get:Rule
    val permissionRule =
        GrantPermissionRule.grant(
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.ACCESS_FINE_LOCATION,
        )!!

    @get:Rule
    val activityRule = ActivityTestRule(MainActivity::class.java, false, false)

    @Before
    fun setUp() {
        Intents.init()
        val context = ApplicationProvider.getApplicationContext<Context>()
        PreferenceManager
            .getDefaultSharedPreferences(context)
            .edit()
            .putBoolean("openDocumentPhotoPickerPref", true)
            .putBoolean("login_skipped", false)
            .putBoolean("firstrun", false)
            .putBoolean("last_opened_nearby", false)
            .putBoolean("hasAlreadyLaunchedBigMultiupload", true)
            .apply()
        activityRule.launchActivity(null)
        UITestHelper.sleep(3000)
        UITestHelper.skipWelcome()
    }

    @After
    fun tearDown() {
        Intents.release()
    }

    @Test
    fun galleryPickerAllowsMultipleImagesAndPassesAllOfThemToUpload() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val firstUri = createImageUri(context, "multiple-upload-first.jpg")
        val secondUri = createImageUri(context, "multiple-upload-second.jpg")
        val pickerResult =
            Intent().apply {
                clipData =
                    android.content.ClipData
                        .newUri(context.contentResolver, "selected images", firstUri)
                        .apply { addItem(android.content.ClipData.Item(secondUri)) }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
        intending(allOf(hasAction(Intent.ACTION_OPEN_DOCUMENT), hasType("image/*")))
            .respondWith(ActivityResult(Activity.RESULT_OK, pickerResult))

        openContributionsTab()
        onView(allOf(withId(R.id.fab_plus), isDisplayed())).perform(click())
        onView(allOf(withId(R.id.fab_gallery), isDisplayed())).perform(click())

        intended(
            allOf(
                hasAction(Intent.ACTION_OPEN_DOCUMENT),
                hasType("image/*"),
                hasExtra(Intent.EXTRA_ALLOW_MULTIPLE, true),
            ),
        )

        UITestHelper.sleep(1000)
        val uploadIntent =
            Intents
                .getIntents()
                .firstOrNull { it.component?.className == UploadActivity::class.java.name }
        assertNotNull(uploadIntent)
        @Suppress("DEPRECATION")
        val files = uploadIntent!!.getParcelableArrayListExtra<UploadableFile>(UploadActivity.EXTRA_FILES)
        assertNotNull(files)
        assertEquals(2, files!!.size)
        assertEquals(2, files.map { it.getFilePath() }.toSet().size)
    }

    private fun openContributionsTab() {
        onView(
            allOf(
                UITestHelper.childAtPosition(
                    UITestHelper.childAtPosition(withId(R.id.fragment_main_nav_tab_layout), 0),
                    0,
                ),
                isDisplayed(),
            ),
        ).perform(click())
    }

    private fun createImageUri(
        context: Context,
        name: String,
    ): Uri {
        val file = File(context.cacheDir, name)
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        FileOutputStream(file).use { outputStream ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 100, outputStream)
        }
        bitmap.recycle()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        context.grantUriPermission(
            context.packageName,
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
        )
        return uri
    }
}
