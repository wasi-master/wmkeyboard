package com.wasimaster.wmkeyboard.docshots

import android.app.AppOpsManager
import android.app.Application
import android.graphics.Bitmap
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.espresso.AppNotIdleException
import androidx.test.espresso.IdlingPolicies
import java.lang.reflect.Field
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.ShadowStatFs
import org.robolectric.shadows.StorageVolumeBuilder

/** What every shot needs in place before its screen opens. */
internal fun prepareDevice(app: Application) {
    grantInternet(app)
    // Robolectric has no shared storage, and asking whether the app may manage all files throws without one.
    ShadowEnvironment.addExternalDir("sdcard")
    sharedStorage(app)
    // Robolectric's native side looks up Java's buffer classes the first time anything needs one, and
    // aborts the whole process when several threads get there at once: a gallery's thumbnails, say, in
    // the first shot of a run. One use from this thread and the lookup is done.
    Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(ByteBuffer.allocate(4))
    // The keyboard reads the settings through one flow that lives as long as the process, and the
    // first shot's would go on reading that shot's own files: a later shot's custom themes are not in
    // them. The next reader starts a new one. The object is internal to core:settings.
    val shared = Class.forName("com.wasimaster.wmkeyboard.core.settings.SharedSettings")
    shared.getMethod("reset").invoke(shared.getField("INSTANCE").get(null))
}

/**
 * The phone's own storage as one mounted volume with a size, which the Files
 * tool names its folders after, and All files access off until a shot turns
 * it on: Robolectric answers that it is on until it is told anything.
 */
private fun sharedStorage(app: Application) {
    val root = Environment.getExternalStorageDirectory()
    shadowOf(app.getSystemService(StorageManager::class.java)).run {
        resetStorageVolumeList()
        addStorageVolume(
            StorageVolumeBuilder("primary", root, "Internal shared storage", Process.myUserHandle(), Environment.MEDIA_MOUNTED)
                .setIsPrimary(true)
                .build(),
        )
    }
    // 128 GB with a little over half of it used, in the shadow's 4 KB blocks.
    ShadowStatFs.registerStats(root, 31_250_000, 14_000_000, 14_000_000)
    shadowOf(app.getSystemService(AppOpsManager::class.java))
        .setMode("android:manage_external_storage", Process.myUid(), app.packageName, AppOpsManager.MODE_ERRORED)
}

/** Milliseconds a busy screen is waited for once it has shown that it never goes idle. */
private const val BUSY_WAIT_MS = 600L

/**
 * Lets a shot go on when its screen never reads idle.
 *
 * A focused field's cursor blinks for as long as it is on screen, some panels
 * animate without end, and now and then a Compose root waits for a layout pass
 * Robolectric never makes. Compose's test rule waits for idle before every look
 * at the screen and fails when that does not come, though the picture is long
 * finished. Here the wait gives up quietly instead, after the usual timeout the
 * first time and [BUSY_WAIT_MS] from then on.
 *
 * The rule keeps its waiting in an internal `IdlingStrategy`, with no way to
 * hand it another, so the one in place is wrapped by reflection.
 */
internal fun tolerateBusyScreens(rule: ComposeTestRule) {
    val environment = requireNotNull(fieldNamed(rule.javaClass, "environment").get(rule))
    val slot = fieldNamed(environment.javaClass, "idlingStrategy")
    val strategy = slot.get(environment)
    val type = slot.type
    slot.set(
        environment,
        Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
            try {
                method.isAccessible = true
                method.invoke(strategy, *(args ?: emptyArray()))
            } catch (e: InvocationTargetException) {
                val cause = e.targetException
                if (cause !is AppNotIdleException) throw cause
                freeStuckRoots()
                IdlingPolicies.setMasterPolicyTimeout(BUSY_WAIT_MS, TimeUnit.MILLISECONDS)
                null
            }
        },
    )
}

private fun fieldNamed(type: Class<*>, name: String): Field =
    generateSequence<Class<*>>(type) { it.superclass }
        .firstNotNullOf { owner -> owner.declaredFields.firstOrNull { it.name == name } }
        .apply { isAccessible = true }
