package com.wasimaster.wmkeyboard.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The plug-in keyboard layouts, checked against the Windows ones they are copies of. */
class PhysicalLayoutsTest {

    private val portuguese = PhysicalLayouts.byId("pt_pt")!!

    private fun level(shift: Boolean = false, altGr: Boolean = false, caps: Boolean = false) = { scan: Int ->
        portuguese.textFor(scan, shift = shift, capsLock = caps, altGr = altGr) ?: " "
    }

    private fun row(codes: IntRange, type: (Int) -> String) = codes.joinToString("", transform = type)

    /** Scan codes 2-13, 16-27, 30-40 and 43, 86 and 44-53, read off KBDPO. */
    @Test fun portugueseIsTheWindowsLayout() {
        assertEquals("1234567890'«", row(2..13, level()))
        assertEquals("!\"#$%&/()=?»", row(2..13, level(shift = true)))
        assertEquals(" @£§€ {[]}  ", row(2..13, level(altGr = true)))
        assertEquals("qwertyuiop+\u0301", row(16..27, level()))
        assertEquals("QWERTYUIOP*\u0300", row(16..27, level(shift = true)))
        assertEquals("  €       \u0308]", row(16..27, level(altGr = true)))
        assertEquals("asdfghjklçº\\", row(30..41, level()))
        assertEquals("ASDFGHJKLÇª|", row(30..41, level(shift = true)))
        assertEquals("\u0303zxcvbnm,.-", row(43..53, level()))
        assertEquals("\u0302ZXCVBNM;:_", row(43..53, level(shift = true)))
        assertEquals("<", level()(86))
        assertEquals(">", level(shift = true)(86))
    }

    @Test fun capsLockIsForLettersOnly() {
        assertEquals("Ç", level(caps = true)(39))
        assertEquals("ç", level(caps = true, shift = true)(39))
        assertEquals("º", level(caps = true)(40))
        assertEquals("2", level(caps = true)(3))
        assertEquals("€", level(caps = true, altGr = true)(18))
    }

    @Test fun aKeyOutsideTheBlockIsThePhones() {
        assertNull(portuguese.textFor(59, shift = false, capsLock = false, altGr = false))
        assertNull(PhysicalLayouts.usKeyAt(59))
        assertNull(PhysicalLayouts.usKeyAt(42))
        assertNull(PhysicalLayouts.usKeyAt(86))
    }

    @Test fun scanCodesNameTheirUsKey() {
        assertEquals("1234567890-=", (2..13).map { PhysicalLayouts.usKeyAt(it) }.joinToString(""))
        assertEquals("qwertyuiop[]", (16..27).map { PhysicalLayouts.usKeyAt(it) }.joinToString(""))
        assertEquals("asdfghjkl;'`", (30..41).map { PhysicalLayouts.usKeyAt(it) }.joinToString(""))
        assertEquals("\\zxcvbnm,./", (43..53).map { PhysicalLayouts.usKeyAt(it) }.joinToString(""))
    }

    @Test fun everyLayoutIsFoundByItsId() {
        for (layout in PhysicalLayouts.all) assertNotNull(PhysicalLayouts.byId(layout.id))
        assertNull(PhysicalLayouts.byId(""))
    }
}
