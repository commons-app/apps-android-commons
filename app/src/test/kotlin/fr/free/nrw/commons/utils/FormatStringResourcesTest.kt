package fr.free.nrw.commons.utils

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.DuplicateFormatFlagsException
import java.util.FormatFlagsConversionMismatchException
import java.util.IllegalFormatFlagsException
import java.util.IllegalFormatPrecisionException
import java.util.UnknownFormatConversionException
import java.util.UnknownFormatFlagsException

/**
 * Build-time guard for #7003: a broken translatewiki placeholder must fail tests
 * instead of crashing users at runtime.
 */
@RunWith(RobolectricTestRunner::class)
class FormatStringResourcesTest {
    @Test
    fun `translated format strings are parseable by Formatter`() {
        val resDir = File("src/main/res")
        assertTrue("Missing ${resDir.absolutePath}", resDir.isDirectory)

        val failures =
            resDir
                .listFiles { file -> file.isDirectory && file.name.startsWith("values") }
                .orEmpty()
                .sortedBy { it.name }
                .flatMap { valuesDir -> checkValuesDirectory(valuesDir) }

        assertTrue(
            "Unparseable format placeholders:\n${failures.joinToString("\n")}",
            failures.isEmpty(),
        )
    }

    private fun checkValuesDirectory(valuesDir: File): List<String> {
        val stringsFile = File(valuesDir, "strings.xml")
        if (!stringsFile.isFile) {
            return emptyList()
        }
        return readEntriesWithPercent(stringsFile.readText()).mapNotNull { entry ->
            try {
                String.format(entry.text, *SAMPLE_ARGS)
                null
            } catch (error: Exception) {
                if (error.isUnparseablePlaceholder()) {
                    "${valuesDir.name}/${entry.name}: " +
                        "${error.javaClass.simpleName}: ${error.message}"
                } else {
                    null
                }
            }
        }
    }

    private data class Entry(
        val name: String,
        val text: String,
    )

    private fun readEntriesWithPercent(xml: String): List<Entry> = readPluralEntries(xml) + readStringEntries(xml)

    private fun readPluralEntries(xml: String): List<Entry> {
        val plurals =
            Regex(
                """<plurals\b([^>]*)>(.*?)</plurals>""",
                setOf(RegexOption.DOT_MATCHES_ALL),
            )
        val item =
            Regex(
                """<item\b([^>]*)>(.*?)</item>""",
                setOf(RegexOption.DOT_MATCHES_ALL),
            )
        val nameAttr = Regex("""name="([^"]+)"""")
        val quantityAttr = Regex("""quantity="([^"]+)"""")
        val entries = mutableListOf<Entry>()
        for (match in plurals.findAll(xml)) {
            val pluralName = nameAttr.find(match.groupValues[1])?.groupValues?.get(1) ?: "?"
            for (itemMatch in item.findAll(match.groupValues[2])) {
                val quantity = quantityAttr.find(itemMatch.groupValues[1])?.groupValues?.get(1) ?: "?"
                val text = decodeXmlEntities(itemMatch.groupValues[2])
                if (text.contains('%')) {
                    entries += Entry("$pluralName/$quantity", text)
                }
            }
        }
        return entries
    }

    private fun readStringEntries(xml: String): List<Entry> {
        val strings =
            Regex(
                """<string\b([^>]*)>(.*?)</string>""",
                setOf(RegexOption.DOT_MATCHES_ALL),
            )
        val nameAttr = Regex("""name="([^"]+)"""")
        return strings
            .findAll(xml)
            .mapNotNull { match ->
                val name = nameAttr.find(match.groupValues[1])?.groupValues?.get(1) ?: "?"
                val text = decodeXmlEntities(match.groupValues[2])
                if (text.contains('%')) Entry(name, text) else null
            }.toList()
    }

    private fun decodeXmlEntities(text: String): String =
        text
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .replace("\\'", "'")
            .replace("\\\"", "\"")
            .replace("\\n", "\n")

    private fun Exception.isUnparseablePlaceholder(): Boolean =
        this is UnknownFormatConversionException ||
            this is IllegalFormatFlagsException ||
            this is FormatFlagsConversionMismatchException ||
            this is IllegalFormatPrecisionException ||
            this is DuplicateFormatFlagsException ||
            this is UnknownFormatFlagsException

    companion object {
        private val SAMPLE_ARGS: Array<Any> = arrayOf("a", "b", "c", 1, 2, 3, 4, 5)
    }
}
