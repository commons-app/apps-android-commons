package fr.free.nrw.commons.media

import org.junit.Assert.assertEquals
import org.junit.Test

class IdAndLabelsTest {
    @Test
    fun `returns label in the user's language`() {
        val item = IdAndLabels("Q1", mapOf("en" to "Cat", "hi" to "Billi"))

        assertEquals("Billi", item.getLocalizedLabel("hi"))
    }

    @Test
    fun `falls back to english`() {
        val item = IdAndLabels("Q1", mapOf("fr" to "Chat", "en" to "Cat"))

        assertEquals("Cat", item.getLocalizedLabel("hi"))
    }

    @Test
    fun `falls back to id`() {
        val item = IdAndLabels("Q1", emptyMap())

        assertEquals("Q1", item.getLocalizedLabel("hi"))
    }
}
