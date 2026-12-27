package com.wasimaster.wmkeyboard.core.addons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AddonStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun store(dir: File? = File(temp.root, "addons")) = AddonStore(dir?.apply { mkdirs() })

    private val githubManifest =
        "https://raw.githubusercontent.com/user/repo/HEAD/wmkeyboard-repo.json"

    // ---- repositories --------------------------------------------------

    @Test
    fun `adding a repository stores its resolved manifest URL`() {
        val added = store().addRepo("https://github.com/user/repo")
        assertNotNull(added)
        assertEquals(githubManifest, added!!.manifestUrl)
        // The pasted form is kept too, because that is what the user recognises.
        assertEquals("https://github.com/user/repo", added.url)
    }

    @Test
    fun `an unresolvable URL is not added`() {
        val s = store()
        assertNull(s.addRepo("http://example.com/wmkeyboard-repo.json"))
        assertNull(s.addRepo(""))
        assertTrue(s.repos().isEmpty())
    }

    @Test
    fun `adding the same repository twice is idempotent`() {
        val s = store()
        // Two spellings of the same place — pasting either, or following a deep
        // link to a repository already added, must not produce a duplicate.
        s.addRepo("https://github.com/user/repo")
        s.addRepo(githubManifest)
        assertEquals(1, s.repos().size)
    }

    @Test
    fun `repositories survive a reload`() {
        val dir = File(temp.root, "addons")
        store(dir).addRepo("https://github.com/user/repo")
        assertEquals(1, AddonStore(dir).repos().size)
    }

    @Test
    fun `removing a repository leaves its installs alone`() {
        // An installed theme is still the user's theme; removing the source
        // only stops the update check.
        val s = store()
        val ref = s.addRepo("https://github.com/user/repo")!!
        s.markInstalled("repo/theme", InstalledAddon(version = "1.0.0", type = AddonType.Theme))
        s.removeRepo(ref.manifestUrl)
        assertTrue(s.repos().isEmpty())
        assertEquals(1, s.installed().size)
    }

    @Test
    fun `the repository cap is enforced`() {
        val s = store()
        repeat(AddonStore.MAX_REPOS + 5) { s.addRepo("https://example.com/r$it") }
        assertEquals(AddonStore.MAX_REPOS, s.repos().size)
    }

    @Test
    fun `a cached manifest is stored against its repository`() {
        val s = store()
        val ref = s.addRepo("https://github.com/user/repo")!!
        assertNull(s.manifestText(ref.manifestUrl))
        s.cacheManifest(ref.manifestUrl, """{"format":"wmkeyboard-repo"}""", now = 5L)
        assertEquals("""{"format":"wmkeyboard-repo"}""", s.manifestText(ref.manifestUrl))
        assertEquals(5L, s.repo(ref.manifestUrl)?.fetchedAt)
        // Read from its file, not held for as long as the keyboard runs.
        assertEquals("", s.repo(ref.manifestUrl)?.cachedManifest)
        assertEquals("""{"format":"wmkeyboard-repo"}""", AddonStore(File(temp.root, "addons")).manifestText(ref.manifestUrl))
    }

    /** What builds up to 0.6.9 wrote: the manifest inside the repository list. */
    private fun oldRepos(dir: File, manifest: String = "{ \\\"é\\\": 1 }") = File(dir.apply { mkdirs() }, "repos.json").writeText(
        """{"version":1,"repos":[{"url":"https://github.com/user/repo","manifestUrl":"$githubManifest",""" +
            """"addedAt":3,"cachedManifest":"$manifest","fetchedAt":7,"seeded":true}],""" +
            """"autoRefresh":false,"refreshUnmeteredOnly":true,"forgeToken":"t"}""",
    )

    @Test
    fun `a manifest an older build kept in the list moves to its own file`() {
        val dir = File(temp.root, "addons")
        oldRepos(dir)
        val s = store(dir)
        assertEquals("{ \"é\": 1 }", s.manifestText(githubManifest))
        val repos = File(dir, "repos.json")
        assertFalse(repos.readText().contains("é"))

        // Everything else in the list came along, and the next start finds the manifest too.
        val again = AddonStore(dir)
        assertEquals("{ \"é\": 1 }", again.manifestText(githubManifest))
        assertFalse(again.autoRefresh())
        assertTrue(again.refreshUnmeteredOnly())
        assertEquals("t", again.forgeToken())
        val ref = AddonRepoRef("https://github.com/user/repo", githubManifest, addedAt = 3, fetchedAt = 7, seeded = true)
        assertEquals(listOf(ref), again.repos())

        // Back to the old build and here again: its newer manifest is the one.
        oldRepos(dir, manifest = "{}")
        assertEquals("{}", AddonStore(dir).manifestText(githubManifest))
        assertEquals("{}", AddonStore(dir).manifestText(githubManifest))
    }

    @Test
    fun `moving the manifests out leaves an installed list it cannot read alone`() {
        val dir = File(temp.root, "addons")
        oldRepos(dir)
        File(dir, "installed.json").writeText("also not json")
        store(dir)
        assertEquals("also not json", File(dir, "installed.json").readText())
    }

    @Test
    fun `a manifest that cannot have a file of its own stays in the list`() {
        val dir = File(temp.root, "addons")
        oldRepos(dir)
        // A plain file where the directory should go: no manifest can be written.
        File(dir, "manifests").writeText("")
        val s = store(dir)
        assertEquals("{ \"é\": 1 }", s.manifestText(githubManifest))
        s.cacheManifest(githubManifest, "{}")
        assertEquals("{}", s.manifestText(githubManifest))
        assertEquals("{}", AddonStore(dir).manifestText(githubManifest))
        File(dir, "manifests").delete()
        assertEquals("{}", AddonStore(dir).manifestText(githubManifest))
        assertEquals(1, File(dir, "manifests").list()?.size)
    }

    @Test
    fun `a repository is due when its manifest is old or its file is gone`() {
        val dir = File(temp.root, "addons")
        val s = store(dir)
        s.addRepo("https://github.com/user/repo")
        s.addRepo("https://github.com/user/other")
        val (first, second) = s.repos().map { it.manifestUrl }
        s.cacheManifest(first, "{}", now = 100L)
        s.cacheManifest(second, "{}", now = 150L)
        assertEquals(emptyList<String>(), s.reposToFetch(age = 60L, now = 159L).map { it.manifestUrl })
        assertEquals(listOf(first), s.reposToFetch(age = 60L, now = 160L).map { it.manifestUrl })

        // What deleting the folder on the Storage screen does: the store is not told.
        File(dir, "manifests").deleteRecursively()
        assertEquals(listOf(first, second), s.reposToFetch(age = 60L, now = 159L).map { it.manifestUrl })
    }

    @Test
    fun `a removed repository takes its manifest with it`() {
        val dir = File(temp.root, "addons")
        val s = store(dir)
        s.addRepo("https://github.com/user/repo")
        s.addRepo("https://github.com/user/other")
        s.repos().forEach { s.cacheManifest(it.manifestUrl, it.url) }
        s.removeRepo(githubManifest)
        assertNull(s.manifestText(githubManifest))
        assertEquals(1, File(dir, "manifests").list()?.size)
        assertEquals("https://github.com/user/other", s.manifestText(s.repos().single().manifestUrl))
        s.addRepo("https://github.com/user/repo")
        assertNull(s.manifestText(githubManifest))
    }

    // ---- seeding -------------------------------------------------------

    @Test
    fun `seeding adds every bundled repository once`() {
        val dir = File(temp.root, "addons")
        val s = store(dir)
        s.seedIfNeeded()
        s.seedIfNeeded()
        assertEquals(AddonStore.SEED_URLS.size, s.repos().size)
        assertTrue(s.repos().all { it.seeded })
    }

    @Test
    fun `removing a seeded repository sticks`() {
        // Helpfully re-adding it on the next launch reads as the app ignoring
        // the user, which is why the marker is a file rather than a check for
        // the repository's presence.
        val dir = File(temp.root, "addons")
        val first = store(dir)
        first.seedIfNeeded()
        first.repos().forEach { first.removeRepo(it.manifestUrl) }

        val second = AddonStore(dir)
        second.seedIfNeeded()
        assertTrue("a seed came back after being removed", second.repos().isEmpty())
    }

    @Test
    fun `a repository added to the seed list reaches an install that already seeded`() {
        // The reason the marker lists URLs rather than holding one "done" flag:
        // without this, only new installs would ever see a newly bundled
        // repository.
        val dir = File(temp.root, "addons").apply { mkdirs() }
        File(dir, ".seeded").writeText(AddonStore.SEED_URLS.first())

        val s = store(dir)
        s.seedIfNeeded()

        val urls = s.repos().map { it.url }
        assertEquals(AddonStore.SEED_URLS.drop(1), urls)
    }

    @Test
    fun `the pre-URL marker counts as the first repository having been offered`() {
        // Builds before the list wrote a bare timestamp. Reading that as "all
        // seeding done" would have hidden every later addition; reading it as
        // "nothing done" would have re-added a repository the user removed.
        val dir = File(temp.root, "addons").apply { mkdirs() }
        File(dir, ".seeded").writeText("1750000000000")

        val s = store(dir)
        s.seedIfNeeded()

        assertTrue(
            "the original seed came back",
            s.repos().none { it.url == AddonStore.SEED_URL },
        )
        assertEquals(AddonStore.SEED_URLS.size - 1, s.repos().size)
    }

    // ---- installs ------------------------------------------------------

    @Test
    fun `installs round-trip through disk`() {
        val dir = File(temp.root, "addons")
        val record = InstalledAddon(
            version = "1.2.0",
            type = AddonType.IconPack,
            localRef = "pack_1",
            name = "Lucide",
            repoName = "Sample",
        )
        store(dir).markInstalled("sample/lucide", record)

        val reloaded = AddonStore(dir).installed("sample/lucide")
        assertEquals(record, reloaded)
    }

    @Test
    fun `uninstalling forgets the record`() {
        val s = store()
        s.markInstalled("a/b", InstalledAddon(version = "1.0.0", type = AddonType.Theme))
        s.markUninstalled("a/b")
        assertNull(s.installed("a/b"))
    }

    @Test
    fun `reconcile drops records whose local target is gone`() {
        // The user deleted the theme from the Themes screen. Without this the
        // addon would keep claiming to be installed and offer an Update for
        // something that no longer exists.
        val s = store()
        s.markInstalled("a/kept", InstalledAddon(version = "1.0.0", localRef = "kept"))
        s.markInstalled("a/gone", InstalledAddon(version = "1.0.0", localRef = "gone"))
        s.reconcileInstalled { it.localRef == "kept" }
        assertEquals(setOf("a/kept"), s.installed().keys)
    }

    // ---- finding a record from a route ---------------------------------

    @Test
    fun `installedFor finds a record by repository url and addon id`() {
        val s = store()
        s.markInstalled(
            "sample/midnight",
            InstalledAddon(type = AddonType.Theme, manifestUrl = "https://a/repo.json"),
        )
        s.markInstalled(
            "other/midnight",
            InstalledAddon(type = AddonType.Theme, manifestUrl = "https://b/repo.json"),
        )

        // Two repositories can ship an addon with the same id; the URL is what
        // tells the routes apart.
        assertEquals("other/midnight", s.installedFor("https://b/repo.json", "midnight")?.first)
        assertNull(s.installedFor("https://c/repo.json", "midnight"))
    }

    @Test
    fun `installedFor falls back to a record written before urls were stored`() {
        val s = store()
        s.markInstalled("sample/lucide", InstalledAddon(type = AddonType.IconPack))

        val found = s.installedFor("https://anything/repo.json", "lucide")
        assertEquals("sample/lucide", found?.first)
    }

    // ---- direct boot ---------------------------------------------------

    @Test
    fun `with no directory the store reads as empty and writes nothing`() {
        // Before the first unlock there is no filesDir to point at. Reading as
        // empty is right; throwing, or pretending to persist, is not.
        val s = store(dir = null)
        assertTrue(s.repos().isEmpty())
        assertNull(s.addRepo("https://github.com/user/repo")?.let { s.repo(it.manifestUrl) })
        s.markInstalled("a/b", InstalledAddon(version = "1.0.0"))
        s.seedIfNeeded()
        assertTrue("nothing should have been written", temp.root.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `attaching a directory after unlock picks up what is on disk`() {
        val dir = File(temp.root, "addons").apply { mkdirs() }
        store(dir).addRepo("https://github.com/user/repo")

        val locked = AddonStore(null)
        assertTrue(locked.repos().isEmpty())
        locked.attach(dir)
        assertEquals(1, locked.repos().size)
    }

    @Test
    fun `an unreadable manifest is survived rather than thrown`() {
        val dir = File(temp.root, "addons").apply { mkdirs() }
        File(dir, "repos.json").writeText("{ this is not json")
        File(dir, "installed.json").writeText("also not json")
        val s = AddonStore(dir)
        assertTrue(s.repos().isEmpty())
        assertTrue(s.installed().isEmpty())
        // And the store is still usable afterwards.
        assertNotNull(s.addRepo("https://github.com/user/repo"))
    }

    @Test
    fun `the revision flow advances on every change`() {
        val s = store()
        val before = s.revision.value
        s.addRepo("https://github.com/user/repo")
        assertFalse(s.revision.value == before)
    }
}
