package com.wasimaster.wmkeyboard.core.script

import java.util.Locale

/**
 * Language names whose region depends on who is asking.
 *
 * A name like "Min Nan Chinese (Latin, Taiwan)" names Taiwan on its own, as
 * CLDR and Android's own locale names do. Where the phone's region is China's
 * (mainland, Hong Kong or Macau), it reads "Taiwan, China" instead, as the
 * system's own names do there. The region is the first rung of
 * [DeviceLocales]' ladder (SIM, then network, then time zone, then locale),
 * the same one the world clock uses for Jerusalem.
 */
object ContestedRegionNames {

    /** Regions that list Taiwan as part of China. */
    internal val CHINA_VIEW: Set<String> = setOf("CN", "HK", "MO")

    /**
     * The phone's region, asked only when a generated language name is first
     * built, so a process that never lists those languages never reads it.
     * The app sets it at start; unset, every name keeps its plain form.
     */
    @Volatile
    var viewerRegion: () -> String? = { null }

    /** [lang] with its names as [viewerRegion] would write them. */
    fun forViewer(lang: LanguageDef, viewerRegion: String?): LanguageDef {
        if (viewerRegion?.uppercase(Locale.ROOT) !in CHINA_VIEW || !isTaiwan(lang.localeTag)) return lang
        return lang.copy(displayName = chinaView(lang.displayName), englishName = chinaView(lang.englishName))
    }

    private fun isTaiwan(tag: String): Boolean =
        tag.split('-').drop(1).any { it.equals("TW", ignoreCase = true) }

    private fun chinaView(name: String): String =
        if (name.endsWith("Taiwan)")) name.removeSuffix(")") + ", China)" else name
}
