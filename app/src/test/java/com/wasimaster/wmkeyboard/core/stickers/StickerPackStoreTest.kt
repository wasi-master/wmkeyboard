package com.wasimaster.wmkeyboard.core.stickers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StickerPackStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun store(): StickerPackStore = StickerPackStore(temp.root)

    private fun webp(marker: Byte = 1) = ProcessedSticker(
        bytes = byteArrayOf(marker, 2, 3),
        mime = "image/webp",
        animated = false,
        aspectRatio = 1f,
    )

    @Test
    fun `adds a sticker and writes its file`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val added = store.addSticker(pack.id, webp(), name = "grumpy")
        assertTrue(added is StickerAddResult.Added)
        val sticker = (added as StickerAddResult.Added).sticker
        assertEquals("${sticker.id}.webp", sticker.fileName)
        assertTrue(store.fileFor(pack.id, sticker)!!.isFile)
        assertEquals(1, store.packs().single().stickers.size)
    }

    @Test
    fun `survives a reload`() {
        val first = store()
        val pack = first.createPack("Cats")!!
        first.addSticker(pack.id, webp())

        val second = store()
        assertEquals("Cats", second.packs().single().name)
        assertEquals(1, second.totalStickers())
    }

    @Test
    fun `drops manifest entries whose file vanished`() {
        val first = store()
        val pack = first.createPack("Cats")!!
        val sticker = (first.addSticker(pack.id, webp()) as StickerAddResult.Added).sticker
        assertTrue(first.fileFor(pack.id, sticker)!!.delete())

        assertEquals(0, store().totalStickers())
    }

    @Test
    fun `deletes files nothing references`() {
        val first = store()
        val pack = first.createPack("Cats")!!
        val orphan = File(first.packDir(pack.id), "stray.webp").apply { writeBytes(byteArrayOf(9)) }
        val strayPack = File(temp.root, "pack_nobody").apply { mkdirs() }

        store()
        assertFalse(orphan.exists())
        assertFalse(strayPack.exists())
    }

    @Test
    fun `leaves an import staging directory alone`() {
        val store = store()
        val staging = store.stagingDir()!!
        File(staging, "e1.bin").writeBytes(byteArrayOf(1))

        store.reload()
        assertTrue(staging.isDirectory)
    }

    @Test
    fun `sweeps a staging directory a dead import left a day ago`() {
        val store = store()
        val staging = store.stagingDir()!!
        File(staging, "e1.bin").writeBytes(byteArrayOf(1))
        assertTrue(staging.setLastModified(System.currentTimeMillis() - 2L * 24 * 60 * 60 * 1000))

        store.reload()
        assertFalse(staging.exists())
    }

    @Test
    fun `removes several stickers in one go`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val stickers = (1..4).map { (store.addSticker(pack.id, webp(it.toByte())) as StickerAddResult.Added).sticker }
        val gone = setOf(stickers[0].id, stickers[2].id, "s_not_here")

        assertEquals(2, store.removeStickers(pack.id, gone))
        val left = store.pack(pack.id)!!.stickers
        assertEquals(listOf(stickers[1].id, stickers[3].id), left.map { it.id })
        assertFalse(File(store.packDir(pack.id), stickers[0].fileName).exists())
        assertFalse(File(store.packDir(pack.id), stickers[2].fileName).exists())
        assertTrue(store.fileFor(pack.id, stickers[1])!!.isFile)
        // And the manifest on disk says the same.
        assertEquals(2, store().pack(pack.id)!!.stickers.size)
    }

    @Test
    fun `refuses a sticker past the per-pack cap`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        repeat(StickerPackStore.MAX_STICKERS_PER_PACK) { store.addSticker(pack.id, webp()) }
        assertEquals(StickerAddResult.PackFull, store.addSticker(pack.id, webp()))
    }

    @Test
    fun `refuses a pack past the cap`() {
        val store = store()
        repeat(StickerPackStore.MAX_PACKS) { store.createPack("Pack $it") }
        assertNull(store.createPack("One more"))
    }

    @Test
    fun `disambiguates a duplicate pack name`() {
        val store = store()
        store.createPack("Cats")
        assertEquals("Cats (2)", store.createPack("Cats")!!.name)
        assertEquals("Cats (3)", store.createPack("Cats")!!.name)
    }

    @Test
    fun `deleting a pack removes its files`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        store.addSticker(pack.id, webp())
        val dir = store.packDir(pack.id)!!

        store.deletePack(pack.id)
        assertFalse(dir.exists())
        assertTrue(store.isEmpty())
    }

    @Test
    fun `moving a sticker carries its file across`() {
        val store = store()
        val from = store.createPack("Cats")!!
        val to = store.createPack("Dogs")!!
        val sticker = (store.addSticker(from.id, webp()) as StickerAddResult.Added).sticker

        assertTrue(store.moveSticker(from.id, sticker.id, to.id))
        assertFalse(File(store.packDir(from.id), sticker.fileName).exists())
        assertTrue(File(store.packDir(to.id), sticker.fileName).isFile)
        assertEquals(0, store.pack(from.id)!!.stickers.size)
        assertEquals(1, store.pack(to.id)!!.stickers.size)
    }

    @Test
    fun `moving several takes them across in order`() {
        val store = store()
        val from = store.createPack("Cats")!!
        val to = store.createPack("Dogs")!!
        val added = List(3) { (store.addSticker(from.id, webp()) as StickerAddResult.Added).sticker }

        assertEquals(2, store.moveStickers(from.id, setOf(added[0].id, added[2].id), to.id))
        assertEquals(listOf(added[1].id), store.pack(from.id)!!.stickers.map { it.id })
        assertEquals(listOf(added[0].id, added[2].id), store.pack(to.id)!!.stickers.map { it.id })
    }

    @Test
    fun `a copy has its own file, so deleting the first leaves it whole`() {
        val store = store()
        val from = store.createPack("Cats")!!
        val to = store.createPack("Dogs")!!
        val sticker = (store.addSticker(from.id, webp()) as StickerAddResult.Added).sticker

        assertEquals(1, store.copyStickers(from.id, setOf(sticker.id), to.id))
        val copy = store.pack(to.id)!!.stickers.single()
        assertTrue(copy.id != sticker.id)
        assertEquals(1, store.pack(from.id)!!.stickers.size)

        store.removeStickers(from.id, setOf(sticker.id))
        assertTrue(File(store.packDir(to.id), copy.fileName).isFile)
    }

    @Test
    fun `copying into its own pack does nothing`() {
        val store = store()
        val from = store.createPack("Cats")!!
        val sticker = (store.addSticker(from.id, webp()) as StickerAddResult.Added).sticker

        assertEquals(0, store.copyStickers(from.id, setOf(sticker.id), from.id))
        assertEquals(1, store.pack(from.id)!!.stickers.size)
    }

    @Test
    fun `moving a sticker takes what finds it and what it was made from along`() {
        val store = store()
        val from = store.createPack("Cats")!!
        val to = store.createPack("Dogs")!!
        val sticker = store.sticker(from, "grumpy", original = byteArrayOf(7))
        store.writeEditState(sticker.id, StickerEditState(brushPx = 20f), null)

        assertTrue(store.moveSticker(from.id, sticker.id, to.id))
        assertEquals(sticker, store.pack(to.id)!!.stickers.single())
        assertNotNull(store.originalFor(sticker.id))
        assertNotNull(store.editStateFor(sticker.id))
        // The grid item of the old place names nothing now, and the new one is found.
        assertNull(store.findByItemId("${StickerPackStore.ITEM_PREFIX}${from.id}_${sticker.id}"))
        assertEquals(to.id, store.findByItemId(store.searchAsGifItems("").single().id)!!.first.id)
        assertEquals(to.id, StickerTriggerIndex.build(store.packs()).match("grumpy")!!.hits.single().packId)
        // And it is all still so after a restart.
        val later = store()
        assertTrue(later.fileFor(to.id, later.pack(to.id)!!.stickers.single())!!.isFile)
        assertNotNull(later.originalFor(sticker.id))
    }

    @Test
    fun `a move cut short before the manifest was saved loses nothing`() {
        val first = store()
        // Both ways round: the pack the file strayed to is reconciled before or after its own.
        val cats = first.createPack("Cats")!!
        val dogs = first.createPack("Dogs")!!
        val inCats = first.sticker(cats, "grumpy")
        val inDogs = first.sticker(dogs, "happy")
        assertTrue(first.fileFor(cats.id, inCats)!!.renameTo(File(first.packDir(dogs.id), inCats.fileName)))
        assertTrue(first.fileFor(dogs.id, inDogs)!!.renameTo(File(first.packDir(cats.id), inDogs.fileName)))

        val second = store()
        assertEquals(listOf(inCats), second.pack(cats.id)!!.stickers)
        assertEquals(listOf(inDogs), second.pack(dogs.id)!!.stickers)
        assertTrue(second.fileFor(cats.id, inCats)!!.isFile)
        assertTrue(second.fileFor(dogs.id, inDogs)!!.isFile)
        assertFalse(File(second.packDir(dogs.id), inCats.fileName).exists())
    }

    @Test
    fun `a full pack takes no sticker, moved or copied, and the sticker stays`() {
        val store = store()
        val from = store.createPack("Cats")!!
        val full = store.createPack("Dogs")!!
        repeat(StickerPackStore.MAX_STICKERS_PER_PACK) { store.addSticker(full.id, webp()) }
        val sticker = store.sticker(from, "grumpy")

        assertFalse(store.moveSticker(from.id, sticker.id, full.id))
        assertEquals(0, store.copyStickers(from.id, setOf(sticker.id), full.id))
        assertEquals(listOf(sticker), store.pack(from.id)!!.stickers)
        assertTrue(store.fileFor(from.id, sticker)!!.isFile)
    }

    @Test
    fun `a move whose manifest cannot be saved is taken back`() {
        val store = store()
        val from = store.createPack("Cats")!!
        val to = store.createPack("Dogs")!!
        val sticker = store.sticker(from, "grumpy")
        blockManifest()

        assertFalse(store.moveSticker(from.id, sticker.id, to.id))
        assertEquals(listOf(sticker), store.pack(from.id)!!.stickers)
        assertTrue(store.pack(to.id)!!.stickers.isEmpty())
        assertTrue(store.fileFor(from.id, sticker)!!.isFile)
    }

    @Test
    fun `a detached sticker is gone from the packs and its files are not`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val sticker = store.sticker(pack, "grumpy", original = byteArrayOf(7))
        val itemId = store.searchAsGifItems("").single().id

        val taken = store.detachSticker(pack.id, sticker.id)!!
        assertEquals(listOf(taken), store.detachedStickers())
        assertEquals(0, store.totalStickers())
        assertNull(store.findByItemId(itemId))
        assertNull(StickerTriggerIndex.build(store.packs()).match("grumpy"))
        assertTrue(store.fileFor(pack.id, sticker)!!.isFile)
        assertNotNull(store.originalFor(sticker.id))
        // A second delete of it has nothing to do.
        assertNull(store.detachSticker(pack.id, sticker.id))
        assertEquals(1, store.detachedStickers().size)
    }

    @Test
    fun `undo puts detached stickers back where they were, with everything of theirs`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val stickers = listOf("one", "two", "three", "four").map { store.sticker(pack, it, original = byteArrayOf(1)) }

        val taken = listOf(stickers[1], stickers[0], stickers[3]).map { store.detachSticker(pack.id, it.id)!! }
        assertEquals(listOf("three"), store.pack(pack.id)!!.stickers.map { it.name })
        taken.asReversed().forEach { assertTrue(store.reattachSticker(it)) }

        assertEquals(stickers, store.pack(pack.id)!!.stickers)
        assertTrue(store.detachedStickers().isEmpty())
        assertTrue(stickers.all { store.originalFor(it.id) != null })
        assertEquals("one", StickerTriggerIndex.build(store.packs()).match("one")!!.hits.single().sticker.name)
        assertEquals(stickers, store().pack(pack.id)!!.stickers)
        // A second tap on Undo has nothing to do.
        assertFalse(store.reattachSticker(taken.first()))
        assertEquals(stickers, store.pack(pack.id)!!.stickers)
    }

    @Test
    fun `discarding a detached sticker deletes its files and no one else's`() {
        val store = store()
        val from = store.createPack("Cats")!!
        val to = store.createPack("Dogs")!!
        val sticker = store.sticker(from, "grumpy", original = byteArrayOf(7))
        assertEquals(1, store.copyStickers(from.id, setOf(sticker.id), to.id))
        val copy = store.pack(to.id)!!.stickers.single()

        val taken = store.detachSticker(from.id, sticker.id)!!
        store.discardSticker(taken)
        assertFalse(store.fileFor(from.id, sticker)!!.exists())
        assertNull(store.originalFor(sticker.id))
        assertFalse(store.reattachSticker(taken))
        assertTrue(store.fileFor(to.id, copy)!!.isFile)
        assertNotNull(store.originalFor(copy.id))
    }

    @Test
    fun `a reload keeps a detached sticker's files, and a new process sweeps them`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val sticker = store.sticker(pack, "grumpy", original = byteArrayOf(7))
        val taken = store.detachSticker(pack.id, sticker.id)!!

        store.reload()
        assertTrue(store.reattachSticker(taken))
        assertNotNull(store.originalFor(sticker.id))

        store.detachSticker(pack.id, sticker.id)
        val later = store()
        assertEquals(0, later.totalStickers())
        assertFalse(later.fileFor(pack.id, sticker)!!.exists())
        assertNull(later.originalFor(sticker.id))
    }

    @Test
    fun `a full pack refuses an undo and keeps it for another try`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val sticker = store.sticker(pack, "grumpy")
        repeat(StickerPackStore.MAX_STICKERS_PER_PACK - 1) { store.addSticker(pack.id, webp()) }
        val taken = store.detachSticker(pack.id, sticker.id)!!
        val filler = (store.addSticker(pack.id, webp()) as StickerAddResult.Added).sticker

        assertFalse(store.reattachSticker(taken))
        assertTrue(store.fileFor(pack.id, sticker)!!.isFile)
        store.removeSticker(pack.id, filler.id)
        assertTrue(store.reattachSticker(taken))
        assertEquals(sticker, store.pack(pack.id)!!.stickers.first())
    }

    @Test
    fun `deleting the pack ends the undo of a sticker from it`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val sticker = store.sticker(pack, "grumpy", original = byteArrayOf(7))
        val taken = store.detachSticker(pack.id, sticker.id)!!

        store.deletePack(pack.id)
        assertTrue(store.detachedStickers().isEmpty())
        assertNull(store.originalFor(sticker.id))
        assertFalse(store.reattachSticker(taken))
        assertTrue(store.isEmpty())
    }

    @Test
    fun `a detached sticker that came back another way keeps its file`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val sticker = store.sticker(pack, "grumpy")
        val manifest = File(temp.root, "packs.json")
        val before = manifest.readText()
        val undone = store.detachSticker(pack.id, sticker.id)!!
        // What a restored backup does: the old manifest, read again.
        manifest.writeText(before)
        store.reload()
        assertTrue(store.reattachSticker(undone))
        assertEquals(listOf(sticker), store.pack(pack.id)!!.stickers)

        val ended = store.detachSticker(pack.id, sticker.id)!!
        manifest.writeText(before)
        store.reload()
        store.discardSticker(ended)
        assertTrue(store.fileFor(pack.id, sticker)!!.isFile)
        assertTrue(store.detachedStickers().isEmpty())
    }

    @Test
    fun `a sticker stays when the manifest cannot be saved without it`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val sticker = store.sticker(pack, "grumpy")
        blockManifest()

        assertNull(store.detachSticker(pack.id, sticker.id))
        assertEquals(listOf(sticker), store.pack(pack.id)!!.stickers)
        assertTrue(store.detachedStickers().isEmpty())
    }

    /** A sticker called [name], as the store keeps it. */
    private fun StickerPackStore.sticker(pack: StickerPack, name: String, original: ByteArray? = null): CustomSticker =
        (addSticker(pack.id, webp(), name = name, original = original) as StickerAddResult.Added).sticker

    /** Makes every save fail, with a directory where the new manifest is written first. */
    private fun blockManifest() {
        assertTrue(File(temp.root, "packs.json.part").mkdirs())
    }

    @Test
    fun `reordering moves a sticker within its pack`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val first = (store.addSticker(pack.id, webp(1)) as StickerAddResult.Added).sticker
        store.addSticker(pack.id, webp(2))

        store.reorderSticker(pack.id, first.id, 1)
        assertEquals(first.id, store.pack(pack.id)!!.stickers[1].id)
        // Clamped at the end rather than wrapping.
        store.reorderSticker(pack.id, first.id, 5)
        assertEquals(first.id, store.pack(pack.id)!!.stickers[1].id)
        // And at the start, which is how the keyboard puts one first.
        store.reorderSticker(pack.id, first.id, -StickerPackStore.MAX_STICKERS_PER_PACK)
        assertEquals(first.id, store.pack(pack.id)!!.stickers[0].id)
        assertEquals(first.id, store().pack(pack.id)!!.stickers[0].id)
    }

    @Test
    fun `search matches name, tags and pack`() {
        val store = store()
        val cats = store.createPack("Cats")!!
        val dogs = store.createPack("Dogs")!!
        store.addSticker(cats.id, webp(1), name = "grumpy")
        store.addSticker(dogs.id, webp(2), name = "happy", keywords = listOf("🐶"))

        assertEquals(2, store.searchAsGifItems("").size)
        assertEquals(1, store.searchAsGifItems("grump").size)
        assertEquals(1, store.searchAsGifItems("🐶").size)
        // Pack name matches every sticker inside it.
        assertEquals(1, store.searchAsGifItems("dogs").size)
        assertEquals(0, store.searchAsGifItems("nothing").size)
        assertEquals(1, store.searchAsGifItems("", packId = cats.id).size)
    }

    @Test
    fun `replacing an image keeps the sticker and renames its file`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        store.addSticker(pack.id, webp(1), name = "first")
        val target = (
            store.addSticker(pack.id, webp(2), name = "grumpy", keywords = listOf("cat"))
                as StickerAddResult.Added
            ).sticker
        val oldFile = store.fileFor(pack.id, target)!!

        val replaced = store.replaceStickerImage(pack.id, target.id, webp(9))
        assertTrue(replaced is StickerAddResult.Added)
        val sticker = (replaced as StickerAddResult.Added).sticker

        assertEquals(target.id, sticker.id)
        assertEquals("grumpy", sticker.name)
        assertEquals(listOf("cat"), sticker.keywords)
        assertEquals(target.addedAt, sticker.addedAt)
        // Still second in the pack: an edit is not a re-add.
        assertEquals(1, store.pack(pack.id)!!.stickers.indexOfFirst { it.id == target.id })
        // A new name, or two caches would keep serving the old picture.
        assertEquals("${target.id}_1.webp", sticker.fileName)
        assertFalse(oldFile.exists())
        assertEquals(9.toByte(), store.fileFor(pack.id, sticker)!!.readBytes()[0])
    }

    @Test
    fun `replacing an image leaves nothing for reconcile to sweep`() {
        val first = store()
        val pack = first.createPack("Cats")!!
        val sticker = (first.addSticker(pack.id, webp()) as StickerAddResult.Added).sticker
        first.replaceStickerImage(pack.id, sticker.id, webp(2))
        first.replaceStickerImage(pack.id, sticker.id, webp(3))

        val dir = File(temp.root, pack.id)
        assertEquals(1, dir.listFiles()!!.size)
        // The second edit counts on from the first.
        assertEquals("${sticker.id}_2.webp", store().pack(pack.id)!!.stickers.single().fileName)
        assertEquals(1, store().totalStickers())
    }

    @Test
    fun `replacing an image on a missing sticker changes nothing`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        assertEquals(StickerAddResult.PackMissing, store.replaceStickerImage(pack.id, "nope", webp()))
        assertEquals(StickerAddResult.PackMissing, store.replaceStickerImage("nopack", "nope", webp()))
        assertEquals(0, store.totalStickers())
    }

    @Test
    fun `file names count generations up`() {
        assertEquals("s1_1.webp", StickerPackStore.nextFileName("s1.webp", "s1", "image/webp"))
        assertEquals("s1_2.webp", StickerPackStore.nextFileName("s1_1.webp", "s1", "image/webp"))
        assertEquals("s1_10.webp", StickerPackStore.nextFileName("s1_9.webp", "s1", "image/webp"))
        // An id with an underscore of its own is not mistaken for a counter.
        assertEquals("a_b_1.webp", StickerPackStore.nextFileName("a_b.webp", "a_b", "image/webp"))
    }

    @Test
    fun `search matches a phrase that spans the name and the tags`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        // What an imported "grumpy cat" looks like once the editor has split
        // it: first word in the name, the rest in the tags.
        store.addSticker(pack.id, webp(), name = "grumpy", keywords = listOf("cat"))

        assertEquals(1, store.searchAsGifItems("grumpy cat").size)
    }

    @Test
    fun `a sticker found by its triggers becomes the same item a search lists`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val sticker = (store.addSticker(pack.id, webp(), name = "grumpy") as StickerAddResult.Added).sticker

        assertEquals(store.searchAsGifItems("").single(), store.asGifItem(pack.id, sticker))
        assertEquals(null, store.asGifItem("gone", sticker))
    }

    @Test
    fun `item ids round-trip back to their sticker`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val sticker = (store.addSticker(pack.id, webp()) as StickerAddResult.Added).sticker

        val item = store.searchAsGifItems("").single()
        assertTrue(item.id.startsWith(StickerPackStore.ITEM_PREFIX))
        val found = store.findByItemId(item.id)
        assertNotNull(found)
        assertEquals(pack.id, found!!.first.id)
        assertEquals(sticker.id, found.second.id)
        assertNull(store.findByItemId("giphy_123"))
    }

    @Test
    fun `originals are keyed by sticker id, so a move carries them`() {
        val store = store()
        val from = store.createPack("Cats")!!
        val to = store.createPack("Dogs")!!
        val sticker = (
            store.addSticker(from.id, webp(1), original = byteArrayOf(4))
                as StickerAddResult.Added
            ).sticker

        assertTrue(store.moveSticker(from.id, sticker.id, to.id))
        assertEquals(4.toByte(), store.originalFor(sticker.id)!!.readBytes()[0])
        // And the reload after it does not read the moved sticker as an orphan.
        assertNotNull(store().originalFor(sticker.id))
    }

    @Test
    fun `keeps the picture a sticker was made from, outside the pack`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val sticker = (
            store.addSticker(pack.id, webp(1), original = byteArrayOf(7, 7))
                as StickerAddResult.Added
            ).sticker

        val original = store.originalFor(sticker.id)
        assertNotNull(original)
        assertEquals(7.toByte(), original!!.readBytes()[0])
        // Not in the pack directory: that is what an export walks.
        assertEquals(listOf(sticker.fileName), store.packDir(pack.id)!!.list()!!.toList())
    }

    @Test
    fun `the first edit keeps the picture it replaced, later ones do not`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val sticker = (store.addSticker(pack.id, webp(1)) as StickerAddResult.Added).sticker

        store.replaceStickerImage(pack.id, sticker.id, webp(2))
        assertEquals(1.toByte(), store.originalFor(sticker.id)!!.readBytes()[0])
        // A second edit must not promote the first edit over the picture the
        // sticker actually came from.
        store.replaceStickerImage(pack.id, sticker.id, webp(3))
        assertEquals(1.toByte(), store.originalFor(sticker.id)!!.readBytes()[0])
    }

    @Test
    fun `deleting a sticker or a pack deletes the originals with it`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val one = (
            store.addSticker(pack.id, webp(1), original = byteArrayOf(1))
                as StickerAddResult.Added
            ).sticker
        val two = (
            store.addSticker(pack.id, webp(2), original = byteArrayOf(2))
                as StickerAddResult.Added
            ).sticker

        store.removeSticker(pack.id, one.id)
        assertNull(store.originalFor(one.id))
        assertNotNull(store.originalFor(two.id))

        store.deletePack(pack.id)
        assertNull(store.originalFor(two.id))
    }

    @Test
    fun `reconcile sweeps orphan originals and keeps live ones`() {
        val first = store()
        val pack = first.createPack("Cats")!!
        val sticker = (
            first.addSticker(pack.id, webp(1), original = byteArrayOf(1))
                as StickerAddResult.Added
            ).sticker
        val orphan = File(first.originalsDir(), "s_nobody.webp").apply { writeBytes(byteArrayOf(9)) }

        val second = store()
        assertFalse(orphan.exists())
        // The directory itself is not an unknown pack.
        assertTrue(second.originalsDir()!!.isDirectory)
        assertNotNull(second.originalFor(sticker.id))
    }

    @Test
    fun `keeps the edit beside the picture and reads it back`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val sticker = (
            store.addSticker(pack.id, webp(1), original = byteArrayOf(1))
                as StickerAddResult.Added
            ).sticker
        val edit = StickerEditState(
            cropLeft = 0.25f,
            cropTop = 0.1f,
            cropWidth = 0.5f,
            cropHeight = 0.5f,
            borderWidthPx = 6f,
            borderColor = -1,
            brushPx = 44f,
            hasMask = true,
        )

        store.writeEditState(sticker.id, edit, byteArrayOf(8, 9))
        assertEquals(edit, store().editStateFor(sticker.id))
        assertEquals(8.toByte(), store.maskFor(sticker.id)!!.readBytes()[0])

        // Erasing everything back to nothing takes the mask with it.
        store.writeEditState(sticker.id, edit.copy(hasMask = false), null)
        assertNull(store.maskFor(sticker.id))
        assertNotNull(store.editStateFor(sticker.id))
    }

    @Test
    fun `an unreadable edit reads as none, and loses no picture`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val sticker = (
            store.addSticker(pack.id, webp(1), original = byteArrayOf(1))
                as StickerAddResult.Added
            ).sticker
        store.writeEditState(sticker.id, StickerEditState(brushPx = 20f), null)
        File(store.originalsDir(), "${sticker.id}.json").writeText("{ not json")

        assertNull(store.editStateFor(sticker.id))
        assertNotNull(store.originalFor(sticker.id))
    }

    @Test
    fun `the mask and the edit follow the picture when a sticker goes`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val sticker = (
            store.addSticker(pack.id, webp(1), original = byteArrayOf(1))
                as StickerAddResult.Added
            ).sticker
        store.writeEditState(sticker.id, StickerEditState(hasMask = true), byteArrayOf(2))

        store.removeSticker(pack.id, sticker.id)
        assertNull(store.originalFor(sticker.id))
        assertNull(store.maskFor(sticker.id))
        assertNull(store.editStateFor(sticker.id))
        assertEquals(0, store.originalsDir()!!.listFiles()!!.size)
    }

    @Test
    fun `reconcile keeps a live sticker's mask and edit`() {
        val first = store()
        val pack = first.createPack("Cats")!!
        val sticker = (
            first.addSticker(pack.id, webp(1), original = byteArrayOf(1))
                as StickerAddResult.Added
            ).sticker
        first.writeEditState(sticker.id, StickerEditState(hasMask = true), byteArrayOf(2))
        val orphanMask = File(first.originalsDir(), "s_nobody.mask.png")
            .apply { writeBytes(byteArrayOf(9)) }

        val second = store()
        assertFalse(orphanMask.exists())
        assertNotNull(second.maskFor(sticker.id))
        assertNotNull(second.editStateFor(sticker.id))
    }

    @Test
    fun `clearing the originals leaves the stickers alone`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        val sticker = (
            store.addSticker(pack.id, webp(1), original = byteArrayOf(1))
                as StickerAddResult.Added
            ).sticker

        store.clearOriginals()
        assertNull(store.originalFor(sticker.id))
        assertTrue(store.fileFor(pack.id, sticker)!!.isFile)
        assertEquals(1, store.totalStickers())
    }

    @Test
    fun `a pack whose id is a path is dropped, and nothing outside is touched`() {
        val outside = temp.newFolder("outside")
        val keep = File(outside, "settings.json").apply { writeText("{}") }
        for (id in listOf("../outside", "..", ".", "", "a/../../outside", outside.absolutePath, "packs.json")) {
            val dir = File(temp.root, "stickers").apply { mkdirs() }
            val manifest = File(dir, "packs.json")
            manifest.writeText("""{"packs":[{"id":"$id","name":"Bad","stickers":[]}]}""")

            val store = StickerPackStore(dir)
            assertTrue("$id deleted a file outside", keep.isFile)
            assertEquals(id, "{}", keep.readText())
            assertTrue(id, store.isEmpty())
            // The row is not in the saved list either.
            assertTrue(id, "Bad" !in manifest.readText())
        }
    }

    @Test
    fun `a sticker whose id or file name is a path is dropped, and the rest of its pack stays`() {
        val dir = temp.newFolder("stickers")
        val keep = File(temp.newFolder("outside"), "note.json").apply { writeText("{}") }
        val first = StickerPackStore(dir)
        val pack = first.createPack("Cats")!!
        val good = first.sticker(pack, "grumpy", original = byteArrayOf(7))
        val manifest = File(dir, "packs.json")
        val listed = manifest.readText()
        val bad = listOf(
            "../../outside/note" to good.fileName,
            "s1" to "../../outside/note.json",
            "s2" to keep.absolutePath,
            "s3" to "..",
        ).joinToString("") { (id, fileName) -> """{"id":"$id","fileName":"$fileName","mime":"image/webp"},""" }
        assertEquals(1, Regex.fromLiteral("\"stickers\":[").findAll(listed).count())
        manifest.writeText(listed.replace("\"stickers\":[", "\"stickers\":[$bad"))

        val second = StickerPackStore(dir)
        assertEquals(listOf(good), second.pack(pack.id)!!.stickers)
        assertTrue(second.fileFor(pack.id, good)!!.isFile)
        assertNotNull(second.originalFor(good.id))
        second.deletePack(pack.id)
        assertEquals("{}", keep.readText())
        assertTrue("outside" !in manifest.readText())
    }

    @Test
    fun `a corrupt manifest loses no images`() {
        val store = store()
        val pack = store.createPack("Cats")!!
        store.addSticker(pack.id, webp())
        val dir = store.packDir(pack.id)!!
        File(temp.root, "packs.json").writeText("{ not json")

        assertTrue(store().isEmpty())
        // The manifest is unreadable, so the directory is left for a repair,
        // not swept as an orphan.
        assertTrue(dir.isDirectory)
        assertEquals(1, dir.listFiles()!!.size)
    }
}
