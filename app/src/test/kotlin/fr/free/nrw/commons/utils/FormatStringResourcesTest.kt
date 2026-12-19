package fr.free.nrw.commons.utils

import org.junit.Assert.assertTrue
import org.junit.Test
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
 *
 * Only translations of English keys that are real format strings are checked, so a
 * literal "%" in a plain string does not fail CI. Translator docs in values-qq are skipped.
 */
class FormatStringResourcesTest {
    @Test
    fun `translated format strings are parseable by Formatter`() {
        val resDir = File("src/main/res")
        assertTrue("Missing ${resDir.absolutePath}", resDir.isDirectory)

        val englishFile = File(resDir, "values/strings.xml")
        assertTrue("Missing ${englishFile.absolutePath}", englishFile.isFile)
        val formatKeys = readFormatKeys(englishFile.readText())
        assertTrue("Expected format keys in values/strings.xml", formatKeys.isNotEmpty())

        val failures =
            resDir
                .listFiles { file ->
                    file.isDirectory &&
                        file.name.startsWith("values") &&
                        file.name != "values-qq"
                }.orEmpty()
                .sortedBy { it.name }
                .flatMap { valuesDir -> checkValuesDirectory(valuesDir, formatKeys) }

        assertTrue(
            "Unparseable format placeholders:\n${failures.joinToString("\n")}",
            failures.isEmpty(),
        )
    }

    private fun checkValuesDirectory(
        valuesDir: File,
        formatKeys: Set<String>,
    ): List<String> {
        val stringsFile = File(valuesDir, "strings.xml")
        if (!stringsFile.isFile) {
            return emptyList()
        }
        return readResourceEntries(stringsFile.readText())
            .filter { entry -> formatKeys.contains(entry.baseName) }
            .mapNotNull { entry -> failureFor(valuesDir.name, entry) }
    }

    private fun failureFor(
        valuesDirName: String,
        entry: ResourceEntry,
    ): String? =
        try {
            String.format(entry.text, *SAMPLE_ARGS)
            null
        } catch (error: Exception) {
            if (error.isUnparseablePlaceholder()) {
                "$valuesDirName/${entry.name}: " +
                    "${error.javaClass.simpleName}: ${error.message}"
            } else {
                null
            }
        }

    private fun readFormatKeys(xml: String): Set<String> =
        readResourceEntries(xml)
            .filterNot { it.isFormattedFalse }
            .filter { looksLikeFormatString(it.text) }
            .map { it.baseName }
            .toSet()

    private data class ResourceEntry(
        val name: String,
        val text: String,
        val isFormattedFalse: Boolean,
    ) {
        val baseName: String get() = name.substringBefore('/')
    }

    private fun readResourceEntries(xml: String): List<ResourceEntry> = readPluralEntries(xml) + readStringEntries(xml)

    private fun readPluralEntries(xml: String): List<ResourceEntry> {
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
        val entries = mutableListOf<ResourceEntry>()
        for (match in plurals.findAll(xml)) {
            val attrs = match.groupValues[1]
            val pluralName = nameAttr.find(attrs)?.groupValues?.get(1) ?: "?"
            val formattedFalse = attrs.contains("""formatted="false"""")
            for (itemMatch in item.findAll(match.groupValues[2])) {
                val quantity = quantityAttr.find(itemMatch.groupValues[1])?.groupValues?.get(1) ?: "?"
                entries +=
                    ResourceEntry(
                        name = "$pluralName/$quantity",
                        text = decodeXmlEntities(itemMatch.groupValues[2]),
                        isFormattedFalse = formattedFalse,
                    )
            }
        }
        return entries
    }

    private fun readStringEntries(xml: String): List<ResourceEntry> {
        val strings =
            Regex(
                """<string\b([^>]*)>(.*?)</string>""",
                setOf(RegexOption.DOT_MATCHES_ALL),
            )
        val nameAttr = Regex("""name="([^"]+)"""")
        return strings
            .findAll(xml)
            .map { match ->
                val attrs = match.groupValues[1]
                ResourceEntry(
                    name = nameAttr.find(attrs)?.groupValues?.get(1) ?: "?",
                    text = decodeXmlEntities(match.groupValues[2]),
                    isFormattedFalse = attrs.contains("""formatted="false""""),
                )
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

    private fun looksLikeFormatString(text: String): Boolean {
        val withoutEscapedPercents = text.replace("%%", "")
        return FORMAT_SPECIFIER.containsMatchIn(withoutEscapedPercents)
    }

    private fun Exception.isUnparseablePlaceholder(): Boolean =
        this is UnknownFormatConversionException ||
            this is IllegalFormatFlagsException ||
            this is FormatFlagsConversionMismatchException ||
            this is IllegalFormatPrecisionException ||
            this is DuplicateFormatFlagsException ||
            this is UnknownFormatFlagsException

    companion object {
        private val SAMPLE_ARGS: Array<Any> = arrayOf("a", "b", "c", 1, 2, 3, 4, 5)
        private val FORMAT_SPECIFIER =
            Regex("""%(?:\d+\$)?(?:[-#+ 0,(]*\d*(?:\.\d+)?)?[a-zA-Z]""")
    }
}
