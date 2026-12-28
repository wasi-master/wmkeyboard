package com.wasimaster.wmkeyboard.core.voice.sherpa

import com.wasimaster.wmkeyboard.core.voice.executorch.SherpaKind
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A model the user brings is read before sherpa-onnx sees it, which exits the
 * process on one it cannot run. The shapes and metadata are those of k2-fsa's
 * exports of GigaAM v4, Parakeet and X-ASR.
 */
class SherpaModelCheckTest {

    private val dir: File = Files.createTempDirectory("sherpacheck").toFile()

    @After fun tearDown() {
        dir.deleteRecursively()
    }

    private class Proto {
        private val out = ByteArrayOutputStream()
        val bytes: ByteArray get() = out.toByteArray()

        private fun varint(value: Long) {
            var left = value
            while (left ushr 7 != 0L) {
                out.write(((left and 0x7F) or 0x80).toInt())
                left = left ushr 7
            }
            out.write(left.toInt())
        }

        fun number(field: Int, value: Long) = apply {
            varint((field shl 3).toLong())
            varint(value)
        }

        fun bytes(field: Int, value: ByteArray) = apply {
            varint(((field shl 3) or 2).toLong())
            varint(value.size.toLong())
            out.write(value)
        }

        fun text(field: Int, value: String) = bytes(field, value.toByteArray())
        fun message(field: Int, value: Proto) = bytes(field, value.bytes)
    }

    /** An ONNX file with nothing in it but what is checked, and [weights] bytes to step over. */
    private fun onnx(
        name: String,
        metadata: Map<String, String> = emptyMap(),
        inputs: List<List<Long?>>,
        outputs: List<List<Long?>>,
        weights: Int = 50_000,
    ): File {
        fun value(name: String, dims: List<Long?>): Proto {
            val shape = Proto()
            for (dim in dims) shape.message(1, if (dim == null) Proto().text(2, "N") else Proto().number(1, dim))
            return Proto().text(1, name).message(2, Proto().message(1, Proto().number(1, 1).message(2, shape)))
        }
        val graph = Proto().text(2, "graph").message(5, Proto().bytes(9, ByteArray(weights) { 0x7F }))
        inputs.forEachIndexed { i, dims -> graph.message(11, value("in$i", dims)) }
        outputs.forEachIndexed { i, dims -> graph.message(12, value("out$i", dims)) }
        val model = Proto().number(1, 8).message(7, graph)
        for ((key, value) in metadata) model.message(14, Proto().text(1, key).text(2, value))
        return File(dir, name).apply { writeBytes(model.bytes) }
    }

    private fun tokens(count: Int, last: String = "<blk>"): File = File(dir, "tokens.txt").apply {
        writeText((0 until count).joinToString("\n") { i -> if (i == count - 1) "$last $i" else "p$i $i" } + "\n")
    }

    private val gigaam = mapOf(
        "vocab_size" to "1024", "pred_rnn_layers" to "1", "pred_hidden" to "320", "normalize_type" to "",
        "subsampling_factor" to "4", "model_type" to "EncDecRNNTBPEModel", "is_giga_am" to "1",
    )

    private val parakeet = mapOf(
        "vocab_size" to "1024", "pred_rnn_layers" to "1", "pred_hidden" to "640", "normalize_type" to "per_feature",
        "subsampling_factor" to "8", "model_type" to "EncDecHybridRNNTCTCBPEModel",
        "url" to "https://huggingface.co/parakeet-tdt_ctc-110m",
    )

    private fun nemo(metadata: Map<String, String>, mels: Long, scores: Long?, extraInputs: Int = 0): List<File> = listOf(
        onnx(
            "encoder.int8.onnx", metadata,
            listOf(listOf(null, mels, null), listOf<Long?>(null)) + List(extraInputs) { listOf(null, 17L) },
            listOf(listOf(null, null, null), listOf(null)),
        ),
        onnx("decoder.onnx", emptyMap(), listOf(listOf(null, 1L)), listOf(listOf(null, 320L, 1L))),
        onnx("joiner.onnx", emptyMap(), listOf(listOf(null, 768L, 1L), listOf(null, 320L, 1L)), listOf(listOf(null, 1L, 1L, scores))),
    )

    @Test
    fun `gigaam and parakeet are offline transducers`() {
        assertEquals(SherpaKind.TRANSDUCER, SherpaModelCheck.offlineKind(nemo(gigaam, 64, 1025) + tokens(1025)))
        assertEquals(SherpaKind.TRANSDUCER, SherpaModelCheck.offlineKind(nemo(parakeet, 80, 1030) + tokens(1025)))
        val wide = parakeet + ("feat_dim" to "128")
        assertEquals(SherpaKind.TRANSDUCER, SherpaModelCheck.offlineKind(nemo(wide, 128, 1030) + tokens(1025)))
    }

    @Test
    fun `a model sherpa-onnx would exit on is refused`() {
        // Another model's vocabulary, and one whose blank is not last.
        assertNull(SherpaModelCheck.offlineKind(nemo(gigaam, 64, 1025) + tokens(1024)))
        assertNull(SherpaModelCheck.offlineKind(nemo(gigaam, 64, 1025) + tokens(1025, last = "<b>")))
        // A TDT joiner without the metadata that says so, and the other way about.
        assertNull(SherpaModelCheck.offlineKind(nemo(gigaam, 64, 1030) + tokens(1025)))
        assertNull(SherpaModelCheck.offlineKind(nemo(parakeet, 80, 1025) + tokens(1025)))
        // No metadata, a missing count, and a kind it has no loader for.
        assertNull(SherpaModelCheck.offlineKind(nemo(emptyMap(), 64, 1025) + tokens(1025)))
        assertNull(SherpaModelCheck.offlineKind(nemo(gigaam - "pred_hidden", 64, 1025) + tokens(1025)))
        assertNull(SherpaModelCheck.offlineKind(nemo(gigaam + ("model_type" to "tiny"), 64, 1025) + tokens(1025)))
    }

    @Test
    fun `a streaming encoder, or one fed other features, is refused`() {
        assertNull(SherpaModelCheck.offlineKind(nemo(gigaam, 64, 1025, extraInputs = 3) + tokens(1025)))
        assertNull(SherpaModelCheck.offlineKind(nemo(parakeet, 128, 1030) + tokens(1025)))
    }

    @Test
    fun `an offline zipformer needs its decoder's metadata`() {
        fun files(decoder: Map<String, String>) = listOf(
            onnx(
                "encoder-epoch-99-avg-1.int8.onnx", mapOf("model_type" to "zipformer2", "version" to "1"),
                listOf(listOf(null, null, 80L), listOf(null)), listOf(listOf(null, null, 512L), listOf(null)),
            ),
            onnx("decoder-epoch-99-avg-1.onnx", decoder, listOf(listOf(null, 2L)), listOf(listOf(null, 512L))),
            onnx("joiner-epoch-99-avg-1.int8.onnx", emptyMap(), listOf(listOf(null, 512L)), listOf(listOf(null, 50L))),
        )
        val described = mapOf("vocab_size" to "50", "context_size" to "2")
        assertEquals(SherpaKind.TRANSDUCER, SherpaModelCheck.offlineKind(files(described) + tokens(50)))
        assertNull(SherpaModelCheck.offlineKind(files(emptyMap()) + tokens(50)))
        assertNull(SherpaModelCheck.offlineKind(files(described) + tokens(49)))
    }

    @Test
    fun `a NeMo CTC model is one, another single model is not`() {
        val described = mapOf("model_type" to "EncDecCTCModelBPE", "vocab_size" to "1024", "subsampling_factor" to "8")
        fun files(metadata: Map<String, String>) = listOf(
            onnx("model.int8.onnx", metadata, listOf(listOf(null, 80L, null), listOf(null)), listOf(listOf(null, null, 1025L))),
        )
        assertEquals(SherpaKind.NEMO_CTC, SherpaModelCheck.offlineKind(files(described) + tokens(1025)))
        assertNull(SherpaModelCheck.offlineKind(files(described + ("model_type" to "sense_voice")) + tokens(1025)))
        assertNull(SherpaModelCheck.offlineKind(files(described) + tokens(1025, last = "zz")))
        assertNull(SherpaModelCheck.offlineKind(files(described)))
    }

    @Test
    fun `a file that is not a model is refused rather than read`() {
        val text = File(dir, "model.onnx").apply { writeText("not a model at all, only words") }
        assertNull(OnnxFile.read(text))
        assertNull(SherpaModelCheck.offlineKind(listOf(text, tokens(4))))
    }

    @Test
    fun `a vocabulary line of three fields is one sherpa-onnx exits on`() {
        assertNull(SherpaModelCheck.Vocabulary.parse(sequenceOf("a 0", "b c 1")))
        assertEquals(mapOf(0 to "a", 1 to " "), SherpaModelCheck.Vocabulary.parse(sequenceOf("a 0", " 1", ""))!!.ids)
    }
}
