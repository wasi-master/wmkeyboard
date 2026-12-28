package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.feedback.SoundPackStore
import com.wasimaster.wmkeyboard.core.feedback.SoundStore
import com.wasimaster.wmkeyboard.core.fonts.FontStore
import com.wasimaster.wmkeyboard.core.icons.IconLibrary
import com.wasimaster.wmkeyboard.core.icons.IconOverrides
import com.wasimaster.wmkeyboard.core.icons.IconPackStore
import com.wasimaster.wmkeyboard.core.icons.IconSlotGroup
import com.wasimaster.wmkeyboard.core.icons.IconSlots
import com.wasimaster.wmkeyboard.core.icons.SystemIconPacks
import com.wasimaster.wmkeyboard.core.script.ScriptId
import com.wasimaster.wmkeyboard.core.settings.KeySoundStyle
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.ThemeSetup
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.selfAndVariants
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.ui.BuiltinIcons
import com.wasimaster.wmkeyboard.ime.ui.IconDefaults
import com.wasimaster.wmkeyboard.ime.ui.KeyboardFonts
import com.wasimaster.wmkeyboard.ime.ui.toSvg
import java.io.ByteArrayOutputStream
import java.io.File

/** Reading the user's own look off the phone, for a theme file that carries it. */
internal object ThemeSetups {

    /** A font past this goes by name alone: a CJK face would make the file too large to send. */
    private const val MAX_FONT_BYTES = 12L * 1024 * 1024

    private const val SYSTEM_ICON_PX = 192

    /**
     * The fonts, icons, shapes and key sound [settings] draw around [theme], or
     * null when the theme's own file already says all of it. Blocking.
     */
    fun of(context: Context, theme: ThemeSpec, settings: KeyboardSettings): ThemeSetup? = ThemeSetup(
        settings = settings,
        icons = iconsOf(context, theme, settings),
        fonts = fontsOf(context, theme, settings),
        soundName = soundNameOf(context, settings),
    ).takeIf { it.addsTo(theme) }

    private fun fontsOf(context: Context, theme: ThemeSpec, settings: KeyboardSettings): Map<String, ThemeSetup.Font> {
        val store = FontStore.get(context)
        val own = theme.selfAndVariants().flatMap { listOfNotNull(it.fontId) + it.scriptFontIds.values }
        return buildMap {
            put(KeyboardFonts.CUSTOM_ID, settings.customFontName, KeyboardFonts.customFontFile(context), settings.keyFontId)
            for ((script, id) in settings.scriptFontIds) {
                val scriptId = ScriptId.entries.firstOrNull { it.name == script } ?: continue
                val file = KeyboardFonts.customScriptFontFile(context, scriptId) ?: continue
                val customId = KeyboardFonts.customScriptFontId(scriptId) ?: continue
                put(customId, settings.customScriptFontNames[script].orEmpty(), file, id)
            }
            for (id in own + settings.keyFontId + settings.scriptFontIds.values) {
                // By id, then by name: what a theme that came in a file says.
                val wanted = FontStore.storeIdOf(id) ?: continue
                val font = store.font(wanted)
                    ?: store.textFonts().firstOrNull { it.name.equals(wanted, ignoreCase = true) }
                    ?: continue
                store.existingFileFor(font.id)?.let { put(id, font.name, it, id) }
            }
        }
    }

    /** Adds the font [id] in [file], when [worn] says the keyboard draws in it. */
    private fun MutableMap<String, ThemeSetup.Font>.put(id: String, name: String, file: File, worn: String) {
        if (worn != id || !file.isFile || file.length() == 0L) return
        val fits = file.length() <= MAX_FONT_BYTES
        put(
            id,
            ThemeSetup.Font(
                name = name.ifBlank { file.nameWithoutExtension },
                bytes = if (fits) ({ runCatching { file.readBytes() }.getOrNull() }) else null,
            ),
        )
    }

    private fun soundNameOf(context: Context, settings: KeyboardSettings): String? = when (settings.sound.style) {
        KeySoundStyle.CUSTOM ->
            SoundStore.get(context).sounds().firstOrNull { it.id == settings.sound.customId }?.name
        KeySoundStyle.PACK ->
            SoundPackStore.get(context).packs().firstOrNull { it.id == settings.sound.packId }?.name
        else -> null
    }

    /**
     * Every icon the Icons screen changed, as a file: the same layers, in the
     * same order, as `buildIconSet` draws them. A theme that decides its own
     * keys keeps them.
     */
    private fun iconsOf(context: Context, theme: ThemeSpec, settings: KeyboardSettings): Map<String, ByteArray> {
        val store = IconPackStore.get(context)
        val active = settings.icons.activePackId
        val packSlots = store.pack(active)?.slots.orEmpty().toSet()
        val files = HashMap<String, ByteArray>()
        for (slot in packSlots) {
            if (IconSlots.variantOf(slot) == null) fileBytes(store.fileFor(active, slot))?.let { files[slot] = it }
        }
        for ((slot, source) in settings.icons.overrides) {
            val variant = IconOverrides.variantOf(source)
            if (variant != null) {
                val key = IconSlots.variantKey(slot, variant)
                val look = when {
                    key in packSlots -> fileBytes(store.fileFor(active, key))
                    slot in packSlots -> null
                    else -> IconDefaults.variant(slot, variant)?.toSvg()?.toByteArray()
                }
                if (look != null) files[slot] = look
                continue
            }
            val bytes = iconBytes(context, store, slot, source)
            if (bytes != null) files[slot] = bytes else files.remove(slot)
        }
        val ownsKeys = theme.keyIconPack?.let { wanted ->
            wanted.isEmpty() || store.packs().any { it.id == wanted || it.name.equals(wanted, ignoreCase = true) }
        } ?: false
        if (ownsKeys) IconSlots.inGroup(IconSlotGroup.KEY).forEach { files.remove(it.id) }
        return files
    }

    private fun iconBytes(context: Context, store: IconPackStore, slot: String, source: String): ByteArray? = when {
        source.startsWith(IconOverrides.BUILTIN_PREFIX) ->
            BuiltinIcons.byName(source.removePrefix(IconOverrides.BUILTIN_PREFIX))?.toSvg()?.toByteArray()
        source.startsWith(IconOverrides.PACK_PREFIX) ->
            fileBytes(store.fileFor(source.removePrefix(IconOverrides.PACK_PREFIX), slot))
        source.startsWith(IconOverrides.LIBRARY_PREFIX) ->
            IconLibrary.get(context).bytesOf(source.removePrefix(IconOverrides.LIBRARY_PREFIX))
        source.startsWith(IconOverrides.SYSTEM_PACK_PREFIX) -> SystemIconPacks.parseSource(source)
            ?.let { (pkg, name) -> SystemIconPacks.drawable(context, pkg, name, SYSTEM_ICON_PX) }
            ?.let { bitmap ->
                ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            }
        else -> null
    }

    private fun fileBytes(file: File?): ByteArray? =
        file?.takeIf { it.isFile }?.let { runCatching { it.readBytes() }.getOrNull() }
}

/** What [setup] would put in [theme]'s file, a line a thing: the fonts by name, then the icons, then the rest. */
@Composable
internal fun themeSetupSummary(setup: ThemeSetup, theme: ThemeSpec): String {
    val dropsKeyFaces = remember(setup, theme) { setup.dropsKeyFaces(theme) }
    val lines = buildList {
        for (font in setup.fonts.values.distinctBy { it.name }) {
            add(
                stringResource(
                    if (font.bytes != null) R.string.theme_setup_font_line else R.string.theme_setup_font_name_line,
                    font.name,
                ),
            )
        }
        if (setup.icons.isNotEmpty()) {
            add(
                pluralStringResource(R.plurals.theme_setup_icons_line, setup.icons.size, setup.icons.size),
            )
        }
        if (dropsKeyFaces) add(stringResource(R.string.theme_setup_borders_line))
        add(stringResource(R.string.theme_setup_shapes_line))
    }
    return lines.joinToString("\n") { "\u2022 $it" }
}

/** Asks, before the theme in use is exported, whether the rest of the keyboard's look goes too. */
@Composable
internal fun ThemeSetupDialog(
    setup: ThemeSetup,
    theme: ThemeSpec,
    onPick: (whole: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.theme_setup_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(stringResource(R.string.theme_setup_body))
                Text(themeSetupSummary(setup, theme), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(true) }) { Text(stringResource(R.string.theme_setup_whole_action)) }
        },
        dismissButton = {
            TextButton(onClick = { onPick(false) }) { Text(stringResource(R.string.theme_setup_theme_action)) }
        },
    )
}
