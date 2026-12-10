package fr.free.nrw.commons.review

import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.os.Looper
import android.text.Spanned
import android.text.style.BulletSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentTransaction
import androidx.test.core.app.ApplicationProvider
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.soloader.SoLoader
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.doReturn
import com.nhaarman.mockitokotlin2.verify
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.databinding.FragmentReviewImageBinding
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.lang.reflect.Method

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class ReviewImageFragmentTest {
    private lateinit var fragment: ReviewImageFragment

    private lateinit var context: Context

    lateinit var textViewQuestion: TextView

    lateinit var textViewQuestionContext: TextView

    lateinit var yesButton: Button

    lateinit var noButton: Button

    lateinit var view: View

    @Mock
    private lateinit var savedInstanceState: Bundle

    private lateinit var activity: ReviewActivity

    private lateinit var binding: FragmentReviewImageBinding

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        context = ApplicationProvider.getApplicationContext()
        OkHttpConnectionFactory.CLIENT = createTestClient()
        SoLoader.setInTestMode()

        Fresco.initialize(context)
        activity = Robolectric.buildActivity(ReviewActivity::class.java).create().get()
        fragment = ReviewImageFragment()
        val bundle = Bundle()
        bundle.putInt("position", 1)
        fragment.arguments = bundle
        val fragmentManager: FragmentManager = activity.supportFragmentManager
        val fragmentTransaction: FragmentTransaction = fragmentManager.beginTransaction()
        fragmentTransaction.add(fragment, null)
        fragmentTransaction.commit()

        view =
            LayoutInflater
                .from(activity)
                .inflate(R.layout.fragment_review_image, null) as View
        binding = FragmentReviewImageBinding.inflate(LayoutInflater.from(activity))

        noButton = view.findViewById(R.id.button_no)
        yesButton = view.findViewById(R.id.button_yes)
        textViewQuestion = view.findViewById(R.id.tv_review_question)
        textViewQuestionContext = view.findViewById(R.id.tv_review_question_context)

        Whitebox.setInternalState(fragment, "binding", binding)
        Whitebox.setInternalState(binding, "buttonYes", yesButton)
        Whitebox.setInternalState(binding, "buttonNo", noButton)
        Whitebox.setInternalState(binding, "tvReviewQuestion", textViewQuestion)
        Whitebox.setInternalState(binding, "tvReviewQuestionContext", textViewQuestionContext)
    }

    @Test
    @Throws(Exception::class)
    fun testOnDisableButton() {
        fragment.disableButtons()
        assertEquals(yesButton.isEnabled, false)
        assertEquals(yesButton.alpha, 0.5f)
        assertEquals(noButton.isEnabled, false)
        assertEquals(noButton.alpha, 0.5f)
    }

    @Test
    @Throws(Exception::class)
    fun testOnEnableButton() {
        fragment.enableButtons()
        assertEquals(yesButton.isEnabled, true)
        assertEquals(yesButton.alpha, 1f)
        assertEquals(noButton.isEnabled, true)
        assertEquals(noButton.alpha, 1f)
    }

    /**
     * The first question can be answered when it is made again after swiping back to it
     */
    @Test
    fun testFirstQuestionIsEnabledWhenImageIsLoaded() {
        activity.questionsEnabled = true

        Assert.assertTrue(createQuestion(0).findViewById<Button>(R.id.button_yes).isEnabled)
    }

    @Test
    fun testFirstQuestionIsDisabledWhileImageLoads() {
        activity.questionsEnabled = false

        Assert.assertFalse(createQuestion(0).findViewById<Button>(R.id.button_yes).isEnabled)
    }

    /**
     * The categories can't be reported twice by swiping back, unless the report failed
     */
    @Test
    fun testSwipingIsDisabledWhileCategoriesAreReported() {
        val reviewController = mock(ReviewController::class.java)
        activity.reviewController = reviewController
        activity.questionsEnabled = true

        createQuestion(ReviewImageFragment.CATEGORY).findViewById<Button>(R.id.button_no).performClick()
        Assert.assertFalse(activity.questionsEnabled)

        val callback = argumentCaptor<ReviewController.ReviewCallback>()
        verify(reviewController).reportWrongCategory(any(), callback.capture())
        callback.firstValue.onFailure()
        Assert.assertTrue(activity.questionsEnabled)
    }

    @Test
    fun testThanksUsesSavedUserAndSendsFromTheNoButton() {
        val reviewController = mock(ReviewController::class.java)
        activity.reviewController = reviewController
        val savedState = Bundle().apply { putString("saved_user", "Example photographer") }

        val thanks = createQuestion(3, savedState)
        val sendThanks = thanks.findViewById<Button>(R.id.button_no)

        assertEquals(
            activity.getString(R.string.review_thanks_explanation, "Example photographer"),
            thanks.findViewById<TextView>(R.id.tv_review_question_context).text.toString(),
        )
        assertEquals(
            activity.getString(R.string.review_thanks_yes_button_text),
            thanks.findViewById<Button>(R.id.button_yes).text.toString(),
        )
        assertEquals(activity.getString(R.string.review_thanks_no_button_text), sendThanks.text.toString())
        sendThanks.performClick()
        verify(reviewController).sendThanks(activity)
    }

    private fun createQuestion(
        position: Int,
        savedState: Bundle? = null,
    ): View {
        val question = ReviewImageFragment().apply { arguments = Bundle().apply { putInt("position", position) } }
        activity.supportFragmentManager
            .beginTransaction()
            .add(question, null)
            .commitNow()
        return question.onCreateView(activity.layoutInflater, null, savedState)!!
    }

    @Test
    @Throws(Exception::class)
    fun testOnUpdateCategoriesQuestion() {
        shadowOf(Looper.getMainLooper()).idle()
        val media = mock(Media::class.java)
        Whitebox.setInternalState(activity, "media", media)
        Assert.assertNotNull(media)
        val categories = mapOf<String, Boolean>("Category:" to false)
        doReturn(categories).`when`(media).categoriesHiddenStatus
        Assert.assertNotNull(media.categoriesHiddenStatus)
        Assert.assertNotNull(fragment.isAdded)
        val method: Method =
            ReviewImageFragment::class.java.getDeclaredMethod("updateCategoriesQuestion")
        method.isAccessible = true
        method.invoke(fragment)
    }

    @Test
    fun testBuildCategoryListMakesEachCategoryABoldBulletedLine() {
        val categories = listOf("Bars", "CC-BY-4.0")

        val result =
            ReviewImageFragment.buildCategoryList("Intro:", categories, 16, 32) as Spanned

        assertEquals("Intro:\nBars\nCC-BY-4.0", result.toString())
        categories.forEach { category ->
            val start = result.toString().indexOf(category)
            val end = start + category.length
            assertEquals(
                Typeface.BOLD,
                result.getSpans(start, end, StyleSpan::class.java).single().style,
            )
            assertEquals(1, result.getSpans(start, end, BulletSpan::class.java).size)
        }
        assertEquals(0, result.getSpans(0, "Intro:".length, StyleSpan::class.java).size)
        assertEquals(0, result.getSpans(0, "Intro:".length, BulletSpan::class.java).size)
    }

    @Test
    fun testUpdateCategoriesQuestionListsEachCategoryOnItsOwnLine() {
        shadowOf(Looper.getMainLooper()).idle()
        val media = mock(Media::class.java)
        Whitebox.setInternalState(activity, "media", media)
        doReturn(linkedMapOf("Category:Bars" to false, "Category:CC-BY-4.0" to false))
            .`when`(media)
            .categoriesHiddenStatus
        val method: Method =
            ReviewImageFragment::class.java.getDeclaredMethod("updateCategoriesQuestion")
        method.isAccessible = true

        val result = method.invoke(fragment) as CharSequence

        assertEquals(
            context.getString(R.string.review_category_list_intro) + "\nBars\nCC-BY-4.0",
            result.toString(),
        )
    }

    @Test
    fun testUpdateCategoriesQuestionSkipsHiddenCategories() {
        shadowOf(Looper.getMainLooper()).idle()
        val media = mock(Media::class.java)
        Whitebox.setInternalState(activity, "media", media)
        doReturn(
            linkedMapOf(
                "Category:Self-published work" to true,
                "Category:Sunsets" to false,
                "Category:Files with coordinates missing SDC location of creation" to true,
                "Category:Leoforos Nikis (Thessaloniki)" to false,
            ),
        ).`when`(media).categoriesHiddenStatus
        val method: Method =
            ReviewImageFragment::class.java.getDeclaredMethod("updateCategoriesQuestion")
        method.isAccessible = true

        val result = method.invoke(fragment) as CharSequence

        assertEquals(
            context.getString(R.string.review_category_list_intro) +
                "\nSunsets\nLeoforos Nikis (Thessaloniki)",
            result.toString(),
        )
    }

    @Test
    fun testUpdateCategoriesQuestionWithOnlyHiddenCategoriesShowsNoCategoryNotice() {
        shadowOf(Looper.getMainLooper()).idle()
        val media = mock(Media::class.java)
        Whitebox.setInternalState(activity, "media", media)
        doReturn(linkedMapOf("Category:Self-published work" to true))
            .`when`(media)
            .categoriesHiddenStatus
        val method: Method =
            ReviewImageFragment::class.java.getDeclaredMethod("updateCategoriesQuestion")
        method.isAccessible = true

        val result = method.invoke(fragment) as CharSequence

        assertEquals(context.getString(R.string.review_no_category), result.toString())
    }

    @Test
    fun testUpdateCategoriesQuestionWithoutCategoriesShowsNoCategoryNotice() {
        shadowOf(Looper.getMainLooper()).idle()
        val media = mock(Media::class.java)
        Whitebox.setInternalState(activity, "media", media)
        doReturn(emptyMap<String, Boolean>()).`when`(media).categoriesHiddenStatus
        val method: Method =
            ReviewImageFragment::class.java.getDeclaredMethod("updateCategoriesQuestion")
        method.isAccessible = true

        val result = method.invoke(fragment) as CharSequence

        assertEquals(context.getString(R.string.review_no_category), result.toString())
    }

    @Test
    @Throws(Exception::class)
    fun testOnSaveInstanceState() {
        fragment.onSaveInstanceState(savedInstanceState)
    }

    @Test
    @Throws(Exception::class)
    fun testOnYesButtonClicked() {
        shadowOf(Looper.getMainLooper()).idle()
        fragment.onYesButtonClicked()
    }

    @Test
    @Throws(Exception::class)
    fun testOnGetReviewCallback() {
        val method: Method =
            ReviewImageFragment::class.java.getDeclaredMethod("getReviewCallback")
        method.isAccessible = true
        method.invoke(fragment)
    }

    @Test
    fun testOnGetReviewActivity() {
        val method: Method =
            ReviewImageFragment::class.java.getDeclaredMethod("getReviewActivity")
        method.isAccessible = true
        shadowOf(Looper.getMainLooper()).idle()
        Assert.assertNotNull(method.invoke(fragment))
    }
}
