package com.wasimaster.wmkeyboard.app

import androidx.compose.ui.unit.Constraints
import org.junit.Assert.*
import org.junit.Test

class GroupSkeletonTest {
    @Test fun smallGroupsKeepTheirOriginalHeight() {
        for (rows in 0..48) assertEquals(rows, boundedSkeletonRows(rows))
    }

    @Test fun `original 1500 row import reproduces the recorded constraint crash`() {
        // 1500 imported rows minus the 12 eager rows leaves this placeholder.
        val originalPixels = kotlin.math.round((1488 * 72 + 1487 * 3 + 16) * 3.5f).toInt()
        assertEquals(390646, originalPixels)
        try {
            Constraints.fixedHeight(originalPixels)
            fail("The original placeholder must exceed Compose's constraint encoding")
        } catch (_: IllegalArgumentException) { }
        Constraints.fixedHeight((boundedSkeletonRows(1488) * 75 * 3.5f).toInt())
    }
    @Test fun `large placeholder dimensions remain representable on high density screens`() {
        for (count in listOf(0, 1, 1500, Int.MAX_VALUE)) for (density in listOf(1f, 3.5f, 6f)) {
            val rows = boundedSkeletonRows(count)
            val pixels = ((32 + rows * 75 + 16) * density).toInt()
            val constraints = Constraints.fixedHeight(pixels)
            assertEquals(pixels, constraints.maxHeight)
        }
    }
}
