package com.wasimaster.wmkeyboard.core.imagegen

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which CPUs the first build of libwmimagegen crashes on: i8mm without SVE. */
class ImageGenCpuTest {

    @Test
    fun snapdragonWithoutSveNeedsTheFixedBuild() {
        assertTrue(
            ImageGenNative.needsSveFreeBuild(
                listOf(
                    "processor\t: 0",
                    "Features\t: fp asimd aes crc32 atomics fphp asimdhp asimddp i8mm bf16",
                    "CPU implementer\t: 0x51",
                ),
            ),
        )
    }

    @Test
    fun otherCpusRunEitherBuild() {
        assertFalse(ImageGenNative.needsSveFreeBuild(listOf("Features\t: fp asimd asimddp sve sve2 i8mm")))
        assertFalse(ImageGenNative.needsSveFreeBuild(listOf("Features\t: fp asimd aes crc32 atomics asimddp")))
        assertFalse(ImageGenNative.needsSveFreeBuild(emptyList()))
    }
}
