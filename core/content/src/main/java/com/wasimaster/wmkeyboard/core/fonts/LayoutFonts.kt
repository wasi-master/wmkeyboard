package com.wasimaster.wmkeyboard.core.fonts

import com.wasimaster.wmkeyboard.core.integrity.IntegrityChecks
import android.content.Context
import android.os.SystemClock
import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoints
import com.wasimaster.wmkeyboard.core.endpoints.ServiceRepo
import com.wasimaster.wmkeyboard.core.netlog.NetLog
import com.wasimaster.wmkeyboard.core.netlog.NetSource
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Default faces for scripts no phone font covers, fetched the first time the
 * keyboard draws that script: from the data repository, or from where its
 * makers publish it ([Entry.directUrl]).
 *
 * The keyboard reaches one as `installed:<name>`, the same id an add-on font
 * is reached by, so once the file is in the [FontStore] nothing about it is
 * special and the user can still pick another face for the script. What this
 * adds is getting it there: when that id finds no installed font and the name
 * is one listed here, the keyboard asks for it ([request]) and draws the keys
 * in the fallback face until it lands, at which point [installs] moves and the
 * board picks it up.
 *
 * Today that is Klingon pIqaD, whose letters live in the Private Use Area
 * (the ConScript registry's U+F8D0–U+F8FF) and so in no system font at all,
 * Noto Sans SignWriting, which phones leave out, and Noto Sans Myanmar for
 * Burmese keys on a phone whose own Myanmar font may be a Zawgyi one.
 * [Entry.sha256] pins each file, so a mirror [ServiceRepo.DATA] points at
 * cannot serve a different one.
 */
object LayoutFonts {

    class Entry(
        val name: String,
        val author: String,
        val version: String,
        /** Inside the data repository; unused when [directUrl] is set. */
        val repoPath: String = "",
        val sizeBytes: Long,
        val sha256: String,
        /** The file at its makers', pinned to a commit, for a face the data repository has no copy of. */
        val directUrl: String? = null,
    ) {
        val url: String get() = directUrl ?: ServiceEndpoints.repo(ServiceRepo.DATA).rawUrl(repoPath)
    }

    /** Klingon pIqaD HaSta, SIL OFL 1.1, for the Klingon pIqaD layout. */
    val KLINGON_PIQAD = Entry(
        name = "Klingon pIqaD HaSta",
        author = "Mike Neff, Michael Everson",
        version = "2.003",
        repoPath = "fonts/tlh/klingon-piqad-hasta.ttf",
        sizeBytes = 99_920L,
        sha256 = "b71d452bdebf7f92e338d594a0a05f143e879011f8ced7191f5ce516e5ca1e09",
    )

    /**
     * Noto Sans Myanmar, SIL OFL 1.1, for Burmese keys with Unicode key font
     * on: a phone set up for Zawgyi replaces its Myanmar font with a Zawgyi
     * one, which draws Unicode wrong, and the Google Fonts provider that
     * would otherwise supply this face is missing on many of those phones.
     */
    val NOTO_SANS_MYANMAR = Entry(
        name = "Noto Sans Myanmar",
        author = "The Noto Project Authors",
        version = "2.107",
        repoPath = "fonts/my/noto-sans-myanmar-regular.ttf",
        sizeBytes = 195_088L,
        sha256 = "fafce4db400bc0b214907ccdbfb0ad2f18a57bfefd08c8a571830b84088cf2fc",
    )

    /**
     * Noto Sans SignWriting, SIL OFL 1.1, for the SignWriting layout. Its
     * OpenType rules are what turn a hand and its fill and rotation marks into
     * one drawing, and set the features of a face on the head before them. The
     * CFF build, half the size of the TrueType one.
     */
    val NOTO_SANS_SIGNWRITING = Entry(
        name = "Noto Sans SignWriting",
        author = "The Noto Project Authors",
        version = "2.005",
        sizeBytes = 2_780_224L,
        sha256 = "64f52f62d29924eaae3171f379957e30aa5a25b4b9eea8d64ee5c9b3468ab501",
        directUrl = "https://raw.githubusercontent.com/notofonts/notofonts.github.io/" +
            "697036293e33348e51314b5faaf0ae280b42b25d/fonts/NotoSansSignWriting/unhinted/otf/" +
            "NotoSansSignWriting-Regular.otf",
    )

    private val entries = listOf(KLINGON_PIQAD, NOTO_SANS_MYANMAR, NOTO_SANS_SIGNWRITING)

    /** The entry installed under [name], or null for a font this does not fetch. */
    fun byName(name: String): Entry? = entries.firstOrNull { it.name.equals(name, ignoreCase = true) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Names being fetched, and when each name's last fetch failed (uptime ms). */
    private val running = ConcurrentHashMap.newKeySet<String>()
    private val failedAt = ConcurrentHashMap<String, Long>()

    private val _installs = MutableStateFlow(0)

    /**
     * Moves each time one of these fonts is installed, for the keyboard to
     * resolve its faces again: the font id it already holds is unchanged, and
     * only what it points at has appeared.
     */
    val installs: StateFlow<Int> = _installs.asStateFlow()

    /**
     * Fetches and installs [entry] in the background, unless it is on its way
     * or failed less than [RETRY_AFTER_MS] ago: this is asked on every resolve
     * of a face that is not there yet, and offline that is every time the
     * keyboard draws. A failure is tried again after the pause rather than
     * never, so a phone that was offline at first still gets the font.
     */
    fun request(context: Context, entry: Entry) {
        val now = SystemClock.uptimeMillis()
        val failed = failedAt[entry.name]
        if (failed != null && now - failed < RETRY_AFTER_MS) return
        if (!running.add(entry.name)) return
        val app = context.applicationContext
        scope.launch {
            val installed = runCatching { fetchAndInstall(app, entry) }.getOrDefault(false)
            running.remove(entry.name)
            if (installed) {
                failedAt.remove(entry.name)
                _installs.value++
            } else {
                failedAt[entry.name] = SystemClock.uptimeMillis()
            }
        }
    }

    private fun fetchAndInstall(context: Context, entry: Entry): Boolean {
        val store = FontStore.get(context)
        if (store.textFonts().any { it.name.equals(entry.name, ignoreCase = true) }) return true
        val bytes = fetch(entry) ?: return false
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        if (!IntegrityChecks.accept(digest == entry.sha256, entry.name)) return false
        val result = FontFile.import(
            input = ByteArrayInputStream(bytes),
            store = store,
            name = entry.name,
            author = entry.author,
            version = entry.version,
        )
        return result is FontImportResult.Imported
    }

    /** The file's bytes, or null for any answer that is not exactly the file. */
    private fun fetch(entry: Entry): ByteArray? {
        val url = entry.url
        val connection = URL(url).openConnection() as HttpURLConnection
        val netCall = NetLog.call(NetSource.DOWNLOAD_FONT, "GET", url, route = NetLog.pathOf(url))
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", USER_AGENT)
            netCall.status = connection.responseCode
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            val out = ByteArrayOutputStream(entry.sizeBytes.toInt())
            netCall.countIn(connection.inputStream).use { input ->
                val buffer = ByteArray(BUFFER_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    // A server sending more than the file is not sending the file.
                    if (out.size() + read > entry.sizeBytes) return null
                    out.write(buffer, 0, read)
                }
            }
            return out.toByteArray().takeIf { it.size.toLong() == entry.sizeBytes }
        } catch (t: Throwable) {
            netCall.fail(t)
            throw t
        } finally {
            connection.disconnect()
            netCall.end()
        }
    }

    private const val USER_AGENT = "WMKeyboard layout font downloader"
    private const val RETRY_AFTER_MS = 60_000L
    private const val TIMEOUT_MS = 15_000
    private const val BUFFER_BYTES = 16 * 1024
}
