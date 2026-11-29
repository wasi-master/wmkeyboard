package com.wasimaster.wmkeyboard.ime.gallery

import com.wasimaster.wmkeyboard.core.media.gallery.AlbumKind
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryAlbum
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryFilter
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryItem
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryKind
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryStore
import com.wasimaster.wmkeyboard.ime.CaptureTarget
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The gallery's search by file name (#1638): an older search's answer never
 * replaces a newer one's, its pages neither skip nor repeat a file, and what
 * it does to the panel's state.
 */
class NameSearchTest {

    private fun item(id: Long, name: String = "IMG_$id.jpg") = GalleryItem(
        id = id, mime = "image/jpeg", kind = GalleryKind.IMAGE, name = name, width = 1, height = 1, orientation = 0,
        size = 1, durationMs = 0, dateMs = 0, bucketId = "b", bucketName = "B", favorite = false,
    )

    private fun items(ids: Iterable<Long>) = ids.map { item(it) }

    private fun query(words: String) = NameQuery(words, GalleryAlbum.Recents.key, GalleryFilter.ALL)

    // ---- Running searches --------------------------------------------------

    /** A search whose own thread is this test's, with two more to do the finding on. */
    private fun searching(body: suspend (NameSearch) -> Unit) = runBlocking {
        val pool = Executors.newFixedThreadPool(2)
        val scope = CoroutineScope(coroutineContext + Job())
        try {
            withTimeout(10_000) { body(NameSearch(scope, pool.asCoroutineDispatcher())) }
        } finally {
            scope.cancel()
            pool.shutdown()
        }
    }

    private fun NameSearch.ask(
        words: String,
        wait: Long = 0,
        ready: suspend () -> Unit = {},
        find: (() -> Boolean) -> NameResults,
        onPage: (Result<NamePage>) -> Unit,
    ) = start(query(words), wait, limit = 2, find = find, ready = ready, onPage = onPage)

    @Test
    fun `a slow answer to an older search is dropped`() = searching { search ->
        val shown = ArrayList<String>()
        val oldStarted = CountDownLatch(1)
        val letOldEnd = CountDownLatch(1)
        var oldWanted = true
        val newShown = CompletableDeferred<Unit>()
        val oldRead = CompletableDeferred<Unit>()
        search.ask("old", find = { wanted ->
            oldStarted.countDown()
            // Deaf to being cancelled, as a query in progress is.
            letOldEnd.await()
            oldWanted = wanted()
            oldRead.complete(Unit)
            PhoneNames(listOf(1L), ::items)
        }) { shown += "old" }
        while (oldStarted.count > 0) delay(1)
        search.ask("new", find = { PhoneNames(listOf(2L), ::items) }) {
            shown += "new"
            newShown.complete(Unit)
        }
        newShown.await()
        letOldEnd.countDown()
        oldRead.await()
        delay(50)
        assertEquals(listOf("new"), shown)
        assertFalse("the old search is told it is not wanted", oldWanted)
        assertEquals(query("new"), search.asked)
    }

    @Test
    fun `only the last of a run of keys is looked for`() = searching { search ->
        val looked = java.util.Collections.synchronizedList(ArrayList<String>())
        val done = CompletableDeferred<Unit>()
        for (words in listOf("b", "be", "bea")) {
            search.ask(words, wait = 60, find = {
                looked += words
                PhoneNames(emptyList(), ::items)
            }) { done.complete(Unit) }
            delay(5)
        }
        done.await()
        assertEquals(listOf("bea"), looked)
    }

    @Test
    fun `nothing is shown after a stop, even an answer that was only waiting to be`() = searching { search ->
        var shown = false
        val waiting = CompletableDeferred<Unit>()
        val viewerClosed = CompletableDeferred<Unit>()
        search.ask(
            "x",
            ready = {
                waiting.complete(Unit)
                viewerClosed.await()
            },
            find = { PhoneNames(listOf(1L), ::items) },
        ) { shown = true }
        waiting.await()
        assertFalse("it waits to be shown", shown)
        search.stop()
        viewerClosed.complete(Unit)
        delay(50)
        assertFalse(shown)
        assertNull(search.asked)
        assertFalse(search.more(2) { shown = true })
    }

    @Test
    fun `a search that failed can be asked again, and has no more to read`() = searching { search ->
        val failed = CompletableDeferred<Throwable?>()
        search.ask("x", find = { throw IOException("no server") }) { failed.complete(it.exceptionOrNull()) }
        assertTrue(failed.await() is IOException)
        assertNull(search.asked)
        assertFalse(search.more(2) {})
    }

    @Test
    fun `more carries on from where the last page ended, one read at a time`() = searching { search ->
        val first = CompletableDeferred<NamePage>()
        search.ask("x", find = { PhoneNames((1L..5L).toList(), ::items) }) { first.complete(it.getOrThrow()) }
        assertFalse("nothing to carry on from yet", search.more(2) {})
        assertEquals(listOf(1L, 2L), first.await().items.map { it.id })
        delay(10)
        val second = CompletableDeferred<NamePage>()
        assertTrue(search.more(2) { second.complete(it.getOrThrow()) })
        assertFalse("one is being read", search.more(2) {})
        assertEquals(listOf(3L, 4L), second.await().items.map { it.id })
    }

    // ---- Pages ---------------------------------------------------------------

    @Test
    fun `phone pages fill up past files deleted since, so a short one is the last`() {
        val names = PhoneNames((1L..7L).toList()) { ids -> items(ids.filter { it != 2L && it != 3L }) }
        assertEquals(listOf(1L, 4L), names.next(2).items.map { it.id })
        val next = names.next(2)
        assertEquals(listOf(5L, 6L), next.items.map { it.id })
        assertFalse(next.end)
        assertEquals(NamePage(items(listOf(7L)), end = true), names.next(2))
        assertEquals(NamePage(emptyList(), end = true), PhoneNames(emptyList(), ::items).next(2))
    }

    @Test
    fun `server pages become the grid's, and a file listed twice is shown once`() {
        val asked = ArrayList<Int>()
        val pages = mapOf(1 to (items(1L..3L) to 2), 2 to (items(3L..5L) to 3), 3 to (items(6L..6L) to null))
        val names = ServerNames { page ->
            asked += page
            pages.getValue(page)
        }
        assertEquals(listOf(1L, 2L), names.next(2).items.map { it.id })
        assertEquals("a page the grid has not reached is not asked for", listOf(1), asked)
        assertEquals(listOf(3L, 4L), names.next(2).items.map { it.id })
        assertEquals(NamePage(items(5L..6L), end = true), names.next(5))
        assertEquals(listOf(1, 2, 3), asked)
    }

    @Test
    fun `a server that names the same page again ends the search`() {
        var asked = 0
        val names = ServerNames {
            asked++
            items(1L..1L) to 1
        }
        assertEquals(NamePage(items(1L..1L), end = true), names.next(10))
        assertEquals(1, asked)
    }

    // ---- The panel's state -----------------------------------------------------

    private val searching = GalleryUi(
        access = GalleryStore.Access.FULL,
        items = items(90L..91L),
        search = GallerySearch("beach ", pending = true, by = GallerySearchBy.NAME),
    )

    @Test
    fun `a page is shown only for the words, album and filter on screen`() {
        val page = NamePage(items(1L..2L), end = false)
        val found = searching.withNames(query("beach"), page, first = true)
        assertEquals(listOf(1L, 2L), found.items.map { it.id })
        assertEquals(GallerySearch("beach ", showing = true, by = GallerySearchBy.NAME, answered = "beach"), found.search)
        assertFalse(found.endReached)

        val folder = GalleryAlbum(AlbumKind.BUCKET, "7", "Trip", 1, null)
        for (other in listOf(
            searching.copy(search = null),
            searching.copy(search = searching.search?.copy(query = "beaches")),
            searching.copy(search = searching.search?.copy(by = GallerySearchBy.MEANING)),
            searching.copy(album = folder),
            searching.copy(filter = GalleryFilter.VIDEOS),
        )) {
            assertSame(other, other.withNames(query("beach"), page, first = true))
            assertSame(other, other.withoutNames(query("beach"), first = true))
        }
        // The same album listed afresh, with one more photo in it, is still that album.
        assertEquals(2, searching.copy(album = GalleryAlbum.Recents.copy(count = 9)).withNames(query("beach"), page, true).items.size)
    }

    @Test
    fun `a later page goes after the first and repeats nothing`() {
        val first = searching.withNames(query("beach"), NamePage(items(1L..3L), end = false), first = true)
        val both = first.copy(loading = true).withNames(query("beach"), NamePage(items(3L..4L), end = true), first = false)
        assertEquals(listOf(1L, 2L, 3L, 4L), both.items.map { it.id })
        assertTrue(both.endReached)
        assertFalse(both.loading)
    }

    @Test
    fun `picks stay when the results change, and one found again takes its fresh row`() {
        val picked = searching.copy(selection = listOf(item(1, "old.jpg"), item(50)))
        val found = picked.withNames(query("beach"), NamePage(listOf(item(1, "new.jpg")), end = true), first = true)
        assertEquals(listOf("new.jpg", "IMG_50.jpg"), found.selection.map { it.name })
        val none = picked.withNames(query("beach"), NamePage(emptyList(), end = true), first = true)
        assertEquals(picked.selection, none.selection)
    }

    @Test
    fun `a failure says so on the first page, and ends the grid on a later one`() {
        val failed = searching.withoutNames(query("beach"), first = true)
        assertEquals(true, failed.search?.failed)
        assertEquals(emptyList<GalleryItem>(), failed.items)
        assertFalse(failed.canSearchEverywhere)
        val shown = searching.withNames(query("beach"), NamePage(items(1L..2L), end = false), first = true)
        val ended = shown.withoutNames(query("beach"), first = false)
        assertEquals(shown.items, ended.items)
        assertEquals(false, ended.search?.failed)
        assertTrue(ended.endReached)
    }

    @Test
    fun `names are searched where meaning cannot be, or when they were picked`() {
        val phone = GalleryUi(access = GalleryStore.Access.FULL)
        assertEquals(GallerySearchBy.NAME, phone.searchBy)
        assertEquals(GallerySearchBy.MEANING, phone.copy(searchAvailable = true).searchBy)
        assertEquals(GallerySearchBy.NAME, phone.copy(searchAvailable = true, searchNames = true).searchBy)
        // Without the photo permission there is nothing of the phone's to search either way.
        val server = GalleryUi(searchAvailable = true, immich = true)
        assertFalse(server.canSearchMeaning)
        assertFalse(server.canSearch)
        assertTrue(server.copy(album = GalleryAlbum.of(AlbumKind.IMMICH)).canSearch)
    }

    @Test
    fun `the header's search is the album list's while that is open`() {
        val albums = listOf(GalleryAlbum.Recents, GalleryAlbum(AlbumKind.BUCKET, "7", "Trip", 1, null))
        val open = GalleryUi(access = GalleryStore.Access.FULL, albums = albums, albumsOpen = true, albumQuery = "tr")
        assertEquals("tr", open.headerQuery)
        assertFalse(open.showsFilters)
        assertFalse("one folder has no other order", open.canSortAlbums)
        assertTrue(open.copy(albumQuery = null).showsFilters)
        val more = albums + GalleryAlbum(AlbumKind.BUCKET, "8", "Work", 1, null)
        assertTrue(open.copy(albums = more).canSortAlbums)
        assertFalse(open.copy(albums = more, albumsOpen = false).canSortAlbums)
    }

    @Test
    fun `the filters stay beside a search by name, and one by meaning takes their place`() {
        assertTrue(GalleryUi().showsFilters)
        assertTrue(searching.showsFilters)
        assertFalse(searching.copy(search = searching.search?.copy(by = GallerySearchBy.MEANING)).showsFilters)
    }

    @Test
    fun `a name one album does not have can be looked for in all of them`() {
        val folder = GalleryAlbum(AlbumKind.BUCKET, "7", "Trip", 1, null)
        val asked = NameQuery("beach", folder.key, GalleryFilter.ALL)
        val inFolder = searching.copy(album = folder, albums = listOf(GalleryAlbum.Recents, folder))
        assertFalse("not while it is being looked for", inFolder.copy(items = emptyList()).canSearchEverywhere)
        val none = inFolder.withNames(asked, NamePage(emptyList(), end = true), first = true)
        assertTrue(none.canSearchEverywhere)
        assertFalse(none.copy(album = GalleryAlbum.Recents).canSearchEverywhere)
        assertFalse(inFolder.withNames(asked, NamePage(items(1L..1L), end = true), first = true).canSearchEverywhere)
        // From an Immich album that is the server's timeline, not the phone's library.
        val remote = GalleryAlbum(AlbumKind.IMMICH_ALBUM, "x", "Trip", 1, null)
        assertFalse(none.copy(album = remote).canSearchEverywhere)
        assertTrue(none.copy(album = remote, albums = listOf(GalleryAlbum.of(AlbumKind.IMMICH), remote)).canSearchEverywhere)
    }

    // ---- The boxes -----------------------------------------------------------

    @Test
    fun `both searches are search boxes, one line long, and teach the keyboard nothing`() {
        for (field in listOf(GalleryTextField.SEARCH, GalleryTextField.ALBUMS)) {
            assertEquals(CaptureTarget.GALLERY_SEARCH, field.captureTarget)
            assertEquals("a b", GalleryTextEntry(field).typed("a\nb").text)
            assertEquals(GalleryController.SEARCH_MAX, GalleryTextEntry(field).typed("x".repeat(1000)).text.length)
        }
        for (field in listOf(GalleryTextField.CAPTION, GalleryTextField.LAYER)) {
            assertEquals(CaptureTarget.GALLERY_TEXT, field.captureTarget)
            assertEquals("a\nb", GalleryTextEntry(field).typed("a\nb").text)
        }
        assertTrue(CaptureTarget.GALLERY_SEARCH.isSearch)
        assertFalse("a full stop in a file name has no space after it", CaptureTarget.GALLERY_SEARCH.prose)
        assertFalse(CaptureTarget.GALLERY_SEARCH.learnsConversions)
        assertTrue(CaptureTarget.GALLERY_TEXT.learnsConversions)
    }
}
