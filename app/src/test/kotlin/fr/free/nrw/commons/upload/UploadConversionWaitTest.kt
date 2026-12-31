package fr.free.nrw.commons.upload

import fr.free.nrw.commons.upload.conversion.ConversionState
import org.junit.Assert.assertEquals
import org.junit.Test

class UploadConversionWaitTest {
    @Test
    fun theOverallProgressCountsFinishedVideosAsComplete() {
        val states = listOf(ConversionState.Converting(0.5f), ConversionState.Done)

        assertEquals(75, overallPercent(states))
    }

    @Test
    fun theOverallProgressOfOneVideoIsItsOwn() {
        assertEquals(45, overallPercent(listOf(ConversionState.Converting(0.45f))))
    }
}
