package com.wasimaster.wmkeyboard.core.settings

import com.wasimaster.wmkeyboard.core.clipboard.ClipboardSyncSanitizer
import com.wasimaster.wmkeyboard.core.snippets.SnippetValues
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Restoring some of a backup (#1796): what is in a bundle, item by item, which
 * of it this device already has, and the section as it has to be written once
 * a person picked from it.
 *
 * Works on the raw JSON of a section, like [ConfigBackup] and [NotesBackup], so
 * a field a newer build added rides through. Pure: the caller reads what is on
 * the device and writes what comes out, through the same importer a whole
 * restore uses, so every check that importer makes on a file still holds.
 *
 * Merging is the same everywhere. What is on the device stays. An item picked
 * from the file is added, or takes the place of the item here that is the same
 * one ([sameKeys]), keeping the id the one here had, since other things point
 * at it. Two stores both count their ids from one, so an item that is new here
 * gets a new id when its own is taken, and what pointed at it in the file is
 * pointed at the new one.
 */
object SelectiveRestore {

    /** How a part goes back: into what is here, or in its place. */
    enum class Mode { MERGE, REPLACE }

    /**
     * What a person chooses from, which is the bundle's sections with the
     * custom layouts taken out of the settings, where they are stored.
     *
     * [modes] are the ways the part can go back, the first one the safe
     * default. Settings and repositories always merge, the first by name and
     * the second by address, and so do dynamic sticker packs. Typing counts
     * and the swipe style only replace: two sets of averages have no sum.
     */
    enum class Part(val section: ConfigBackup.Section, vararg val modes: Mode) {
        SETTINGS(ConfigBackup.Section.SETTINGS, Mode.MERGE),
        LAYOUTS(ConfigBackup.Section.SETTINGS, Mode.MERGE, Mode.REPLACE),
        THEMES(ConfigBackup.Section.THEMES, Mode.MERGE, Mode.REPLACE),
        SNIPPETS(ConfigBackup.Section.SNIPPETS, Mode.MERGE, Mode.REPLACE),
        NOTES(ConfigBackup.Section.NOTES, Mode.MERGE, Mode.REPLACE),
        TODO(ConfigBackup.Section.TODO, Mode.MERGE, Mode.REPLACE),
        CLOCK(ConfigBackup.Section.CLOCK, Mode.MERGE, Mode.REPLACE),
        DICTIONARY(ConfigBackup.Section.DICTIONARY, Mode.MERGE, Mode.REPLACE),
        WORDLISTS(ConfigBackup.Section.WORDLISTS, Mode.MERGE, Mode.REPLACE),
        SWIPE(ConfigBackup.Section.SWIPE, Mode.REPLACE),
        CLIPBOARD(ConfigBackup.Section.CLIPBOARD, Mode.MERGE, Mode.REPLACE),
        STICKERS(ConfigBackup.Section.STICKERS, Mode.MERGE, Mode.REPLACE),
        DYNAMIC_STICKERS(ConfigBackup.Section.DYNAMIC_STICKERS, Mode.MERGE),
        EMOJI(ConfigBackup.Section.EMOJI, Mode.MERGE, Mode.REPLACE),
        KAOMOJI(ConfigBackup.Section.KAOMOJI, Mode.MERGE, Mode.REPLACE),
        ICONS(ConfigBackup.Section.ICONS, Mode.MERGE, Mode.REPLACE),
        VOCAB(ConfigBackup.Section.VOCAB, Mode.MERGE, Mode.REPLACE),
        STATISTICS(ConfigBackup.Section.STATISTICS, Mode.REPLACE),
        AI_MEMORY(ConfigBackup.Section.AI_MEMORY, Mode.MERGE, Mode.REPLACE),
        ADDONS(ConfigBackup.Section.ADDONS, Mode.MERGE),
    }

    /** Where in its part an item sits, when the part has shelves. */
    enum class Shelf { FOLDER, ARCHIVED, TRASH, DONE, ALARMS, PRESETS, COUNTDOWNS }

    /** A heading over some items; [name] is a [Shelf.FOLDER]'s. */
    data class Group(val shelf: Shelf, val name: String = "")

    /**
     * One thing to tick. [key] names it in [PartChoice.left] and is the same
     * every time the same file is read. [title] is the user's own words and
     * can be empty; for [Part.SETTINGS] it is empty and [key] is a
     * [SettingGroup.id].
     */
    data class Item(
        val key: String,
        val title: String,
        val detail: String = "",
        /** The same item is on the device, and the file's copy would take its place. */
        val onDevice: Boolean = false,
        val group: Group? = null,
        /** What the item holds: settings, a task's steps, a pack's stickers. 0 where there is nothing to count. */
        val count: Int = 0,
        /** Of [count] settings, how many are set differently here. */
        val different: Int = 0,
        /** A theme's colours, for a swatch. */
        val colours: List<Long> = emptyList(),
    )

    /** A part as it is in the file. [items] is empty for one that goes back whole; [count] sizes it either way. */
    data class Listed(val part: Part, val count: Int, val items: List<Item>)

    /** [left] are the keys of the items left out. */
    data class PartChoice(val mode: Mode, val left: Set<String> = emptySet())

    /** What to restore. A part that is not in [parts] is left alone. */
    data class Choice(val parts: Map<Part, PartChoice>)

    /** A section ready for the importer. [merged] says it already holds what was here. */
    data class Ready(val element: JsonElement, val merged: Boolean)

    /** The clock's own options, as an item beside its alarms. */
    const val CLOCK_OPTIONS = "config"

    /** The stored list of custom layouts, inside the settings section. */
    const val LAYOUTS_KEY = "custom_layouts"

    private val json = Json { ignoreUnknownKeys = true }

    // ---- listing ----------------------------------------------------------

    /**
     * The parts in [section] and their items. [count] is the count the import
     * dialog shows for it, and [here] the same section as this device has it,
     * or null where it has none.
     */
    fun list(section: ConfigBackup.Section, element: JsonElement, count: Int, here: JsonElement?): List<Listed> =
        when (section) {
            ConfigBackup.Section.SETTINGS -> listSettings(element, here)
            ConfigBackup.Section.THEMES ->
                listed(Part.THEMES, count, rows(element), rows(here), ::idKeys) { key, row, on ->
                    Item(key, row.text("name"), onDevice = on, colours = THEME_COLOURS.mapNotNull { row.number(it) })
                }
            ConfigBackup.Section.SNIPPETS -> listSnippets(element, count, here)
            ConfigBackup.Section.NOTES -> {
                listed(Part.NOTES, count, rows(element, "notes"), rows(here, "notes"), ::noteKeys) { key, row, on ->
                    // A locked note in an encrypted file comes with its text.
                    // Its title is all a list may show of it.
                    val body = if (row.flag("locked")) "" else row.text("body").trim()
                    val title = row.text("title").ifBlank { body.lineSequence().firstOrNull().orEmpty() }
                    val shelf = when {
                        row.number("deletedAt") != null -> Shelf.TRASH
                        row.flag("archived") -> Shelf.ARCHIVED
                        else -> null
                    }
                    Item(
                        key,
                        title.short(),
                        detail = body.takeIf { it != title }?.removePrefix(title)?.trim().orEmpty().short(),
                        onDevice = on,
                        group = shelf?.let { Group(it) },
                    )
                }
            }
            ConfigBackup.Section.TODO -> listTodo(element, count, here)
            ConfigBackup.Section.CLOCK -> listOf(listClock(element, count, here))
            ConfigBackup.Section.WORDLISTS -> {
                val known = (here as? JsonObject)?.keys.orEmpty()
                val items = (element as? JsonObject)?.keys.orEmpty().map { path ->
                    Item(
                        path,
                        path.substringAfter('/').removeSuffix(".txt"),
                        detail = path.substringBefore('/'),
                        onDevice = path in known,
                    )
                }
                listOf(Listed(Part.WORDLISTS, count, items))
            }
            ConfigBackup.Section.STICKERS ->
                listed(Part.STICKERS, count, packs(element), packs(here), ::idKeys) { key, row, on ->
                    Item(key, row.text("name"), onDevice = on, count = rows(row, "stickers").size)
                }
            ConfigBackup.Section.ICONS -> listIcons(element, count, here)
            ConfigBackup.Section.DYNAMIC_STICKERS -> {
                val known = packIds(here)
                val items = packIds(element).map { id -> Item(id, dynPackName(element, id), onDevice = id in known) }
                listOf(Listed(Part.DYNAMIC_STICKERS, count, items))
            }
            ConfigBackup.Section.AI_MEMORY ->
                listed(Part.AI_MEMORY, count, rows(element, "memories"), rows(here, "memories"), ::memoryKeys) { key, row, on ->
                    Item(key, row.text("text").short(), onDevice = on)
                }
            ConfigBackup.Section.ADDONS ->
                listed(Part.ADDONS, count, rows(element, "repos"), rows(here, "repos"), ::repoKeys) { key, row, on ->
                    val url = row.text("manifestUrl")
                    Item(key, row.text("name").ifBlank { url }, detail = url, onDevice = on)
                }
            ConfigBackup.Section.DICTIONARY -> listOf(Listed(Part.DICTIONARY, count, emptyList()))
            ConfigBackup.Section.CLIPBOARD -> listOf(Listed(Part.CLIPBOARD, count, emptyList()))
            ConfigBackup.Section.EMOJI -> listOf(Listed(Part.EMOJI, count, emptyList()))
            ConfigBackup.Section.STATISTICS -> listOf(Listed(Part.STATISTICS, count, emptyList()))
            ConfigBackup.Section.VOCAB -> listOf(Listed(Part.VOCAB, count, emptyList()))
            ConfigBackup.Section.SWIPE -> listOf(Listed(Part.SWIPE, count, emptyList()))
            ConfigBackup.Section.KAOMOJI -> listOf(Listed(Part.KAOMOJI, count, emptyList()))
        }

    private fun listed(
        part: Part,
        count: Int,
        rows: List<JsonObject>,
        here: List<JsonObject>,
        keys: (JsonObject) -> List<String>,
        item: (key: String, row: JsonObject, onDevice: Boolean) -> Item,
    ): List<Listed> {
        val known = here.flatMapTo(HashSet(), keys)
        return listOf(
            Listed(part, count, rows.mapIndexed { i, row -> item(rowKey(i), row, keys(row).any { it in known }) }),
        )
    }

    private fun listSettings(element: JsonElement, here: JsonElement?): List<Listed> {
        val settings = element as? JsonObject ?: return emptyList()
        val current = here as? JsonObject
        val byGroup = (settings.keys - LAYOUTS_KEY - PrivacyShadePhoto.BACKUP_KEY).groupBy { SettingGroup.of(it) }
        val items = SettingGroup.entries.mapNotNull { group ->
            val keys = byGroup[group] ?: return@mapNotNull null
            Item(group.id, "", count = keys.size, different = keys.count { !sameSetting(settings[it], current?.get(it)) })
        }
        val layouts = storedLayouts(settings)
        return listOfNotNull(
            Listed(Part.SETTINGS, items.sumOf { it.count }, items).takeIf { items.isNotEmpty() },
            listed(Part.LAYOUTS, layouts.size, layouts, storedLayouts(current), ::idKeys) { key, row, on ->
                Item(key, row.text("name"), detail = row.text("langId"), onDevice = on)
            }.single().takeIf { layouts.isNotEmpty() },
        )
    }

    private fun listSnippets(element: JsonElement, count: Int, here: JsonElement?): List<Listed> {
        val folders = rows(element, "folders").associateBy({ it.text("id") }, { it.text("name") })
        return listed(Part.SNIPPETS, count, rows(element, "snippets"), rows(here, "snippets"), ::snippetKeys) { key, row, on ->
            val trigger = row.text("trigger").ifBlank { row.text("triggerPattern") }
            val text = row.text("text")
            val label = row.text("label").ifBlank { trigger }.ifBlank { text }
            Item(
                key,
                label.short(),
                detail = listOf(trigger, text).filter { it.isNotBlank() && it != label }.joinToString(" → ").short(),
                onDevice = on,
                group = folders[row.text("folderId")]?.let { Group(Shelf.FOLDER, it) },
            )
        }
    }

    /** Top-level tasks; a task's steps go where it goes. */
    private fun listTodo(element: JsonElement, count: Int, here: JsonElement?): List<Listed> {
        val tasks = rows(element, "tasks")
        val keys = taskKeys(tasks)
        val known = rows(here, "tasks").let { local -> local.flatMapTo(HashSet(), taskKeys(local)) }
        val steps = tasks.mapNotNull { it.textOrNull("parentId") }.groupingBy { it }.eachCount()
        val items = tasks.mapIndexedNotNull { i, task ->
            if (parentIn(tasks, task) != null) return@mapIndexedNotNull null
            Item(
                rowKey(i),
                task.text("text").short(),
                onDevice = keys(task).any { it in known },
                group = if (task.flag("done")) Group(Shelf.DONE) else null,
                count = steps[task.text("id")] ?: 0,
            )
        }
        return listOf(Listed(Part.TODO, count, items))
    }

    private fun listClock(element: JsonElement, count: Int, here: JsonElement?): Listed {
        val items = ArrayList<Item>()
        for ((field, shelf) in CLOCK_FIELDS) {
            val known = clockRows(here, field).flatMapTo(HashSet()) { clockKeys(field, it) }
            clockRows(element, field).forEachIndexed { i, row ->
                val label = row.text("label").ifBlank { row.text("title") }
                val time = when (shelf) {
                    Shelf.ALARMS -> "%02d:%02d".format(row.number("hour") ?: 0L, row.number("minute") ?: 0L)
                    Shelf.PRESETS -> duration(row.number("durationMs") ?: 0L)
                    else -> ""
                }
                items += Item(
                    "$field${rowKey(i)}",
                    label.ifBlank { time },
                    detail = time.takeIf { label.isNotBlank() }.orEmpty(),
                    onDevice = clockKeys(field, row).any { it in known },
                    group = Group(shelf),
                )
            }
        }
        if ((element as? JsonObject)?.get(CLOCK_OPTIONS) != null) {
            items += Item(CLOCK_OPTIONS, "", onDevice = (here as? JsonObject)?.get(CLOCK_OPTIONS) != null)
        }
        return Listed(Part.CLOCK, count, items)
    }

    private fun listIcons(element: JsonElement, count: Int, here: JsonElement?): List<Listed> {
        val packs = listed(Part.ICONS, count, packs(element), packs(here), ::idKeys) { key, row, on ->
            Item(key, row.text("name"), onDevice = on, count = (row["slots"] as? JsonArray)?.size ?: 0)
        }.single()
        val own = rows(library(element)?.get("manifest"), "icons")
        if (own.isEmpty()) return listOf(packs)
        val known = rows(library(here)?.get("manifest"), "icons").flatMapTo(HashSet(), ::idKeys)
        // Single pictures, kept together: their names are file names.
        return listOf(
            packs.copy(items = packs.items + Item(ICON_LIBRARY, "", count = own.size, onDevice = own.all { idKeys(it).any(known::contains) })),
        )
    }

    /** The user's own pictures, as one item beside the icon packs. */
    const val ICON_LIBRARY = "library"

    /**
     * A settings-only file from before whole backups ([SettingsBackup]) as a
     * bundle of that one section, so its settings can be chosen from as well.
     * Null when it holds none.
     */
    fun bundleOfSettings(text: String): String? {
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject
        val settings = root?.get("settings") as? JsonObject ?: return null
        return ConfigBackup.encode(0, "", mapOf(ConfigBackup.Section.SETTINGS to settings))
    }

    // ---- restoring --------------------------------------------------------

    /**
     * [section] as it has to be written for [choice], or null when nothing of
     * it was picked. [here] is read only where the device's own copy matters.
     */
    fun ready(section: ConfigBackup.Section, element: JsonElement, choice: Choice, here: () -> JsonElement?): Ready? {
        if (section == ConfigBackup.Section.SETTINGS) return readySettings(element, choice, here)
        val part = Part.entries.first { it.section == section }
        val wanted = choice.parts[part] ?: return null
        val picked = pick(section, element, wanted.left) ?: return null
        val mode = wanted.mode.takeIf { it in part.modes } ?: part.modes.first()
        if (mode == Mode.REPLACE) return Ready(picked, merged = false)
        return Ready(merge(section, here(), picked), merged = true)
    }

    private fun readySettings(element: JsonElement, choice: Choice, here: () -> JsonElement?): Ready? {
        val settings = element as? JsonObject ?: return null
        val out = LinkedHashMap<String, JsonElement>()
        choice.parts[Part.SETTINGS]?.let { wanted ->
            for ((key, value) in settings) {
                if (key == LAYOUTS_KEY || key == PrivacyShadePhoto.BACKUP_KEY) continue
                if (SettingGroup.of(key).id !in wanted.left) out[key] = value
            }
            // The shade's photo is of no use without the settings that name it.
            settings[PrivacyShadePhoto.BACKUP_KEY]?.takeIf { SettingGroup.PRIVACY.id !in wanted.left }
                ?.let { out[PrivacyShadePhoto.BACKUP_KEY] = it }
        }
        choice.parts[Part.LAYOUTS]?.let { wanted ->
            val picked = keep(storedLayouts(settings), wanted.left)
            if (picked.isEmpty()) return@let
            val layouts = if (wanted.mode == Mode.REPLACE) {
                picked
            } else {
                fold(storedLayouts(here()), picked, idsOf = null, ::idKeys, ::idKeys).items
            }
            out[LAYOUTS_KEY] = JsonObject(
                mapOf("type" to JsonPrimitive("string"), "value" to JsonPrimitive(JsonArray(layouts).toString())),
            )
        }
        return if (out.isEmpty()) null else Ready(JsonObject(out), merged = true)
    }

    /** [element] without the items in [left], and without what only they used. Null when nothing is left. */
    internal fun pick(section: ConfigBackup.Section, element: JsonElement, left: Set<String>): JsonElement? {
        if (left.isEmpty()) return element
        val root = element as? JsonObject
        return when (section) {
            ConfigBackup.Section.THEMES -> keep(rows(element), left).orNull()?.let(::JsonArray)
            ConfigBackup.Section.SNIPPETS -> pickSnippets(root ?: return null, left)
            ConfigBackup.Section.NOTES -> pickNotes(root ?: return null, left)
            ConfigBackup.Section.TODO -> {
                val tasks = rows(element, "tasks")
                val gone = tasks.filterIndexed { i, _ -> rowKey(i) in left }.mapTo(HashSet()) { it.text("id") }
                tasks.filter { task -> task.text("id") !in gone && parentIn(tasks, task)?.let { it in gone } != true }
                    .orNull()?.let { JsonObject(root.orEmpty() + ("tasks" to JsonArray(it))) }
            }
            ConfigBackup.Section.CLOCK -> pickClock(root ?: return null, left)
            ConfigBackup.Section.WORDLISTS -> root?.filterKeys { it !in left }?.takeIf { it.isNotEmpty() }?.let(::JsonObject)
            ConfigBackup.Section.STICKERS -> root?.let { pickPacks(it, left) }
            ConfigBackup.Section.ICONS -> {
                val packs = pickPacks(JsonObject(root.orEmpty() - ICON_LIBRARY), left)
                val own = root?.get(ICON_LIBRARY)?.takeIf { ICON_LIBRARY !in left }
                if (packs == null && own == null) null
                else JsonObject(packs.orEmpty() + listOfNotNull(own?.let { ICON_LIBRARY to it }))
            }
            ConfigBackup.Section.DYNAMIC_STICKERS ->
                (root.orEmpty()["files"] as? JsonObject)?.filterKeys { it.substringBefore('/') !in left }
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { JsonObject(root.orEmpty() + ("files" to JsonObject(it))) }
            ConfigBackup.Section.AI_MEMORY -> pickRows(root, "memories", left)
            ConfigBackup.Section.ADDONS -> pickRows(root, "repos", left)
            ConfigBackup.Section.SETTINGS,
            ConfigBackup.Section.DICTIONARY,
            ConfigBackup.Section.CLIPBOARD,
            ConfigBackup.Section.EMOJI,
            ConfigBackup.Section.STATISTICS,
            ConfigBackup.Section.VOCAB,
            ConfigBackup.Section.SWIPE,
            ConfigBackup.Section.KAOMOJI,
            -> element
        }
    }

    private fun pickRows(root: JsonObject?, field: String, left: Set<String>): JsonObject? =
        keep(rows(root, field), left).orNull()?.let { JsonObject(root.orEmpty() + (field to JsonArray(it))) }

    /** Folders only while a picked snippet is in them, pictures only while one shows them, links only to picked ones. */
    private fun pickSnippets(root: JsonObject, left: Set<String>): JsonObject? {
        val picked = keep(rows(root, "snippets"), left).orNull() ?: return null
        val ids = picked.mapTo(HashSet()) { it.text("id") }
        val folders = picked.mapTo(HashSet()) { it.text("folderId") }
        val images = picked.mapTo(HashSet()) { it.text("image") }
        val linked = picked.map { row -> row.withLinks("children") { it.takeIf { id -> id in ids }?.let { id -> idOf(id) } } }
        return JsonObject(
            root + ("snippets" to JsonArray(linked)) +
                ("folders" to JsonArray(rows(root, "folders").filter { it.text("id") in folders })) +
                listOfNotNull(
                    (root["images"] as? JsonObject)?.let { all -> "images" to JsonObject(all.filterKeys { it in images }) },
                ),
        )
    }

    private fun pickNotes(root: JsonObject, left: Set<String>): JsonObject? {
        val picked = keep(rows(root, "notes"), left).orNull() ?: return null
        val tags = picked.flatMapTo(HashSet()) { note ->
            (note["tags"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.lowercase() }
        }
        val out = JsonObject(
            root + ("notes" to JsonArray(picked)) +
                ("tags" to JsonArray(rows(root, "tags").filter { it.text("name").lowercase() in tags })),
        )
        val pictures = root[NotesBackup.ATTACHMENTS] as? JsonObject ?: return out
        val shown = NotesBackup.attachmentNames(out)
        return JsonObject(out + (NotesBackup.ATTACHMENTS to JsonObject(pictures.filterKeys { it in shown })))
    }

    private fun pickClock(root: JsonObject, left: Set<String>): JsonObject? {
        val data = root["data"] as? JsonObject ?: return null
        // A list the file does not have stays out: no presets means the built-in ones.
        val kept = CLOCK_FIELDS.keys.associateWith { field ->
            clockRows(root, field).filterIndexed { i, _ -> "$field${rowKey(i)}" !in left }
        }
        val options = root[CLOCK_OPTIONS]?.takeIf { CLOCK_OPTIONS !in left }
        if (options == null && kept.values.all { it.isEmpty() }) return null
        return JsonObject(
            mapOf("data" to JsonObject(data + kept.filterKeys { it in data }.mapValues { JsonArray(it.value) })) +
                listOfNotNull(options?.let { CLOCK_OPTIONS to it }),
        )
    }

    /** A `{manifest: {packs}, files}` section with some of its packs. */
    private fun pickPacks(root: JsonObject, left: Set<String>): JsonObject? {
        val manifest = root["manifest"] as? JsonObject ?: return null
        val picked = keep(rows(manifest, "packs"), left).orNull() ?: return null
        val ids = picked.mapTo(HashSet()) { it.text("id") }
        val files = (root["files"] as? JsonObject).orEmpty().filterKeys { it.substringBefore('/') in ids }
        return JsonObject(
            root + ("manifest" to JsonObject(manifest + ("packs" to JsonArray(picked)))) + ("files" to JsonObject(files)),
        )
    }

    /** [picked] folded into what is [here]; the whole section, as the importer is to write it. */
    internal fun merge(section: ConfigBackup.Section, here: JsonElement?, picked: JsonElement): JsonElement {
        val file = picked as? JsonObject
        val local = here as? JsonObject
        return when (section) {
            ConfigBackup.Section.THEMES -> JsonArray(fold(rows(here), rows(picked), idsOf = null, ::idKeys, ::idKeys).items)
            ConfigBackup.Section.SNIPPETS -> mergeSnippets(local, file ?: return picked)
            ConfigBackup.Section.NOTES -> mergeNotes(local, file ?: return picked)
            ConfigBackup.Section.TODO -> {
                val mine = rows(local, "tasks")
                val theirs = rows(file, "tasks")
                val folded = fold(mine, theirs, Ids.of(mine, theirs), taskKeys(mine), taskKeys(theirs))
                val tasks = folded.relinked { task ->
                    val parent = task.textOrNull("parentId") ?: return@relinked task
                    folded.ids[parent]?.let { JsonObject(task + ("parentId" to it)) } ?: JsonObject(task - "parentId")
                }
                // The deletes still to send to this phone's task app are its own.
                JsonObject((local ?: file.orEmpty() - "pendingDeletes") + ("tasks" to JsonArray(tasks)))
            }
            ConfigBackup.Section.CLOCK -> mergeClock(local, file ?: return picked)
            ConfigBackup.Section.CLIPBOARD -> {
                // Checked item by item first (#1215), and only the file's: the
                // clips here hold pictures and files, which never travel.
                val mine = rows(local, "items")
                val theirs = rows(ClipboardSyncSanitizer.sanitize(picked), "items")
                val clips = fold(mine, theirs, Ids.of(mine, theirs), ::clipKeys, ::clipKeys, fileWins = false).items
                JsonObject(local.orEmpty() + ("items" to JsonArray(clips)))
            }
            ConfigBackup.Section.AI_MEMORY -> {
                val mine = rows(local, "memories")
                val theirs = rows(file, "memories")
                val all = fold(mine, theirs, Ids.of(mine, theirs), ::memoryKeys, ::memoryKeys).items
                JsonObject(local.orEmpty() + ("memories" to JsonArray(all)))
            }
            ConfigBackup.Section.KAOMOJI -> mergeKaomoji(local, file ?: return picked)
            ConfigBackup.Section.STICKERS -> mergePacks(local, file ?: return picked)
            ConfigBackup.Section.ICONS -> {
                val own = mergeLibrary(library(local), library(file))
                val packs = file?.takeIf { "manifest" in it }?.let { mergePacks(local, it) }.orEmpty()
                JsonObject(packs - ICON_LIBRARY + listOfNotNull(own?.let { ICON_LIBRARY to it }))
            }
            // Which packs are on and starred here is not the file's business.
            ConfigBackup.Section.DYNAMIC_STICKERS -> if (local?.get("state") == null) picked else JsonObject(file.orEmpty() - "state")
            ConfigBackup.Section.DICTIONARY -> mergeDictionary(local, file ?: return picked)
            ConfigBackup.Section.EMOJI -> union(local, picked, larger = true)
            // A word here keeps its own learning record; mixing two says neither.
            ConfigBackup.Section.VOCAB -> {
                val progress = file?.get("progress") as? JsonObject
                val mine = local?.get("progress") as? JsonObject
                if (progress == null || mine == null) return picked
                val words = (progress["words"] as? JsonObject).orEmpty() + (mine["words"] as? JsonObject).orEmpty()
                JsonObject(file.orEmpty() + ("progress" to JsonObject(progress + mine + ("words" to JsonObject(words)))))
            }
            // Merged by the importer itself, or files written one by one beside the ones here.
            ConfigBackup.Section.ADDONS, ConfigBackup.Section.WORDLISTS -> picked
            ConfigBackup.Section.SETTINGS, ConfigBackup.Section.STATISTICS, ConfigBackup.Section.SWIPE -> picked
        }
    }

    private fun mergeSnippets(here: JsonObject?, file: JsonObject): JsonObject {
        val myFolders = rows(here, "folders")
        val newFolders = rows(file, "folders")
        // A folder here keeps its name, icon and switch.
        val folders = fold(myFolders, newFolders, Ids.of(myFolders, newFolders), ::folderKeys, ::folderKeys, fileWins = false)
        val mine = rows(here, "snippets")
        val theirs = rows(file, "snippets")
        val folded = fold(mine, theirs, Ids.of(mine, theirs), ::snippetKeys, ::snippetKeys)
        val snippets = folded.relinked { row ->
            val moved = folders.ids[row.text("folderId")]?.let { JsonObject(row + ("folderId" to it)) } ?: JsonObject(row - "folderId")
            moved.withLinks("children") { folded.ids[it] }
        }
        // Saved values (#1913): a name here keeps its value, one only the file has comes in.
        val values = SnippetValues.merged(
            SnippetValues.fromJson(here?.get(SnippetValues.BACKUP_KEY)).orEmpty(),
            SnippetValues.fromJson(file[SnippetValues.BACKUP_KEY]).orEmpty(),
        )
        return JsonObject(
            here.orEmpty() + ("snippets" to JsonArray(snippets)) + ("folders" to JsonArray(folders.items)) +
                listOfNotNull(
                    file["images"]?.let { "images" to it },
                    values.takeIf { it.isNotEmpty() }?.let { SnippetValues.BACKUP_KEY to SnippetValues.toJson(it) },
                ),
        )
    }

    private fun mergeNotes(here: JsonObject?, file: JsonObject): JsonObject {
        val mine = rows(here, "notes")
        val theirs = rows(file, "notes")
        val notes = fold(mine, theirs, Ids.of(mine, theirs), ::noteKeys, ::noteKeys).items
        val myTags = rows(here, "tags")
        val known = myTags.mapTo(HashSet()) { it.text("name").lowercase() }
        val tags = myTags + rows(file, "tags").filter { known.add(it.text("name").lowercase()) }
        return JsonObject(
            (here ?: file) + ("notes" to JsonArray(notes)) + ("tags" to JsonArray(tags)) +
                listOfNotNull(file[NotesBackup.ATTACHMENTS]?.let { NotesBackup.ATTACHMENTS to it }),
        )
    }

    private fun mergeClock(here: JsonObject?, file: JsonObject): JsonObject {
        val data = here?.get("data") as? JsonObject ?: return file
        // One counter hands out the ids of every kind here.
        val everything = (CLOCK_FIELDS.keys + "timers").flatMap { clockRows(here, it) }
        val last = data.number("lastId") ?: 0L
        val ids = Ids(everything.mapTo(HashSet()) { it.text("id") }, maxOf(last, everything.maxOfOrNull { it.number("id") ?: 0L } ?: 0L))
        val merged = CLOCK_FIELDS.keys.associateWith { field ->
            val keys = { row: JsonObject -> clockKeys(field, row) }
            JsonArray(fold(clockRows(here, field), clockRows(file, field), ids, keys, keys).items)
        }
        // The clock's options are an item like the rest: there only when picked.
        val options = file[CLOCK_OPTIONS]?.let { CLOCK_OPTIONS to it }
        return JsonObject(
            mapOf("data" to JsonObject(data + merged + ("lastId" to JsonPrimitive(ids.last)))) + listOfNotNull(options),
        )
    }

    private fun mergeKaomoji(here: JsonObject?, file: JsonObject): JsonObject {
        if (here == null) return file
        val mine = rows(here, "items")
        val theirs = rows(file, "items")
        val items = fold(mine, theirs, Ids.of(mine, theirs), ::kaomojiKeys, ::kaomojiKeys, fileWins = false).items
        val tags = file["tags"]?.let { union(here["tags"], it, larger = false) }
        return JsonObject(here + ("items" to JsonArray(items)) + listOfNotNull(tags?.let { "tags" to it }))
    }

    /**
     * A pack on both sides is one pack with what either has in it. The icon
     * pack for single icons has the same id on every device, and a sticker
     * pack may have grown here since the backup.
     */
    private fun mergePacks(here: JsonObject?, file: JsonObject): JsonObject {
        val manifest = file["manifest"] as? JsonObject ?: return file
        val mine = packs(here).associateBy { it.text("id") }
        val theirs = packs(file).map { pack ->
            val local = mine[pack.text("id")] ?: return@map pack
            val stickers = rows(local, "stickers").orNull()
                ?.let { JsonArray(fold(it, rows(pack, "stickers"), idsOf = null, ::idKeys, ::idKeys).items) }
            val slots = (local["slots"] as? JsonArray)?.let { union(it, pack["slots"], larger = false) }
            JsonObject(pack + listOfNotNull(stickers?.let { "stickers" to it }, slots?.let { "slots" to it }))
        }
        val all = fold(packs(here), theirs, idsOf = null, ::idKeys, ::idKeys).items
        return JsonObject(file + ("manifest" to JsonObject(manifest + ("packs" to JsonArray(all)))))
    }

    private fun mergeLibrary(here: JsonObject?, file: JsonObject?): JsonObject? {
        val manifest = file?.get("manifest") as? JsonObject ?: return null
        val all = fold(rows(here?.get("manifest"), "icons"), rows(manifest, "icons"), idsOf = null, ::idKeys, ::idKeys, fileWins = false)
        return JsonObject(file + ("manifest" to JsonObject(manifest + ("icons" to JsonArray(all.items)))))
    }

    /**
     * The learned words, with the stores that ride along in their section.
     * Counts take the larger of the two and nothing is taken away. How old a
     * word is is told by a save counter, so the side that saved less often has
     * its counters moved up to the other's: without it every word of a young
     * dictionary would look long unused beside an old one's.
     */
    private fun mergeDictionary(here: JsonObject?, file: JsonObject): JsonObject {
        if (here == null) return file
        val ages = maxOf(here.number("generation") ?: 0L, file.number("generation") ?: 0L)
        val mine = aged(here, ages)
        val theirs = aged(file, ages).filter { (key, _) -> key !in here || key !in KEPT_WHOLE }
        val merged = union(mine, JsonObject(theirs), larger = true) as? JsonObject ?: mine
        // A rank is the user's push up or down, not a count.
        val ranks = union(here[WORD_RANKS], file[WORD_RANKS], larger = false)
        return if (ranks is JsonObject) JsonObject(merged + (WORD_RANKS to ranks)) else merged
    }

    private fun aged(lexicon: JsonObject, generation: Long): JsonObject {
        val by = generation - (lexicon.number("generation") ?: 0L)
        if (by == 0L) return lexicon
        val moved = listOf("wordGen", "wordBorn").mapNotNull { field ->
            val words = lexicon[field] as? JsonObject ?: return@mapNotNull null
            field to JsonObject(words.mapValues { (_, at) -> (at as? JsonPrimitive)?.longOrNull?.let { JsonPrimitive(it + by) } ?: at })
        }
        return JsonObject(lexicon + moved + ("generation" to JsonPrimitive(generation)))
    }

    /**
     * Everything in either: an object by its keys, a list by its elements in
     * [here]'s order. Where both have a value [here]'s stays, or the larger of
     * two numbers when they count something ([larger]).
     */
    internal fun union(here: JsonElement?, file: JsonElement?, larger: Boolean): JsonElement = when {
        here == null || here is JsonNull -> file ?: JsonNull
        here is JsonObject && file is JsonObject ->
            JsonObject(here + file.mapValues { (key, value) -> here[key]?.let { union(it, value, larger) } ?: value })
        here is JsonArray && file is JsonArray -> JsonArray((here + file).distinct())
        larger && here is JsonPrimitive && file is JsonPrimitive && !here.isString && !file.isString -> {
            val a = here.longOrNull
            val b = file.longOrNull
            if (a != null && b != null && b > a) file else here
        }
        else -> here
    }

    // ---- the same item ------------------------------------------------------

    /** The ids a store has used, and the last number it gave out. */
    private class Ids(val used: HashSet<String>, var last: Long) {
        /** [id] when it is free here, else the next number. */
        fun claim(id: String): JsonPrimitive {
            if (id.isNotEmpty() && used.add(id)) {
                id.toLongOrNull()?.let { last = maxOf(last, it) }
                return idOf(id)
            }
            last++
            used.add(last.toString())
            return JsonPrimitive(last)
        }

        companion object {
            /** For [here], numbering past [file] too, so a new id is never one a later row of the file still has. */
            fun of(here: List<JsonObject>, file: List<JsonObject>) = Ids(
                here.mapTo(HashSet()) { it.text("id") },
                (here + file).maxOfOrNull { it.number("id") ?: 0L } ?: 0L,
            )
        }
    }

    /** What [fold] made: the rows, which of them came from the file, and the id each of the file's ended up with. */
    private class Folded(val items: List<JsonObject>, val fromFile: Set<Int>, val ids: Map<String, JsonPrimitive>) {
        /** The rows with what the file's point at put right. */
        fun relinked(fix: (JsonObject) -> JsonObject): List<JsonObject> =
            items.mapIndexed { i, row -> if (i in fromFile) fix(row) else row }
    }

    /**
     * [file]'s rows into [here]'s. A row with a key one of [here]'s has is the
     * same item: it takes that one's place and id, or with [fileWins] off is
     * dropped. Any other goes at the end, with its own id or, through [idsOf],
     * a free one; null for stores whose ids are unique everywhere.
     */
    private fun fold(
        here: List<JsonObject>,
        file: List<JsonObject>,
        idsOf: Ids?,
        hereKeys: (JsonObject) -> List<String>,
        fileKeys: (JsonObject) -> List<String>,
        fileWins: Boolean = true,
    ): Folded {
        val out = here.toMutableList()
        val at = HashMap<String, Int>()
        here.forEachIndexed { i, row -> hereKeys(row).forEach { at.putIfAbsent(it, i) } }
        val fromFile = HashSet<Int>()
        val ids = HashMap<String, JsonPrimitive>()
        for (row in file) {
            val old = row.text("id")
            val found = fileKeys(row).firstNotNullOfOrNull { at[it] }
            if (found != null) {
                val id = out[found]["id"] as? JsonPrimitive
                // Two rows of the file can be one item here: the first one it is.
                if (fileWins && fromFile.add(found)) out[found] = if (id == null) row else JsonObject(row + ("id" to id))
                if (id != null) ids[old] = id
                continue
            }
            val id = idsOf?.claim(old)
            fromFile += out.size
            out += if (id == null) row else JsonObject(row + ("id" to id))
            if (id != null) ids[old] = id
        }
        return Folded(out, fromFile, ids)
    }

    private fun idKeys(row: JsonObject): List<String> = listOfNotNull(row.textOrNull("id"))

    /** An id counted from one says nothing on its own; with the moment the item was made it does, as in sync. */
    private fun madeKey(row: JsonObject): String? =
        row.number("createdAt")?.takeIf { it != 0L }?.let { "made:${row.text("id")}@$it" }

    private fun snippetKeys(row: JsonObject): List<String> = listOfNotNull(
        madeKey(row),
        listOf("label", "trigger", "triggerPattern", "text", "image").joinToString(SEPARATOR) { row.text(it) },
    )

    private fun folderKeys(row: JsonObject): List<String> = listOfNotNull(madeKey(row), "name:" + row.text("name").lowercase())

    private fun noteKeys(row: JsonObject): List<String> {
        val said = row.text("title") + SEPARATOR + row.text("body")
        return listOfNotNull(madeKey(row), "said:$said".takeIf { !row.flag("locked") && said.length > SEPARATOR.length })
    }

    /** A step is told by its task's words too: "milk" is on more than one list. */
    private fun taskKeys(tasks: List<JsonObject>): (JsonObject) -> List<String> {
        val words = tasks.associate { it.text("id") to it.text("text") }
        return { row ->
            listOfNotNull(
                madeKey(row),
                row.textOrNull("uid")?.let { "uid:$it" },
                "said:" + words[row.text("parentId")].orEmpty() + SEPARATOR + row.text("text") + SEPARATOR + row.text("due"),
            )
        }
    }

    private fun parentIn(tasks: List<JsonObject>, task: JsonObject): String? =
        task.textOrNull("parentId")?.takeIf { parent -> tasks.any { it.text("id") == parent } }

    private fun clockKeys(field: String, row: JsonObject): List<String> = listOf(
        when (field) {
            "alarms" -> listOf("hour", "minute", "days", "date", "label")
            "presets" -> listOf("durationMs", "label")
            else -> listOf("title", "target")
        }.joinToString(SEPARATOR) { field -> plain(row[field]) },
    )

    /** A value as text, the same for a default spelled out and one left out of the file. */
    private fun plain(value: JsonElement?): String = when (value) {
        is JsonArray -> value.map { plain(it) }.sorted().joinToString(",")
        is JsonPrimitive -> value.contentOrNull?.takeIf { it != "0" && it != "false" }.orEmpty()
        else -> ""
    }

    private fun clipKeys(row: JsonObject): List<String> = listOfNotNull(row.textOrNull("text")?.let { "text:$it" })

    private fun memoryKeys(row: JsonObject): List<String> = listOfNotNull(madeKey(row), "text:" + row.text("text").trim().lowercase())

    private fun kaomojiKeys(row: JsonObject): List<String> = listOf(row.text("text"))

    private fun repoKeys(row: JsonObject): List<String> = listOfNotNull(row.textOrNull("manifestUrl"))

    // ---- reading JSON ---------------------------------------------------------

    private fun rowKey(index: Int) = "#$index"

    /** [a] set to what [b] is. A set of names is stored in no particular order, so it has none here. */
    private fun sameSetting(a: JsonElement?, b: JsonElement?): Boolean {
        if (a == b) return true
        val x = (a as? JsonObject)?.get("value") as? JsonArray ?: return false
        val y = (b as? JsonObject)?.get("value") as? JsonArray ?: return false
        return x.size == y.size && x.toSet() == y.toSet()
    }

    private fun keep(rows: List<JsonObject>, left: Set<String>): List<JsonObject> =
        rows.filterIndexed { i, _ -> rowKey(i) !in left }

    private fun <T> List<T>.orNull(): List<T>? = takeIf { it.isNotEmpty() }

    /** The objects of a list, or of the list under [field]. What is no object is no item. */
    private fun rows(element: JsonElement?, field: String? = null): List<JsonObject> =
        ((if (field == null) element else (element as? JsonObject)?.get(field)) as? JsonArray).orEmpty()
            .filterIsInstance<JsonObject>()

    private fun packs(element: JsonElement?): List<JsonObject> = rows((element as? JsonObject)?.get("manifest"), "packs")

    private fun library(element: JsonElement?): JsonObject? = (element as? JsonObject)?.get(ICON_LIBRARY) as? JsonObject

    private fun clockRows(element: JsonElement?, field: String): List<JsonObject> =
        rows((element as? JsonObject)?.get("data"), field)

    /** The layouts stored as text in one setting; [LAYOUTS_KEY]. */
    private fun storedLayouts(settings: JsonElement?): List<JsonObject> {
        val entry = (settings as? JsonObject)?.get(LAYOUTS_KEY) as? JsonObject ?: return emptyList()
        val text = entry.textOrNull("value") ?: return emptyList()
        return rows(runCatching { json.parseToJsonElement(text) }.getOrNull())
    }

    /** The packs whose files a dynamic sticker section holds. */
    private fun packIds(element: JsonElement?): Set<String> =
        ((element as? JsonObject)?.get("files") as? JsonObject)?.keys.orEmpty().mapTo(LinkedHashSet()) { it.substringBefore('/') }

    /** The name in the pack's own manifest, which travels base64'd like its other files. */
    private fun dynPackName(element: JsonElement, id: String): String = runCatching {
        val files = (element as JsonObject).getValue("files") as JsonObject
        val bytes = android.util.Base64.decode(files.text("$id/pack.json"), android.util.Base64.DEFAULT)
        (json.parseToJsonElement(bytes.decodeToString()) as JsonObject).text("name")
    }.getOrDefault("").ifBlank { id }

    private fun JsonObject.textOrNull(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }

    private fun JsonObject.text(key: String): String = textOrNull(key).orEmpty()

    private fun JsonObject.number(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.flag(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull == true

    /** An id as its store writes it: a number where it is one. */
    private fun idOf(id: String): JsonPrimitive = id.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(id)

    /** The ids in the list under [field] run through [to]; one it has no answer for goes. */
    private fun JsonObject.withLinks(field: String, to: (String) -> JsonPrimitive?): JsonObject {
        val links = this[field] as? JsonArray ?: return this
        return JsonObject(this + (field to JsonArray(links.mapNotNull { link -> (link as? JsonPrimitive)?.contentOrNull?.let(to) })))
    }

    private fun String.short(): String = replace('\n', ' ').let { if (it.length > SHORT) it.take(SHORT).trimEnd() + "…" else it }

    private fun duration(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    /**
     * The learned stores in the dictionary section that go in as they are:
     * averages of where the finger lands, and other engines' own files. This
     * device's stay, where it has them. The names are the importer's.
     */
    private val KEPT_WHOLE = setOf("tapOffsets", "chewingUserPhrases", "cjkHistory")
    private const val WORD_RANKS = "wordRanks"

    private const val SHORT = 90
    private const val SEPARATOR = "\u0001"
    private val THEME_COLOURS = listOf("boardBackground", "keyBackground", "accent")
    private val CLOCK_FIELDS =
        linkedMapOf("alarms" to Shelf.ALARMS, "presets" to Shelf.PRESETS, "countdowns" to Shelf.COUNTDOWNS)
}
