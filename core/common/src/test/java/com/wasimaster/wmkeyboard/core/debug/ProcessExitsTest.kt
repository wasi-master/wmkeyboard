package com.wasimaster.wmkeyboard.core.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class ProcessExitsTest {

    private class Message {
        val out = ByteArrayOutputStream()

        private fun varint(value: Long) {
            var left = value
            while (left >= 0x80) {
                out.write(((left and 0x7F) or 0x80).toInt())
                left = left ushr 7
            }
            out.write(left.toInt())
        }

        fun number(field: Int, value: Long) = apply {
            varint(field.toLong() shl 3)
            varint(value)
        }

        fun bytes(field: Int, value: ByteArray) = apply {
            varint((field.toLong() shl 3) or 2)
            varint(value.size.toLong())
            out.write(value)
        }

        fun text(field: Int, value: String) = bytes(field, value.toByteArray())

        fun message(field: Int, value: Message) = bytes(field, value.out.toByteArray())
    }

    private fun thread(name: String, vararg functions: String) = Message().text(2, name).apply {
        functions.forEachIndexed { index, function ->
            message(
                4,
                Message().number(1, 0x1a2bL + index).text(4, function).number(5, 12)
                    .text(6, "/data/app/lib/arm64/libwmx.so").text(8, "abc123"),
            )
        }
        // The thread's memory dump, which must never be read out.
        message(5, Message().text(1, "x0").text(3, "typed secret"))
    }

    @Test
    fun `a native crash gives its signal and the crashing thread only`() {
        val record = Message()
            .number(5, 100).number(6, 4242)
            .message(10, Message().number(1, 11).text(2, "SIGSEGV").number(3, 1).text(4, "SEGV_MAPERR"))
            .text(14, "panicked at 'typed secret'")
            .message(16, Message().number(1, 100).message(2, thread("main", "idle")))
            .message(16, Message().number(1, 4242).message(2, thread("glide", "decode", "walk")))
            .out.toByteArray()

        val lines = ProcessExits.nativeFrames(record)

        assertEquals(
            listOf(
                "signal: SIGSEGV SEGV_MAPERR, thread glide",
                "pc 00001a2b libwmx.so (decode+12) abc123",
                "pc 00001a2c libwmx.so (walk+12) abc123",
            ),
            lines,
        )
        assertFalse(lines.any { "secret" in it })
    }

    @Test
    fun `a record that is not a tombstone gives nothing`() {
        assertEquals(emptyList<String>(), ProcessExits.nativeFrames(ByteArray(0)))
        assertEquals(emptyList<String>(), ProcessExits.nativeFrames(byteArrayOf(0x12, 0x7F, 1, 2)))
        assertEquals(emptyList<String>(), ProcessExits.nativeFrames("not a protobuf".toByteArray()))
    }

    @Test
    fun `a force stop is named whoever asked for it`() {
        val app = "com.wasimaster.wmkeyboard"
        listOf(
            "stop $app due to from pid 4321",
            "[FORCE STOP] stop $app due to from pid 4321 (com.example.battery)",
            "[FORCE STOP] stop $app due to a cause only one manufacturer uses",
        ).forEach { assertEquals(it, "force-stopped", ProcessExits.stopName(it)) }
        assertEquals(
            "stopped from the active apps list",
            ProcessExits.stopName("[STOP APP] fully stop $app/0 by user request"),
        )
    }

    @Test
    fun `an ordinary user requested exit is left out`() {
        val app = "com.wasimaster.wmkeyboard"
        listOf(
            null,
            "",
            "remove task",
            "[REMOVE TASK] remove task",
            "[KILL BACKGROUND] kill background",
            "change $app",
            "stop $app due to installPackageLI",
            "[FORCE STOP] stop $app due to pkg removed",
            "stop $app due to clear data",
        ).forEach { assertNull(it, ProcessExits.stopName(it)) }
    }

    @Test
    fun `an exit the keyboard chose is told by its mark`() {
        assertEquals("memory", ProcessExits.ownRestartReason(ProcessExits.ownRestart("memory")))
        assertNull(ProcessExits.ownRestartReason(null))
        assertNull(ProcessExits.ownRestartReason(ByteArray(0)))
        assertNull(ProcessExits.ownRestartReason("something else".toByteArray()))
        // Android refuses a longer one.
        assertTrue(ProcessExits.ownRestart("memory").size <= 128)
    }

    @Test
    fun `the keyboard's own exits are summed up on one line`() {
        assertNull(ProcessExits.ownRestartLine(emptyList()))
        val last = DebugLog.timestamp(3_000L)
        assertEquals(
            "restarted by the keyboard itself: once (Force restart 1), last at $last",
            ProcessExits.ownRestartLine(listOf(3_000L to "user")),
        )
        assertEquals(
            "restarted by the keyboard itself: 3 times (Low memory mode 2, AI model on the GPU 1), last at $last",
            ProcessExits.ownRestartLine(listOf(1_000L to "gpu", 3_000L to "memory", 2_000L to "memory")),
        )
    }

    @Test
    fun `an ANR gives the main thread's frames`() {
        val trace = """
            |----- pid 100 at 2026-11-28 -----
            |"Signal Catcher" daemon prio=10
            |  at other.Thread.run(Thread.java:1)
            |
            |"main" prio=5 tid=1 Blocked
            |  | group="main" sCount=1
            |  at a.b.c(SourceFile:1)
            |  - waiting to lock <0x01> (a java.lang.Object) held by thread 12
            |  native: #00 pc 0001 libc.so
            |
            |"other" prio=5
            |  at d.e.f(SourceFile:2)
        """.trimMargin()

        assertEquals(
            listOf("at a.b.c(SourceFile:1)", "native: #00 pc 0001 libc.so"),
            ProcessExits.mainThreadFrames(trace),
        )
    }
}
