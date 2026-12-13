package com.wasimaster.wmkeyboard.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The entries an address field adds to a popup, as a layout changes them (#1430). */
class AddressHoldsTest {

    private val stop = Key(".", role = KeyRole.Period, longPress = listOf("…", ","))
    private val default = stop.defaultAddressHold(AddressField.WEB, KeyRole.Period)
    private val spec = LayoutSpec(id = "custom_address", name = "Address")

    @Test
    fun `the keyboard's own entries go ahead of the key's`() {
        assertEquals(
            listOf(".com", ".org", ".net", "www.", "https://", "/", "…", ","),
            stop.withAddressHold(default).longPress,
        )
    }

    @Test
    fun `a change is written for that field and that key alone`() {
        val edited = spec.withAddressHold(AddressField.WEB, KeyRole.Period, default) { it.withHoldText(".io") }
        val holds = edited.addressHolds!!
        assertEquals(default.longPress + ".io", holds.hold(AddressField.WEB, KeyRole.Period)?.longPress)
        assertNull(holds.hold(AddressField.EMAIL, KeyRole.Period))
        assertNull(holds.hold(AddressField.WEB, KeyRole.Comma))
        assertNull(holds.hold(AddressField.WEB, null))
    }

    @Test
    fun `a change taken back leaves nothing written`() {
        val edited = spec.withAddressHold(AddressField.WEB, KeyRole.Period, default) { it.withHoldText(".io") }
        val back = edited.withAddressHold(AddressField.WEB, KeyRole.Period, default) {
            it.copy(longPress = it.longPress - ".io")
        }
        assertEquals(spec, back)
    }

    @Test
    fun `taking out one of the key's usual entries keeps the popup as seen`() {
        val shown = stop.withAddressHold(default)
        val hold = default.withoutHoldEntry(shown, shown.longPress.indexOf("…"))
        assertEquals(shown.longPress - "…", stop.withAddressHold(hold).longPress)
    }

    @Test
    fun `taking out an ending leaves the key's usual entries to the key`() {
        val shown = stop.withAddressHold(default)
        val hold = default.withoutHoldEntry(shown, shown.longPress.indexOf("www."))
        assertEquals(shown.longPress - "www.", stop.withAddressHold(hold).longPress)
        assertEquals(false, hold.holdAsLaidOut)
    }

    @Test
    fun `a key with an ending of its own in a popup of its own gets no others`() {
        val own = stop.copy(longPress = listOf(".com", "…"), holdAsLaidOut = true)
        assertEquals(own.longPress, own.withAddressHold(own.defaultAddressHold(AddressField.WEB, KeyRole.Period)).longPress)
    }

    @Test
    fun `a layout file keeps them`() {
        val edited = spec.withAddressHold(AddressField.EMAIL, KeyRole.Comma, Key("@")) { it.withHoldText("_") }
        val text = layoutJson.encodeToString(LayoutSpec.serializer(), edited)
        assertEquals(edited.addressHolds, layoutJson.decodeFromString(LayoutSpec.serializer(), text).addressHolds)
    }
}
