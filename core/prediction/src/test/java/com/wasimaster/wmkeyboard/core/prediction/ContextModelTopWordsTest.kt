package com.wasimaster.wmkeyboard.core.prediction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** [ContextModel.topWords] remembers its answer: what it says must still be what a model just opened says. */
class ContextModelTopWordsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file: File by lazy { folder.newFile("tiny.wmlm").apply { writeBytes(tinyModel()) } }

    private fun open(): ContextModel = requireNotNull(ContextModel.open(file)) { "the tiny model opens" }

    /** What a model that has answered nothing yet says after [words]. */
    private fun fresh(words: List<String>, k: Int, floor: Float = ContextModel.NEXT_WORD_FLOOR): List<Pair<String, Float>> {
        val model = open()
        model.setContext(words)
        return model.topWords(k, floor).also { model.close() }
    }

    @Test fun aShorterAnswerIsTheFrontOfALongerOne() {
        val model = open()
        val sentence = listOf("w3", "w8")
        model.setContext(sentence)
        // More than is remembered, then every size that is, asked for out of order.
        for (k in listOf(5, 24, 5, 1, 24, 30, 24, 7, 0, 200)) {
            assertEquals("$k words", fresh(sentence, k), model.topWords(k))
        }
        assertEquals(24, model.topWords(24).size)
        model.close()
    }

    @Test fun theAnswerIsKeptUntilTheSentenceChanges() {
        val model = open()
        model.setContext(listOf("w3"))
        val first = model.topWords(5)
        assertSame(first[0], model.topWords(24)[0])
        model.setContext(listOf("w3", "w40"))
        val second = model.topWords(5)
        assertNotSame(first[0], second[0])
        assertNotEquals(first, second)
        assertEquals(fresh(listOf("w3", "w40"), 5), second)
        model.setContext(listOf("w3"))
        assertEquals(first, model.topWords(5))
        model.close()
    }

    @Test fun anotherFloorIsAnotherAnswer() {
        val sentence = listOf("w12")
        val model = open()
        model.setContext(sentence)
        val all = model.topWords(24)
        val floor = all[3].second
        assertEquals(all.filter { it.second >= floor }, model.topWords(24, floor))
        assertEquals(all, model.topWords(24))
        model.close()
    }

    @Test fun askingInPassingLeavesTheAnswer() {
        val sentence = listOf("w3", "w8")
        val model = open()
        model.setContext(sentence)
        for (before in listOf(true, false)) {
            if (before) model.topWords(5)
            model.phrase(maxWords = 2, minProb = 0f)
            model.revise(listOf("w1"), listOf("w2", "w4"), listOf("w5"), margin = 100f)
            model.scoresSpelled(listOf("w9", "nothing"))
            assertEquals(fresh(sentence, 24), model.topWords(24))
            model.setContext(sentence)
        }
        model.close()
    }

    @Test fun aClosedModelSaysNothing() {
        val model = open()
        model.setContext(listOf("w3"))
        assertEquals(5, model.topWords(5).size)
        model.close()
        assertTrue(model.topWords(5).isEmpty())
    }

    /** A small model the way the exporter writes one, as in wm-engine's own tests: one layer, sixteen specials, [WORDS] words. */
    private fun tinyModel(): ByteArray {
        val (d, ff, ctx) = Triple(4, 8, 8)
        val vocab = SPECIALS.size + WORDS
        val data = ByteArrayOutputStream()
        val tensors = ArrayList<String>()
        fun add(name: String, vararg shape: Int, bytes: ByteArray) {
            val type = if (shape.size == 2 && name != "pos") "i8" else "f32"
            tensors += """{"name":"$name","shape":[${shape.joinToString(",")}],"dtype":"$type",""" +
                """"offset":${data.size()},"bytes":${bytes.size}}"""
            data.write(bytes)
            while (data.size() % 4 != 0) data.write(0)
        }
        fun floats(n: Int, value: (Int) -> Float): ByteArray =
            ByteBuffer.allocate(n * 4).order(ByteOrder.LITTLE_ENDIAN).apply { repeat(n) { putFloat(value(it)) } }.array()
        fun matrix(name: String, rows: Int, cols: Int) =
            add(name, rows, cols, bytes = ByteArray(rows * cols) { (it * 7 % 13 - 6).toByte() } + floats(rows) { 0.05f })
        fun ones(name: String, n: Int) = add(name, n, bytes = floats(n) { 1f })
        fun small(name: String, n: Int) = add(name, n, bytes = floats(n) { it % 3 * 0.01f })
        matrix("emb", vocab, d)
        add("pos", ctx, d, bytes = floats(ctx * d) { it % 3 * 0.01f })
        small("out_bias", vocab)
        ones("l0.ln1.w", d)
        small("l0.ln1.b", d)
        matrix("l0.qkv.w", 3 * d, d)
        small("l0.qkv.b", 3 * d)
        matrix("l0.o.w", d, d)
        small("l0.o.b", d)
        ones("l0.ln2.w", d)
        small("l0.ln2.b", d)
        matrix("l0.w1.w", ff, d)
        small("l0.w1.b", ff)
        matrix("l0.w2.w", d, ff)
        small("l0.w2.b", d)
        ones("ln.w", d)
        small("ln.b", d)
        val header = (
            """{"d":$d,"layers":1,"heads":2,"ff":$ff,"ctx":$ctx,"vocab":$vocab,"name":"tiny","langs":["en"],""" +
                """"tensors":[${tensors.joinToString(",")}]}"""
            ).toByteArray()
        val out = ByteArrayOutputStream()
        fun int(value: Int) = out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array())
        fun pad() {
            while (out.size() % 4 != 0) out.write(0)
        }
        out.write("WMLM".toByteArray())
        int(1)
        int((header.size + 3) / 4 * 4)
        out.write(header)
        pad()
        int(vocab)
        for (word in SPECIALS + List(WORDS) { "w$it" }) {
            val text = word.toByteArray()
            out.write(byteArrayOf(text.size.toByte(), 0))
            out.write(text)
        }
        pad()
        data.writeTo(out)
        return out.toByteArray()
    }

    private companion object {
        /** More than [ContextModel.topWords] remembers, so its answers are cut short. */
        const val WORDS = 60

        val SPECIALS = listOf(
            "<pad>", "<s>", "</s>", "<unk>", "<num>", "<reg:neutral>", "<reg:casual>", "<reg:formal>", "<field:other>",
            "<field:chat>", "<field:email>", "<field:search>", "<lang:0>", "<lang:1>", "<lang:2>", "<lang:3>",
        )
    }
}
