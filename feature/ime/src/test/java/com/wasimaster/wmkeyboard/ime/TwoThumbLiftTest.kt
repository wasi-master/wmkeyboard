package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.gesture.GlideCase
import com.wasimaster.wmkeyboard.core.settings.TwoThumbWordEnd
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * [TwoThumbWordEnd.LIFT]: the last thumb lifting types a word with a swipe in
 * it, at once, and only gestures that overlap are one word. No dictionary is
 * planted, so a swipe shows the keys under it, `qy` ([TwoThumbKit]).
 */
@RunWith(RobolectricTestRunner::class)
class TwoThumbLiftTest {

    private fun keyboard() = TwoThumbKit.keyboard(TwoThumbKit.settings(lift = true))

    private fun thumbDown(service: WMKeyboardService) =
        service.onGesturePreview(emptyList(), emptyList(), DUET_PING_DOWN, GlideCase.None)

    /** Every thumb up. No time passes: only the decode is waited for. */
    private fun thumbsUp(service: WMKeyboardService) =
        service.onGesturePreview(emptyList(), emptyList(), DUET_PING_ALL_UP, GlideCase.None)

    @Test
    fun `the last thumb lifting types a swiped word without a pause`() {
        val (service, editor) = keyboard()
        thumbDown(service)
        TwoThumbKit.swipe(service)
        thumbsUp(service)
        TwoThumbKit.drain(service)
        assertEquals("qy ", editor.text.toString())
    }

    @Test
    fun `a thumb landing before the last read is done starts a new word`() {
        val (service, editor) = keyboard()
        thumbDown(service)
        TwoThumbKit.swipe(service)
        thumbsUp(service)
        // The next word's thumb and swipe, before the first word's decode has
        // been given a chance to come back.
        thumbDown(service)
        TwoThumbKit.swipe(service)
        thumbsUp(service)
        TwoThumbKit.drain(service)
        assertEquals("qy qy ", editor.text.toString())
    }

    @Test
    fun `a letter tapped before the last read is done starts a new word`() {
        val (service, editor) = keyboard()
        thumbDown(service)
        TwoThumbKit.swipe(service)
        thumbsUp(service)
        thumbDown(service)
        TwoThumbKit.tap(service, "a")
        thumbsUp(service)
        TwoThumbKit.drain(service)
        assertEquals("qy a", editor.text.toString())
    }

    @Test
    fun `a letter tapped while the other thumb is down joins the swipe`() {
        val (service, editor) = keyboard()
        thumbDown(service)
        TwoThumbKit.tap(service, "a")
        TwoThumbKit.swipe(service)
        TwoThumbKit.drain(service)
        assertEquals("nothing ends while a thumb may still be down", "aqy", editor.text.toString())
        thumbsUp(service)
        TwoThumbKit.drain(service)
        assertEquals("aqy ", editor.text.toString())
    }

    @Test
    fun `a letter tapped before this touch is a word of its own`() {
        val (service, editor) = keyboard()
        thumbDown(service)
        TwoThumbKit.tap(service, "a")
        thumbsUp(service)
        thumbDown(service)
        TwoThumbKit.swipe(service)
        thumbsUp(service)
        TwoThumbKit.drain(service)
        assertEquals("a qy ", editor.text.toString())
    }

    @Test
    fun `letters before this touch split from the ones tapped during it`() {
        val (service, editor) = keyboard()
        thumbDown(service)
        TwoThumbKit.tap(service, "a")
        thumbsUp(service)
        thumbDown(service)
        TwoThumbKit.tap(service, "d")
        TwoThumbKit.swipe(service)
        thumbsUp(service)
        TwoThumbKit.drain(service)
        assertEquals("a dqy ", editor.text.toString())
    }

    @Test
    fun `letters alone wait for a space`() {
        val (service, editor) = keyboard()
        thumbDown(service)
        TwoThumbKit.tap(service, "t")
        thumbsUp(service)
        TwoThumbKit.drain(service)
        assertEquals("t", editor.text.toString())
        assertTrue("a lift ended a tapped word: ${editor.commits}", editor.commits.isEmpty())
    }
}
