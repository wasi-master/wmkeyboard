package com.wasimaster.wmkeyboard.app

/** The English word [phoneSpelling] gives in each language's own letters. */
internal const val SPELLING_EXAMPLE_WORD = "phone"

/**
 * "phone" as the known spellings of each language write it, for the line under
 * "Use known spellings" on that language's page. A word that is on every list,
 * and that no typing rule spells right letter by letter. Bengali is not here:
 * its page has a line of its own, with a romanized word on it too.
 *
 * Copied from `assets/dictionaries/en_<language>.tsv`, which SpellingExampleTest
 * holds it to; the lists are too long to read for one line of text.
 */
internal fun phoneSpelling(langId: String): String? = PHONE_SPELLINGS[langId]

private val PHONE_SPELLINGS: Map<String, String> = mapOf(
    "ar" to "تليفون",
    "as" to "ফোন",
    "fa" to "تلفن",
    "gu" to "ફોન",
    "hi" to "फ़ोन",
    "kn" to "ಫೋನ್",
    "ml" to "ഫോൺ",
    "mr" to "फोन",
    "ne" to "फोन",
    "or" to "ଫୋନ",
    "pa" to "ਫ਼ੋਨ",
    "ta" to "போன்",
    "te" to "ఫోన్",
    "ur" to "فون",
)
