package com.wasimaster.wmkeyboard.core.plugins

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * File converters (#1663): a provider whose `tool` is [TOOL], which the Files
 * tool's **Convert…** asks instead of a provider list.
 *
 * The manifest says what a converter takes (`extensions`, `mimes`, as a file
 * preview does), the extension it makes (`to`), whether it takes all the picked
 * files in one call (`multiple`), and what to ask first (`options`, switches
 * and choices). `@plugin.provider("convert", id)` gets the request [request]
 * builds and answers with one of the shapes [parse] reads.
 *
 * The interpreter's strings stop at 100,000 characters, so a plugin cannot
 * hand back a big file. It gets a small file whole ([INLINE_MAX]) and may
 * answer with text or bytes; for pictures and PDFs it answers with a recipe
 * instead ([Reply.Image], [Reply.Pdf]) and the keyboard does the heavy work
 * with Android's own encoders. A converter runs with no host services at all:
 * no network, no clipboard, no field, no files beyond what it is given.
 *
 * Everything here is pure, so the JVM tests cover the rules and the shapes.
 */
object PluginConverters {

    const val TOOL = "convert"

    /** A file this size or smaller reaches the script whole, as `text` or base64 `data`. */
    const val INLINE_MAX = 32 * 1024

    /**
     * The longest request, in characters. The interpreter's strings stop at
     * 100,000; past this the files' contents are left out, the last file's
     * first, and their facts stay.
     */
    const val REQUEST_MAX = 90_000

    /** Files one Convert takes at once. */
    const val MAX_FILES = 50
    const val MAX_OPTIONS = 6
    const val MAX_CHOICES = 12

    /** The longest side of a picture an image recipe writes, as the gallery's own re-encode. */
    const val IMAGE_MAX_EDGE = 4096

    /** A PDF page's margin, in millimetres, at most. */
    const val MAX_MARGIN_MM = 50

    private const val MAX_NAME = 120
    private const val MAX_LABEL = 40
    private const val DEFAULT_QUALITY = 90

    /** A4 and US Letter, in points, upright. */
    private const val A4_W = 595
    private const val A4_H = 842
    private const val LETTER_W = 612
    private const val LETTER_H = 792
    private const val POINTS_PER_MM = 72.0 / 25.4

    /** A converter's call gets a file preview's allowance: about 20 million steps and 5 seconds. */
    val LIMIT: PluginLimit get() = PluginLimit.PREVIEW

    // Built on first use, as the manifest's own patterns are.
    private val EXTENSION by lazy { Regex("^[a-z0-9][a-z0-9._+-]{0,15}$") }
    private val MIME by lazy { Regex("^[a-z0-9][a-z0-9.+-]*/([a-z0-9][a-z0-9.+_-]*\\*?|\\*)$") }
    private val OPTION_KEY by lazy { Regex("^[a-z_][a-z0-9_]{0,31}$") }

    fun isConverter(provider: PluginProviderSpec): Boolean = provider.tool.trim() == TOOL

    // ---- Manifest ------------------------------------------------------------

    /**
     * [provider] as the store keeps it: the converter fields trimmed and lower
     * cased, or cleared on a provider that is not a converter, which never
     * reads them.
     */
    fun sanitise(provider: PluginProviderSpec): PluginProviderSpec {
        if (!isConverter(provider)) {
            return if (provider.extensions.isEmpty() && provider.mimes.isEmpty() && provider.to.isEmpty() &&
                !provider.multiple && provider.options.isEmpty()
            ) {
                provider
            } else {
                provider.copy(extensions = emptyList(), mimes = emptyList(), to = "", multiple = false, options = emptyList())
            }
        }
        return provider.copy(
            extensions = provider.extensions.map { it.trim().lowercase().removePrefix(".") }.distinct(),
            mimes = provider.mimes.map { it.trim().lowercase() }.distinct(),
            to = provider.to.trim().lowercase().removePrefix("."),
            options = provider.options.map { o ->
                o.copy(
                    key = o.key.trim(),
                    type = o.type.trim(),
                    label = PluginManifestCodec.displayText(o.label, MAX_LABEL),
                    summary = PluginManifestCodec.displayText(o.summary, MAX_NAME),
                    default = o.default.trim(),
                    options = o.options.map { it.trim() },
                )
            },
        )
    }

    /**
     * Whether every converter in [providers] (already through [sanitise]) is
     * well formed: file types to take, an extension to make, and options that
     * are switches or choices the Files tool can ask without the keys.
     */
    fun convertersOk(providers: List<PluginProviderSpec>): Boolean = providers.filter(::isConverter).all { p ->
        (p.extensions.isNotEmpty() || p.mimes.isNotEmpty()) &&
            p.extensions.size <= PluginPreviewSpec.MAX_EXTENSIONS && p.extensions.all(EXTENSION::matches) &&
            p.mimes.size <= PluginPreviewSpec.MAX_MIMES && p.mimes.all(MIME::matches) &&
            EXTENSION.matches(p.to) &&
            p.options.size <= MAX_OPTIONS &&
            p.options.map { it.key }.toSet().size == p.options.size &&
            p.options.all(::optionOk)
    }

    private fun optionOk(o: PluginSettingSpec): Boolean {
        if (!OPTION_KEY.matches(o.key) || o.label.isEmpty()) return false
        return when (o.type) {
            PluginSettingSpec.TYPE_SWITCH -> o.default.isEmpty() || o.default == "true" || o.default == "false"
            PluginSettingSpec.TYPE_CHOICE -> o.options.isNotEmpty() && o.options.size <= MAX_CHOICES &&
                o.options.none { it.isEmpty() } && (o.default.isEmpty() || o.default in o.options)
            else -> false
        }
    }

    // ---- Matching ------------------------------------------------------------

    private fun asPreview(p: PluginProviderSpec) = PluginPreviewSpec(id = p.providerId, extensions = p.extensions, mimes = p.mimes)

    /** Whether converter [provider] takes a file called [fileName] of type [mime]. */
    fun matches(provider: PluginProviderSpec, fileName: String, mime: String?): Boolean =
        isConverter(provider) && asPreview(provider).matches(fileName, mime)

    /**
     * The converters in [refs] that take every one of [files] (name and MIME
     * type), the closest fit first: an extension over a type family, as file
     * previews rank. Empty for no files or more than [MAX_FILES].
     */
    fun choicesFor(refs: List<PluginProviderRef>, files: List<Pair<String, String?>>): List<PluginProviderRef> {
        if (files.isEmpty() || files.size > MAX_FILES) return emptyList()
        return refs
            .filter { ref -> files.all { (name, mime) -> matches(ref.provider, name, mime) } }
            .sortedByDescending { ref -> files.minOf { (name, mime) -> asPreview(ref.provider).fit(name, mime) } }
    }

    // ---- Options -------------------------------------------------------------

    /** Where [option] starts: its default, else off for a switch and the first value for a choice. */
    fun startOf(option: PluginSettingSpec): String = when (option.type) {
        PluginSettingSpec.TYPE_SWITCH -> if (option.default == "true") "true" else "false"
        else -> option.default.takeIf { it in option.options } ?: option.options.firstOrNull().orEmpty()
    }

    /** Every option of [provider] at its start. */
    fun defaults(provider: PluginProviderSpec): Map<String, String> = provider.options.associate { it.key to startOf(it) }

    /**
     * [values] typed for the script: a switch as a bool, a choice as its text.
     * A key the converter does not have is dropped; one missing, or set to
     * something it cannot be, is at its start.
     */
    fun optionsJson(provider: PluginProviderSpec, values: Map<String, String>): JsonObject = buildJsonObject {
        for (option in provider.options) {
            val raw = values[option.key]
            if (option.type == PluginSettingSpec.TYPE_SWITCH) {
                put(option.key, (raw?.takeIf { it == "true" || it == "false" } ?: startOf(option)) == "true")
            } else {
                put(option.key, raw?.takeIf { it in option.options } ?: startOf(option))
            }
        }
    }

    // ---- Requests ------------------------------------------------------------

    /**
     * One file as the request describes it. [width] and [height] are a
     * picture's upright size, 0 for anything Android cannot read as one.
     * [bytes] is the whole file when it is [INLINE_MAX] or smaller.
     */
    class Input(
        val name: String,
        val mime: String?,
        val size: Long,
        val modifiedMs: Long = 0,
        val width: Int = 0,
        val height: Int = 0,
        val bytes: ByteArray? = null,
    )

    /** [name] without its last extension: `photo` for `photo.png`, `.bashrc` for itself. */
    fun stemOf(name: String): String {
        val dot = name.lastIndexOf('.')
        return if (dot > 0) name.substring(0, dot) else name
    }

    /** [name]'s last extension, lower case without the dot; empty for none. */
    fun extensionOf(name: String): String {
        val dot = name.lastIndexOf('.')
        return if (dot > 0 && dot < name.length - 1) name.substring(dot + 1).lowercase() else ""
    }

    /**
     * The request for one call of [provider] on [files] with the option
     * [values]. A converter without `multiple` gets one file, its facts at the
     * top level; one with it gets them all under `files`. Contents that would
     * take the request past [REQUEST_MAX] are left out, last file first.
     */
    fun request(provider: PluginProviderSpec, files: List<Input>, values: Map<String, String>): JsonObject {
        val list = if (provider.multiple) files else files.take(1)
        var withContent = list.size
        while (true) {
            val built = build(provider, list, values, withContent)
            if (withContent == 0 || built.toString().length <= REQUEST_MAX) return built
            withContent--
        }
    }

    private fun build(provider: PluginProviderSpec, files: List<Input>, values: Map<String, String>, withContent: Int): JsonObject =
        buildJsonObject {
            put("id", provider.providerId)
            put("to", provider.to)
            put("options", optionsJson(provider, values))
            if (provider.multiple) {
                put("files", JsonArray(files.mapIndexed { i, f -> fileJson(f, i < withContent) }))
            } else {
                files.firstOrNull()?.let { f -> fileJson(f, withContent > 0).forEach { (key, value) -> put(key, value) } }
            }
        }

    private fun fileJson(f: Input, withContent: Boolean): JsonObject = buildJsonObject {
        put("name", f.name)
        put("stem", stemOf(f.name))
        put("extension", extensionOf(f.name))
        put("mime", f.mime.orEmpty())
        put("size", f.size)
        if (f.modifiedMs > 0) put("modified", f.modifiedMs / 1000)
        if (f.width > 0 && f.height > 0) {
            put("image", buildJsonObject {
                put("width", f.width)
                put("height", f.height)
            })
        }
        val bytes = f.bytes
        if (withContent && bytes != null && bytes.size <= INLINE_MAX) {
            val text = textOf(bytes)
            if (text != null) put("text", text) else put("data", java.util.Base64.getEncoder().encodeToString(bytes))
        }
    }

    /** [bytes] as text when they are UTF-8 (a byte-order mark dropped) and hold no NUL; else null. */
    fun textOf(bytes: ByteArray): String? {
        val start = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) 3 else 0
        val text = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes, start, bytes.size - start))
                .toString()
        } catch (e: CharacterCodingException) {
            return null
        }
        return text.takeIf { '\u0000' !in it }
    }

    // ---- Replies -------------------------------------------------------------

    /** What a converter answered. */
    sealed interface Reply {
        /** `None`, an empty string or empty bytes: nothing to save. */
        data object Empty : Reply

        /** Anything else: the answer has none of the shapes below, or bad base64. */
        data object Unreadable : Reply

        /** Text, saved as UTF-8. */
        data class Text(val text: String, val name: String?) : Reply

        /** Bytes the script made, sent as base64. */
        class Bytes(val bytes: ByteArray, val name: String?) : Reply

        /** Each picture re-encoded by the keyboard: `jpeg`, `png` or `webp`. */
        data class Image(
            val format: String,
            val quality: Int,
            val maxWidth: Int,
            val maxHeight: Int,
            val scale: Double,
            val name: String?,
        ) : Reply

        /** The pictures, in order, as the pages of one PDF. */
        data class Pdf(val page: String, val marginMm: Int, val name: String?) : Reply
    }

    const val PAGE_A4 = "a4"
    const val PAGE_LETTER = "letter"
    const val PAGE_FIT = "fit"

    /** The answer as the runner opened it: what the `@plugin.provider` function returned. */
    fun parse(reply: JsonElement): Reply = when (reply) {
        is JsonNull -> Reply.Empty
        is JsonPrimitive -> if (!reply.isString) {
            Reply.Unreadable
        } else {
            reply.content.takeIf { it.isNotEmpty() }?.let { Reply.Text(it, null) } ?: Reply.Empty
        }
        is JsonObject -> parseObject(reply)
        else -> Reply.Unreadable
    }

    private fun parseObject(o: JsonObject): Reply {
        val name = o.string("name")
        o["text"]?.let { t ->
            val text = (t as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return Reply.Unreadable
            return if (text.isEmpty()) Reply.Empty else Reply.Text(text, name)
        }
        o["data"]?.let { d ->
            val encoded = (d as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return Reply.Unreadable
            val bytes = runCatching { java.util.Base64.getDecoder().decode(encoded) }.getOrNull() ?: return Reply.Unreadable
            return if (bytes.isEmpty()) Reply.Empty else Reply.Bytes(bytes, name)
        }
        o["image"]?.let { i ->
            val recipe = i as? JsonObject ?: return Reply.Unreadable
            val format = when (recipe.string("format")?.lowercase()) {
                "jpeg", "jpg" -> "jpeg"
                "png" -> "png"
                "webp" -> "webp"
                else -> return Reply.Unreadable
            }
            return Reply.Image(
                format = format,
                quality = recipe.number("quality")?.roundToInt()?.coerceIn(1, 100) ?: DEFAULT_QUALITY,
                maxWidth = recipe.number("max_width")?.roundToInt()?.coerceAtLeast(0) ?: 0,
                maxHeight = recipe.number("max_height")?.roundToInt()?.coerceAtLeast(0) ?: 0,
                scale = recipe.number("scale")?.takeIf { it > 0 }?.coerceAtMost(1.0) ?: 1.0,
                name = name,
            )
        }
        o["pdf"]?.let { p ->
            val recipe = p as? JsonObject ?: return Reply.Unreadable
            val page = when (recipe.string("page")?.lowercase() ?: PAGE_A4) {
                PAGE_A4 -> PAGE_A4
                PAGE_LETTER -> PAGE_LETTER
                PAGE_FIT -> PAGE_FIT
                else -> return Reply.Unreadable
            }
            val margin = recipe.number("margin")?.roundToInt()?.coerceIn(0, MAX_MARGIN_MM) ?: 0
            return Reply.Pdf(page, margin, name)
        }
        return Reply.Unreadable
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    private fun JsonObject.number(key: String): Double? =
        (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }

    // ---- Results -------------------------------------------------------------

    /** The extension [reply] is saved under: the picture format's, `pdf`, or the converter's `to`. */
    fun extensionFor(reply: Reply, provider: PluginProviderSpec): String = when (reply) {
        is Reply.Image -> when (reply.format) {
            "jpeg" -> if (provider.to == "jpeg") "jpeg" else "jpg"
            else -> reply.format
        }
        is Reply.Pdf -> "pdf"
        else -> provider.to
    }

    /**
     * The new file's name: the one the script [asked] for, cleaned to a single
     * name with no folder, else [stem]; [extension] added unless it already
     * ends that way. Never empty.
     */
    fun outputName(asked: String?, stem: String, extension: String): String {
        val clean = asked?.let(::cleanName).orEmpty()
        val base = clean.ifEmpty { cleanName(stem) }.ifEmpty { "converted" }
        val ext = extension.lowercase()
        return if (ext.isEmpty() || base.lowercase().endsWith(".$ext")) base else "$base.$ext"
    }

    private fun cleanName(raw: String): String =
        raw.substringAfterLast('/').substringAfterLast('\\')
            .filter { it >= ' ' && it !in "\\/:*?\"<>|" }
            .trim().trimStart('.').trim()
            .take(MAX_NAME)

    /**
     * The size a [width] by [height] picture comes out at under [image]:
     * within its `max_width`, `max_height` and `scale`, never larger than it
     * was, and never past [IMAGE_MAX_EDGE] on its longer side.
     */
    fun imageSize(width: Int, height: Int, image: Reply.Image): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return width to height
        var s = image.scale.coerceIn(0.01, 1.0)
        if (image.maxWidth > 0) s = min(s, image.maxWidth.toDouble() / width)
        if (image.maxHeight > 0) s = min(s, image.maxHeight.toDouble() / height)
        s = min(s, IMAGE_MAX_EDGE.toDouble() / max(width, height))
        s = min(s, 1.0)
        return max(1, (width * s).roundToInt()) to max(1, (height * s).roundToInt())
    }

    /**
     * A PDF page for a [width] by [height] picture, in points: A4 or Letter
     * turned to the picture's way round, or for [PAGE_FIT] the picture's own
     * shape with its longer side as long as an A4 page.
     */
    fun pageSize(page: String, width: Int, height: Int): Pair<Int, Int> {
        val wide = width > height
        return when (page) {
            PAGE_LETTER -> if (wide) LETTER_H to LETTER_W else LETTER_W to LETTER_H
            PAGE_FIT -> when {
                width <= 0 || height <= 0 -> A4_W to A4_H
                wide -> A4_H to max(1, (A4_H.toLong() * height / width).toInt())
                else -> max(1, (A4_H.toLong() * width / height).toInt()) to A4_H
            }
            else -> if (wide) A4_H to A4_W else A4_W to A4_H
        }
    }

    /**
     * Where a [width] by [height] picture goes on a [pageWidth] by
     * [pageHeight] page with a [marginMm] margin: left, top, right and bottom
     * in points, as large as fits, centred, its shape kept.
     */
    fun placement(pageWidth: Int, pageHeight: Int, marginMm: Int, width: Int, height: Int): FloatArray {
        val margin = (marginMm.coerceIn(0, MAX_MARGIN_MM) * POINTS_PER_MM).toFloat()
            .coerceAtMost(min(pageWidth, pageHeight) / 4f)
        val boxW = pageWidth - 2 * margin
        val boxH = pageHeight - 2 * margin
        if (width <= 0 || height <= 0) return floatArrayOf(margin, margin, margin + boxW, margin + boxH)
        val s = min(boxW / width, boxH / height)
        val w = width * s
        val h = height * s
        val left = (pageWidth - w) / 2f
        val top = (pageHeight - h) / 2f
        return floatArrayOf(left, top, left + w, top + h)
    }
}
