package com.wasimaster.wmkeyboard.core.modules

import android.annotation.SuppressLint
import android.os.Build
import com.wasimaster.wmkeyboard.core.debug.DebugLog
import java.io.File

/**
 * Adds a directory to the ones the app's class loader looks for native
 * libraries in, for Android 10 and older.
 *
 * `System.loadLibrary(name)` asks the class loader for the file. When it knows
 * none, Android 11 and later go on to ask the linker for the name, and there
 * the `dlopen` in [NativeDelivery.preload] has already put it; Android 10 and
 * older give up instead. So a downloaded library that a dependency loads
 * itself (ML Kit's readers, translation, LiteRT) opened with no error and was
 * then reported missing, and Read never worked on those phones.
 *
 * The class loader has no public way to be given a directory. The fields and
 * constructors used here are on the lists of ones an app may still reach in
 * Android 9 and 10, and are open in 7 and 8, and no newer version gets here.
 */
internal object NativeLibraryPath {
    private const val TAG = "NativeLibraryPath"

    private val added = HashSet<String>()

    /** Whether this Android looks in the class loader's directories and nowhere else. */
    val needed: Boolean get() = Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q

    /**
     * Puts [dir] first, before the system's own directories: a phone that
     * ships another copy of the library there would hand out that one, which
     * an app may not open. True when it is there.
     */
    @SuppressLint("DiscouragedPrivateApi", "PrivateApi")
    @Synchronized
    fun add(dir: File): Boolean {
        if (!needed || dir.path in added) return true
        return runCatching {
            val loader = checkNotNull(NativeLibraryPath::class.java.classLoader)
            val pathListField = Class.forName("dalvik.system.BaseDexClassLoader").getDeclaredField("pathList")
            pathListField.isAccessible = true
            val pathList = checkNotNull(pathListField.get(loader))
            val elementsField = pathList.javaClass.getDeclaredField("nativeLibraryPathElements")
            elementsField.isAccessible = true
            val old = elementsField.get(pathList) as Array<*>
            val type = checkNotNull(old.javaClass.componentType)
            // A copy with room for one more keeps the array's own element type.
            val elements = java.lang.reflect.Array.newInstance(type, old.size + 1)
            java.lang.reflect.Array.set(elements, 0, element(type, dir))
            System.arraycopy(old, 0, elements, 1, old.size)
            elementsField.set(pathList, elements)
            added += dir.path
        }.onFailure { DebugLog.w(TAG, "${dir.name} was not added: $it") }.isSuccess
    }

    /** `NativeLibraryElement(dir)` from Android 8, `Element(dir, isDirectory, zip, dexFile)` before it. */
    private fun element(type: Class<*>, dir: File): Any {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val make = type.getDeclaredConstructor(File::class.java)
            make.isAccessible = true
            return make.newInstance(dir)
        }
        val make = type.getDeclaredConstructor(
            File::class.java, Boolean::class.javaPrimitiveType, File::class.java, Class.forName("dalvik.system.DexFile"),
        )
        make.isAccessible = true
        return make.newInstance(dir, true, null, null)
    }
}
