package com.wasimaster.wmkeyboard.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * A string that takes format arguments goes through `String.format`, which
 * reads every `%` as the start of a format code. A literal percent sign has to
 * be written `%%` there: `56% of` reads as the code `% o`, and `25% in` as the
 * invalid `% i`, which throws when the string is drawn. That crashed the
 * Bengali and Hindi language page (11da0fc08), and lint has no check that
 * would have caught it, so this one reads every module's strings in every
 * language.
 */
class StringFormatSafetyTest {

    @Test
    fun `no formatted string has a bare percent sign`() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "settings.gradle.kts").isFile }
        val files = root.walk()
            .onEnter { it.name != "build" && it.name != "node_modules" && !it.name.startsWith(".") }
            .filter { it.isFile && it.name.startsWith("strings") && it.extension == "xml" }
            .filter { it.parentFile.name.startsWith("values") && it.path.contains("/src/main/res/") }
            .toList()
        val offenders = files.flatMap { file ->
            ENTRY.findAll(file.readText()).mapNotNull { match ->
                val attributes = match.groupValues[1].ifEmpty { match.groupValues[3] }
                val text = match.groupValues[2].ifEmpty { match.groupValues[4] }
                val formatted = "formatted=\"false\"" !in attributes && FORMAT_ARGUMENT.containsMatchIn(text)
                if (formatted && '%' in VALID_CODE.replace(text, "")) {
                    val name = NAME.find(attributes)?.groupValues?.get(1) ?: "<plurals item>"
                    "${file.relativeTo(root)}: $name"
                } else {
                    null
                }
            }.toList()
        }
        assertEquals("write a literal percent sign as %% in these", emptyList<String>(), offenders)
    }

    /**
     * A sentence that takes an argument says its numbers some other way than
     * "160%%". Play translates strings of its own accord after an upload, and
     * writes that as "160%": on 0.6.8 it threw on the page of every language,
     * for a German, French, Russian or Arabic interface. Short values such as
     * `%1$d%%` come back whole.
     */
    @Test
    fun `no English sentence with an argument has a number in per cent`() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "settings.gradle.kts").isFile }
        val offenders = root.walk()
            .onEnter { it.name != "build" && it.name != "node_modules" && !it.name.startsWith(".") }
            .filter { it.isFile && it.name.startsWith("strings") && it.extension == "xml" }
            .filter { it.parentFile.name == "values" && it.path.contains("/src/main/res/") }
            .flatMap { file ->
                ENTRY.findAll(file.readText()).filter { match ->
                    val text = match.groupValues[2].ifEmpty { match.groupValues[4] }
                    FORMAT_ARGUMENT.containsMatchIn(text) && WRITTEN_PERCENT.containsMatchIn(text)
                }.map { "${file.name}: ${NAME.find(it.groupValues[1])?.groupValues?.get(1) ?: "<plurals item>"}" }
            }.toList()
        assertEquals("say the number without a per cent sign in these", emptyList<String>(), offenders)
    }

    /**
     * Code reads its format strings through the guarded functions in
     * `core.util` and `core.ui`. Play writes translations of its own after an
     * upload, which none of the checks above see, and the plain functions end
     * the app on a broken one.
     */
    @Test
    fun `format strings are read through the guarded functions`() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "settings.gradle.kts").isFile }
        val offenders = listOf("app", "core", "feature").flatMap { top ->
            File(root, top).walk()
                .onEnter { it.name != "build" && it.name != "test" && it.name != "androidTest" && it.name != "assets" }
                .filter { it.isFile && it.extension == "kt" && it.name !in GUARDS }
                .filter { file -> UNGUARDED.containsMatchIn(file.readText()) }
                .map { it.relativeTo(root).path }
                .toList()
        }
        assertEquals(
            "use safeString, safeQuantityString or core.ui.stringResource in these",
            emptyList<String>(),
            offenders,
        )
    }

    private companion object {
        /** Where the guarded functions live. */
        val GUARDS = setOf("SafeStrings.kt", "StringResources.kt")

        /** Compose's own `stringResource`, or a `getString` with values for its placeholders. */
        val UNGUARDED = Regex(
            """androidx\.compose\.ui\.res\.(?:stringResource|pluralStringResource)\b|""" +
                """\bgetString\(\s*R\.string\.\w+\s*,(?!\s*\))|^(?!\s*(?://|\*)).*\bgetQuantityString\(""",
            RegexOption.MULTILINE,
        )

        /** A number written out, `160%%`, as against `%1$d%%`. */
        val WRITTEN_PERCENT = Regex("""\d%%""")

        val ENTRY = Regex("""<string\b([^>]*)>(.*?)</string>|<item\b([^>]*)>(.*?)</item>""", RegexOption.DOT_MATCHES_ALL)
        val NAME = Regex("""name="([^"]+)"""")

        /** What makes Android format the string at all. */
        val FORMAT_ARGUMENT = Regex("""%(\d+\$)?[-#+0,(]*\d*[sd]""")

        /**
         * The codes this project writes, and `%%`. A space flag is left out on
         * purpose: in prose `% ` is always a percent sign followed by a word.
         */
        val VALID_CODE = Regex("""%(?:\d+\$)?[-#+0,(]*\d*(?:\.\d+)?[sdfxXc]|%%""")
    }
}
