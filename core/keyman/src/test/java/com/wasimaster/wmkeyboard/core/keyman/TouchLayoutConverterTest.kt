package com.wasimaster.wmkeyboard.core.keyman

import com.wasimaster.wmkeyboard.core.layout.FlickDirection
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.LayoutFile
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.layout.LayoutSeverity
import com.wasimaster.wmkeyboard.core.layout.canBeEnabled
import com.wasimaster.wmkeyboard.core.layout.flickKey
import com.wasimaster.wmkeyboard.core.layout.labelOf
import com.wasimaster.wmkeyboard.core.layout.multitapKey
import com.wasimaster.wmkeyboard.core.layout.repair
import com.wasimaster.wmkeyboard.core.layout.validateLayout
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Converts real Keyman touch layouts and holds the result to the same standard
 * every shipped asset layout is held to.
 *
 * The invariants here are the ones `AssetLayoutsTest` enforces on the committed
 * grids — parses, needs no repair, can be turned on — checked at the point of
 * conversion rather than after the fact, so a pipeline run cannot produce a file
 * that only fails once it is in the repository.
 */
class TouchLayoutConverterTest {

    private fun fixture(id: String): KeymanTouchLayout {
        val text = checkNotNull(
            javaClass.classLoader?.getResourceAsStream("touch/$id.keyman-touch-layout"),
        ) { "missing fixture touch/$id.keyman-touch-layout" }.use { it.readBytes().decodeToString() }
        return when (val r = KeymanTouchLayoutReader.parse(text)) {
            is KeymanResult.Success -> r.value
            is KeymanResult.Failure -> error("$id did not parse: ${r.fault}")
        }
    }

    private fun convert(id: String): ConvertedKeymanLayout =
        when (val r = TouchLayoutConverter.convert(fixture(id), id, id)) {
            is KeymanResult.Success -> r.value
            is KeymanResult.Failure -> error("$id did not convert: ${r.fault}")
        }

    @Test
    fun `every fixture converts`() {
        for (id in FIXTURES) {
            val spec = convert(id).layout
            assertTrue("$id produced no layers", spec.layers.isNotEmpty())
            assertTrue(
                "$id has no letters layer",
                LayoutLayer.LETTERS.key in spec.layers,
            )
        }
    }

    /**
     * The invariant `AssetLayoutsTest` enforces on everything committed: a
     * converted layout must already be repaired, so the pipeline cannot emit a
     * file that the loader silently rewrites on first read.
     */
    @Test
    fun `every conversion is already repaired`() {
        for (id in FIXTURES) {
            val spec = convert(id).layout
            val repaired = spec.repair()
            assertTrue(
                "$id needed repair: " + repaired.repairNotes.joinToString {
                    "res=${it.stringRes}/plural=${it.pluralsRes} args=${it.args}"
                },
                repaired.repairNotes.isEmpty(),
            )
            assertEquals("$id changed under repair", spec, repaired.spec)
        }
    }

    @Test
    fun `every conversion can be turned on`() {
        for (id in FIXTURES) {
            val spec = convert(id).layout.copy(langId = "en")
            assertTrue(
                "$id cannot be enabled: " + validateLayout(spec)
                    .filter { it.severity == LayoutSeverity.BLOCKING }
                    .joinToString { "${it.layer}: res=${it.text.stringRes} args=${it.text.args}" },
                spec.canBeEnabled(),
            )
        }
    }

    @Test
    fun `every conversion survives the layout file format`() {
        for (id in FIXTURES) {
            val spec = convert(id).layout.copy(langId = "en")
            val decoded = LayoutFile.decode(LayoutFile.encode(spec, 1, "test"))?.layout
            assertTrue("$id did not round-trip through LayoutFile", decoded != null)
            assertEquals("$id lost layers in the round trip", spec.layers.keys, decoded!!.layers.keys)
        }
    }

    /**
     * Every `nextLayer` must name a layer that exists. A dangling one strands
     * the user on a grid they cannot type on and cannot leave, which is the
     * exact failure the repair pass's way-back rules exist to prevent.
     */
    @Test
    fun `every next layer names a layer that exists`() {
        for (id in FIXTURES) {
            val spec = convert(id).layout
            // Our own layers always exist: a missing one draws the built-in grid.
            val known = spec.layers.keys + LayoutLayer.entries.map { it.key }
            for ((name, layer) in spec.layers) {
                for (row in layer.rows) {
                    for (key in row) {
                        val keyman = key.action as? KeyAction.KeymanKey ?: continue
                        val targets = listOfNotNull(keyman.nextLayer) +
                            keyman.longPress.mapNotNull { it.nextLayer } +
                            keyman.flick.values.mapNotNull { it.nextLayer }
                        for (target in targets) {
                            assertTrue(
                                "$id layer '$name' key '${key.label}' points at missing layer '$target'",
                                target in known,
                            )
                        }
                    }
                }
            }
        }
    }

    /** No key may be wider than the grid, or a row silently overflows. */
    @Test
    fun `key widths stay inside the grid`() {
        for (id in FIXTURES) {
            val spec = convert(id).layout
            for ((name, layer) in spec.layers) {
                for ((r, row) in layer.rows.withIndex()) {
                    val total = row.sumOf { it.width.toDouble() }
                    assertTrue(
                        "$id layer '$name' row $r sums to $total",
                        total > 0.0 && total < 40.0,
                    )
                }
            }
        }
    }

    private fun ConvertedKeymanLayout.keys(layer: String): List<com.wasimaster.wmkeyboard.core.layout.Key> =
        layout.layers.getValue(layer).rows.flatten()

    /**
     * Keyman's shift layer is its own set of keys. Khmer Angkor's puts `K_M`
     * pressed with shift where the letters page has `ើ`, and `K_B` where it has
     * `វ` — so it is kept whole, each key as Keyman knows it, rather than being
     * read as the letters page with shift held.
     */
    @Test
    fun `the shift layer is kept whole, each key as keyman knows it`() {
        val converted = convert("khmer_angkor")
        val shift = converted.keys(KeymanLayers.SHIFT)
        val am = shift.single { it.label == "ំ" }.action as KeyAction.KeymanKey
        assertEquals(77, am.vkey)
        assertEquals(KmxFormat.K_SHIFTFLAG, am.modifiers)
        // `៊` is K_SLASH with `layer: default` on the shift page: no shift.
        val triisap = shift.single { it.label == "៊" }.action as KeyAction.KeymanKey
        assertEquals(191, triisap.vkey)
        assertEquals(0, triisap.modifiers)
        // A U_ key keeps its name and types its code point with no rules.
        val repeat = shift.single { it.label == "ៗ" }
        assertEquals("U_17D7", (repeat.action as KeyAction.KeymanKey).id)
        // The letters page's shift key is ours, and so is the shift page's.
        assertTrue(converted.keys(LayoutLayer.LETTERS.key).any { it.action == KeyAction.Shift })
        assertTrue(shift.any { it.action == KeyAction.Shift })
    }

    /** A key's `layer` attribute, else its layer's name, is what the rules see as held. */
    @Test
    fun `keys on a right alt layer are pressed with right alt`() {
        val converted = convert("lao_2008_basic")
        val keys = converted.keys(KeymanLayers.PREFIX + "rightalt")
            .mapNotNull { it.action as? KeyAction.KeymanKey }
            .filter { !it.isLayerSwitch }
        assertTrue("no keys on Lao's rightalt layer", keys.isNotEmpty())
        assertTrue(keys.all { it.modifiers and KmxFormat.RALTFLAG != 0 })
    }

    /** A flick or long press is a key of its own in Keyman, and reaches the rules as one. */
    @Test
    fun `gesture keys keep their keyman identity`() {
        val letters = convert("khmer_angkor").keys(LayoutLayer.LETTERS.key)
        val q = letters.single { it.label == "ឆ" }
        val qFlick = (q.action as KeyAction.KeymanKey).flick.values.single()
        assertEquals("T_17D2_1786", qFlick.id)
        assertEquals(null, qFlick.text)
        assertEquals("្ឆ", q.flick.values.single())
        val w = letters.single { it.label == "ឹ" }
        val wFlick = (w.action as KeyAction.KeymanKey).flick.values.single()
        assertEquals(87, wFlick.vkey)
        assertEquals(KmxFormat.K_SHIFTFLAG, wFlick.modifiers)
    }

    /** Long-press entries and their keys stay parallel, which is how a pick finds its key. */
    @Test
    fun `long press keys line up with their labels`() {
        for (id in FIXTURES) {
            for ((_, layer) in convert(id).layout.layers) {
                for (key in layer.rows.flatten()) {
                    val keyman = key.action as? KeyAction.KeymanKey ?: continue
                    assertEquals("$id '${key.label}'", key.longPress.size, keyman.longPress.size)
                    assertEquals("$id '${key.label}'", key.flick.keys, keyman.flick.keys)
                }
            }
        }
    }

    /** Keyman layer ids that are also names of ours must not land on ours. */
    @Test
    fun `keyman layer names are kept apart from ours`() {
        assertEquals("letters", KeymanLayers.specKey("default"))
        assertEquals("symbols", KeymanLayers.specKey("numeric"))
        assertEquals("symbols2", KeymanLayers.specKey("symbol"))
        assertEquals("k:symbols", KeymanLayers.specKey("symbols"))
        assertEquals("k:number", KeymanLayers.specKey("number"))
        for (id in listOf("default", "numeric", "symbol", "symbols", "rightalt-shift")) {
            assertEquals(id, KeymanLayers.keymanId(KeymanLayers.specKey(id)))
        }
    }

    /** Layer names are read the way KeymanWeb reads them: by what they contain. */
    @Test
    fun `layer names become modifiers the way keymanweb reads them`() {
        assertEquals(0, KeymanLayers.modifiers("default"))
        assertEquals(0, KeymanLayers.modifiers("numeric"))
        assertEquals(KmxFormat.K_SHIFTFLAG, KeymanLayers.modifiers("shift"))
        assertEquals(KmxFormat.RALTFLAG or KmxFormat.K_SHIFTFLAG, KeymanLayers.modifiers("rightalt-shift"))
        assertEquals(KmxFormat.LCTRLFLAG, KeymanLayers.modifiers("leftctrl"))
        assertEquals(KmxFormat.K_CTRLFLAG or KmxFormat.K_ALTFLAG, KeymanLayers.modifiers("ctrlalt"))
        assertEquals(KmxFormat.CAPITALFLAG, KeymanLayers.modifiers("caps"))
    }

    /**
     * The gestures we cannot express are counted, not silently discarded. A
     * cycle on a layer switch is one: these returned before the cycle was
     * looked at, and went uncounted.
     */
    @Test
    fun `dropped gestures are reported`() {
        // Six `*123*`/`*Currency*`/`*Symbol*` keys that cycle through pages.
        assertEquals(6, convert("sil_euro_latin").report.droppedMultitaps)
        // Two `K_NUMLOCK` keys that cycle to the western digits.
        assertEquals(2, convert("khmer_angkor").report.droppedMultitaps)
    }

    /**
     * A cycle on a key that types is kept: its caps on the key, and a Keyman
     * key for each step on the action, so each later tap reaches the rules as
     * the key it is — `U_1255` here, which types ቕ with no rules loaded.
     */
    @Test
    fun `multitap steps keep their keyman identity`() {
        val converted = convert("geezword_tigrinya")
        assertEquals(0, converted.report.droppedMultitaps)
        val q = converted.keys(LayoutLayer.LETTERS.key).single { it.label == "ቅ." }
        val keyman = q.action as KeyAction.KeymanKey
        assertEquals(listOf("ቕ"), q.multitap)
        val step = keyman.multitap.single()
        assertEquals("U_1255", step.id)
        assertEquals(0, step.vkey)
        // The cap is the step's own character, so it needs no fallback of its own.
        assertEquals(null, step.text)

        val pressed = q.multitapKey(1)
        assertEquals("ቕ", pressed.label)
        assertEquals(step.toAction(), pressed.action)
        assertTrue(pressed.multitap.isEmpty())
        assertEquals(q, q.multitapKey(0))
    }

    /** Multitap caps and their keys stay parallel, which is how a step finds its key. */
    @Test
    fun `multitap keys line up with their labels`() {
        var kept = 0
        for (id in FIXTURES) {
            for ((_, layer) in convert(id).layout.layers) {
                for (key in layer.rows.flatten()) {
                    val keyman = key.action as? KeyAction.KeymanKey
                    assertEquals("$id '${key.label}'", key.multitap.size, keyman?.multitap?.size ?: 0)
                    kept += key.multitap.size
                }
            }
        }
        assertTrue("no fixture kept a multitap", kept > 0)
    }

    // ---- hand-written layouts, in the published touch-layout format ----

    /**
     * A phone layout whose letters page is [keys] plus backspace and enter,
     * with [platform] spliced into the platform object (`"defaultHint":"none",`)
     * and [layers] appended after the letters page.
     */
    private fun layout(keys: String, platform: String = "", layers: String = ""): ConvertedKeymanLayout {
        val text = "{\"phone\":{$platform\"layer\":[{\"id\":\"default\",\"row\":[{\"id\":1,\"key\":[" +
            "$keys,{\"id\":\"K_BKSP\",\"text\":\"*BkSp*\",\"sp\":1},{\"id\":\"K_ENTER\",\"text\":\"*Enter*\",\"sp\":1}" +
            "]}]}$layers]}}"
        val doc = when (val r = KeymanTouchLayoutReader.parse(text)) {
            is KeymanResult.Success -> r.value
            is KeymanResult.Failure -> error("did not parse: ${r.fault}")
        }
        return when (val r = TouchLayoutConverter.convert(doc, "t", "t")) {
            is KeymanResult.Success -> r.value
            is KeymanResult.Failure -> error("did not convert: ${r.fault}")
        }
    }

    private fun ConvertedKeymanLayout.letters() = keys(LayoutLayer.LETTERS.key)

    /** A one-key page, for a layer switch to land on. */
    private fun page(id: String, key: String = "{\"id\":\"U_0031\",\"text\":\"1\"}") =
        ",{\"id\":\"$id\",\"row\":[{\"id\":1,\"key\":[$key]}]}"

    /**
     * A space bar's long press is a key of its own. Khmer keyboards type a
     * zero-width space on the tap and a real one on the hold; the frame path
     * returned before the hold was read, so the real space was gone.
     */
    @Test
    fun `a space bar keeps its long press as keys`() {
        val space = layout(
            "{\"id\":\"K_Q\",\"text\":\"q\"},{\"id\":\"K_SPACE\",\"text\":\"\u200b\",\"sk\":[{\"id\":\"U_0020\",\"text\":\" \"}]}",
        ).letters().single { it.action == KeyAction.Space }
        val alternate = space.actionAlternates.single()
        assertEquals(" ", alternate.label)
        assertEquals("U_0020", (alternate.action as KeyAction.KeymanKey).id)
    }

    /** Flicks on frame keys come across as action arms pressing their Keyman keys (#549). */
    @Test
    fun `flicks on enter and backspace become action arms`() {
        val letters = layout(
            "{\"id\":\"K_Q\",\"text\":\"q\"},{\"id\":\"K_SPACE\",\"text\":\"\"}," +
                "{\"id\":\"K_ENTER\",\"text\":\"*Enter*\",\"sp\":1,\"flick\":{\"n\":{\"id\":\"U_003F\",\"text\":\"?\"}}}," +
                "{\"id\":\"K_BKSP\",\"text\":\"*BkSp*\",\"sp\":1,\"sk\":[{\"id\":\"U_0021\",\"text\":\"!\"}]," +
                "\"flick\":{\"w\":{\"id\":\"T_WORD\",\"text\":\"w\"}}}",
        ).letters()
        val enter = letters.first { it.action == KeyAction.Enter && it.flickActions.isNotEmpty() }
        val up = enter.flickActions.getValue(FlickDirection.UP)
        assertEquals("?", up.label)
        assertEquals("U_003F", (up.action as KeyAction.KeymanKey).id)
        assertEquals(up.action, enter.flickKey(FlickDirection.UP)?.action)

        // Backspace's hold repeats, so its long press stays off it; its flick does not.
        val delete = letters.first { it.action == KeyAction.Delete && it.flickActions.isNotEmpty() }
        assertTrue(delete.actionAlternates.isEmpty())
        assertEquals("T_WORD", (delete.flickActions.getValue(FlickDirection.LEFT).action as KeyAction.KeymanKey).id)
    }

    /** `basic_kbdus` reaches its currency page from a hold on `*123*`. */
    @Test
    fun `a layer key keeps the pages behind its long press`() {
        val converted = layout(
            "{\"id\":\"K_Q\",\"text\":\"q\"},{\"id\":\"K_SPACE\",\"text\":\"\"}," +
                "{\"id\":\"K_NUMERALS\",\"text\":\"*123*\",\"sp\":1,\"nextlayer\":\"numeric\"," +
                "\"sk\":[{\"id\":\"K_CURRENCIES\",\"text\":\"*Currency*\",\"sp\":1,\"nextlayer\":\"currency\"}]}",
            layers = page("numeric") + page("currency", "{\"id\":\"U_20AC\",\"text\":\"€\"}"),
        )
        val numerals = converted.letters().single { it.action == KeyAction.Symbols }
        val currency = numerals.actionAlternates.single().action as KeyAction.KeymanKey
        assertEquals(KeymanLayers.specKey("currency"), currency.nextLayer)
        // A way to the page and nothing else: it types no cap of its own.
        assertTrue(currency.isLayerSwitch)
        assertTrue(currency.nextLayer in converted.layout.layers)
    }

    /**
     * A shift key's flick is kept as an action arm pressing its Keyman key: a
     * text arm on our shift key would have typed the arm's cap. Its hold is
     * ours (a chord), so its long press goes, and its tap cycle into caps is
     * what our shift key's double tap already does, so it is not counted lost.
     */
    @Test
    fun `a shift key keeps its flicks as keys and its caps cycle uncounted`() {
        val converted = layout(
            "{\"id\":\"K_Q\",\"text\":\"q\"},{\"id\":\"K_SPACE\",\"text\":\"\"}," +
                "{\"id\":\"K_SHIFT\",\"text\":\"*Shift*\",\"sp\":1,\"nextlayer\":\"shift\"," +
                "\"sk\":[{\"id\":\"U_00C9\",\"text\":\"É\"}]," +
                "\"flick\":{\"n\":{\"id\":\"U_00E9\",\"text\":\"é\"}}," +
                "\"multitap\":[{\"id\":\"K_SHIFT\",\"text\":\"*ShiftLock*\",\"nextlayer\":\"caps\"}]}",
            layers = page("shift", "{\"id\":\"K_Q\",\"text\":\"Q\"},{\"id\":\"K_SHIFT\",\"text\":\"*Shifted*\",\"sp\":2,\"nextlayer\":\"default\"}") +
                page("caps", "{\"id\":\"K_Q\",\"text\":\"Q\"}"),
        )
        val shift = converted.letters().single { it.action == KeyAction.Shift }
        assertTrue(shift.longPress.isEmpty())
        assertTrue(shift.actionAlternates.isEmpty())
        assertTrue(shift.flick.isEmpty())
        val arm = shift.flickActions.getValue(FlickDirection.UP)
        assertEquals("é", arm.label)
        assertEquals("U_00E9", (arm.action as KeyAction.KeymanKey).id)
        assertEquals(0, converted.report.droppedMultitaps)
    }

    /**
     * A key's own `hint` is its corner. Not where it repeats a flick arm the
     * face already draws, and not on a key with no gesture left to name.
     */
    @Test
    fun `a key's hint becomes its corner`() {
        val converted = layout(
            "{\"id\":\"K_A\",\"text\":\"a\",\"hint\":\"á\",\"sk\":[{\"id\":\"U_00E0\",\"text\":\"à\"},{\"id\":\"U_00E1\",\"text\":\"á\"}]}," +
                "{\"id\":\"K_Q\",\"text\":\"q\",\"hint\":\"ʠ\",\"flick\":{\"s\":{\"id\":\"U_02A0\",\"text\":\"ʠ\"}}}," +
                "{\"id\":\"K_NUMLOCK\",\"text\":\"12\",\"sp\":1,\"nextlayer\":\"numeric\",\"hint\":\"@\"}," +
                "{\"id\":\"K_SPACE\",\"text\":\"\"}",
            layers = page("numeric"),
        ).letters()
        assertEquals("á", converted.single { it.label == "a" }.hint)
        assertNull(converted.single { it.label == "q" }.hint)
        assertNull(converted.single { it.label == "12" }.hint)
    }

    /** The platform's `defaultHint` says what a key with no hint of its own shows. */
    @Test
    fun `the default hint is followed`() {
        val none = layout(
            "{\"id\":\"K_A\",\"text\":\"a\",\"sk\":[{\"id\":\"U_00E0\",\"text\":\"à\"}]},{\"id\":\"K_SPACE\",\"text\":\"\"}",
            platform = "\"defaultHint\":\"none\",",
        ).letters().single { it.label == "a" }
        assertTrue(none.hideHint)

        val multitap = layout(
            "{\"id\":\"K_C\",\"text\":\"c\",\"multitap\":[{\"id\":\"U_00E7\",\"text\":\"ç\"}]},{\"id\":\"K_SPACE\",\"text\":\"\"}",
            platform = "\"defaultHint\":\"multitap\",",
        ).letters().single { it.label == "c" }
        assertEquals("ç", multitap.hint)
    }

    /**
     * The `default` subkey is what a hold and a lift with no pick types. Ours
     * types the first entry, so it goes first; under `longpress` hints the
     * corner still shows the first subkey as the file lists it.
     */
    @Test
    fun `the default subkey goes first`() {
        val e = layout(
            "{\"id\":\"K_E\",\"text\":\"e\",\"sk\":[{\"id\":\"U_00E8\",\"text\":\"è\"},{\"id\":\"U_00E9\",\"text\":\"é\",\"default\":true}]}," +
                "{\"id\":\"K_SPACE\",\"text\":\"\"}",
            platform = "\"defaultHint\":\"longpress\",",
        ).letters().single { it.label == "e" }
        assertEquals(listOf("é", "è"), e.longPress)
        assertEquals("U_00E9", (e.action as KeyAction.KeymanKey).longPress.first().id)
        assertEquals("è", e.hint)
    }

    /**
     * A key with no id types its cap, and its subkeys what they stand for: a
     * `*ZWNJ*` entry draws its dotted circles and types the joiner, where it
     * used to type the circles.
     */
    @Test
    fun `a key with no id types what its caps stand for`() {
        val letters = layout(
            "{\"text\":\"x\",\"sk\":[{\"text\":\"*ZWNJ*\"}]},{\"text\":\"*ZWJ*\"},{\"id\":\"K_SPACE\",\"text\":\"\"}",
        ).letters()
        val x = letters.single { it.label == "x" }
        assertEquals(KeyAction.Text, x.action)
        assertEquals(listOf("\u200C"), x.longPress)
        assertEquals("◌│◌", x.labelOf("\u200C"))
        assertEquals("\u200D", letters.single { it.label == "◌‿◌" }.output)
    }

    /**
     * The caret and editing keys of a desktop-style grid are the keys they
     * name when drawn as frame keys; a key with a character on its cap is
     * left to the rules.
     */
    @Test
    fun `editing keys are the keys they name`() {
        val letters = layout(
            "{\"id\":\"K_DEL\",\"sp\":1},{\"id\":\"K_LEFT\",\"text\":\"←\",\"sp\":1}," +
                "{\"id\":\"K_TABBACK\",\"text\":\"*TabLeft*\",\"sp\":1},{\"id\":\"K_HOME\",\"text\":\"ŋ\"}," +
                "{\"id\":\"K_SPACE\",\"text\":\"\"}",
        ).letters()
        assertTrue(letters.any { it.action == KeyAction.ForwardDelete })
        assertEquals(KeyAction.SendKey(21), letters.single { it.label == "←" }.action)
        assertEquals(KeyAction.SendKey(61, 1), letters.single { it.label == "⇤" }.action)
        assertEquals(36, (letters.single { it.label == "ŋ" }.action as KeyAction.KeymanKey).vkey)
    }

    /**
     * Sweeps the whole `release/` corpus when it is checked out, which is how a
     * pipeline run is validated before it writes anything. Skipped — not failed
     * — when the corpus is absent, so an ordinary build does not need a 78 MB
     * checkout to go green.
     *
     * Point `KEYMAN_CORPUS` at the checkout to run it.
     */
    @Test
    fun `the whole corpus converts when it is available`() {
        val root = System.getenv("KEYMAN_CORPUS")?.let(::File)?.takeIf { it.isDirectory } ?: return
        val files = root.resolve("release").walkTopDown()
            .filter { it.isFile && it.name.endsWith(".keyman-touch-layout") }
            .toList()
        assertTrue("KEYMAN_CORPUS is set but holds no touch layouts", files.isNotEmpty())

        val failures = mutableListOf<String>()
        var converted = 0
        for (file in files) {
            val id = file.name.removeSuffix(".keyman-touch-layout")
            val doc = when (val r = KeymanTouchLayoutReader.parse(file.readText())) {
                is KeymanResult.Success -> r.value
                is KeymanResult.Failure -> {
                    failures += "$id: parse ${r.fault}"
                    continue
                }
            }
            val spec = when (val r = TouchLayoutConverter.convert(doc, id, id)) {
                is KeymanResult.Success -> r.value.layout
                is KeymanResult.Failure -> {
                    failures += "$id: convert ${r.fault}"
                    continue
                }
            }
            converted++
            val repaired = spec.repair()
            if (repaired.repairNotes.isNotEmpty()) {
                failures += "$id: repairs " + repaired.repairNotes.joinToString {
                    "res=${it.stringRes} args=${it.args}"
                }
            }
            val blocking = validateLayout(spec.copy(langId = "en"))
                .filter { it.severity == LayoutSeverity.BLOCKING }
            if (blocking.isNotEmpty()) {
                failures += "$id: blocking " + blocking.joinToString {
                    "${it.layer}/res=${it.text.stringRes} args=${it.text.args}"
                }
            }
            val known = spec.layers.keys
            for ((name, layer) in spec.layers) {
                for (row in layer.rows) {
                    for (key in row) {
                        val target = (key.action as? KeyAction.KeymanKey)?.nextLayer ?: continue
                        if (target !in known) failures += "$id: '$name' -> missing '$target'"
                    }
                }
            }
        }
        println("corpus sweep: $converted of ${files.size} converted, ${failures.size} problems")
        assertTrue(
            "corpus problems (${failures.size}):\n" + failures.take(40).joinToString("\n"),
            failures.isEmpty(),
        )
    }

    private companion object {
        val FIXTURES = listOf(
            "basic_kbdus",
            "khmer_angkor",
            "lao_2008_basic",
            "sil_euro_latin",
            "geezword_tigrinya",
            "urdu_dvorak",
        )
    }
}
