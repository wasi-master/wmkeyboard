package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.settings.DynamicStickerSettings
import com.wasimaster.wmkeyboard.core.stickers.dynamic.DynStickerStore
import com.wasimaster.wmkeyboard.ime.dynstickers.DynStickerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger

/** The dynamic sticker templates are read when a sticker is asked for, not with the keyboard's first view. */
@RunWith(RobolectricTestRunner::class)
class DynStickerControllerTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val refreshes = AtomicInteger()
    private val shared = DynStickerStore::class.java.getDeclaredField("shared").apply { isAccessible = true }

    private val host = Proxy.newProxyInstance(
        javaClass.classLoader,
        arrayOf(DynStickerController.Host::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "getSettings" -> DynamicStickerSettings()
            "refreshGrid" -> {
                refreshes.incrementAndGet()
                Unit
            }
            else -> error("not expected: ${method.name}")
        }
    } as DynStickerController.Host

    @Before
    fun noStoreYet() = shared.set(null, null)

    @After
    fun tearDown() {
        scope.cancel()
        shared.set(null, null)
    }

    @Test
    fun `made with the view, it reads no templates until the grid asks`() {
        val controller = DynStickerController(RuntimeEnvironment.getApplication(), scope, host)
        controller.callbacks
        assertEquals(emptyList<Any>(), controller.offerFor("good morning"))
        ShadowLooper.idleMainLooper()
        assertNull(shared.get(null))

        // On the main thread, the one the store's own collector could re-enter on.
        controller.panelItems("")
        assertNotNull(shared.get(null))
        controller.onDestroy()
    }

    @Test
    fun `a change of the packs draws the grid again, the first read does not`() {
        // A favourite on disk, so that the chips show when the first round has run.
        File(RuntimeEnvironment.getApplication().filesDir, DynStickerStore.DIR_NAME).apply { mkdirs() }
            .resolve("state.json").writeText("""{"favourites":["mine/one"]}""")
        val controller = DynStickerController(RuntimeEnvironment.getApplication(), scope, host)
        controller.panelItems("")
        idleUntil { controller.ui.value.hasFavourites }
        assertTrue("the first round never ran", controller.ui.value.hasFavourites)
        settle()
        assertEquals(0, refreshes.get())

        DynStickerStore.get(RuntimeEnvironment.getApplication()).reload()
        idleUntil { refreshes.get() > 0 }
        settle()
        assertEquals(1, refreshes.get())
        controller.onDestroy()
    }

    private fun idleUntil(waitMs: Long = WAIT_MS, done: () -> Boolean) {
        val deadline = System.nanoTime() + waitMs * 1_000_000
        while (!done() && System.nanoTime() < deadline) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(POLL_MS)
        }
    }

    /** Time for a refresh that should not come to be posted from the other thread, and run. */
    private fun settle() = idleUntil(SETTLE_MS) { false }

    private companion object {
        const val WAIT_MS = 10_000L
        const val SETTLE_MS = 300L
        const val POLL_MS = 10L
    }
}
