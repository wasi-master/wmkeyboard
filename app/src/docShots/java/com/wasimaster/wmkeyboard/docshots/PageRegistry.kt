package com.wasimaster.wmkeyboard.docshots

/*
 * The docs pages' own lists, joined. Apart from ShotRegistry.kt on purpose:
 * the help lists read KB_SHOTS as they load ([docs]) and KB_SHOTS reads these,
 * so in one file the two would wait on each other. For the same reason a page
 * list never calls [docs].
 */

/** [KbShot]s of the docs pages. */
internal val PAGE_KB_SHOTS: List<KbShot> = KB_PAGE_TOOLS + KB_PAGE_TYPING + KB_PAGE_REST

/** Settings [Shot]s of the docs pages. */
internal val PAGE_SHOTS: List<Shot> = PAGE_TOOLS + PAGE_TYPING + PAGE_REST
