package fr.free.nrw.commons.wikidata.model.page

import android.os.Parcel
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class PagePropertiesTest {
    // Values in the order the parcel constructor reads them.
    private val defaults: List<Parcel.() -> Unit> =
        listOf(
            { writeInt(1) }, // pageId
            { writeInt(Namespace.FILE.code()) },
            { writeLong(2) }, // revisionId
            { writeLong(3) }, // lastModified
            { writeString("File:Example.jpg") }, // displayTitleText
            { writeString(null) }, // editProtectionStatus
            { writeInt(4) }, // languageCount
            { writeInt(0) }, // isMainPage
            { writeInt(0) }, // isDisambiguationPage
            { writeString("upload.example.org/a.jpg") }, // leadImageUrl
            { writeString("a.jpg") }, // leadImageName
            { writeString(null) }, // titlePronunciationUrl
            { writeString(null) }, // geo
            { writeString("Q1") }, // wikiBaseItem
            { writeString("central") }, // descriptionSource
            { writeInt(1) }, // canEdit
        )

    // One different value per field, same order as above.
    private val changed: List<Parcel.() -> Unit> =
        listOf(
            { writeInt(9) },
            { writeInt(Namespace.CATEGORY.code()) },
            { writeLong(9) },
            { writeLong(9) },
            { writeString("File:Other.jpg") },
            { writeString("sysop") },
            { writeInt(9) },
            { writeInt(1) },
            { writeInt(1) },
            { writeString("upload.example.org/b.jpg") },
            { writeString("b.jpg") },
            { writeString("upload.example.org/a.ogg") },
            { writeString("{\"latitude\":1.0,\"longitude\":2.0}") },
            { writeString("Q2") },
            { writeString("local") },
            { writeInt(0) },
        )

    private val descriptionSourceIndex = 14

    private fun properties(changedIndex: Int = -1): PageProperties {
        val parcel = Parcel.obtain()
        defaults.forEachIndexed { i, write ->
            (if (i == changedIndex) changed[i] else write).invoke(parcel)
        }
        parcel.setDataPosition(0)
        val properties = PageProperties.CREATOR.createFromParcel(parcel)
        parcel.recycle()
        return properties
    }

    @Test
    fun sameValuesAreEqualAndHaveTheSameHashCode() {
        val first = properties()
        val second = properties()

        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
    }

    @Test
    fun anyComparedFieldThatDiffersMakesThemNotEqual() {
        val base = properties()

        for (i in defaults.indices) {
            if (i == descriptionSourceIndex) continue
            assertNotEquals("field $i", base, properties(i))
            assertNotEquals("field $i", properties(i), base)
        }
    }

    @Test
    fun descriptionSourceIsNotCompared() {
        assertEquals(properties(), properties(descriptionSourceIndex))
    }

    @Test
    fun notEqualToNullOrAnotherType() {
        val base = properties()

        assertNotEquals(base, null)
        assertNotEquals(base, "File:Example.jpg")
    }
}
