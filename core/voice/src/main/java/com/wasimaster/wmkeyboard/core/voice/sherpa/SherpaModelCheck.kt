package com.wasimaster.wmkeyboard.core.voice.sherpa

import com.wasimaster.wmkeyboard.core.voice.executorch.SherpaKind
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

// ModelProto's and GraphProto's field numbers, from onnx.proto.
private const val GRAPH = 7
private const val METADATA_PROPS = 14
private const val GRAPH_INPUT = 11
private const val GRAPH_OUTPUT = 12

/** Longer than any metadata value sherpa-onnx's exports write. */
private const val MAX_TEXT = 1L shl 20

/**
 * What an ONNX file says about itself, read without ONNX Runtime: its
 * metadata and the shapes of its inputs and outputs. The weights in between,
 * which are nearly all of the file, are stepped over by their length, so a
 * model of hundreds of megabytes takes a few hundred small reads.
 */
internal class OnnxFile(
    val metadata: Map<String, String>,
    /** Each input's dimensions, null for one the file leaves open. */
    val inputs: List<List<Long?>>,
    val outputs: List<List<Long?>>,
) {
    /** [key] as sherpa-onnx takes it: a whole number, not negative. Null for anything else. */
    fun count(key: String): Int? = metadata[key]?.trim()?.toIntOrNull()?.takeIf { it >= 0 }

    companion object {
        /** [file] read, or null when it is not an ONNX model. */
        fun read(file: File): OnnxFile? = try {
            RandomAccessFile(file, "r").use { Parser(it).model() }
        } catch (_: IOException) {
            null
        }
    }

    /** Just enough protobuf to read a ModelProto. */
    private class Parser(private val file: RandomAccessFile) {
        private val size = file.length()
        private val buffer = ByteArray(1 shl 14)
        private var start = 0L
        private var held = 0
        private var at = 0L

        fun model(): OnnxFile {
            val metadata = HashMap<String, String>()
            val inputs = ArrayList<List<Long?>>()
            val outputs = ArrayList<List<Long?>>()
            fields(size, message = { field, end ->
                when (field) {
                    GRAPH -> fields(end, message = { part, partEnd ->
                        when (part) {
                            GRAPH_INPUT -> inputs.add(shape(partEnd))
                            GRAPH_OUTPUT -> outputs.add(shape(partEnd))
                        }
                    })
                    METADATA_PROPS -> {
                        var key = ""
                        var value = ""
                        fields(end, message = { part, partEnd ->
                            when (part) {
                                1 -> key = text(partEnd)
                                2 -> value = text(partEnd)
                            }
                        })
                        metadata[key] = value
                    }
                }
            })
            if (inputs.isEmpty() || outputs.isEmpty()) throw IOException("no graph")
            return OnnxFile(metadata, inputs, outputs)
        }

        /** A ValueInfoProto's dimensions: type (2), tensor_type (1), shape (2), dim (1), dim_value (1). */
        private fun shape(end: Long): List<Long?> {
            val dims = ArrayList<Long?>()
            fields(end, message = { a, typeEnd ->
                if (a == 2) fields(typeEnd, message = { b, tensorEnd ->
                    if (b == 1) fields(tensorEnd, message = { c, shapeEnd ->
                        if (c == 2) fields(shapeEnd, message = { d, dimEnd ->
                            if (d == 1) {
                                var value: Long? = null
                                fields(dimEnd, message = { _, _ -> }, number = { e, n -> if (e == 1) value = n })
                                dims.add(value)
                            }
                        })
                    })
                })
            })
            return dims
        }

        /**
         * Walks the fields up to [end]: [message] gets a length-delimited
         * field's number and where it ends, and may read into it or not;
         * [number] a varint's number and value.
         */
        private fun fields(end: Long, message: (Int, Long) -> Unit, number: (Int, Long) -> Unit = { _, _ -> }) {
            while (at < end) {
                val tag = varint()
                val field = (tag ushr 3).toInt()
                when ((tag and 7L).toInt()) {
                    0 -> number(field, varint())
                    1 -> at += 8
                    2 -> {
                        val length = varint()
                        if (length < 0 || length > end - at) throw IOException("a field runs past its end")
                        val fieldEnd = at + length
                        message(field, fieldEnd)
                        at = fieldEnd
                    }
                    5 -> at += 4
                    else -> throw IOException("not protobuf")
                }
            }
        }

        private fun text(end: Long): String {
            val length = end - at
            if (length > MAX_TEXT) return ""
            return String(ByteArray(length.toInt()) { byte().toByte() }, Charsets.UTF_8)
        }

        private fun varint(): Long {
            var out = 0L
            var shift = 0
            while (shift < 64) {
                val b = byte()
                out = out or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) return out
                shift += 7
            }
            throw IOException("not protobuf")
        }

        private fun byte(): Int {
            if (at < start || at >= start + held) {
                if (at >= size) throw EOFException()
                file.seek(at)
                held = file.read(buffer)
                start = at
                if (held <= 0) throw EOFException()
            }
            return buffer[(at++ - start).toInt()].toInt() and 0xFF
        }
    }
}

/**
 * Whether a whole-phrase model the user brings is one sherpa-onnx loads
 * (#1940, #1978). sherpa-onnx exits the process on a model whose metadata or
 * vocabulary is not what it expects, and that process is the keyboard, so
 * everything it checks is checked here first, as sherpa-onnx 2.0.1 does in
 * offline-transducer-nemo-model.cc, offline-transducer-model.cc,
 * offline-nemo-enc-dec-ctc-model.cc and the recognizers around them.
 */
internal object SherpaModelCheck {

    private val NEMO_TRANSDUCERS = setOf("EncDecHybridRNNTCTCBPEModel", "EncDecRNNTBPEModel")
    private val ICEFALL_TRANSDUCERS = setOf("conformer", "zipformer", "zipformer2")
    private val NEMO_CTC = setOf("EncDecCTCModelBPE", "EncDecCTCModel", "EncDecHybridRNNTCTCBPEModel")
    private val CTC_BLANKS = listOf("<blk>", "<eps>", "<blank>")

    /** The mel bands the keyboard's bridge asks for, and GigaAM's own, which sherpa-onnx puts in their place. */
    private const val MELS = 80
    private const val GIGA_AM_MELS = 64

    /**
     * How sherpa-onnx runs [files], an offline transducer's encoder, decoder,
     * joiner and tokens.txt or a NeMo CTC model and its tokens.txt; null when
     * it would not. Blocking.
     */
    fun offlineKind(files: List<File>): SherpaKind? {
        val vocabulary = files.firstOrNull { it.name == "tokens.txt" }?.let { Vocabulary.read(it) } ?: return null
        fun graph(part: String): OnnxFile? =
            files.firstOrNull { it.name.startsWith(part) && it.name.endsWith(".onnx") }?.let(OnnxFile::read)
        if (files.any { it.name.startsWith("joiner") }) {
            val encoder = graph("encoder") ?: return null
            val decoder = graph("decoder") ?: return null
            val joiner = graph("joiner") ?: return null
            return SherpaKind.TRANSDUCER.takeIf { transducerFits(encoder, decoder, joiner, vocabulary) }
        }
        val model = graph("model") ?: return null
        return SherpaKind.NEMO_CTC.takeIf { nemoCtcFits(model, vocabulary) }
    }

    fun transducerFits(encoder: OnnxFile, decoder: OnnxFile, joiner: OnnxFile, vocabulary: Vocabulary): Boolean {
        // A streaming encoder has its caches as inputs too.
        if (encoder.inputs.size != 2 || encoder.outputs.size < 2) return false
        return when (encoder.metadata["model_type"]) {
            in NEMO_TRANSDUCERS -> nemoFits(encoder, joiner, vocabulary)
            in ICEFALL_TRANSDUCERS -> {
                val size = decoder.count("vocab_size") ?: return false
                (decoder.count("context_size") ?: 0) > 0 && vocabulary.covers(size) && bands(encoder, axis = 2, MELS)
            }
            else -> false
        }
    }

    private fun nemoFits(encoder: OnnxFile, joiner: OnnxFile, vocabulary: Vocabulary): Boolean {
        for (key in listOf("subsampling_factor", "pred_rnn_layers", "pred_hidden")) encoder.count(key) ?: return false
        if (!encoder.countOrAbsent("is_giga_am") || !encoder.countOrAbsent("feat_dim")) return false
        // NeMo leaves the blank out of its count; it comes last.
        val size = (encoder.count("vocab_size") ?: return false) + 1
        if (vocabulary.ids.size != size || vocabulary.idOf("<blk>") != size - 1) return false
        val scores = joiner.outputs.first().lastOrNull()
        // A TDT model's joiner also scores how many frames to skip.
        val joined = if ("tdt" in encoder.metadata["url"].orEmpty()) {
            scores == null || scores > size
        } else {
            scores == size.toLong()
        }
        val mels = when {
            (encoder.count("is_giga_am") ?: 0) != 0 -> GIGA_AM_MELS
            else -> encoder.count("feat_dim")?.takeIf { it > 0 } ?: MELS
        }
        return joined && bands(encoder, axis = 1, mels)
    }

    fun nemoCtcFits(model: OnnxFile, vocabulary: Vocabulary): Boolean {
        if (model.metadata["model_type"] !in NEMO_CTC || model.inputs.size != 2) return false
        for (key in listOf("vocab_size", "subsampling_factor")) model.count(key) ?: return false
        if (!model.countOrAbsent("is_giga_am") || CTC_BLANKS.all { vocabulary.idOf(it) == null }) return false
        val scores = model.outputs.first().lastOrNull()
        if (scores != null && !vocabulary.covers(scores.toInt())) return false
        return bands(model, axis = 1, if ((model.count("is_giga_am") ?: 0) != 0) GIGA_AM_MELS else MELS)
    }

    /** [key] is left out or empty, or is a count: sherpa-onnx has a default for the first and exits on a bad one. */
    private fun OnnxFile.countOrAbsent(key: String): Boolean = metadata[key].isNullOrEmpty() || count(key) != null

    /** The features go in with [mels] bands on [axis]; another number would fail in the middle of a phrase. */
    private fun bands(model: OnnxFile, axis: Int, mels: Int): Boolean {
        val expected = model.inputs.first().getOrNull(axis) ?: return true
        return expected == mels.toLong()
    }

    /** A tokens.txt: which piece each id stands for. */
    class Vocabulary(val ids: Map<Int, String>) {

        fun idOf(piece: String): Int? = ids.entries.firstOrNull { it.value == piece }?.key

        /** Every id under [size] has a piece. */
        fun covers(size: Int): Boolean = size > 0 && (0 until size).all { it in ids }

        companion object {
            private val BLANKS = charArrayOf(' ', '\t', '\r', '\u000B', '\u000C')

            /** [file] read, or null for one with a line that is not "piece id": sherpa-onnx exits on it. */
            fun read(file: File): Vocabulary? = file.useLines { parse(it) }

            fun parse(lines: Sequence<String>): Vocabulary? {
                val ids = HashMap<Int, String>()
                for (line in lines) {
                    val fields = line.split(*BLANKS).filter { it.isNotEmpty() }
                    if (fields.isEmpty()) continue
                    if (fields.size > 2) return null
                    val id = fields.last().toIntOrNull() ?: return null
                    // The piece can be the space itself, which leaves the id alone on its line.
                    ids.putIfAbsent(id, if (fields.size == 2) fields[0] else " ")
                }
                return Vocabulary(ids).takeIf { ids.isNotEmpty() }
            }
        }
    }
}
