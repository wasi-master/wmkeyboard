package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.layout.LayoutFile
import com.wasimaster.wmkeyboard.core.snippets.SnippetFile
import com.wasimaster.wmkeyboard.core.theme.ThemeCodec
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlin.math.abs

/**
 * The part of an export file a link has to say.
 *
 * A file is written to be read by anything, for years: it names its format,
 * the version that wrote it, an id for everything, and a theme says all of its
 * hundred and fifty fields so that a later change of a default cannot change
 * it. A link is opened by this app, which can put all of that back:
 *
 * - Ids are made anew when something is kept, so they are only numbered here.
 * - A theme says what differs from [defaults], the untouched theme as it was
 *   when this format began. It is part of the bundled lesson and never changes,
 *   so a link means the same after a default does. A field younger than that is
 *   said when it is not at the sender's own default.
 * - Each further look of a theme says what differs from the first one.
 * - Opacities and sizes keep three decimals, which no screen can show more of.
 *
 * [text] of [tree] is a file that opens as the same thing, not the same file.
 */
internal class ShareTree(private val defaults: Map<String, JsonObject>) {

    /** What to pack of [file], the text of an export of [kind]; null when it is not one. */
    fun tree(kind: ShareLink.Kind, file: String): JsonElement? = try {
        when (kind) {
            ShareLink.Kind.THEME -> theme(file)
            ShareLink.Kind.LAYOUT -> layout(file)
            ShareLink.Kind.SNIPPETS -> snippets(file)
            ShareLink.Kind.SETTINGS -> null
        }
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    /** The file [tree] was made of, or one that opens as the same thing. */
    fun text(kind: ShareLink.Kind, tree: JsonElement): String? = try {
        when (kind) {
            ShareLink.Kind.THEME -> themeFile(tree.jsonObject)
            ShareLink.Kind.LAYOUT -> layoutFile(tree.jsonObject)
            ShareLink.Kind.SNIPPETS -> snippetsFile(tree.jsonObject)
            ShareLink.Kind.SETTINGS -> null
        }?.toString()
    } catch (_: IllegalArgumentException) {
        null
    }

    // ---- themes ----

    private fun theme(file: String): JsonObject? {
        val full = exact(Json.parseToJsonElement(file), THEME_DECIMALS).jsonObject
        val lean = exact(ThemeCodec.changedTree(ThemeCodec.decode(file) ?: return null), THEME_DECIMALS).jsonObject
        val out = LinkedHashMap(changed(full - LOOKS, lean - LOOKS, THEME))
        // Not a field of a theme: the look to open, which the file names first.
        full[OPEN_LOOK]?.let { out[OPEN_LOOK] = it }
        val looks = full[LOOKS] as? JsonArray
        if (looks.isNullOrEmpty()) return JsonObject(out)
        val leanLooks = lean[LOOKS] as? JsonArray
        out[LOOKS] = JsonArray(
            looks.mapIndexed { i, look ->
                val leanLook = leanLooks?.getOrNull(i) as? JsonObject
                val said = look.jsonObject.filter { (name, value) -> name !in UNSAID && full[name] != value }
                JsonObject(said.mapValues { (name, value) -> inside(value, leanLook?.get(name), "$THEME.$name") })
            },
        )
        return JsonObject(out)
    }

    private fun themeFile(tree: JsonObject): JsonObject {
        val first = whole(JsonObject(tree - LOOKS), THEME)
        val looks = (tree[LOOKS] as? JsonArray).orEmpty().mapIndexed { i, look ->
            val said = look.jsonObject.mapValues { (name, value) -> filled(value, "$THEME.$name") }
            JsonObject(first - OPEN_LOOK + said + (ID to JsonPrimitive("$SHARED-${i + 1}")))
        }
        val out = LinkedHashMap<String, JsonElement>()
        // The reader looks for it at the very front.
        first[OPEN_LOOK]?.let { out[OPEN_LOOK] = it }
        out[ID] = JsonPrimitive(SHARED)
        out += first
        if (looks.isNotEmpty()) out[LOOKS] = JsonArray(looks)
        return JsonObject(out)
    }

    /** The fields of [full] that are not as [defaults] has them at [path]. */
    private fun changed(full: Map<String, JsonElement>, lean: Map<String, JsonElement>?, path: String): JsonObject {
        val usual = defaults[path]
        val out = LinkedHashMap<String, JsonElement>()
        for ((name, value) in full) {
            if (path == THEME && name == ID) continue
            val before = usual?.get(name)
            // A field the lesson never heard of counts by the sender's own default.
            if (if (before != null) before == value else lean != null && name !in lean) continue
            out[name] = inside(value, lean?.get(name), "$path.$name")
        }
        return JsonObject(out)
    }

    private fun inside(value: JsonElement, lean: JsonElement?, path: String): JsonElement = when (value) {
        is JsonObject -> if ("$path.$ANY" in defaults) {
            JsonObject(value.mapValues { (name, one) -> inside(one, (lean as? JsonObject)?.get(name), "$path.$ANY") })
        } else {
            changed(value, lean as? JsonObject, path)
        }
        is JsonArray -> {
            val leanItems = (lean as? JsonArray)?.takeIf { it.size == value.size }
            JsonArray(value.mapIndexed { i, one -> inside(one, leanItems?.get(i), "$path.$ITEM") })
        }
        is JsonPrimitive -> value
    }

    /** [changed] the other way round: [tree] with everything it left out. */
    private fun whole(tree: JsonObject, path: String): JsonObject {
        val out = LinkedHashMap<String, JsonElement>()
        defaults[path]?.let { out += it }
        for ((name, value) in tree) out[name] = filled(value, "$path.$name")
        return JsonObject(out)
    }

    private fun filled(value: JsonElement, path: String): JsonElement = when (value) {
        is JsonObject -> if ("$path.$ANY" in defaults) {
            JsonObject(value.mapValues { (_, one) -> filled(one, "$path.$ANY") })
        } else {
            whole(value, path)
        }
        is JsonArray -> JsonArray(value.map { filled(it, "$path.$ITEM") })
        is JsonPrimitive -> value
    }

    // ---- layouts ----

    private fun layout(file: String): JsonObject? {
        val envelope = exact(Json.parseToJsonElement(file), LAYOUT_DECIMALS).jsonObject
        if (envelope[FORMAT] != JsonPrimitive(LayoutFile.FORMAT)) return null
        val layout = envelope[LAYOUT] as? JsonObject ?: return null
        return JsonObject(envelope - WRAPPER + (LAYOUT to JsonObject(layout - ID)))
    }

    private fun layoutFile(tree: JsonObject): JsonObject {
        val layout = tree.getValue(LAYOUT).jsonObject
        return JsonObject(
            wrapper(LayoutFile.FORMAT, LayoutFile.VERSION) + tree +
                (LAYOUT to JsonObject(mapOf(ID to JsonPrimitive(SHARED)) + layout)),
        )
    }

    // ---- snippets ----

    /** Snippets and folders go by their place in the list, from 1, in place of the ids they have on this phone. */
    private fun snippets(file: String): JsonObject? {
        val envelope = exact(Json.parseToJsonElement(file), LAYOUT_DECIMALS).jsonObject
        if (envelope[FORMAT] != JsonPrimitive(SnippetFile.FORMAT)) return null
        val snippets = envelope[SNIPPETS]?.jsonArray?.map { it.jsonObject } ?: return null
        val folders = envelope[FOLDERS]?.jsonArray?.map { it.jsonObject }.orEmpty()
        val numbers = numbers(snippets)
        val folderNumbers = numbers(folders)
        val out = LinkedHashMap<String, JsonElement>(envelope - WRAPPER)
        out[SNIPPETS] = JsonArray(
            snippets.map { snippet ->
                val one = LinkedHashMap<String, JsonElement>(snippet - ID)
                one.remove(FOLDER)?.let { folder -> folderNumbers[folder]?.let { one[FOLDER] = it } }
                (one.remove(CHILDREN) as? JsonArray)?.mapNotNull(numbers::get)?.takeIf { it.isNotEmpty() }
                    ?.let { one[CHILDREN] = JsonArray(it) }
                JsonObject(one)
            },
        )
        if (folders.isEmpty()) out -= FOLDERS else out[FOLDERS] = JsonArray(folders.map { JsonObject(it - ID) })
        return JsonObject(out)
    }

    private fun numbers(list: List<JsonObject>): Map<JsonElement, JsonPrimitive> =
        list.withIndex().mapNotNull { (i, one) -> one[ID]?.let { it to JsonPrimitive(i + 1L) } }.toMap()

    private fun snippetsFile(tree: JsonObject): JsonObject {
        fun numbered(name: String) = JsonArray(
            tree[name]?.jsonArray.orEmpty().mapIndexed { i, one ->
                JsonObject(mapOf(ID to JsonPrimitive(i + 1L)) + one.jsonObject)
            },
        )
        return JsonObject(
            wrapper(SnippetFile.FORMAT, SnippetFile.VERSION) + tree +
                (SNIPPETS to numbered(SNIPPETS)) + (FOLDERS to numbered(FOLDERS)),
        )
    }

    private fun wrapper(format: String, version: Int): Map<String, JsonElement> =
        mapOf(FORMAT to JsonPrimitive(format), VERSION to JsonPrimitive(version))

    /** [tree] with every number written one way: `1` for `1.0`, and no more than [decimals] of them. */
    private fun exact(tree: JsonElement, decimals: Double): JsonElement = when (tree) {
        is JsonObject -> JsonObject(tree.mapValues { exact(it.value, decimals) })
        is JsonArray -> JsonArray(tree.map { exact(it, decimals) })
        JsonNull -> tree
        is JsonPrimitive -> if (tree.isString || tree.longOrNull != null) tree else number(tree, decimals)
    }

    private fun number(value: JsonPrimitive, decimals: Double): JsonPrimitive {
        val number = value.content.toDoubleOrNull()?.takeIf { it.isFinite() && abs(it) < MOST } ?: return value
        // Something as small as this is small on purpose.
        val steps = if (abs(number) < SMALL) decimals * FINER else decimals
        val round = Math.round(number * steps) / steps
        val whole = round.toLong()
        return if (whole.toDouble() == round) JsonPrimitive(whole) else JsonPrimitive(round)
    }

    private companion object {
        const val THEME = "theme"
        const val LOOKS = "variants"
        const val OPEN_LOOK = "openLook"
        const val LAYOUT = "layout"
        const val SNIPPETS = "snippets"
        const val FOLDERS = "folders"
        const val FOLDER = "folderId"
        const val CHILDREN = "children"
        const val ID = "id"
        const val FORMAT = "format"
        const val VERSION = "version"

        /** Paths in [defaults]: any key of a map, any item of a list. */
        const val ANY = "*"
        const val ITEM = "[]"

        /** What everything out of a link is called until it is kept and named anew. */
        const val SHARED = "shared"

        /** What an envelope says of the file and its writer, not of what is in it. */
        val WRAPPER = setOf(FORMAT, VERSION, "appVersion", "appVersionName")
        val UNSAID = setOf(ID, LOOKS)

        const val THEME_DECIMALS = 1e3
        const val LAYOUT_DECIMALS = 1e6
        const val SMALL = 0.01
        const val FINER = 100.0
        const val MOST = 1e9
    }
}
