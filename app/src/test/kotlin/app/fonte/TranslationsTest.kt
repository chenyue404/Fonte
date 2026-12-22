package app.fonte

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Simplified Chinese resources match the default ones: every translatable text, and the same format arguments. */
class TranslationsTest {
    private val english = StringsXml.read(StringsXml.defaultFile())
    private val chinese = StringsXml.read(File(StringsXml.defaultFile().parentFile.parentFile, "values-zh-rCN/strings.xml"))

    @Test fun everyTranslatableStringIsTranslated() {
        val expected = english.strings.filterValues { it.translatable }.keys
        assertEquals(expected, chinese.strings.keys)
        assertTrue(chinese.strings.values.all { it.translatable })
        // Nothing left in English by accident: every translation contains a Chinese character, except brand and format-only texts.
        val same = setOf("settings_about_title", "msg_app_error")
        val untranslated = chinese.strings.filterKeys { it !in same }.filterValues { entry -> entry.text.none { it in '\u4e00'..'\u9fff' } }.keys
        assertTrue(untranslated.isEmpty(), "No Chinese text: $untranslated")
    }

    @Test fun everyPluralIsTranslated() {
        assertEquals(english.plurals.keys, chinese.plurals.keys)
        for ((name, items) in english.plurals) {
            val translated = chinese.plurals.getValue(name)
            assertTrue("other" in translated, "No 'other' in $name")
            assertTrue(translated.keys.all { it == "other" || it == "one" }, "Unexpected quantities in $name: ${translated.keys}")
            val formats = items.values.map(::formats).toSet()
            assertEquals(1, formats.size, "Plural items of $name use different formats")
            assertEquals(formats.single(), formats(translated.getValue("other")), "Format of plural $name")
        }
    }

    @Test fun formatArgumentsMatch() {
        for ((name, entry) in chinese.strings) {
            assertEquals(formats(english.strings.getValue(name).text), formats(entry.text), "Format of string $name")
        }
    }

    /** The format specifiers of a text in order, with the literal "%%" left out. */
    private fun formats(text: String): List<String> =
        Regex("""%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z%]""").findAll(text).map { it.value }.filter { it != "%%" }.toList()
}
