package com.wasimaster.wmkeyboard.docshots

import java.io.File

/*
 * What lets a long run of shots be split and picked up again: every runner
 * (HelpShots, HelpScreens, KeyboardShots, SettingsShots) passes its list
 * through [shotsToRun] and marks a shot with [claim] as it starts.
 */

/**
 * The shots this run renders out of [all]. `-Pwmkb.shots.shard=2/8` keeps
 * every eighth one, counting from the third, so eight machines share a list.
 * With `-Pwmkb.shots.resume=true` a shot an earlier run started is left out,
 * finished or not: the one that hung is what a rerun has to step over.
 */
internal fun <T> shotsToRun(all: List<T>, base: (T) -> File): List<T> {
    val shard = System.getProperty("wmkb.shots.shard").orEmpty().split('/').mapNotNull { it.toIntOrNull() }
    val mine = if (shard.size == 2) all.filterIndexed { i, _ -> i % shard[1] == shard[0] } else all
    if (System.getProperty("wmkb.shots.resume") != "true") return mine
    return mine.filterNot { started(base(it)).exists() }
}

/** Marks the shot written to [base] as started. */
internal fun claim(base: File) {
    base.parentFile?.mkdirs()
    started(base).writeText("")
}

private fun started(base: File) = File("${base.path}.started")

/**
 * The filter in system property [name], or null when it is not set: a regex,
 * or `@` and the path of a file naming one id a line.
 */
internal fun shotFilter(name: String): ((String) -> Boolean)? {
    val value = System.getProperty(name)?.takeIf { it.isNotBlank() } ?: return null
    if (value.startsWith("@")) {
        val ids = File(value.drop(1)).readLines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        return { it in ids }
    }
    val regex = value.toRegex()
    return { regex.containsMatchIn(it) }
}
