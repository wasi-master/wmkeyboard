package com.wasimaster.wmkeyboard.core.localllm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Reading MediaTek's Neuron version refusal out of the log (#1674). */
class NeuronMismatchTest {

    private val logLine = "12-02 09:16:08.379 E/tflite  (12345): Incompatible Neuron SDK major version: " +
        "bytecode compiled with 9.2.1, but runtime is 8.2.31"

    @Test fun readsBothVersionsFromLiteRtsLine() {
        assertEquals(NeuronMismatch.Versions("9.2.1", "8.2.31"), NeuronMismatch.parse(logLine))
    }

    @Test fun theLastMismatchInTheLogWins() {
        val older = logLine.replace("9.2.1", "8.0.0").replace("8.2.31", "7.1.0")
        assertEquals(NeuronMismatch.Versions("9.2.1", "8.2.31"), NeuronMismatch.parse("$older\nsomething else\n$logLine\n"))
    }

    @Test fun otherFailuresAreNoMismatch() {
        assertNull(NeuronMismatch.parse(null))
        assertNull(NeuronMismatch.parse(""))
        assertNull(NeuronMismatch.parse("LiteRtLmJniException: Failed to create engine: Neuron SDK major version mismatch"))
        assertNull(NeuronMismatch.parse("E/tflite: Failed to finish compilation"))
    }

    @Test fun storedVersionsBelongToTheirModelOnly() {
        val key = "google/x/y:17/AB12|1764660000000|1020411904|/data/user/0/app/files/models/gemma3-1b/g_mt6993.litertlm"
        val versions = NeuronMismatch.Versions("9.2.1", "8.2.31")
        val line = NeuronMismatch.encode(key, versions)
        assertEquals(versions, NeuronMismatch.decode(line, key))
        assertEquals(versions, NeuronMismatch.decode("$line\n", key))
        assertNull(NeuronMismatch.decode(line, key.replace("gemma3-1b", "gemma3-270m")))
        assertNull(NeuronMismatch.decode("", key))
        assertNull(NeuronMismatch.decode("$key\t9.2.1", key))
    }
}
