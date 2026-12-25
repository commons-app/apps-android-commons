package fr.free.nrw.commons.quiz

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.Mockito.any
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations

class QuizControllerTest {
    @Mock
    private lateinit var quizController: QuizController

    @Mock
    private lateinit var context: Context

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        `when`(context.getString(any(Int::class.java)))
            .thenReturn("")
        quizController = QuizController()
    }

    @Test
    fun testInitialise() {
        quizController.initialize(context)
    }

    @Test
    fun testInitialiseNumbersQuestionsInOrder() {
        quizController.initialize(context)
        val quiz = quizController.getQuiz()
        assertEquals(listOf(1, 2, 3, 4, 5), quiz.map { it.questionNumber })
        assertEquals(listOf(false, true, false, false, true), quiz.map { it.isAnswer })
    }

    @Test
    fun testGetQuiz() {
        assertNotNull(quizController.getQuiz())
    }
}
