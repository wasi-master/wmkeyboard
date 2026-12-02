package com.wasimaster.wmkeyboard.ime

import android.app.KeyguardManager
import android.content.Context
import android.os.Looper
import com.wasimaster.wmkeyboard.core.clipboard.ClipItem
import com.wasimaster.wmkeyboard.core.clipboard.ClipboardStore
import com.wasimaster.wmkeyboard.core.notes.NoteStore
import com.wasimaster.wmkeyboard.core.settings.HapticSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SmartChipSettings
import com.wasimaster.wmkeyboard.core.tools.NoteLineExtra
import com.wasimaster.wmkeyboard.core.tools.NoteLines
import com.wasimaster.wmkeyboard.core.tools.SmartSuggest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

/**
 * A tap on the lines-from-notes chip (#1099) types its line, whole, only while
 * the note or clip it is from is still there and may be read. The chip was
 * made some time before the tap.
 */
@RunWith(RobolectricTestRunner::class)
class NoteLineTapTest {

    private val editor = RecordingEditor(initial = START)
    private val service = GlideKeyboard(editor).also(::plantPersonalStores)
    private val notesFile = File(service.filesDir, NoteStore.FILE_PATH)
    private val historyFile = File(service.filesDir, "clipboard/history.json")
    private val store = ClipboardStore(null)

    private fun field(name: String) =
        WMKeyboardService::class.java.getDeclaredField(name).apply { isAccessible = true }

    private fun call(name: String) {
        WMKeyboardService::class.java.getDeclaredMethod(name).apply { isAccessible = true }.invoke(service)
    }

    private val now: KeyboardUiState get() = service.uiState.value

    private fun change(edit: KeyboardUiState.() -> KeyboardUiState) {
        seedState(service, now.edit())
    }

    private fun KeyboardUiState.withExtras(extras: Set<NoteLineExtra>): KeyboardUiState =
        copy(settings = settings.copy(smartChips = settings.smartChips.copy(noteLineExtras = extras)))

    /** Also in incognito (#1099) switched on. */
    private fun KeyboardUiState.clipsInIncognito(): KeyboardUiState =
        copy(settings = settings.copy(smartChips = settings.smartChips.copy(noteLineClipsInIncognito = true)))

    private fun setUp(extras: Set<NoteLineExtra>) {
        val settings = KeyboardSettings(
            learnFromTyping = false,
            haptics = HapticSettings(enabled = false),
            smartChips = SmartChipSettings(noteLines = true),
        )
        seedState(service, glideReadyState(settings = settings).withExtras(extras))
    }

    private fun lines(): NoteLines? {
        val read = WMKeyboardService::class.java.getDeclaredMethod("noteLinesFor", KeyboardUiState::class.java)
        read.isAccessible = true
        return read.invoke(service, now) as NoteLines?
    }

    /** Puts up the chip for what the field says, and returns it. */
    private fun raise(): SmartSuggest.SmartHit {
        settle { lines() != null }
        val lines = lines()
        assertNotNull("the notes and clips were read", lines)
        val taken = field("noteLineTaken").get(service) as NoteLines.Spot?
        val hit = SmartSuggest.detect(editor.text.toString(), SmartSuggest.Context(noteLines = lines, noteLineTaken = taken))
        assertEquals(SmartSuggest.Kind.NOTE_LINE, hit?.kind)
        change { copy(smart = hit) }
        return hit!!
    }

    /** A note in the notes file, and the app's own store of them. */
    private fun withNote(body: String = NOTE, extras: Set<NoteLineExtra> = emptySet()): Pair<NoteStore, Long> {
        setUp(extras)
        val app = NoteStore(notesFile)
        val note = app.add(body)
        app.save()
        return app to note.id
    }

    private fun NoteStore.saveLater() {
        val before = notesFile.lastModified()
        save()
        assertTrue(notesFile.setLastModified(before + 2_000))
    }

    /** A clip in the history, which has its file, and no notes. */
    private fun withClip(timestamp: Long = System.currentTimeMillis()): ClipItem {
        setUp(setOf(NoteLineExtra.CLIPS))
        field("clipboardStore").set(service, store)
        historyFile.parentFile!!.mkdirs()
        historyFile.writeText("{}")
        val clip = store.add(NOTE, now = timestamp)!!
        change { copy(clipboardItems = store.items()) }
        return clip
    }

    private fun assertRefused() {
        service.onSmartSuggestionTapped()
        assertEquals("nothing is typed", emptyList<String>(), editor.commits)
        assertEquals("nothing is deleted", START, editor.text.toString())
        assertNull("the chip is gone", now.smart)
    }

    // ---- notes ----

    @Test
    fun `a line is typed whole, though the chip shows its start`() {
        val long = "The first line " + "x".repeat(3_000)
        withNote("$long\nAnd the next")
        val hit = raise()
        assertTrue(hit.result!!.length < long.length)
        service.onSmartSuggestionTapped()
        assertEquals(listOf(long), editor.commits)
        assertEquals(long, editor.text.toString())
    }

    private fun refusedOnceNoteIs(change: NoteStore.(Long) -> Unit) {
        val (app, id) = withNote()
        raise()
        app.change(id)
        app.saveLater()
        assertRefused()
    }

    @Test
    fun `a note locked since is refused`() = refusedOnceNoteIs { setLocked(it, true) }

    @Test
    fun `a note archived since is refused`() = refusedOnceNoteIs { setArchived(it, true) }

    @Test
    fun `a note put in the trash since is refused`() = refusedOnceNoteIs { trash(it) }

    @Test
    fun `a note deleted since is refused`() = refusedOnceNoteIs { deleteForever(it) }

    @Test
    fun `a change on its way to the file is waited for`() {
        withNote()
        raise()
        val saves = field("noteSaves").get(service) as AtomicInteger
        saves.incrementAndGet()
        assertRefused()
        assertNull(lines())
        saves.decrementAndGet()
        raise()
        service.onSmartSuggestionTapped()
        assertEquals("The first line of it", editor.text.toString())
    }

    @Test
    fun `a save of the notes is counted until it lands`() {
        withNote()
        val saves = field("noteSaves").get(service) as AtomicInteger
        call("saveNotesSoon")
        settle { saves.get() == 0 }
        assertEquals(0, saves.get())
    }

    @Test
    fun `another note's change only has the notes read again`() {
        val (app, _) = withNote()
        raise()
        app.add("Something else\nAnd more of it")
        app.saveLater()
        assertRefused()
        raise()
        service.onSmartSuggestionTapped()
        assertEquals("The first line of it", editor.text.toString())
    }

    @Test
    fun `a note's line is refused in a password field and with the chip off`() {
        withNote()
        raise()
        change { copy(secureField = true) }
        assertRefused()
        change { copy(secureField = false) }
        raise()
        change { copy(settings = settings.copy(smartChips = settings.smartChips.copy(noteLines = false))) }
        assertRefused()
    }

    @Test
    fun `notes are still offered in incognito, and clips are not`() {
        withNote()
        withClip()
        change { copy(settings = settings.copy(incognito = true)) }
        val hit = raise()
        assertFalse(hit.noteLine!!.clip)
        service.onSmartSuggestionTapped()
        assertEquals("The first line of it", editor.text.toString())
    }

    // ---- clips ----

    @Test
    fun `no clip is read until it is asked for`() {
        withClip()
        change { withExtras(NoteLineExtra.entries.toSet() - NoteLineExtra.CLIPS) }
        settle { lines() != null }
        assertTrue(lines()!!.isEmpty)
    }

    @Test
    fun `a clip's line is typed`() {
        withClip()
        assertTrue(raise().noteLine!!.clip)
        service.onSmartSuggestionTapped()
        assertEquals(listOf("The first line of it"), editor.commits)
        assertEquals("The first line of it", editor.text.toString())
    }

    private fun refusedOnceClipIs(change: (ClipItem) -> Unit) {
        val clip = withClip(timestamp = System.currentTimeMillis() - 60_000)
        raise()
        change(clip)
        assertRefused()
    }

    @Test
    fun `a clip deleted since is refused, and not offered again`() {
        refusedOnceClipIs { store.remove(it.id) }
        assertTrue(now.clipboardItems.isEmpty())
        settle { lines() != null }
        assertTrue(lines()!!.isEmpty)
    }

    @Test
    fun `a clip marked sensitive since is refused, and not offered again`() {
        refusedOnceClipIs { assertTrue(store.add(NOTE, sensitive = true)!!.sensitive) }
        settle { lines() != null }
        assertTrue(lines()!!.isEmpty)
    }

    @Test
    fun `a clip edited since is refused`() = refusedOnceClipIs { store.editText(it.id, "$NOTE!") }

    @Test
    fun `a clip past its time is refused`() = refusedOnceClipIs { store.expiryMillis = 1_000 }

    @Test
    fun `a clip is refused once incognito is on`() =
        refusedOnceClipIs { change { copy(settings = settings.copy(incognito = true)) } }

    @Test
    fun `a clip is refused once the field is a private one`() = refusedOnceClipIs { change { copy(fieldIncognito = true) } }

    @Test
    fun `a clip is refused in a password field`() = refusedOnceClipIs { change { copy(secureField = true) } }

    @Test
    fun `with Also in incognito a clip's line is typed in incognito and in a private field`() {
        withClip()
        change { clipsInIncognito() }
        change { copy(settings = settings.copy(incognito = true), fieldIncognito = true) }
        assertTrue(raise().noteLine!!.clip)
        service.onSmartSuggestionTapped()
        assertEquals(listOf("The first line of it"), editor.commits)
    }

    @Test
    fun `with Also in incognito a clip is still refused in a password field`() = refusedOnceClipIs {
        change { clipsInIncognito() }
        change { copy(settings = settings.copy(incognito = true), secureField = true) }
    }

    @Test
    fun `a clip is refused once clips are not read`() = refusedOnceClipIs { change { withExtras(emptySet()) } }

    @Test
    fun `a clip is refused once the history's file is gone`() = refusedOnceClipIs { assertTrue(historyFile.delete()) }

    @Test
    fun `a clip is refused over the lock screen`() = refusedOnceClipIs {
        val keyguard = service.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        shadowOf(keyguard).setKeyguardLocked(true)
    }

    @Test
    fun `a clip is refused before the first unlock`() = refusedOnceClipIs { field("userUnlocked").set(service, false) }

    @Test
    fun `nothing of the clips is kept once they may not be read`() {
        withClip()
        change { withExtras(setOf(NoteLineExtra.CLIPS, NoteLineExtra.PICK_LINE)) }
        raise()
        service.onSmartSuggestionTapped()
        assertNotNull(field("noteLineTaken").get(service))
        change { copy(settings = settings.copy(incognito = true)) }
        lines()
        assertNull(field("noteLineTaken").get(service))
        assertNull(field("noteLineClips").get(service))
        settle { lines() != null }
        assertTrue(lines()!!.isEmpty)
    }

    // ---- the chip on the strip ----

    @Test
    fun `a clip's chip goes when the clip does`() {
        val clip = withClip()
        call("watchNoteLineChip")
        raise()
        settle { true }
        assertNotNull("the chip stays while the clip does", now.smart)
        store.remove(clip.id)
        change { copy(clipboardItems = store.items()) }
        settle { now.smart == null }
        assertNull(now.smart)
        assertEquals(emptyList<String>(), editor.commits)
    }

    @Test
    fun `a clip's chip goes when incognito comes on`() {
        withClip()
        call("watchNoteLineChip")
        raise()
        change { copy(settings = settings.copy(incognito = true)) }
        settle { now.smart == null }
        assertNull(now.smart)
    }

    @Test
    fun `with Also in incognito a clip's chip stays when incognito comes on`() {
        withClip()
        change { clipsInIncognito() }
        call("watchNoteLineChip")
        raise()
        change { copy(settings = settings.copy(incognito = true)) }
        settle { true }
        assertNotNull(now.smart)
    }

    @Test
    fun `a clip's chip goes when its time is up`() {
        withClip(timestamp = System.currentTimeMillis() - 60_000)
        call("watchNoteLineChip")
        raise()
        settle { true }
        assertNotNull(now.smart)
        // The wait is on the test's clock and the clip's time is on the real
        // one, so the time is shortened and the wait let pass.
        store.expiryMillis = 1_000
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofDays(2))
        assertNull(now.smart)
    }

    // ---- the list of lines ----

    @Test
    fun `a line picked is typed in the chip's place, and the chip goes on from it`() {
        withNote(extras = setOf(NoteLineExtra.PICK_LINE))
        val spot = raise().noteLine!!
        service.onSmartLinePicked(spot, 2)
        assertEquals(listOf("Ok"), editor.commits)
        assertEquals("Ok", editor.text.toString())
        // Two letters say nothing by themselves.
        assertEquals("\nThe last line of it", raise().insert)
    }

    @Test
    fun `a line picked after another goes on a line of its own`() {
        withNote(extras = setOf(NoteLineExtra.PICK_LINE))
        raise()
        service.onSmartSuggestionTapped()
        val next = raise()
        assertEquals("\nThe second line of it", next.insert)
        service.onSmartLinePicked(next.noteLine!!, 3)
        assertEquals("The first line of it\nThe last line of it", editor.text.toString())
    }

    @Test
    fun `no line is picked unless the list is on`() {
        withNote()
        val hit = raise()
        service.onSmartLinePicked(hit.noteLine!!, 2)
        assertEquals(emptyList<String>(), editor.commits)
        assertEquals(hit, now.smart)
    }

    @Test
    fun `nothing is remembered unless the list is on`() {
        withNote()
        raise()
        service.onSmartSuggestionTapped()
        assertEquals("The first line of it", editor.text.toString())
        assertNull(field("noteLineTaken").get(service))
    }

    @Test
    fun `a line of a chip that has changed is not picked`() {
        withNote(extras = setOf(NoteLineExtra.PICK_LINE))
        val spot = raise().noteLine!!
        service.onSmartLinePicked(spot.at(1), 2)
        service.onSmartLinePicked(spot, spot.size)
        service.onSmartLinePicked(spot, -1)
        assertEquals(emptyList<String>(), editor.commits)
        change { copy(smart = null) }
        service.onSmartLinePicked(spot, 2)
        assertEquals(emptyList<String>(), editor.commits)
    }

    @Test
    fun `a line of a note locked since is not picked`() {
        val (app, id) = withNote(extras = setOf(NoteLineExtra.PICK_LINE))
        val spot = raise().noteLine!!
        app.setLocked(id, true)
        app.saveLater()
        service.onSmartLinePicked(spot, 2)
        assertEquals(emptyList<String>(), editor.commits)
        assertEquals(START, editor.text.toString())
        assertNull(now.smart)
    }

    private companion object {
        /** What the field says at first: the start of [NOTE]. */
        const val START = "The first line"
        const val NOTE = "The first line of it\nThe second line of it\nOk\nThe last line of it"
    }
}
