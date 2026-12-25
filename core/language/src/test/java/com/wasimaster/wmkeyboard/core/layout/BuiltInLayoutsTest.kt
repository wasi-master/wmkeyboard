package com.wasimaster.wmkeyboard.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Each built-in is built when asked for, from an id list and a lookup that must agree. */
class BuiltInLayoutsTest {

    @Test
    fun `every id answers with its own layout, and the same one each time`() {
        assertEquals(BuiltInLayouts.ids, BuiltInLayouts.all.map { it.id })
        for (id in BuiltInLayouts.ids) assertSame(id, BuiltInLayouts.byId(id), BuiltInLayouts.byId(id))
        assertNull(BuiltInLayouts.byId("builtin_nothing"))
    }

    @Test
    fun `every declared id is on the list once`() {
        val declared = BuiltInLayouts::class.java.fields
            .filter { it.type == String::class.java && it.name.endsWith("_ID") && it.name != "DEFAULT_ID" }
            .map { it.get(null) as String }
        assertEquals(declared.sorted(), BuiltInLayouts.ids.sorted())
    }

    @Test
    fun `the shipped order is the list's`() {
        BuiltInLayouts.ids.forEachIndexed { at, id -> assertEquals(id, at, shippedLayoutRank(id)) }
    }
}
