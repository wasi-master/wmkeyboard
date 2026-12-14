@file:OptIn(ExperimentalSerializationApi::class)

package com.wasimaster.wmkeyboard.core.layout

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.CompositeEncoder
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Labels for the texts a key types other than by its tap (issue #1609).
 *
 * In a file, an entry of `longPress`, `shiftLongPress`, `flick` or `flickShift`
 * may be a plain string or `{"label": "…", "text": "…"}`: what the key draws for
 * the entry, and what it types. An Urdu popup needs it to tell ہ from ە, which look alike on
 * their own and need a joiner beside them to look different; typed, the joiner
 * would be a stray invisible character in the user's text.
 *
 * In memory those stay the plain lists and maps of typed text they have
 * always been, and the labels sit beside them in [Key.textLabels], by text. A
 * hundred places read, filter, sort and add to those lists, all of them asking
 * what is typed; keyed by text, a label follows its entry through every one of
 * them, and only what draws an entry has to know that labels exist.
 *
 * That makes the label a property of the text on that key: a text listed both
 * as an alternate and as a flick is drawn the same in both.
 */
object KeyTexts {
    const val LABEL = "label"
    const val TEXT = "text"

    /** The [Key] properties whose texts may carry a label. */
    const val LONG_PRESS = "longPress"
    const val SHIFT_LONG_PRESS = "shiftLongPress"
    const val FLICK = "flick"
    const val FLICK_SHIFT = "flickShift"
}

/** What the layout draws for [text] on this key, or null when it is drawn as itself. */
fun Key.labelOf(text: String): String? =
    if (textLabels.isEmpty()) null else textLabels[text]?.takeIf { it.isNotEmpty() }

/** What Shift types on this key, or null when Shift only changes the case of its text. */
val Key.shiftTyped: String? get() = shiftText ?: shiftLabel

/** What this key draws while Shift is on, or null when Shift only changes the case of its label. */
val Key.shiftDrawn: String? get() = shiftLabel ?: shiftText

/** This key with [label] drawn for [text], or with no label of its own for it when [label] is blank or the text itself. */
fun Key.withTextLabel(text: String, label: String?): Key {
    val kept = label?.takeIf { it.isNotBlank() && it != text }
    if (kept == labelOf(text)) return this
    return copy(textLabels = if (kept == null) textLabels - text else textLabels + (text to kept))
}

/**
 * Reads and writes a [Key], with the labels its texts may carry; see [KeyTexts].
 *
 * The key itself is read and written by its generated serializer. This hands
 * that serializer a decoder or an encoder which does one thing differently: for
 * the properties that may hold labelled entries, it takes the labels out
 * into [Key.textLabels], or puts them back. Reading stays a single pass, with no
 * tree built for the key, because the keys are most of a layout file and the
 * layouts in use are read as the keyboard starts. A key with no labels is
 * written by the generated serializer alone, byte for byte as before.
 */
object KeySerializer : KSerializer<Key> {

    override val descriptor: SerialDescriptor
        get() = Key.generatedSerializer().descriptor

    override fun deserialize(decoder: Decoder): Key {
        val labels = LinkedHashMap<String, String>()
        val key = Key.generatedSerializer().deserialize(LabelReader(decoder, labels))
        return if (labels.isEmpty()) key else key.copy(textLabels = labels)
    }

    override fun serialize(encoder: Encoder, value: Key) {
        val target = if (value.textLabels.isEmpty()) encoder else LabelWriter(encoder, value.textLabels)
        Key.generatedSerializer().serialize(target, value)
    }
}

/** The serializer of the property called [name], taking labels out into or in from [labels], or null for every other one. */
private fun labelledSerializer(name: String, labels: MutableMap<String, String>?, known: Map<String, String>): KSerializer<*>? =
    when (name) {
        KeyTexts.LONG_PRESS, KeyTexts.SHIFT_LONG_PRESS -> ListSerializer(LabelledTextSerializer(labels, known))
        KeyTexts.FLICK, KeyTexts.FLICK_SHIFT ->
            MapSerializer(FlickDirection.serializer(), LabelledTextSerializer(labels, known))
        else -> null
    }

/**
 * One text that may carry a label: a string, or an object with a `text` and a
 * `label`. Labels read go into [found]; labels written come from [known].
 */
private class LabelledTextSerializer(
    private val found: MutableMap<String, String>?,
    private val known: Map<String, String>,
) : KSerializer<String> {

    override val descriptor: SerialDescriptor get() = String.serializer().descriptor

    override fun deserialize(decoder: Decoder): String {
        val json = decoder as? JsonDecoder ?: return decoder.decodeString()
        val element = json.decodeJsonElement()
        // Anything else fails the file the way it always has: a number or a
        // null where a text belongs is a mistake, not a label.
        if (element !is JsonObject) return element.string("an entry")
        val label = element[KeyTexts.LABEL]?.takeIf { it !is JsonNull }?.string(KeyTexts.LABEL)
        val text = element[KeyTexts.TEXT]?.takeIf { it !is JsonNull }?.string(KeyTexts.TEXT) ?: label.orEmpty()
        if (!label.isNullOrEmpty() && label != text) found?.put(text, label)
        return text
    }

    override fun serialize(encoder: Encoder, value: String) {
        val label = known[value]?.takeIf { it.isNotEmpty() && it != value }
        if (label == null || encoder !is JsonEncoder) {
            encoder.encodeString(value)
        } else {
            encoder.encodeJsonElement(
                buildJsonObject {
                    put(KeyTexts.LABEL, label)
                    put(KeyTexts.TEXT, value)
                },
            )
        }
    }

    private fun JsonElement.string(what: String): String =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: throw SerializationException("Expected a string for $what, not $this")
}

private class LabelReader(
    private val inner: Decoder,
    private val labels: MutableMap<String, String>,
) : Decoder by inner {

    override fun beginStructure(descriptor: SerialDescriptor): CompositeDecoder {
        val composite = inner.beginStructure(descriptor)
        return object : CompositeDecoder by composite {
            override fun <T> decodeSerializableElement(
                descriptor: SerialDescriptor,
                index: Int,
                deserializer: DeserializationStrategy<T>,
                previousValue: T?,
            ): T {
                val labelled = labelledSerializer(descriptor.getElementName(index), labels, emptyMap())
                // The same shape as the generated serializer's own, with the
                // labels taken out on the way past.
                @Suppress("UNCHECKED_CAST")
                val reader = labelled as DeserializationStrategy<T>? ?: deserializer
                return composite.decodeSerializableElement(descriptor, index, reader, previousValue)
            }
        }
    }
}

private class LabelWriter(
    private val inner: Encoder,
    private val labels: Map<String, String>,
) : Encoder by inner {

    override fun beginStructure(descriptor: SerialDescriptor): CompositeEncoder {
        val composite = inner.beginStructure(descriptor)
        return object : CompositeEncoder by composite {
            override fun <T> encodeSerializableElement(
                descriptor: SerialDescriptor,
                index: Int,
                serializer: SerializationStrategy<T>,
                value: T,
            ) {
                val labelled = labelledSerializer(descriptor.getElementName(index), null, labels)
                @Suppress("UNCHECKED_CAST")
                val writer = labelled as SerializationStrategy<T>? ?: serializer
                composite.encodeSerializableElement(descriptor, index, writer, value)
            }
        }
    }
}

/**
 * A short name for a text that draws nothing, or null for one that can be seen.
 *
 * A joiner, a direction mark or a variation selector on a key, in a popup or in
 * a corner is otherwise an empty space nobody can tell from a gap (issues #489
 * and #1609). The names are Unicode's own abbreviations.
 */
fun invisibleCharacterName(text: String): String? {
    if (text.isEmpty() || text.length > 2 || text.codePointCount(0, text.length) != 1) return null
    val code = text.codePointAt(0)
    INVISIBLE_NAMES[code]?.let { return it }
    return when (code) {
        in 0xFE00..0xFE0F -> "VS${code - 0xFE00 + 1}"
        in 0xE0100..0xE01EF -> "VS${code - 0xE0100 + 17}"
        else -> null
    }
}

/** [invisibleCharacterName], and a name or a sign for a space of any width. */
fun blankCharacterName(text: String): String? =
    invisibleCharacterName(text) ?: text.singleOrNull()?.let { SPACE_NAMES[it.code] }

private val INVISIBLE_NAMES: Map<Int, String> = mapOf(
    0x00AD to "SHY",
    0x034F to "CGJ",
    0x061C to "ALM",
    0x115F to "HCF",
    0x1160 to "HJF",
    0x17B4 to "KIVAQ",
    0x17B5 to "KIVAA",
    0x180B to "FVS1",
    0x180C to "FVS2",
    0x180D to "FVS3",
    0x180E to "MVS",
    0x180F to "FVS4",
    0x200B to "ZWSP",
    0x200C to "ZWNJ",
    0x200D to "ZWJ",
    0x200E to "LRM",
    0x200F to "RLM",
    0x2028 to "LSEP",
    0x2029 to "PSEP",
    0x202A to "LRE",
    0x202B to "RLE",
    0x202C to "PDF",
    0x202D to "LRO",
    0x202E to "RLO",
    0x2060 to "WJ",
    0x2061 to "FA",
    0x2062 to "IT",
    0x2063 to "IS",
    0x2064 to "IP",
    0x2066 to "LRI",
    0x2067 to "RLI",
    0x2068 to "FSI",
    0x2069 to "PDI",
    0x206A to "ISS",
    0x206B to "ASS",
    0x206C to "IAFS",
    0x206D to "AAFS",
    0x206E to "NADS",
    0x206F to "NODS",
    0x3164 to "HF",
    0xFEFF to "ZWNBSP",
    0xFFA0 to "HWHF",
    0xFFF9 to "IAA",
    0xFFFA to "IAS",
    0xFFFB to "IAT",
)

private val SPACE_NAMES: Map<Int, String> = mapOf(
    0x0009 to "⇥",
    0x000A to "↵",
    0x0020 to "␣",
    0x00A0 to "NBSP",
    0x2000 to "NQSP",
    0x2001 to "MQSP",
    0x2002 to "ENSP",
    0x2003 to "EMSP",
    0x2004 to "3/MSP",
    0x2005 to "4/MSP",
    0x2006 to "6/MSP",
    0x2007 to "FSP",
    0x2008 to "PSP",
    0x2009 to "THSP",
    0x200A to "HSP",
    0x202F to "NNBSP",
    0x205F to "MMSP",
    0x3000 to "IDSP",
)
