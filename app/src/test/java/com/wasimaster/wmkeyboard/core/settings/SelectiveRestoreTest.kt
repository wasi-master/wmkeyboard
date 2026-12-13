package com.wasimaster.wmkeyboard.core.settings

import com.wasimaster.wmkeyboard.core.settings.ConfigBackup.Section
import com.wasimaster.wmkeyboard.core.settings.SelectiveRestore.Mode
import com.wasimaster.wmkeyboard.core.settings.SelectiveRestore.Part
import com.wasimaster.wmkeyboard.core.settings.SelectiveRestore.PartChoice
import com.wasimaster.wmkeyboard.core.settings.SelectiveRestore.Shelf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Restoring some of a backup (#1796), on the raw JSON the stores write. */
class SelectiveRestoreTest {

    private fun json(text: String): JsonElement = Json.parseToJsonElement(text)

    private fun JsonElement.rows(field: String): List<JsonObject> =
        jsonObject.getValue(field).jsonArray.map { it.jsonObject }

    private fun JsonObject.text(field: String): String? = this[field]?.jsonPrimitive?.contentOrNull

    private fun restore(section: Section, file: String, here: String?, choice: PartChoice, part: Part): JsonElement? =
        SelectiveRestore.ready(section, json(file), SelectiveRestore.Choice(mapOf(part to choice))) { here?.let(::json) }
            ?.element

    private fun items(section: Section, file: String, here: String?) =
        SelectiveRestore.list(section, json(file), 0, here?.let(::json)).associateBy { it.part }

    // ---- snippets ----

    private val snippetsHere = """{"snippets":[
        {"id":1,"label":"Address","text":"1 Old Road","createdAt":10,"trigger":"adr","folderId":1},
        {"id":2,"label":"Mine","text":"only here","createdAt":11}],
        "folders":[{"id":1,"name":"Home","createdAt":5}]}"""

    private val snippetsFile = """{"snippets":[
        {"id":1,"label":"Address","text":"2 New Road","createdAt":10,"trigger":"adr","folderId":7},
        {"id":2,"label":"Sign-off","text":"Regards","createdAt":20,"folderId":8,"children":[1,3]},
        {"id":3,"label":"Hello","text":"Hi","createdAt":21,"image":"a.png"}],
        "folders":[{"id":7,"name":"home","createdAt":90},{"id":8,"name":"Work","createdAt":91}],
        "images":{"a.png":"AA=="}}"""

    @Test
    fun `snippets list what is here already and the folder each is in`() {
        val listed = items(Section.SNIPPETS, snippetsFile, snippetsHere).getValue(Part.SNIPPETS).items
        assertEquals(listOf("Address", "Sign-off", "Hello"), listed.map { it.title })
        assertEquals(listOf(true, false, false), listed.map { it.onDevice })
        assertEquals(listOf("home", "Work", null), listed.map { it.group?.name })
    }

    @Test
    fun `merged snippets keep this device's and renumber the ones that clash`() {
        val out = restore(Section.SNIPPETS, snippetsFile, snippetsHere, PartChoice(Mode.MERGE), Part.SNIPPETS)!!
        val rows = out.rows("snippets")
        assertEquals(listOf("2 New Road", "only here", "Regards", "Hi"), rows.map { it.text("text") })
        // The same snippet keeps its place and id, and goes to the folder of the same name.
        assertEquals("1", rows[0].text("id"))
        assertEquals("1", rows[0].text("folderId"))
        // Id 2 is this device's, so the file's second snippet is renumbered and still finds its folder.
        val ids = rows.map { it.text("id") }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals("8", rows[2].text("folderId"))
        assertEquals(listOf("1", ids[3]), rows[2].getValue("children").jsonArray.map { it.jsonPrimitive.contentOrNull })
        assertEquals(listOf("Home", "Work"), out.rows("folders").map { it.text("name") })
    }

    @Test
    fun `a snippet left out takes its folder, picture and links with it`() {
        val out = restore(Section.SNIPPETS, snippetsFile, null, PartChoice(Mode.REPLACE, setOf("#0", "#2")), Part.SNIPPETS)!!
        assertEquals(listOf("Sign-off"), out.rows("snippets").map { it.text("label") })
        assertEquals(JsonArray(emptyList()), out.rows("snippets").single()["children"])
        assertEquals(listOf("Work"), out.rows("folders").map { it.text("name") })
        assertTrue(out.jsonObject.getValue("images").jsonObject.isEmpty())
    }

    @Test
    fun `nothing picked restores nothing`() {
        assertNull(restore(Section.SNIPPETS, snippetsFile, null, PartChoice(Mode.MERGE, setOf("#0", "#1", "#2")), Part.SNIPPETS))
        // A part that was not chosen is left alone, whatever else is.
        assertNull(restore(Section.SNIPPETS, snippetsFile, null, PartChoice(Mode.MERGE), Part.NOTES))
    }

    // ---- notes and to-do ----

    @Test
    fun `a locked note shows no text of its own and the trash is its own shelf`() {
        val file = """{"notes":[
            {"id":1,"title":"","body":"secret words","locked":true,"createdAt":1},
            {"id":2,"title":"","body":"first line\nsecond","createdAt":2,"deletedAt":9},
            {"id":3,"title":"List","body":"eggs","createdAt":3,"archived":true}],"tags":[]}"""
        val listed = items(Section.NOTES, file, null).getValue(Part.NOTES).items
        assertEquals(listOf("", "first line", "List"), listed.map { it.title })
        assertEquals("", listed[0].detail)
        assertEquals(listOf(null, Shelf.TRASH, Shelf.ARCHIVED), listed.map { it.group?.shelf })
    }

    @Test
    fun `merged notes keep the ones here, sealed bodies included`() {
        val here = """{"notes":[{"id":1,"body":"","sealed":"xyz","locked":true,"createdAt":1}],"tags":[{"name":"Work"}]}"""
        val file = """{"notes":[{"id":1,"body":"new","createdAt":50,"tags":["work","home"]}],
            "tags":[{"name":"work"},{"name":"home"}]}"""
        val out = restore(Section.NOTES, file, here, PartChoice(Mode.MERGE), Part.NOTES)!!
        assertEquals(listOf("xyz", null), out.rows("notes").map { it.text("sealed") })
        assertEquals(listOf("1", "2"), out.rows("notes").map { it.text("id") })
        assertEquals(listOf("Work", "home"), out.rows("tags").map { it.text("name") })
    }

    @Test
    fun `a task brings its steps and they follow its new number`() {
        val here = """{"tasks":[{"id":1,"text":"Call","createdAt":3}],"pendingDeletes":["u1"]}"""
        val file = """{"tasks":[{"id":1,"text":"Shop","createdAt":7},{"id":2,"text":"Milk","parentId":1,"createdAt":8},
            {"id":3,"text":"Old","done":true,"createdAt":9}],"pendingDeletes":["theirs"]}"""
        val listed = items(Section.TODO, file, here).getValue(Part.TODO).items
        assertEquals(listOf("Shop", "Old"), listed.map { it.title })
        assertEquals(1, listed[0].count)

        val out = restore(Section.TODO, file, here, PartChoice(Mode.MERGE, setOf("#2")), Part.TODO)!!
        val rows = out.rows("tasks")
        assertEquals(listOf("Call", "Shop", "Milk"), rows.map { it.text("text") })
        assertEquals(rows[1].text("id"), rows[2].text("parentId"))
        assertEquals(json("""["u1"]"""), out.jsonObject["pendingDeletes"])

        // Leaving the task out leaves its step out.
        val only = restore(Section.TODO, file, here, PartChoice(Mode.REPLACE, setOf("#0")), Part.TODO)!!
        assertEquals(listOf("Old"), only.rows("tasks").map { it.text("text") })
    }

    @Test
    fun `restoring the same file twice adds nothing the second time`() {
        val file = """{"tasks":[{"id":1,"text":"Shop","createdAt":7},{"id":2,"text":"Milk","parentId":1,"createdAt":8}]}"""
        val here = """{"tasks":[{"id":1,"text":"Call","createdAt":3}]}"""
        val once = restore(Section.TODO, file, here, PartChoice(Mode.MERGE), Part.TODO)!!
        val twice = restore(Section.TODO, file, once.toString(), PartChoice(Mode.MERGE), Part.TODO)!!
        assertEquals(once.rows("tasks").size, twice.rows("tasks").size)
    }

    // ---- clock ----

    @Test
    fun `an alarm is the same one by its time, and a file with no presets leaves them`() {
        val here = """{"data":{"alarms":[{"id":4,"hour":7,"minute":0,"label":"Up","snoozedUntil":99}],
            "presets":[{"id":1,"durationMs":60000}],"countdowns":[],"lastId":9}}"""
        val file = """{"data":{"alarms":[{"id":1,"hour":7,"minute":0,"label":"Up"},{"id":4,"hour":8,"minute":5}]},"config":"{}"}"""
        val listed = items(Section.CLOCK, file, here).getValue(Part.CLOCK).items
        assertEquals(listOf("Up", "08:05", ""), listed.map { it.title })
        assertEquals(listOf(true, false, false), listed.map { it.onDevice })

        val out = restore(Section.CLOCK, file, here, PartChoice(Mode.MERGE, setOf(SelectiveRestore.CLOCK_OPTIONS)), Part.CLOCK)!!
        val data = out.jsonObject.getValue("data")
        assertEquals(listOf("4", "10"), data.rows("alarms").map { it.text("id") })
        assertEquals(1, data.rows("presets").size)
        assertFalse(SelectiveRestore.CLOCK_OPTIONS in out.jsonObject)

        val replaced = restore(Section.CLOCK, file, here, PartChoice(Mode.REPLACE, setOf("alarms#0")), Part.CLOCK)!!
        assertFalse("presets" in replaced.jsonObject.getValue("data").jsonObject)
    }

    // ---- settings and layouts ----

    private val settingsFile = """{
        "autocorrect":{"type":"bool","value":true},
        "keyboard_alignment":{"type":"string","value":"LEFT"},
        "enabled_layout_ids":{"type":"stringSet","value":["b","a"]},
        "custom_layouts":{"type":"string","value":"[{\"id\":\"c1\",\"name\":\"Mine\"},{\"id\":\"c2\",\"name\":\"Other\"}]"}}"""

    private val settingsHere = """{
        "autocorrect":{"type":"bool","value":false},
        "enabled_layout_ids":{"type":"stringSet","value":["a","b"]},
        "custom_layouts":{"type":"string","value":"[{\"id\":\"c0\",\"name\":\"Here\"},{\"id\":\"c1\",\"name\":\"Old\"}]"}}"""

    @Test
    fun `settings come in groups and layouts apart from them`() {
        val listed = items(Section.SETTINGS, settingsFile, settingsHere)
        val groups = listed.getValue(Part.SETTINGS).items.associate { it.key to it.different }
        assertEquals(1, groups[SettingGroup.TYPING.id])
        assertEquals(1, groups[SettingGroup.SIZE.id])
        // A set in another order is the same set.
        assertEquals(0, groups[SettingGroup.LANGUAGES.id])
        assertEquals(listOf(true, false), listed.getValue(Part.LAYOUTS).items.map { it.onDevice })
    }

    @Test
    fun `layouts merge without the settings and settings go without the layouts`() {
        val layouts = restore(Section.SETTINGS, settingsFile, settingsHere, PartChoice(Mode.MERGE), Part.LAYOUTS)!!
        assertEquals(setOf("custom_layouts"), layouts.jsonObject.keys)
        val stored = json(layouts.jsonObject.getValue("custom_layouts").jsonObject.text("value")!!)
        assertEquals(listOf("Here", "Mine", "Other"), stored.jsonArray.map { it.jsonObject.text("name") })

        val settings = restore(
            Section.SETTINGS, settingsFile, settingsHere, PartChoice(Mode.MERGE, setOf(SettingGroup.SIZE.id)), Part.SETTINGS,
        )!!
        assertEquals(setOf("autocorrect", "enabled_layout_ids"), settings.jsonObject.keys)
    }

    @Test
    fun `an API key is an account whatever tool it is for`() {
        for (key in SettingsBackup.SECRET_KEYS) assertEquals(key, SettingGroup.ACCOUNTS, SettingGroup.of(key))
        assertEquals(SettingGroup.OTHER, SettingGroup.of("never_heard_of_it"))
    }

    @Test
    fun `an old settings file can be chosen from`() {
        val bundle = SelectiveRestore.bundleOfSettings("""{"format":"x","settings":$settingsFile}""")!!
        assertEquals(setOf(Section.SETTINGS), ConfigBackup.decode(bundle)!!.sections.keys)
        assertNull(SelectiveRestore.bundleOfSettings("[]"))
    }

    // ---- packs and counts ----

    @Test
    fun `a sticker pack on both sides holds the stickers of both`() {
        val here = """{"manifest":{"version":1,"packs":[{"id":"p","name":"Cats","stickers":[{"id":"a"},{"id":"b"}]}]}}"""
        val file = """{"manifest":{"version":1,"packs":[{"id":"p","name":"Cats","stickers":[{"id":"b"},{"id":"c"}]},
            {"id":"q","name":"Dogs","stickers":[]}]},"files":{"p/b.webp":"AA==","p/c.webp":"AA==","q/d.webp":"AA=="}}"""
        val out = restore(Section.STICKERS, file, here, PartChoice(Mode.MERGE, setOf("#1")), Part.STICKERS)!!
        val packs = out.jsonObject.getValue("manifest").rows("packs")
        assertEquals(listOf("Cats"), packs.map { it.text("name") })
        assertEquals(listOf("a", "b", "c"), packs.single().rows("stickers").map { it.text("id") })
        assertEquals(setOf("p/b.webp", "p/c.webp"), out.jsonObject.getValue("files").jsonObject.keys)
    }

    @Test
    fun `merged words take the larger count and keep their age`() {
        val here = """{"generation":10,"words":{"tea":5,"mug":1},"wordGen":{"tea":9},"wordRanks":{"tea":-1}}"""
        val file = """{"generation":4,"words":{"tea":8,"pot":2},"wordGen":{"pot":3},"wordRanks":{"tea":3,"pot":1}}"""
        val out = restore(Section.DICTIONARY, file, here, PartChoice(Mode.MERGE), Part.DICTIONARY)!!.jsonObject
        assertEquals(json("""{"tea":8,"mug":1,"pot":2}"""), out["words"])
        // One save ago there is one save ago here.
        assertEquals(json("""{"tea":9,"pot":9}"""), out["wordGen"])
        assertEquals("10", out.text("generation"))
        assertEquals(json("""{"tea":-1,"pot":1}"""), out["wordRanks"])
    }

    @Test
    fun `every section is a part and every part can go back somehow`() {
        assertEquals(Section.entries.toSet(), Part.entries.map { it.section }.toSet())
        assertTrue(Part.entries.all { it.modes.isNotEmpty() })
    }
}
