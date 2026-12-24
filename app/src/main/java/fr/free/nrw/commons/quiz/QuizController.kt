package fr.free.nrw.commons.quiz

import android.content.Context
import androidx.annotation.StringRes
import fr.free.nrw.commons.R
import java.util.ArrayList

/**
 * Controls the quiz in the Activity
 */
class QuizController {
    private val quiz: ArrayList<QuizQuestion> = ArrayList()

    companion object {
        const val URL_FOR_SELFIE = "https://i.imgur.com/0fMYcpM.jpg"
        const val URL_FOR_TAJ_MAHAL = "https://upload.wikimedia.org/wikipedia/commons/1/15/Taj_Mahal-03.jpg"
        const val URL_FOR_BLURRY_IMAGE = "https://i.imgur.com/Kepb5jR.jpg"

        // Keep URL intact and searchable.
        @Suppress("MaxLineLength", "ktlint:standard:max-line-length")
        const val URL_FOR_SCREENSHOT = "https://upload.wikimedia.org/wikipedia/commons/thumb/8/8b/Social_media_app_mockup_screenshot.svg/500px-Social_media_app_mockup_screenshot.svg.png"

        // Keep URL intact and searchable.
        @Suppress("MaxLineLength", "ktlint:standard:max-line-length")
        const val URL_FOR_EVENT = "https://upload.wikimedia.org/wikipedia/commons/5/51/HouseBuildingInNorthernVietnam.jpg"
    }

    fun initialize(context: Context) {
        listOf(
            QuizEntry(R.string.quiz_question_string, URL_FOR_SELFIE, false, R.string.selfie_answer),
            QuizEntry(R.string.quiz_question_string, URL_FOR_TAJ_MAHAL, true, R.string.taj_mahal_answer),
            QuizEntry(R.string.quiz_question_string, URL_FOR_BLURRY_IMAGE, false, R.string.blurry_image_answer),
            QuizEntry(R.string.quiz_screenshot_question, URL_FOR_SCREENSHOT, false, R.string.screenshot_answer),
            QuizEntry(R.string.quiz_question_string, URL_FOR_EVENT, true, R.string.construction_event_answer),
        ).forEachIndexed { index, entry ->
            quiz.add(
                QuizQuestion(
                    index + 1,
                    context.getString(entry.questionRes),
                    entry.url,
                    entry.isAnswer,
                    context.getString(entry.answerRes),
                ),
            )
        }
    }

    fun getQuiz(): ArrayList<QuizQuestion> = quiz
}

/**
 * One quiz question before its strings are resolved. Questions are numbered by their position in the list.
 */
private class QuizEntry(
    @StringRes val questionRes: Int,
    val url: String,
    val isAnswer: Boolean,
    @StringRes val answerRes: Int,
)
