package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.core.vocab.VocabImportLanguage
import com.wasimaster.wmkeyboard.core.vocab.VocabPacks
import com.wasimaster.wmkeyboard.core.vocab.VocabPackFile
import com.wasimaster.wmkeyboard.core.vocab.VocabPack
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.IntentCompat
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.emoji.EmojiKeywordPacks
import com.wasimaster.wmkeyboard.core.emoji.KaomojiFiles
import com.wasimaster.wmkeyboard.core.emoji.KaomojiStore
import com.wasimaster.wmkeyboard.core.feedback.SoundFile
import com.wasimaster.wmkeyboard.core.feedback.SoundImportResult
import com.wasimaster.wmkeyboard.core.feedback.SoundPackFile
import com.wasimaster.wmkeyboard.core.feedback.SoundStore
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictDownloadManager
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyinProfile
import com.wasimaster.wmkeyboard.core.input.composer.FlexLanguagePack
import com.wasimaster.wmkeyboard.core.input.imported.Conversion
import com.wasimaster.wmkeyboard.core.input.imported.ConvertedMethod
import com.wasimaster.wmkeyboard.core.input.imported.InputMethodImport
import com.wasimaster.wmkeyboard.core.input.imported.SourceFile
import com.wasimaster.wmkeyboard.core.keyman.KeymanImport
import com.wasimaster.wmkeyboard.core.layout.ClinkLayouts
import com.wasimaster.wmkeyboard.core.layout.ForeignLayouts
import com.wasimaster.wmkeyboard.core.prediction.AospCombined
import com.wasimaster.wmkeyboard.core.prediction.AospDictionary
import com.wasimaster.wmkeyboard.core.prediction.CustomDictionaries
import com.wasimaster.wmkeyboard.core.theme.HeliResult
import com.wasimaster.wmkeyboard.core.theme.HeliTheme
import com.wasimaster.wmkeyboard.core.feedback.SoundPackImportResult
import com.wasimaster.wmkeyboard.core.feedback.SoundPackStore
import com.wasimaster.wmkeyboard.core.icons.IconImportResult
import com.wasimaster.wmkeyboard.core.icons.IconPackFile
import com.wasimaster.wmkeyboard.core.icons.IconPackStore
import com.wasimaster.wmkeyboard.core.layout.AssetLayouts
import com.wasimaster.wmkeyboard.core.keyman.ConvertedKeymanLayout
import com.wasimaster.wmkeyboard.core.keyman.KeymanResult
import com.wasimaster.wmkeyboard.core.keyman.KeymanRuleStore
import com.wasimaster.wmkeyboard.core.keyman.KeymanTouchLayoutReader
import com.wasimaster.wmkeyboard.core.keyman.TouchLayoutConverter
import com.wasimaster.wmkeyboard.core.layout.KeymanBinding
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.dictionaries.ContextModelDownloadManager
import com.wasimaster.wmkeyboard.core.keyman.KeymanPackage
import com.wasimaster.wmkeyboard.core.layout.ConvertedLayout
import com.wasimaster.wmkeyboard.core.layout.DesktopLayouts
import com.wasimaster.wmkeyboard.core.layout.FutoLayouts
import com.wasimaster.wmkeyboard.core.layout.ImportedLayout
import com.wasimaster.wmkeyboard.core.layout.Keyboard3Layouts
import com.wasimaster.wmkeyboard.core.layout.KeysCafeLayouts
import com.wasimaster.wmkeyboard.core.layout.LayoutFile
import com.wasimaster.wmkeyboard.core.layout.MultilingLayouts
import com.wasimaster.wmkeyboard.core.layout.UnexpectedLayouts
import com.wasimaster.wmkeyboard.core.plugins.ClinkAction
import com.wasimaster.wmkeyboard.core.plugins.PluginFile
import com.wasimaster.wmkeyboard.core.plugins.PluginImportResult
import com.wasimaster.wmkeyboard.core.plugins.PluginManifestResult
import com.wasimaster.wmkeyboard.core.plugins.PluginPackage
import com.wasimaster.wmkeyboard.core.plugins.PluginStore
import com.wasimaster.wmkeyboard.core.plugins.resolve
import com.wasimaster.wmkeyboard.core.settings.BackupCrypto
import com.wasimaster.wmkeyboard.core.settings.ConfigBackup
import com.wasimaster.wmkeyboard.core.settings.SelectiveRestore
import com.wasimaster.wmkeyboard.core.settings.DeviceForm
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SettingsBackup
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.foreign.ForeignBackup
import com.wasimaster.wmkeyboard.core.settings.foreign.ForeignBackups
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import com.wasimaster.wmkeyboard.core.snippets.GboardDictionary
import com.wasimaster.wmkeyboard.core.snippets.ImportedSnippets
import com.wasimaster.wmkeyboard.core.snippets.SnippetFile
import com.wasimaster.wmkeyboard.core.snippets.SnippetPayload
import com.wasimaster.wmkeyboard.core.snippets.SnippetStore
import com.wasimaster.wmkeyboard.core.stickers.StickerPackFile
import com.wasimaster.wmkeyboard.core.stickers.whatsapp.WaStickersFile
import com.wasimaster.wmkeyboard.core.theme.ConvertedTheme
import com.wasimaster.wmkeyboard.core.theme.FlexResult
import com.wasimaster.wmkeyboard.core.theme.FlexTheme
import com.wasimaster.wmkeyboard.core.theme.FutoTheme
import com.wasimaster.wmkeyboard.core.theme.FutoThemeResult
import com.wasimaster.wmkeyboard.core.theme.FutoThemeUnsupported
import com.wasimaster.wmkeyboard.core.theme.LooseTheme
import com.wasimaster.wmkeyboard.core.theme.deviceWallpaperPalette
import com.wasimaster.wmkeyboard.core.theme.dynamicSnyggPalette
import com.wasimaster.wmkeyboard.core.fonts.FontFile
import com.wasimaster.wmkeyboard.core.fonts.FontImportResult
import com.wasimaster.wmkeyboard.core.fonts.FontStore
import com.wasimaster.wmkeyboard.core.theme.ConvertedFont
import com.wasimaster.wmkeyboard.core.theme.FlexUnsupported
import com.wasimaster.wmkeyboard.core.theme.GboardResult
import com.wasimaster.wmkeyboard.core.theme.GboardTheme
import com.wasimaster.wmkeyboard.core.theme.HeliUnsupported
import com.wasimaster.wmkeyboard.core.theme.ClinkTheme
import com.wasimaster.wmkeyboard.core.theme.ClinkThemeResult
import com.wasimaster.wmkeyboard.core.theme.ClinkUnsupported
import com.wasimaster.wmkeyboard.core.theme.KineticaTheme
import com.wasimaster.wmkeyboard.core.theme.KineticaUnsupported
import com.wasimaster.wmkeyboard.core.theme.MultilingTheme
import com.wasimaster.wmkeyboard.core.theme.MultilingThemeResult
import com.wasimaster.wmkeyboard.core.theme.MultilingUnsupported
import com.wasimaster.wmkeyboard.core.theme.ThemeCodec
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.groupAsFamily
import com.wasimaster.wmkeyboard.core.theme.themeFamilyName
import com.wasimaster.wmkeyboard.core.theme.withExtractedImages
import com.wasimaster.wmkeyboard.core.theme.withFreshIds
import com.wasimaster.wmkeyboard.core.util.MultilingExport
import com.wasimaster.wmkeyboard.core.util.firstJsonDocument
import com.wasimaster.wmkeyboard.core.util.MAX_BACKUP_BYTES
import com.wasimaster.wmkeyboard.core.util.MAX_IMPORT_BYTES
import com.wasimaster.wmkeyboard.core.util.MAX_THEME_BYTES
import com.wasimaster.wmkeyboard.core.util.readCapped
import com.wasimaster.wmkeyboard.core.util.requireInputStream
import com.wasimaster.wmkeyboard.core.util.runCancellable
import com.wasimaster.wmkeyboard.content.R as ContentR
import com.wasimaster.wmkeyboard.feedback.R as FeedbackR
import com.wasimaster.wmkeyboard.icons.R as IconsR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Opening one of the keyboard's own files from outside the app — a file
 * manager, a chat app's "open with", a downloads notification.
 *
 * Every format the keyboard exports is either JSON or a ZIP, so the manifest
 * filters on the *file name* first (`pathPattern` per extension), which is why
 * each export writes a compound extension: `.wmtheme.json` rather than
 * `.json`. A name is the precise signal, and it is what keeps a file of ours
 * out of the chooser's crowd of unknown binaries.
 *
 * A name is not always there, though. A provider may hand out a URI with no
 * file name in it at all — the downloads provider answers `msf:19` for
 * anything MediaStore has indexed — and every pattern misses those, which used
 * to mean a theme downloaded in a browser opened in some other keyboard and
 * never in this one. So the manifest also claims `application/json` and
 * `application/octet-stream` outright, and this app is now offered for files
 * that are nobody's business here. [Opened.Text] is the other half of that
 * bargain: anything readable that turns out not to be ours opens in the editor
 * rather than on an error.
 *
 * The extension only gets the file here. What is actually *done* with it is
 * decided by reading it: every format but the theme carries a format tag, so
 * a `.wmlayout.json` holding a backup still restores a backup. Everything the
 * app imports anywhere is recognised the same way, by its contents: fonts and
 * sounds by their headers, other keyboards' files by their structure (see
 * [FileSniff]), and the files the download screens install by their published
 * names. Only plain text that could be anything (a word list, a note) is left
 * to the editor.
 */
object WMFileTypes {

    /**
     * Extensions the manifest's intent filters match, and what to keep them in
     * step with. Each is a compound extension so that plain `.json` stays
     * unclaimed.
     */
    val EXTENSIONS: List<String> = listOf(
        ThemeCodec.FILE_EXTENSION,
        LayoutFile.FILE_EXTENSION,
        SettingsBackup.FILE_EXTENSION,
        ConfigBackup.FILE_EXTENSION,
        ConfigBackup.ENCRYPTED_FILE_EXTENSION,
        StickerPackFile.FILE_EXTENSION,
        // A pack of dynamic sticker templates (Lottie documents with their rules), the builder's export.
        com.wasimaster.wmkeyboard.core.stickers.dynamic.DynPackFile.FILE_EXTENSION,
        IconPackFile.FILE_EXTENSION,
        SnippetFile.FILE_EXTENSION,
        PluginFile.FILE_EXTENSION,
        VocabPackFile.FILE_EXTENSION,
        SoundPackFile.FILE_EXTENSION,
        // The one extension here that is not ours. A `.flex` is FlorisBoard's
        // theme file, and claiming it is the point: someone moving over opens
        // the file they already have. FlorisBoard's own filter is unaffected —
        // with both installed the user is asked which app to open it with.
        FlexTheme.FILE_EXTENSION,
        // Keyman's keyboard package, claimed for the same reason as `.flex`:
        // someone arriving with a keyboard they already use should be able to
        // open it. Keyman's own filter is unaffected, and with both installed
        // Android asks which app should handle it.
        KEYMAN_PACKAGE_EXTENSION,
        // A WhatsApp sticker pack as the sticker-maker apps export it, claimed
        // for the same reason again: whoever has one made it for WhatsApp and
        // wants it here too. The apps that write the format keep their own
        // filter, and with one installed Android asks which app should open it.
        WaStickersFile.FILE_EXTENSION,
        // A Samsung Keyboard grid shared from Keys Cafe, claimed for the same
        // reason again: the file is somebody's own arrangement, and opening it
        // is how they bring it over. Keys Cafe keeps its own filter.
        KeysCafeLayouts.FILE_EXTENSION,
        // A Windows layout's MSKLC source and a macOS layout from Ukelele,
        // claimed for the same reason again: for a language nobody ships a
        // phone layout for, the desktop file is often the only one there is.
        // Neither extension means anything else, and the desktop tools that
        // own them have no Android app to compete with. XKB files have no
        // extension at all, so they are recognised by their contents alone.
        DesktopLayouts.KLC_EXTENSION,
        DesktopLayouts.KEYLAYOUT_EXTENSION,
        // Clink's theme and layout files, claimed for the same reason again.
        // Clink is an iOS keyboard, so nothing on the phone competes for them:
        // they arrive from its repositories or from someone moving over.
        ClinkTheme.FILE_EXTENSION,
        ClinkLayouts.FILE_EXTENSION,
    )

    /**
     * Keyman's package extension. A bare constant rather than a reference into
     * `:core:keyman`, because that module describes what is *inside* a package
     * and has no opinion about what a file is called.
     */
    const val KEYMAN_PACKAGE_EXTENSION = "kmp"

    /** First four bytes of every `.wmlm` word language model (`lm.rs`'s `MAGIC`). */
    private val WMLM_MAGIC = "WMLM".toByteArray(Charsets.US_ASCII)

    /**
     * The language a model's file name starts with (`de_context.wmlm`,
     * `bn-rom.wmlm`) when this build knows it, else English: only a seed for
     * the language row the dialog draws.
     */
    internal fun languageGuessFromName(name: String): String {
        val parts = name.substringBefore('.').split('_', '-', ' ').filter { it.isNotEmpty() }
        for (n in parts.size downTo 1) {
            for (sep in listOf("_", "-")) {
                val spelled = parts.take(n).joinToString(sep)
                // As written ("pt_BR"), then with the language part in lower
                // case ("DE_context" names German).
                for (id in listOf(spelled, spelled.replaceFirst(parts[0], parts[0].lowercase())).distinct()) {
                    if (LanguageRegistry.byId(id).id == id) return id
                }
            }
        }
        return "en"
    }

    /** First four bytes of every ZIP local file header. */
    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
    private const val GZIP_MAGIC_1: Byte = 0x1f
    private const val GZIP_MAGIC_2: Byte = 0x8b.toByte()

    /** What a file at [uri] turned out to be. */
    sealed interface Opened {
        /** [openLook] is the look the file says to switch to; see [ThemeCodec.encodeFileTo]. */
        data class Theme(val theme: ThemeSpec, val openLook: Int = 0) : Opened
        data class Layout(val layout: ImportedLayout) : Opened
        data class Config(val text: String, val parsed: ConfigBackup.Parsed) : Opened

        /**
         * One of our own bundles, summarised from the file without holding
         * it (#1080). Restoring reads it again from the uri, a section at a
         * time; a bundle is the one file the app writes with no ceiling.
         */
        data class ConfigFile(val summary: ConfigBackup.Summary) : Opened
        data class Snippets(val snippets: ImportedSnippets) : Opened
        data class Vocabulary(val pack: VocabPack) : Opened

        /**
         * A FUTO Keyboard layout, already converted.
         *
         * Its own case rather than a [Layout], for the same reason a
         * [FlorisTheme] is not a [Theme]: the file came from another keyboard,
         * only the letters came across, and the language is a guess that has to
         * be settled before the grid is stored.
         */
        data class FutoLayout(val converted: ConvertedLayout) : Opened

        /**
         * A Samsung Keyboard grid shared from Keys Cafe, already converted. Its
         * own case for the reason [FutoLayout] is: the language is a guess to
         * settle, and the body has to say that this one keeps its whole frame.
         */
        data class KeysCafeLayout(val converted: ConvertedLayout) : Opened

        /**
         * An Unexpected Keyboard or CleverKeys layout, already converted. Its
         * own case for the reason [FutoLayout] is: the language is a guess to
         * settle, and the body says the corner swipes came across.
         */
        data class UnexpectedLayout(val converted: ConvertedLayout) : Opened

        /**
         * A computer keyboard's layout, already converted: a Windows `.klc`,
         * a macOS `.keylayout`, or an XKB `symbols` file, which holds one
         * layout per variant. Its own case for the reason [FutoLayout] is, and
         * a list because of the XKB variants.
         */
        data class DesktopLayoutFile(val layouts: List<ConvertedLayout>) : Opened

        /**
         * CLDR keyboard3 (LDML) layouts, already converted: one XML file of
         * CLDR's or FlorisBoard's, or every layout in a FlorisBoard keyboard
         * extension (`.flex`). Its own case for the reason [FutoLayout] is,
         * and a list because of the extensions.
         */
        data class Keyboard3LayoutFile(val layouts: List<ConvertedLayout>) : Opened

        /**
         * Text from Multiling O Keyboard, already converted: one layout, or a
         * settings export holding every layout its user made and the colours
         * of their theme. [theme] is null when the text has no colours, which
         * is every layout shared on its own.
         */
        data class MultilingFile(
            val layouts: List<ConvertedLayout>,
            val theme: MultilingThemeResult.Converted?,
        ) : Opened

        /**
         * Somebody else's snippets, read into snippets of ours: an Espanso
         * match file, or a table of them from another text expander or a
         * spreadsheet. [SnippetPayload.Parsed.source] says which.
         *
         * Carries the whole [SnippetPayload.Parsed] rather than the snippets
         * alone, because the notes are the point of the dialog — an Espanso file
         * can say things this app has no equivalent for, and finding that out
         * after the import is worse than being told and deciding.
         */
        data class ForeignSnippets(val parsed: SnippetPayload.Parsed) : Opened

        /**
         * Gboard's personal dictionary export. Its own case rather than a
         * [ForeignSnippets], because only half of it is snippets: the words
         * with no shortcut go to the personal dictionary.
         */
        data class GboardDictionaryFile(val contents: GboardDictionary.Contents) : Opened

        /**
         * Another keyboard's whole backup: HeliBoard, LeanType, FUTO,
         * FlorisBoard, CleverKeys, AnySoftKeyboard or Kinetica, already read and
         * converted. Not a [Config]: nothing in it is ours, and the dialog for
         * it is a list of everything inside to tick or leave rather than one
         * question.
         */
        data class ForeignBackupFile(val backup: ForeignBackup) : Opened

        /** The older standalone `wmsettings.json`. */
        data class Settings(val text: String, val parsed: SettingsBackup.Parsed) : Opened

        /**
         * A ZIP whose manifest claims one of the archive formats. Only the
         * manifest is read here — each importer streams the archive itself and
         * repeats the format check, so both re-open [uri].
         */
        data object Stickers : Opened
        data object Icons : Opened

        /**
         * A zip of theme files, as Export selected writes it: no manifest, a
         * `.wmtheme.json` per theme. Read again from the uri on import, a
         * theme at a time ([ThemeBundles]).
         */
        data object ThemeBundle : Opened

        /** A pack of dynamic sticker templates, `.wmdynstickers`: its manifest's tag says so. */
        data object DynamicStickers : Opened

        /**
         * A WhatsApp sticker pack, the `.wastickers` the sticker-maker apps
         * export. Carries what the dialog needs to say — the title, the
         * author and the count — and nothing else: the importer re-opens
         * [uri] and streams the archive itself, as the sticker importer does.
         */
        data class WhatsAppStickers(val header: WaStickersFile.Header) : Opened

        /**
         * A key-sound pack. A ZIP with the same `pack.json` sticker and icon
         * packs carry, told apart by its format tag like those two.
         */
        data object SoundPack : Opened

        /**
         * A FlorisBoard `.flex` theme extension, already converted.
         *
         * Its own case rather than a [Theme], and it carries the whole
         * [FlexResult] rather than only the themes: the dialog has to be able to
         * say that this came from another keyboard, how much of it survived, and
         * what did not. A converted theme must never be presented as one of ours.
         */
        data class FlorisTheme(val result: FlexResult) : Opened

        /**
         * A FUTO Keyboard custom theme ZIP, already converted. Its own case for
         * the reason [FlorisTheme] is: the dialog has to say that it came from
         * another keyboard and what did not come across.
         */
        data class FutoThemeFile(val result: FutoThemeResult.Converted) : Opened

        /**
         * A Gboard theme ZIP or an Rboard pack of them, already converted.
         * Its own case for the reason [FlorisTheme] is: the dialog has to say
         * that it came from another keyboard and how much of it survived.
         */
        data class GboardThemeFile(val result: GboardResult) : Opened

        /**
         * A Keyman keyboard package: the grid, and the rules that decide what
         * its keys type.
         *
         * Carries the whole contents rather than a converted layout because the
         * rules are installed alongside it, and a package that turned out to
         * hold no grid still has something worth saying about it.
         */
        data class KeymanPackageFile(val contents: KeymanPackage.Contents) : Opened

        /**
         * An encrypted config bundle. Nothing but the header has been read: the
         * contents cannot be known until there is a passphrase to try, so the
         * importer re-opens [uri] once it has one. Deliberately carries no
         * bytes, for the same reason [Stickers] and [Icons] do not.
         */
        data object EncryptedConfig : Opened

        /**
         * A `.wmplugin`. Only the manifest is read here — importing re-opens the
         * archive, and the script is never touched just to work out what a file
         * is.
         */
        data object Plugin : Opened

        /**
         * Readable text that is none of the formats above: someone else's JSON,
         * a config file, a note that arrived with the wrong extension. It opens
         * in the editor.
         *
         * Carries no bytes, for the same reason [Stickers] and [Icons] do not:
         * the editor re-opens the file for itself, because a document may be
         * two million characters and an intent extra that size kills the
         * process.
         *
         * Anything that is *not* text — a foreign archive, an image, a PDF —
         * stays [Unrecognized]: a hex dump helps nobody.
         */
        data object Text : Opened

        /**
         * Files the app otherwise downloads or imports on a settings screen: a
         * language pack zip, one word list, word-pair half, emoji name list or
         * dictionary on its own, a model, Google's gesture library, a feature
         * library. They install through [OfflineImport], the same as Import on
         * a download screen, which re-opens the file itself. [kind] is what
         * the question before the import calls them.
         */
        data class OfflineFiles(val kind: OfflineImport.Kind) : Opened

        /** A font. [emoji] when it draws colour glyphs, which is what makes one an emoji font. */
        data class Font(val emoji: Boolean) : Opened

        /** One key-press sound: an MP3, Ogg or WAV. */
        data object KeySound : Opened

        /** A FlorisBoard language pack (`.flex`): Chinese code tables. [schemas] are the tables inside. */
        data class FlorisLanguagePack(val schemas: List<String>) : Opened

        /** A HeliBoard or LeanType colour theme, already converted. */
        data class HeliThemeFile(val result: HeliResult.Converted) : Opened

        /** A theme from the iOS keyboard Clink (`.clinktheme`), already converted. */
        data class ClinkThemeFile(val result: ClinkThemeResult.Converted) : Opened

        /** One of Clink's encrypted export packages, which this app does not open. */
        data object ClinkProtected : Opened

        /** A layout from FlorisBoard's JSON or a Keyman touch layout, already converted. */
        data class ForeignLayout(val converted: ConvertedLayout) : Opened

        /** This app's kaomoji export, or an Emotic archive, already read. */
        data class KaomojiFile(val preview: KaomojiImportPreview) : Opened

        /** An fcitx double-pinyin scheme: lines of `zh=v` under a `方案名称=` name. */
        data class DoublePinyinScheme(val text: String, val name: String?) : Opened

        /** A `.cin` table, a Rime schema or dictionary, or an m17n method, already converted. */
        data class InputMethod(val method: ConvertedMethod) : Opened

        /**
         * Word lists for suggestions: a compiled AOSP `.dict`, AOSP's
         * `.combined` text, or a zip of dictionaries (a LibreOffice `.oxt`, a
         * Firefox `.xpi`). Already read, so the dialog can say how many words.
         */
        data class Dictionaries(val found: List<CustomDictionaries.ImportCandidate>) : Opened

        /** An emoji keyword pack, in its TSV shape or the data repository's JSON. */
        data object EmojiKeywords : Opened

        /**
         * An Anki deck or collection (`.apkg`, `.colpkg`), for the vocabulary
         * tool. Already read, for the language it may state.
         */
        data class AnkiDeck(val read: VocabPacks.ReadResult?) : Opened

        /**
         * A word language model (`.wmlm`) that is not one of the catalogue's
         * (those arrive as [OfflineFiles], checked against their digest): a
         * model the user trained or fetched elsewhere. Becomes the context
         * model of the language they pick; [guessedLangId] seeds that choice
         * from the file name.
         */
        data class LanguageModel(val guessedLangId: String) : Opened

        /** Not one of ours, and not something worth showing either. */
        data object Unrecognized : Opened

        /** Gone, or no permission, or not readable at all. */
        data object Unreadable : Opened
    }

    /**
     * Reads enough of [uri] to say what it is. [name] is the display name, used
     * only for the theme check — see below. Blocking; call off the main thread.
     */
    fun identify(context: android.content.Context, uri: Uri, name: String): Opened {
        val head = runCatching {
            context.contentResolver.requireInputStream(uri).use { readHead(it) }
        }.getOrNull() ?: return Opened.Unreadable
        // A file the download screens install: a word list, a model, a
        // handwriting pack. Told by the name it is published under, and for
        // the models by their size too, before anything below reads it: a
        // word list is gzipped text, and a `.task` model is a zip.
        OfflineImport.kindOf(context, name, sizeOf(context, uri))?.let { return Opened.OfflineFiles(it) }
        // A native library under a name that says nothing (a browser or a
        // chat app renamed it): told by its hash, as its import tells it.
        if (name.endsWith(".so", ignoreCase = true)) {
            val kind = runCatching {
                context.contentResolver.requireInputStream(uri).use { OfflineImport.kindOfLibrary(sha256Of(it)) }
            }.getOrNull()
            return if (kind != null) Opened.OfflineFiles(kind) else Opened.Unrecognized
        }
        if (head.size >= ZIP_MAGIC.size && head.copyOf(ZIP_MAGIC.size).contentEquals(ZIP_MAGIC)) {
            return identifyArchive(context, uri)
        }
        // A word language model of the user's own: a catalogued one was
        // claimed by its published name above.
        if (head.size >= WMLM_MAGIC.size && head.copyOf(WMLM_MAGIC.size).contentEquals(WMLM_MAGIC)) {
            return Opened.LanguageModel(languageGuessFromName(name))
        }
        // Before the text read below, which on a large encrypted bundle would
        // decode megabytes of ciphertext as UTF-8 to produce a string that
        // could never match anything.
        if (BackupCrypto.looksEncrypted(head)) return Opened.EncryptedConfig

        // Binary formats with a header of their own, before the text read
        // would turn them into replacement characters.
        if (FileSniff.isFont(head)) return Opened.Font(emoji = FileSniff.isColourFont(head))
        if (FileSniff.isSound(head, name)) return Opened.KeySound
        if (AospDictionary.looksLikeDictionary(head)) return dictionariesIn(context, uri, name)
        if (com.wasimaster.wmkeyboard.core.prediction.SogouScel.looksLikeScel(head)) {
            return dictionariesIn(context, uri, name)
        }
        if (FileSniff.isSqlite(head) || FileSniff.isTar(head)) return kaomojiIn(context, uri)

        // A gzipped file is read through the inflater: the data repository
        // hosts vocabulary packs that way, and an add-on entry may point
        // straight at one. The proposal re-opens the raw stream when it
        // applies, and each importer inflates for itself.
        val gzipped = head.size >= 2 && head[0] == GZIP_MAGIC_1 && head[1] == GZIP_MAGIC_2
        // Emotic's current export is a gzipped tar, which the inflater below
        // would otherwise read as text.
        if (gzipped) {
            val inner = runCatching {
                context.contentResolver.requireInputStream(uri).use {
                    readHead(java.util.zip.GZIPInputStream(it, 32 * 1024))
                }
            }.getOrNull()
            if (inner != null && FileSniff.isTar(inner)) return kaomojiIn(context, uri)
        }
        // One of our own bundles is listed from the file as it is read rather
        // than read whole first: it can run to tens of megabytes (#1080).
        if (!gzipped && looksLikeOwnBackup(head, name)) {
            SettingsRepository(context.applicationContext)
                .summarizeConfig { context.contentResolver.requireInputStream(uri) }
                ?.let { return Opened.ConfigFile(it) }
        }
        val bytes = runCatching {
            context.contentResolver.requireInputStream(uri).use { raw ->
                val input = if (gzipped) java.util.zip.GZIPInputStream(raw, 32 * 1024) else raw
                // Capped on what comes *out*: a few megabytes of gzip inflate
                // to far more, and this is the one read where the file's own
                // size says nothing about what it costs to hold. One of our own
                // backups gets their ceiling, since the export has none (#1078),
                // and a theme its own, since its pictures travel inside (#1825).
                val cap = when {
                    looksLikeOwnBackup(head, name) -> MAX_BACKUP_BYTES
                    looksLikeOwnTheme(head, name) -> MAX_THEME_BYTES
                    else -> MAX_IMPORT_BYTES
                }
                input.readCapped(cap)
            }
        }.getOrNull() ?: return Opened.Unreadable
        // UTF-16 is read as such: MSKLC saves every `.klc` that way.
        val text = DesktopLayouts.decodeText(bytes)

        // Exports from before the truncating write could carry the tail of an
        // older, longer file after the document. The proposal below keeps this
        // trimmed text, so what gets applied is what got recognised.
        val kind = textKindFor(text.firstJsonDocument(), name)
        if (kind != Opened.Unrecognized) return kind
        // An input method table. After every text format above, because the
        // conversion is the expensive part, and with the raw bytes, because a
        // `.cin` is as often Big5 as UTF-8.
        if (FileSniff.looksLikeInputMethod(text, name)) {
            val conversion = runCatching { InputMethodImport.read(listOf(SourceFile(name, bytes))) }.getOrNull()
            if (conversion is Conversion.Ready) return Opened.InputMethod(conversion.method)
        }
        // None of ours. Text still opens — in the editor rather than on a dead
        // end — now that the manifest claims application/json and
        // application/octet-stream and files that are nobody's business here
        // reach this activity on purpose.
        return if (isEditableText(text)) Opened.Text else Opened.Unrecognized
    }

    /** Up to [FileSniff.HEAD_BYTES] of [input]: enough for every header sniff. */
    /** A backup names its format in its first few bytes, and usually in its file name. */
    private fun looksLikeOwnBackup(head: ByteArray, name: String): Boolean =
        name.endsWith(ConfigBackup.FILE_EXTENSION, ignoreCase = true) ||
            head.decodeToString().contains(ConfigBackup.FORMAT)

    /** A theme file by its name, or by the board colour an export writes among its first fields. */
    private fun looksLikeOwnTheme(head: ByteArray, name: String): Boolean =
        name.endsWith(".${ThemeCodec.FILE_EXTENSION}", ignoreCase = true) ||
            head.decodeToString().contains("\"boardBackground\"")

    private fun readHead(input: java.io.InputStream): ByteArray {
        val buffer = ByteArray(FileSniff.HEAD_BYTES)
        var read = 0
        while (read < buffer.size) {
            val n = input.read(buffer, read, buffer.size - read)
            if (n <= 0) break
            read += n
        }
        return buffer.copyOf(read)
    }

    /** The provider's size for [uri], or -1 when it does not say. */
    private fun sha256Of(input: java.io.InputStream): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun sizeOf(context: android.content.Context, uri: Uri): Long = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else -1L
        }
    }.getOrNull() ?: -1L

    /** Every dictionary in [uri], read the way the word-list screen reads a pick. */
    private fun dictionariesIn(context: android.content.Context, uri: Uri, name: String): Opened {
        val bytes = runCatching {
            context.contentResolver.requireInputStream(uri).use { CustomDictionaries.readCapped(it) }
        }.getOrNull() ?: return Opened.Unrecognized
        val inspection = CustomDictionaries.inspect(listOf(CustomDictionaries.ImportFile(name, bytes)))
        return (inspection as? CustomDictionaries.Inspection.Found)?.let { Opened.Dictionaries(it.dictionaries) }
            ?: Opened.Unrecognized
    }

    /** An Emotic archive or database, read as the kaomoji screen reads one. */
    private fun kaomojiIn(context: android.content.Context, uri: Uri): Opened =
        readKaomojiImport(context, uri)?.let { Opened.KaomojiFile(it) } ?: Opened.Unrecognized

    /**
     * Whether [text] is worth putting in an editor.
     *
     * `decodeToString` turns every byte it cannot read into U+FFFD rather than
     * failing, so a PNG arrives here as a long string of replacement characters
     * and would otherwise open as a screen of garbage. Control characters are
     * counted with them: both are common in binary and vanishingly rare in the
     * text files this is for. One stray byte in an otherwise readable file is
     * not enough to refuse it, so the test is a share of the whole rather than
     * a first sighting — except for NUL, which no text file has and every
     * binary does.
     */
    internal fun isEditableText(text: String): Boolean {
        if (text.isEmpty() || text.length > MAX_EDITABLE_CHARS) return false
        var odd = 0
        for (ch in text) {
            if (ch == '\u0000') return false
            if (ch == '\uFFFD' || (ch.code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r')) odd++
        }
        return odd * BINARY_SHARE < text.length
    }

    /**
     * Which text format [text] holds, from its format tag — or, for the one
     * format that has none, from [name].
     *
     * Split out of [identify] so the decision is testable without a
     * `ContentResolver`. The ordering *is* the safety property here, and the
     * cases worth pinning are the negative ones: a foreign keyboard's layout
     * file carries no tag of ours, so it has to come back [Opened.Unrecognized]
     * rather than falling into the theme branch below.
     */
    internal fun textKindFor(text: String, name: String): Opened {
        // Tagged formats first, and in the order a tag can only mean one thing.
        ConfigBackup.decode(text)?.let { return Opened.Config(text, it) }
        SettingsBackup.decode(text)?.let { return Opened.Settings(text, it) }
        LayoutFile.decode(text)?.let { return Opened.Layout(it) }
        SnippetFile.decode(text)?.let { return Opened.Snippets(it) }
        VocabPackFile.decode(text)?.let { return Opened.Vocabulary(it) }
        // Not ours, but its first line is as good as a tag: no other format
        // can start with Gboard's own header comment.
        GboardDictionary.read(text)?.let { return Opened.GboardDictionaryFile(it) }
        // Kinetica's backup names itself on its first line, and its tab-split
        // records would otherwise read as a table of snippets further down.
        // It is a whole backup: its theme is one item of it.
        if (KineticaTheme.looksLikeBackup(text)) {
            ForeignBackups.readText(text)?.let { return Opened.ForeignBackupFile(it) }
        }
        // This app's kaomoji export carries its format tag; the plain lists the
        // kaomoji screen also reads are any text, and stay with the editor.
        if (text.contains("\"${KaomojiFiles.FORMAT}\"")) {
            KaomojiFiles.decode(text)?.let {
                return Opened.KaomojiFile(KaomojiImportPreview(it.items, it.tags))
            }
        }
        // A theme has no tag and every field has a default, so decoding any JSON
        // object at all succeeds and yields an all-defaults theme. The file name
        // is one piece of evidence that this one was meant to be a theme; the
        // keys every export writes are the other, for the many routes that lose
        // the name (a chat app's cache, a `msf:` URI). No untagged *JSON* format
        // may be added after this line: these checks are what stop the branch
        // claiming every JSON file, and a second untagged one would have
        // nothing left to be told apart by.
        // Clink's theme and layout files are untagged JSON that this app's
        // theme decoder would also take (a Clink theme has an `id` and a
        // `name`), so they are told apart first, by the keys only they use.
        // A Clink action: Python in a JSON string, which installs as a plugin.
        // The plugin reader converts it again from the file, so only the
        // decision is made here.
        if (ClinkAction.looksLikeClinkAction(text)) return Opened.Plugin
        if (ClinkTheme.looksLikeProtectedPackage(text)) return Opened.ClinkProtected
        if (ClinkTheme.looksLikeClinkTheme(text)) {
            (ClinkTheme.read(text) as? ClinkThemeResult.Converted)?.let { return Opened.ClinkThemeFile(it) }
        }
        if (ClinkLayouts.looksLikeClinkLayout(text)) {
            ClinkLayouts.read(text)?.let { return Opened.ForeignLayout(it) }
        }
        val export = looksLikeThemeExport(text)
        if (export || name.endsWith(".${ThemeCodec.FILE_EXTENSION}", ignoreCase = true)) {
            // By its name alone it also has to set something: decoding to the
            // default look is what any other JSON object does here.
            ThemeCodec.decode(text)?.takeIf { export || !ThemeCodec.isBlank(it) }
                ?.let { return Opened.Theme(it, ThemeCodec.openLook(text)) }
        }

        // Untagged JSON from other keyboards, each told by structure the theme
        // check above cannot match: a Keyman touch layout by its platform
        // keys, a HeliBoard theme by its colour pairs or colour roles, and a
        // FlorisBoard layout by its key types. Keyman before FlorisBoard, as
        // the layout editor orders them, since the Floris reader would take a
        // Keyman file and return nothing.
        if (KeymanImport.looksLikeTouchLayout(text)) {
            KeymanImport.convert(text, name)?.let { return Opened.ForeignLayout(it) }
        }
        (HeliTheme.read(text) as? HeliResult.Converted)?.let { return Opened.HeliThemeFile(it) }
        if (FileSniff.looksLikeFlorisLayout(text)) {
            ForeignLayouts.fromFlorisJson(text, name)?.let { return Opened.ForeignLayout(it) }
        }
        // Emoji names for search, as TSV rows that each start with an emoji, or
        // as the data repository's JSON.
        if (FileSniff.looksLikeEmojiKeywords(text) || FileSniff.looksLikeEmojiKeywordJson(text)) {
            return Opened.EmojiKeywords
        }
        // AOSP's `.combined` word list opens with its own header line.
        val firstLine = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
        if (firstLine != null && AospCombined.looksLikeCombined(firstLine)) {
            val inspection = CustomDictionaries.inspect(listOf(CustomDictionaries.ImportFile(name, text.toByteArray())))
            (inspection as? CustomDictionaries.Inspection.Found)?.let { return Opened.Dictionaries(it.dictionaries) }
        }
        // SwiftKey's learned words have nothing but their file name to go by:
        // the words inside are any word list, which otherwise opens as text.
        if (CustomDictionaries.isSwiftKeyVocabulary(name)) {
            val inspection = CustomDictionaries.inspect(listOf(CustomDictionaries.ImportFile(name, text.toByteArray())))
            (inspection as? CustomDictionaries.Inspection.Found)?.let { return Opened.Dictionaries(it.dictionaries) }
        }
        // An fcitx double-pinyin scheme names itself on a line of its own.
        if (text.lineSequence().any { it.trim().removePrefix("\uFEFF").startsWith(DoublePinyinProfile.NAME_PREFIX) }) {
            return Opened.DoublePinyinScheme(text, DoublePinyinProfile.parse(text).name)
        }

        // A Keys Cafe grid is base64 text, which no JSON or YAML document is,
        // so it can sit here safely: the sniff is on the characters, and the
        // conversion then has to decrypt to a grid or the file falls through.
        if (KeysCafeLayouts.looksLikeKcf(text)) {
            KeysCafeLayouts.convert(text, name)?.let { return Opened.KeysCafeLayout(it) }
        }

        // Multiling O shares text: a settings block or a DIY+ layout behind a
        // marker no other file has, or a DIY layout whose JSON is told by its
        // `onScreen` object, a key no other layout format writes. That key is
        // the evidence the theme branch above needs a file name for.
        if (MultilingLayouts.looksLikeMultiling(text) || text.contains(MultilingExport.SETTINGS_BEGIN)) {
            val layouts = MultilingLayouts.convertAll(text, name)
            val theme = MultilingTheme.read(text) as? MultilingThemeResult.Converted
            if (layouts.isNotEmpty() || theme != null) return Opened.MultilingFile(layouts, theme)
        }

        // A CLDR keyboard3 (LDML) layout: CLDR's own keyboards, and
        // FlorisBoard's since it dropped its JSON layouts. XML whose root is
        // `<keyboard3>`, which no other format here writes. Ahead of the two
        // XML readers below, which look for elements of their own.
        if (Keyboard3Layouts.looksLikeKeyboard3(text)) {
            Keyboard3Layouts.convert(text, name)?.let { return Opened.Keyboard3LayoutFile(listOf(it)) }
        }

        // A computer keyboard's layout. A `.klc` is told by its section
        // words, a `.keylayout` by its `<keyMapSet>`, an XKB file by its
        // `xkb_symbols "name" {` blocks; no other format here has any of them.
        // Ahead of the Unexpected Keyboard branch below, whose `<keyboard>`
        // and `<key>` test a `.keylayout` passes as well.
        if (DesktopLayouts.looksLikeDesktopLayout(text)) {
            val layouts = DesktopLayouts.convertAll(text, name)
            if (layouts.isNotEmpty()) return Opened.DesktopLayoutFile(layouts)
        }

        // An Unexpected Keyboard or CleverKeys layout: XML with a `<keyboard>`
        // and its `<key>`s, which no other format here is. AnySoftKeyboard's
        // XML, read just below, has neither element.
        if (UnexpectedLayouts.looksLikeUnexpected(text)) {
            UnexpectedLayouts.convert(text, name)?.let { return Opened.UnexpectedLayout(it) }
        }

        // Another keyboard's settings as one text file: a CleverKeys export,
        // told by its `metadata` and `preferences` objects together, or
        // AnySoftKeyboard's XML, which no other format here is.
        ForeignBackups.readText(text)?.let { return Opened.ForeignBackupFile(it) }

        // The two YAML formats, which are the two that can follow the branch
        // above safely. Both are somebody else's and neither carries a tag of
        // ours, but each is recognised by a key at the start of a line — `rows:`
        // for FUTO, `matches:` for Espanso — and a JSON document cannot have
        // one, because every key in it is inside quotes. That is the whole
        // reason they can sit here rather than needing a file name.
        //
        // FUTO first: it is the narrower test of the two, wanting both `name:`
        // and `rows:`.
        if (FutoLayouts.looksLikeFutoLayout(text)) {
            FutoLayouts.convert(text, name)?.let { return Opened.FutoLayout(it) }
        }
        // The foreign half of SnippetPayload: Espanso, then a table. The native
        // half and Gboard's dictionary already answered above, so only those
        // two can still come back — and asking the shared reader rather than
        // repeating its sniff here is what keeps this screen and the Text
        // Expander screen from disagreeing about what a snippet file is. A
        // table is last of everything: it needs a header naming a text column,
        // or a `.csv` name, and almost any text has a comma in it.
        SnippetPayload.readText(text, name)
            ?.takeIf { it.isForeign }
            ?.let { return Opened.ForeignSnippets(it) }
        // Last of all, a theme in no format at all: the JSON a chat assistant
        // writes when asked for a keyboard theme, or another keyboard's one-off
        // schema. Every real format has turned the text down by now, and the
        // reader still wants a board colour and a key colour by name, so a JSON
        // file of some other kind comes back unrecognised as before.
        LooseTheme.read(text, name.substringBefore('.').ifBlank { LooseTheme.FALLBACK_NAME })
            ?.let { return Opened.Theme(it) }
        return Opened.Unrecognized
    }

    /**
     * Whether [text] is a theme as this app exports it, whatever it is called.
     * Exports write every field, defaults included, so the two colours every
     * theme has are always there; no other format here uses either key, and
     * the tagged formats that embed themes (a config backup) answered above.
     */
    internal fun looksLikeThemeExport(text: String): Boolean =
        text.trimStart().startsWith("{") &&
            text.contains("\"boardBackground\"") &&
            text.contains("\"keyBackground\"")

    /**
     * Which archive format a ZIP holds, from the `format` tag in its manifest.
     *
     * Sticker packs and icon packs are both ZIPs with a `pack.json` at the
     * root, so the magic bytes alone can't tell them apart — reading the
     * manifest is the only way, and guessing would send every icon pack to the
     * sticker importer.
     */
    private fun identifyArchive(context: android.content.Context, uri: Uri): Opened {
        // The entry names seen on the way to the manifest, for the one archive
        // format that has no manifest: a `.wastickers` is told by the two text
        // files it carries, which the scan below walks past.
        val names = ArrayList<String>()
        val manifest = runCatching {
            context.contentResolver.requireInputStream(uri).use { input ->
                java.util.zip.ZipInputStream(input.buffered()).use { zip ->
                    var scanned = 0
                    while (scanned++ < MANIFEST_SCAN_LIMIT) {
                        val entry = zip.nextEntry ?: break
                        if (entry.isDirectory) continue
                        names += entry.name
                        if (entry.name !in ARCHIVE_MANIFESTS) continue
                        // Both manifests are small; the tag is near the front.
                        // (InputStream.readNBytes is API 33; minSdk here is 24.)
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8 * 1024)
                        while (out.size() < MAX_MANIFEST_BYTES) {
                            val n = zip.read(buffer, 0, minOf(buffer.size, MAX_MANIFEST_BYTES - out.size()))
                            if (n <= 0) break
                            out.write(buffer, 0, n)
                        }
                        return@use out.toByteArray().decodeToString()
                    }
                    null
                }
            }
        }.getOrNull() ?: return identifyManifestless(context, uri, names)

        // Converting reads the whole archive, so it happens only once the
        // manifest has said the archive is worth reading.
        // Keyman's manifest has no format tag to check, so the file name it
        // arrived under is the evidence, the same way a .wmtheme.json is. The
        // read below is what actually confirms it: a manifest that names no
        // keyboard comes back null and the archive falls through as
        // unrecognised.
        if (isKeymanManifest(manifest)) {
            val contents = runCatching {
                context.contentResolver.requireInputStream(uri).use { KeymanPackage.read(it) }
            }.getOrNull()
            return if (contents != null) Opened.KeymanPackageFile(contents) else Opened.Unrecognized
        }
        // A FlorisBoard keyboard extension: its layouts are keyboard3 XML
        // under `keyboard/`, and may import files from elsewhere in it.
        if (Keyboard3Layouts.isExtensionManifest(manifest)) {
            val layouts = runCatching {
                context.contentResolver.requireInputStream(uri).use { Keyboard3Layouts.convertArchive(it) }
            }.getOrDefault(emptyList())
            return if (layouts.isNotEmpty()) Opened.Keyboard3LayoutFile(layouts) else Opened.Unrecognized
        }
        if (manifest.contains("\"${FlexLanguagePack.FORMAT}\"")) {
            val schemas = runCatching {
                context.contentResolver.requireInputStream(uri).use { FlexLanguagePack.schemas(it, context.cacheDir) }
            }.getOrDefault(emptyList())
            return Opened.FlorisLanguagePack(schemas)
        }
        if (isFlexManifest(manifest)) {
            val result = runCatching {
                context.contentResolver.requireInputStream(uri).use {
                    FlexTheme.read(it, dynamicSnyggPalette(context))
                }
            }.getOrElse { FlexResult.Unreadable }
            return Opened.FlorisTheme(result)
        }
        if (isGboardManifest(manifest)) {
            val result = runCatching {
                context.contentResolver.requireInputStream(uri).use {
                    GboardTheme.read(it, displayName(context, uri).substringBeforeLast('.'))
                }
            }.getOrElse { GboardResult.Unreadable }
            return Opened.GboardThemeFile(result)
        }
        return archiveKindFor(manifest)
    }

    /**
     * A ZIP with none of the manifests above in it.
     *
     * One format is recognised anyway: a WhatsApp `.wastickers` has no
     * manifest, only a `title.txt` and an `author.txt` beside the pictures,
     * and those two names are its whole signature (see
     * [WaStickersFile.looksLikeWaStickers]). Anything else stays unrecognised,
     * because a ZIP of pictures with no such file is any ZIP of pictures.
     */
    private fun identifyManifestless(context: android.content.Context, uri: Uri, names: List<String>): Opened {
        // A zip of theme files: Export selected writes a theme file first, and
        // nothing but theme files. Opened from a file manager it was nobody's
        // (Telegram 13613), though the theme screen's import took it.
        if (names.firstOrNull()?.endsWith(".${ThemeCodec.FILE_EXTENSION}", ignoreCase = true) == true) {
            return Opened.ThemeBundle
        }
        // A FUTO theme: no manifest, only its settings file beside the
        // pictures. `theme.txt` is a common name, so the read has to find
        // FUTO's colours before the file counts as one.
        if (FutoTheme.looksLikeFutoTheme(names)) {
            val result = runCatching {
                context.contentResolver.requireInputStream(uri).use { FutoTheme.read(it, deviceWallpaperPalette(context)) }
            }.getOrNull()
            if (result is FutoThemeResult.Converted) return Opened.FutoThemeFile(result)
        }
        // Another keyboard's backup, told by the file each one always writes
        // first: its settings, or its export's version stamp.
        if (ForeignBackups.looksLikeBackup(names)) {
            val backup = runCatching {
                context.contentResolver.requireInputStream(uri).use { ForeignBackups.read(it, deviceWallpaperPalette(context)) }
            }.getOrNull()
            return if (backup != null) Opened.ForeignBackupFile(backup) else Opened.Unrecognized
        }
        // Gboard's personal dictionary export: one `dictionary.txt`, which the
        // read then has to find Gboard's header in.
        if (GboardDictionary.looksLikeGboardZip(names)) {
            val contents = runCatching {
                context.contentResolver.requireInputStream(uri).use { GboardDictionary.readZip(it.buffered()) }
            }.getOrNull()
            if (contents != null) return Opened.GboardDictionaryFile(contents)
        }
        // A language pack (word lists, word pairs and emoji names, each under
        // the name it is published under), a GIF pack or a Yomichan
        // dictionary: whatever the download screens install. Any one file of
        // a language pack is enough, since the import reports on every file.
        OfflineImport.kindOfArchive(names)?.let { return Opened.OfflineFiles(it) }
        // An Anki deck, by the collection every export carries.
        if (names.any { it.substringAfterLast('/').startsWith("collection.anki2") }) {
            return Opened.AnkiDeck(
                runCatching {
                    context.contentResolver.requireInputStream(uri).use {
                        VocabPacks.read(context.filesDir, displayName(context, uri), it)
                    }
                }.getOrNull(),
            )
        }
        // Dictionaries for suggestions: AOSP's compiled ones, or a Hunspell pair
        // as LibreOffice and Firefox package them.
        val lower = names.map { it.lowercase() }
        val hunspell = lower.any { it.endsWith(".aff") } && lower.any { it.endsWith(".dic") }
        if (hunspell || lower.any { it.endsWith(".dict") || it.endsWith(".combined") }) {
            val found = dictionariesIn(context, uri, displayName(context, uri))
            if (found is Opened.Dictionaries) return found
        }
        if (!WaStickersFile.looksLikeWaStickers(names)) return Opened.Unrecognized
        val header = runCatching {
            context.contentResolver.requireInputStream(uri).use { WaStickersFile.peek(it) }
        }.getOrNull() ?: return Opened.Unrecognized
        return Opened.WhatsAppStickers(header)
    }

    /**
     * Whether a manifest is a Gboard theme's `metadata.json` or an Rboard
     * pack's `pack.meta`. Neither carries a format tag: the first is told by
     * the stylesheet list every Gboard theme names, the second by its
     * `name=` / `author=` lines, which no JSON manifest can start a line with.
     */
    internal fun isGboardManifest(manifest: String): Boolean {
        if (manifest.contains("\"style_sheets\"")) return true
        if (manifest.trimStart().startsWith("{")) return false
        return manifest.lineSequence().any { it.startsWith("name=") || it.startsWith("author=") }
    }

    /**
     * Which archive format a manifest claims. Split out of [identifyArchive] for
     * the same reason [textKindFor] is: the tag match is the whole decision, and
     * it is worth a test that presence of a manifest *name* is never enough.
     */
    internal fun archiveKindFor(manifest: String): Opened = when {
        manifest.contains("\"${IconPackFile.FORMAT}\"") -> Opened.Icons
        manifest.contains("\"${com.wasimaster.wmkeyboard.core.stickers.dynamic.DynPackFile.FORMAT}\"") -> Opened.DynamicStickers
        manifest.contains("\"${StickerPackFile.FORMAT}\"") -> Opened.Stickers
        manifest.contains("\"${PluginFile.FORMAT}\"") -> Opened.Plugin
        SoundPackFile.recognises(manifest) -> Opened.SoundPack
        else -> Opened.Unrecognized
    }

    /**
     * Whether a manifest is a FlorisBoard theme extension's.
     *
     * The tag, never the file name: `extension.json` is a name plenty of things
     * use, and FlorisBoard has other extension kinds that carry the same
     * manifest: language packs and keyboard extensions, each read by its own
     * branch in [identifyArchive].
     */
    internal fun isFlexManifest(manifest: String): Boolean =
        manifest.contains("\"${FlexTheme.FORMAT}\"")

    /**
     * Entries to look at before giving up on finding the manifest. Matches the
     * cap the importers use, so a pack that zips its manifest last is still
     * recognised here rather than being refused by a check the import itself
     * would have passed.
     */
    private const val MANIFEST_SCAN_LIMIT = 400

    /** Enough of a manifest to carry its format tag, with room to spare. */
    private const val MAX_MANIFEST_BYTES = 64 * 1024

    /**
     * The longest file the editor will open. Well past any hand-written config
     * and far short of what a field holding the whole document can lay out.
     */
    private const val MAX_EDITABLE_CHARS = 2_000_000

    /** One odd character in this many is still text. */
    private const val BINARY_SHARE = 100

    /**
     * The manifest names the archive formats use. Sticker, icon and sound packs
     * all share `pack.json` and are told apart by their format tag; a plugin
     * names its manifest differently so that a `.wmplugin` is recognisable
     * without reading its code.
     */
    private val ARCHIVE_MANIFESTS =
        setOf(
            StickerPackFile.MANIFEST,
            SoundPackFile.MANIFEST,
            PluginFile.MANIFEST,
            FlexTheme.MANIFEST,
            KeymanPackage.MANIFEST,
            GboardTheme.METADATA,
            GboardTheme.PACK_META,
        )

    /**
     * Whether a manifest is Keyman's. Matched on the two fields every package
     * carries and nothing else does, because `kmp.json` has no format tag of its
     * own to check.
     */
    private fun isKeymanManifest(manifest: String): Boolean =
        manifest.contains("\"keyboards\"") && manifest.contains("\"system\"")

    /** The provider's display name for [uri], or its last path segment. */
    fun displayName(context: android.content.Context, uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
                }
        }.getOrNull()
        return fromProvider ?: uri.lastPathSegment.orEmpty()
    }
}

/**
 * The activity the manifest's file associations point at: a single confirm
 * dialog over whatever was on screen, then the import, then a result. It never
 * opens the settings UI — someone who tapped a theme in their downloads wants
 * the theme, not a tour of the app.
 */
class ImportFileActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uris = intent?.let(::sourceUris).orEmpty()
        if (uris.isEmpty()) {
            finish()
            return
        }
        val repository = SettingsRepository(applicationContext)
        // A layout import resolves against the asset layouts, same as the
        // settings app does before its first frame.
        AssetLayouts.load(applicationContext.assets)
        setContent {
            val stored = repository.settings
                .collectAsStateWithLifecycle(null as KeyboardSettings?)
            val deviceForm = DeviceForm.of(LocalConfiguration.current.smallestScreenWidthDp)
            val settings = rememberLiveSettings(stored, deviceForm) ?: return@setContent
            AppTheme(settings) {
                // Several files shared at once (a batch of themes from a file
                // manager, say) come one dialog after another, each read and
                // confirmed as it would be alone.
                var at by remember { mutableIntStateOf(0) }
                key(at) {
                    ImportFileDialog(repository, uris[at]) {
                        if (at + 1 < uris.size) at++ else finish()
                    }
                }
            }
        }
    }
}

/** The most files one share brings in; the rest are left, as a pick of a whole folder would be a mistake. */
private const val MAX_SHARED_FILES = 50

/**
 * The file an intent points at.
 *
 * An "open with" carries it as the data URI. A share sheet carries it as
 * `EXTRA_STREAM` instead, with no data URI at all, which is why the manifest's
 * `ACTION_SEND` filter would otherwise reach an activity that finishes on
 * arrival. `ACTION_SEND_MULTIPLE` carries a list of them, read up to
 * [MAX_SHARED_FILES].
 */
private fun sourceUris(intent: Intent): List<Uri> {
    intent.data?.let { return listOf(it) }
    return when (intent.action) {
        Intent.ACTION_SEND ->
            listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE ->
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                .distinct()
                .take(MAX_SHARED_FILES)
        else -> emptyList()
    }
}

/**
 * The pending import, once the file has been read and named.
 *
 * The title stays a resource id so the dialog resolves it, which keeps the
 * heading in the language the screen is drawn in. A title that counts something
 * sets [titlePluralRes] and [titleQuantity] instead of [titleRes]; a title that
 * names the theme, layout or plugin inside the file sets [titleArg].
 */
private data class ImportProposal(
    @StringRes val titleRes: Int = 0,
    @PluralsRes val titlePluralRes: Int = 0,
    val titleQuantity: Int = 0,
    val titleArg: String? = null,
    val body: String,
    /** Lines describing what had to be fixed to make the file usable. */
    val repairs: List<String> = emptyList(),
    @StringRes val confirmLabelRes: Int = CommonR.string.common_import,
    val apply: (suspend () -> String)? = null,
    /**
     * Set instead of [apply] by a file that cannot be read until the user says
     * something. The dialog draws a passphrase field and hands over what was
     * typed. Separate from [apply] rather than a parameter on it, so that the
     * eight formats which need no such thing say nothing about it.
     */
    val applyWithPassphrase: (suspend (String) -> String)? = null,
    /**
     * Set instead of [apply] by a proposal whose confirm opens a screen rather
     * than importing anything. The dialog runs it and closes; there is no
     * result message to show, because the screen is the result.
     */
    val open: (() -> Unit)? = null,
    /**
     * The language a converted foreign layout is guessed to be in, and the seed
     * for the row the dialog draws to change it. Set together with
     * [applyWithLanguage].
     *
     * A step rather than a guess applied silently, exactly as the in-app import
     * makes it: the language decides the dictionary, the autocorrect, the script
     * rules, dictation and how shift behaves, and no foreign layout file states
     * one.
     */
    val language: String? = null,
    /** Set instead of [apply] by a proposal that has a [language] to settle. */
    val applyWithLanguage: (suspend (String) -> String)? = null,
    /**
     * Set by a backup of ours, beside its [apply] or [applyWithPassphrase]:
     * the same file as a list to tick, for restoring some of it (#1796).
     * Takes the passphrase that was typed, empty where none is asked for.
     */
    val choose: ((String) -> RestoreSource)? = null,
) {
    /** Whether there is anything to press the confirm button for. */
    val actionable: Boolean
        get() = apply != null || applyWithPassphrase != null ||
            applyWithLanguage != null || open != null
}

/** The proposal's heading, resolved against the screen's resources. */
@Composable
private fun proposalTitle(proposal: ImportProposal): String {
    if (proposal.titlePluralRes != 0) {
        return pluralStringResource(
            proposal.titlePluralRes,
            proposal.titleQuantity,
            proposal.titleQuantity,
        )
    }
    val arg = proposal.titleArg
    return if (arg == null) {
        stringResource(proposal.titleRes)
    } else {
        stringResource(proposal.titleRes, arg)
    }
}

@Composable
internal fun ImportFileDialog(
    repository: SettingsRepository,
    /**
     * The file to import. Null while a caller is still fetching it: the dialog
     * is already up and shows [pendingTitle] and [pendingBody], so the
     * download's wait and the import's offer are one dialog that changes its
     * text, not one window closing as another opens.
     */
    uri: Uri?,
    /**
     * Called once a backup has been restored: one of ours, or another
     * keyboard's. The setup wizard listens for it, because a restored phone
     * has nothing left to be asked.
     */
    onImported: () -> Unit = {},
    /** Offered when the file cannot be opened, by a caller that can pick again. */
    onChooseAnother: (() -> Unit)? = null,
    /** The heading while [uri] is null. */
    pendingTitle: String? = null,
    /** What is drawn while [uri] is null, such as a download's progress. */
    pendingBody: (@Composable () -> Unit)? = null,
    /** A caller's own failure, shown in place of the import (a download that did not finish). */
    failure: String? = null,
    onClose: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var opened by remember(uri) { mutableStateOf<WMFileTypes.Opened?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var choosing by remember(uri) { mutableStateOf<RestoreSource?>(null) }
    var passphrase by remember { mutableStateOf("") }

    LaunchedEffect(uri) {
        if (uri == null) return@LaunchedEffect
        opened = withContext(Dispatchers.IO) {
            WMFileTypes.identify(context, uri, WMFileTypes.displayName(context, uri))
        }
    }

    val messageText = message ?: failure
    val state = opened

    // These three are UIs of their own rather than a question in this
    // dialog, so they still take over from it.
    if (messageText == null && uri != null) {
        // A whole backup from another keyboard is a list to choose from, not
        // one question, so it has a dialog of its own.
        if (state is WMFileTypes.Opened.ForeignBackupFile) {
            ForeignBackupDialog(
                backup = state.backup,
                repository = repository,
                onDone = { result ->
                    message = result
                    onImported()
                },
                onDismiss = onClose,
            )
            return
        }

        // A sticker pack, the app's own or a WhatsApp one, opens on a page of
        // its stickers to tick before any of them is converted (#965).
        if (state == WMFileTypes.Opened.Stickers || state is WMFileTypes.Opened.WhatsAppStickers) {
            StickerFileImport(uri) { report -> if (report == null) onClose() else message = report }
            return
        }

        // Word lists and the rest install through the download screens' own
        // import, which brings its own choice of list, progress and report.
        if (state is WMFileTypes.Opened.OfflineFiles) {
            OfflineFilesDialog(uri, state.kind, onClose)
            return
        }

        // A backup of ours being picked from (#1796). Closing the list goes
        // back to the question it was opened from.
        choosing?.let { source ->
            RestoreChooserDialog(
                source = source,
                repository = repository,
                onDone = { done ->
                    message = restoredMessage(context, done.result, done.choice, onImported)
                    choosing = null
                },
                onFailed = { problem ->
                    message = problem
                    choosing = null
                },
                onDismiss = { choosing = null },
            )
            return
        }
    }

    // A plugin is checked before there is anything to offer.
    val plugin = if (uri != null && state == WMFileTypes.Opened.Plugin) {
        rememberPluginPackage(uri) { context.contentResolver.requireInputStream(uri) }
    } else {
        null
    }
    val checking = messageText == null && uri != null && state == WMFileTypes.Opened.Plugin && plugin == null

    val unreadable = state == WMFileTypes.Opened.Unreadable && onChooseAnother != null
    // Everything else is one dialog, called from this one place: the wait
    // for a download, reading the file, the offer, the work and the result
    // all change its text instead of swapping the window for another one.
    val proposal = if (messageText == null && uri != null && state != null && !unreadable && !checking) {
        rememberProposal(state, repository, context, uri, plugin, onImported)
    } else {
        null
    }
    var language by remember(proposal) { mutableStateOf(proposal?.language.orEmpty()) }
    var pickingLanguage by remember { mutableStateOf(false) }
    val needsPassphrase = proposal?.applyWithPassphrase != null
    // Writing it out is not instant either. The dialog stays, its title says
    // so, and the spinner sits in the button that was pressed.
    val phase = if (working) RunPhase.RUNNING else RunPhase.IDLE
    val waiting = messageText == null && (uri == null || state == null)

    val title: String? = when {
        messageText != null -> null
        uri == null -> pendingTitle
        // Reading a backup with sticker packs in it is not instant.
        state == null -> stringResource(R.string.import_progress_reading)
        unreadable -> stringResource(R.string.import_unreadable_title)
        checking -> stringResource(R.string.plugins_install_checking_title)
        working -> stringResource(R.string.import_progress_importing)
        proposal != null -> proposalTitle(proposal)
        else -> null
    }

    ImportShell(
        onDismissRequest = { if (!waiting && !working) onClose() },
        showButtons = !waiting,
        title = if (title != null) {
            { Text(title) }
        } else {
            null
        },
        text = {
            when {
                messageText != null -> Text(messageText)
                uri == null -> if (pendingBody != null) pendingBody() else CircularProgressIndicator()
                state == null || checking -> CircularProgressIndicator()
                unreadable -> Text(stringResource(R.string.import_unreadable_body))
                proposal != null && state != null ->
                    // Scrolls: a preview, a long backup summary and a list of
                    // repairs together are taller than a dialog on a short
                    // screen, and a dialog that cannot reach its own text is
                    // worse than no preview.
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        ImportFilePreview(state, uri)
                        Text(proposal.body)
                        if (proposal.repairs.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            // Future tense: this dialog is the *offer*, and its
                            // button says Import. The past-tense heading belongs
                            // to the messages shown once an import has happened.
                            Text(
                                stringResource(R.string.import_repairs_pending_title),
                                fontWeight = FontWeight.Medium,
                            )
                            for (line in proposal.repairs) Text("• $line")
                        }
                        if (proposal.language != null) {
                            Spacer(Modifier.height(8.dp))
                            WmRow(
                                title = stringResource(R.string.layout_editor_foreign_language_title),
                                icon = SettingsRowIcons[R.string.layout_editor_foreign_language_title],
                                subtitle = LanguageRegistry.byId(language).displayName,
                                onClick = { pickingLanguage = true },
                            )
                        }
                        if (needsPassphrase) {
                            Spacer(Modifier.height(16.dp))
                            OutlinedTextField(
                                value = passphrase,
                                onValueChange = { passphrase = it },
                                singleLine = true,
                                label = { Text(stringResource(R.string.import_encrypted_label)) },
                                visualTransformation = PasswordVisualTransformation(),
                                // A password field, so this keyboard does not
                                // learn the passphrase into the dictionary that
                                // the backup carries.
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            )
                        }
                    }
            }
        },
        confirmButton = {
            when {
                messageText != null -> TextButton(onClick = onClose) {
                    Text(stringResource(CommonR.string.common_ok))
                }
                waiting -> Unit
                unreadable -> TextButton(onClick = { onChooseAnother?.invoke() }) {
                    Text(stringResource(R.string.import_choose_another))
                }
                proposal != null -> ProposalConfirm(
                    proposal = proposal,
                    phase = phase,
                    passphrase = passphrase,
                    onOpen = {
                        proposal.open?.invoke()
                        // Closes on the way out: the screen it opens is the
                        // result, and a dialog left behind it would be waiting
                        // on a finished import.
                        onClose()
                    },
                    onRun = { run ->
                        if (!working) {
                            working = true
                            scope.launch {
                                message = run()
                                working = false
                            }
                        }
                    },
                    run = {
                        val applyWithLanguage = proposal.applyWithLanguage
                        val applyWithPassphrase = proposal.applyWithPassphrase
                        val apply = proposal.apply
                        when {
                            applyWithLanguage != null -> applyWithLanguage(language)
                            applyWithPassphrase != null -> applyWithPassphrase(passphrase)
                            apply != null -> apply()
                            else -> ""
                        }
                    },
                    onClose = onClose,
                )
            }
        },
        dismissButton = {
            val choose = proposal?.choose
            if (choose != null && messageText == null) {
                TextButton(
                    onClick = { choosing = choose(passphrase) },
                    enabled = !working && (!needsPassphrase || passphrase.isNotEmpty()),
                ) { Text(stringResource(R.string.restore_choose_button)) }
            }
            if (unreadable || checking || proposal?.actionable == true) {
                TextButton(onClick = onClose, enabled = !working) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            }
        },
    )

    // Over the dialog above, the same picker the layout editor's own foreign
    // import opens.
    if (pickingLanguage) {
        ForeignLanguageDialog(
            selected = language,
            onPick = {
                language = it
                pickingLanguage = false
            },
            onDismiss = { pickingLanguage = false },
        )
    }
}

/**
 * An alert dialog whose window never changes size.
 *
 * The import's steps (reading, the offer, the work, the result) are one
 * dialog that changes its text. A platform dialog window wraps its content,
 * so each change resized the window a frame behind the content and the card
 * landed in a corner before snapping back. Here the window fills the screen
 * and only the card inside it changes, centred and animating its own size.
 * The look is the Material alert dialog's: same shape, colour, padding and
 * type.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportShell(
    onDismissRequest: () -> Unit,
    title: (@Composable () -> Unit)?,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    /** False while there is only a spinner, so no empty button row sits under it. */
    showButtons: Boolean = true,
) {
    val reduceMotion = LocalReduceMotion.current
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // The window is the whole screen, so a tap beside the card is a tap
        // on this box: it dismisses, as the scrim of a wrapped dialog would.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissRequest,
                )
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
        ) {
            // A Surface consumes the taps that land on it, so the box's
            // dismiss only fires outside the card.
            Surface(
                shape = AlertDialogDefaults.shape,
                color = AlertDialogDefaults.containerColor,
                tonalElevation = AlertDialogDefaults.TonalElevation,
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 560.dp)
                    .then(if (reduceMotion) Modifier else Modifier.animateContentSize()),
            ) {
                Column(Modifier.padding(24.dp)) {
                    if (title != null) {
                        ProvideTextStyle(MaterialTheme.typography.headlineSmall) {
                            Box(Modifier.padding(bottom = 16.dp)) {
                                CompositionLocalProvider(
                                    LocalContentColor provides AlertDialogDefaults.titleContentColor,
                                ) { title() }
                            }
                        }
                    }
                    Box(Modifier.weight(1f, fill = false)) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                            CompositionLocalProvider(
                                LocalContentColor provides AlertDialogDefaults.textContentColor,
                            ) { text() }
                        }
                    }
                    if (showButtons) FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                    ) {
                        // Onto a second line where three buttons are too long for one.
                        dismissButton()
                        confirmButton()
                    }
                }
            }
        }
    }
}

/**
 * The offer's confirm button: opens a screen, runs the import with whatever
 * the proposal needs, or only closes when there is nothing to do. The work
 * runs through [onRun] so the dialog owns the busy state and the result.
 */
@Composable
private fun ProposalConfirm(
    proposal: ImportProposal,
    phase: RunPhase,
    passphrase: String,
    onOpen: () -> Unit,
    onRun: (suspend () -> String) -> Unit,
    run: suspend () -> String,
    onClose: () -> Unit,
) {
    when {
        proposal.open != null -> TextButton(onClick = onOpen) {
            Text(stringResource(proposal.confirmLabelRes))
        }
        proposal.applyWithLanguage != null || proposal.applyWithPassphrase != null || proposal.apply != null ->
            TextButton(
                // Left enabled while it works, so the spinner in it is drawn in
                // the button's colour rather than greyed out.
                enabled = proposal.applyWithPassphrase == null || passphrase.isNotEmpty(),
                onClick = { onRun(run) },
            ) {
                RunGlyph(phase)
                Text(stringResource(proposal.confirmLabelRes))
            }
        else -> TextButton(onClick = onClose) { Text(stringResource(CommonR.string.common_ok)) }
    }
}

/**
 * A language pack or another file the app downloads, opened from outside it.
 * One question, worded for what the file is ([kind]), then the same import,
 * progress and report a download screen's Import button runs; the activity
 * closes with the report.
 */
@Composable
private fun OfflineFilesDialog(uri: Uri, kind: OfflineImport.Kind, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val runner = rememberOfflineImport(onReportDismissed = onClose)
    var started by remember { mutableStateOf(false) }
    if (started) return
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(kind.titleRes)) },
        text = {
            Text(stringResource(kind.bodyRes, remember(uri) { WMFileTypes.displayName(context, uri) }))
        },
        confirmButton = {
            TextButton(onClick = {
                started = true
                runner.install(listOf(uri))
            }) { Text(stringResource(R.string.offline_import_action)) }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/**
 * The layout inside a Keyman package, or null for a package that carries no
 * on-screen keyboard.
 *
 * Shared with the preview above the dialog, so the grid the user is shown is
 * the grid Import would save rather than a second reading of the same file.
 */
internal fun keymanLayoutOf(contents: KeymanPackage.Contents): ConvertedKeymanLayout? {
    val doc = contents.touchLayoutJson
        ?.let { KeymanTouchLayoutReader.parse(it) as? KeymanResult.Success }
        ?.value
    return doc
        ?.let { TouchLayoutConverter.convert(it, contents.keyboardId, contents.name) }
        ?.let { it as? KeymanResult.Success }
        ?.value
}

/**
 * What a Keyman package offers, and what installing it does.
 *
 * A package is two things at once: a grid, and the rules that decide what its
 * keys type. Both are installed together, which is the whole reason to accept a
 * package rather than the touch layout on its own.
 *
 * The rules land in the same directory the downloader writes to, so a keyboard
 * installed from a file behaves exactly like one whose rules were fetched.
 */
private fun keymanProposal(
    contents: KeymanPackage.Contents,
    repository: SettingsRepository,
    context: android.content.Context,
): ImportProposal {
    val converted = keymanLayoutOf(contents)

    if (converted == null) {
        return ImportProposal(
            titleRes = R.string.import_name_title,
            titleArg = contents.name,
            body = context.getString(R.string.import_keyman_no_grid_body),
            apply = { context.getString(R.string.import_keyman_no_grid_body) },
        )
    }

    // The language the package names, when it is one this build knows. A tag we
    // do not carry falls back to the script guess rather than inventing an
    // entry, which is the same rule the bundled set follows.
    val declared = contents.languages.firstOrNull { LanguageRegistry.byId(it).id == it }

    return ImportProposal(
        titleRes = R.string.import_name_title,
        titleArg = contents.name,
        body = context.getString(
            if (contents.rules != null) R.string.import_keyman_body_with_rules
            else R.string.import_keyman_body_no_rules,
        ),
        repairs = converted.repairNotes.map { it.format(context.resources) },
        apply = {
            val id = "custom_${System.currentTimeMillis()}"
            val binding = contents.rules?.let {
                KeymanBinding(keyboardId = contents.keyboardId)
            }
            repository.upsertCustomLayout(
                converted.layout.copy(
                    id = id,
                    langId = declared ?: "en",
                    // Only claim a binding when the rules actually landed, or
                    // the engine would look for a file that is not there.
                    keyman = binding,
                ),
            )
            contents.rules?.let { bytes ->
                val store = KeymanRuleStore(context)
                store.ruleFile(contents.keyboardId)?.let { file ->
                    file.parentFile?.mkdirs()
                    file.writeBytes(bytes)
                    store.invalidate(contents.keyboardId)
                }
            }
            context.safeString(R.string.import_done_name, contents.name)
        },
    )
}

/**
 * What text from Multiling O Keyboard offers.
 *
 * One layout on its own goes through the language step, like every other
 * foreign layout: nothing in a shared layout says what language it is for. A
 * settings export says it for each layout, so all of them are added at once,
 * each with the language it was filed under, or the one its letters suggest
 * where this app does not have that language. Its colours are saved as a theme
 * beside them. Nothing is turned on: a converted layout and a converted theme
 * are both things to look at first.
 */
private fun multilingProposal(
    state: WMFileTypes.Opened.MultilingFile,
    repository: SettingsRepository,
    context: android.content.Context,
): ImportProposal {
    val single = state.layouts.singleOrNull()
    if (single != null && state.theme == null) {
        return ImportProposal(
            titleRes = R.string.import_name_title,
            titleArg = single.layout.name,
            body = context.getString(R.string.import_multiling_layout_body),
            repairs = single.notes.map { it.format(context.resources) },
            language = single.guessedLangId,
            applyWithLanguage = { langId ->
                repository.upsertCustomLayout(
                    single.withLanguage(langId).copy(id = "custom_${System.currentTimeMillis()}"),
                )
                context.safeString(R.string.import_done_name, single.layout.name)
            },
        )
    }
    val count = state.layouts.size
    return ImportProposal(
        titleRes = R.string.import_multiling_title,
        body = buildString {
            if (count > 0) {
                append(context.resources.safeQuantityString(R.plurals.import_multiling_layouts_body, count, count))
            }
            if (state.theme != null) {
                if (isNotEmpty()) append("\n\n")
                append(context.getString(R.string.import_multiling_theme_line))
            }
        },
        apply = {
            val stamp = System.currentTimeMillis()
            state.layouts.forEachIndexed { index, converted ->
                // One stamp for the whole batch, with the position after it:
                // a loop is faster than the clock, and two layouts saved under
                // one id would leave only the second.
                repository.upsertCustomLayout(
                    converted.withLanguage(converted.guessedLangId).copy(id = "custom_${stamp}_$index"),
                )
            }
            state.theme?.let { result ->
                repository.upsertCustomTheme(result.theme.copy(id = "custom_${stamp}_theme"))
            }
            buildString {
                if (count > 0) {
                    append(context.resources.safeQuantityString(R.plurals.import_multiling_layouts_done, count, count))
                }
                if (state.theme != null) {
                    if (isNotEmpty()) append("\n\n")
                    append(context.getString(R.string.import_multiling_theme_done))
                }
            }
        },
    )
}

/**
 * What a computer keyboard's layout file offers.
 *
 * One layout goes through the language step, like every other foreign layout:
 * only a `.klc` states a language, and the picker starts from it. An XKB file
 * with several variants adds them all at once, each with the language its
 * letters suggest, the way a Multiling settings export does. Nothing is turned
 * on.
 */
private fun desktopProposal(
    layouts: List<ConvertedLayout>,
    repository: SettingsRepository,
    context: android.content.Context,
): ImportProposal {
    val single = layouts.singleOrNull()
    if (single != null) {
        return ImportProposal(
            titleRes = R.string.import_name_title,
            titleArg = single.layout.name,
            body = context.getString(R.string.import_desktop_layout_body),
            repairs = single.notes.map { it.format(context.resources) },
            language = single.guessedLangId,
            applyWithLanguage = { langId ->
                repository.upsertCustomLayout(
                    single.withLanguage(langId).copy(id = "custom_${System.currentTimeMillis()}"),
                )
                context.safeString(R.string.import_done_name, single.layout.name)
            },
        )
    }
    val count = layouts.size
    return ImportProposal(
        titleRes = R.string.import_desktop_title,
        body = context.resources.safeQuantityString(R.plurals.import_desktop_layouts_body, count, count) +
            layouts.joinToString(separator = "\n", prefix = "\n\n") { "• ${it.layout.name}" },
        apply = {
            // One stamp for the batch with the position after it, as for a
            // Multiling export: the loop is faster than the clock.
            val stamp = System.currentTimeMillis()
            layouts.forEachIndexed { index, converted ->
                repository.upsertCustomLayout(
                    converted.withLanguage(converted.guessedLangId).copy(id = "custom_${stamp}_$index"),
                )
            }
            context.resources.safeQuantityString(R.plurals.import_multiling_layouts_done, count, count)
        },
    )
}

/**
 * What a CLDR keyboard3 file or a FlorisBoard keyboard extension offers.
 *
 * One layout goes through the language step like every other foreign layout;
 * the picker starts from the language the file states. An extension holding
 * several adds them all at once, each in its own stated or guessed language,
 * the way an XKB file's variants are. Nothing is turned on.
 */
private fun keyboard3Proposal(
    layouts: List<ConvertedLayout>,
    repository: SettingsRepository,
    context: android.content.Context,
): ImportProposal {
    val single = layouts.singleOrNull()
    if (single != null) {
        return ImportProposal(
            titleRes = R.string.import_name_title,
            titleArg = single.layout.name,
            body = context.getString(R.string.import_keyboard3_body),
            repairs = single.notes.map { it.format(context.resources) },
            language = single.guessedLangId,
            applyWithLanguage = { langId ->
                repository.upsertCustomLayout(
                    single.withLanguage(langId).copy(id = "custom_${System.currentTimeMillis()}"),
                )
                context.safeString(R.string.import_done_name, single.layout.name)
            },
        )
    }
    val count = layouts.size
    return ImportProposal(
        titleRes = R.string.import_keyboard3_title,
        body = context.resources.safeQuantityString(R.plurals.import_keyboard3_layouts_body, count, count) +
            layouts.joinToString(separator = "\n", prefix = "\n\n") { "• ${it.layout.name}" },
        apply = {
            // One stamp for the batch with the position after it: the loop is
            // faster than the clock.
            val stamp = System.currentTimeMillis()
            layouts.forEachIndexed { index, converted ->
                repository.upsertCustomLayout(
                    converted.withLanguage(converted.guessedLangId).copy(id = "custom_${stamp}_$index"),
                )
            }
            context.resources.safeQuantityString(R.plurals.import_multiling_layouts_done, count, count)
        },
    )
}

/**
 * A font opened from outside the app. An emoji font is switched on at once,
 * as the emoji screen's own import does; any other font is added to the list
 * the font pickers offer, since which script it should draw is the user's
 * to say.
 */
private fun fontProposal(
    emoji: Boolean,
    repository: SettingsRepository,
    context: android.content.Context,
    uri: Uri,
): ImportProposal {
    val name = WMFileTypes.displayName(context, uri).substringBeforeLast('.')
    return ImportProposal(
        titleRes = R.string.import_name_title,
        titleArg = name,
        body = context.getString(if (emoji) R.string.import_emoji_font_body else R.string.import_font_body),
        apply = {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.requireInputStream(uri).use {
                        FontFile.import(it, FontStore.get(context), name = name, emoji = emoji, reuseSame = true)
                    }
                }.getOrElse { FontImportResult.Failed(ContentR.string.core_content_font_error_read) }
            }
            when (result) {
                is FontImportResult.Imported -> {
                    if (emoji) repository.setInstalledEmojiFont(result.font.id)
                    context.safeString(
                        if (result.alreadyInstalled) R.string.fonts_import_already_message else R.string.import_done_name,
                        result.font.name,
                    )
                }
                is FontImportResult.NotAFont -> context.getString(result.messageRes)
                FontImportResult.TooManyFonts -> context.resources.safeQuantityString(
                    R.plurals.fonts_import_limit_message, FontStore.MAX_FONTS, FontStore.MAX_FONTS,
                )
                is FontImportResult.Failed -> context.safeString(result.messageRes, *result.messageArgs.toTypedArray())
            }
        },
    )
}

/** A key sound opened from outside the app: added, and played on every key from then on. */
private fun keySoundProposal(
    repository: SettingsRepository,
    context: android.content.Context,
    uri: Uri,
): ImportProposal {
    val name = WMFileTypes.displayName(context, uri).substringBeforeLast('.')
    return ImportProposal(
        titleRes = R.string.import_name_title,
        titleArg = name,
        body = context.getString(R.string.import_key_sound_body),
        apply = {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.requireInputStream(uri).use {
                        SoundFile.import(it, SoundStore.get(context), name = name)
                    }
                }.getOrElse { SoundImportResult.Failed(FeedbackR.string.core_feedback_sound_import_read_error) }
            }
            when (result) {
                is SoundImportResult.Imported -> {
                    repository.setKeySoundCustomId(result.sound.id)
                    context.safeString(R.string.import_done_name, result.sound.name)
                }
                is SoundImportResult.NotASound -> context.getString(result.messageRes)
                SoundImportResult.TooManySounds -> context.resources.safeQuantityString(
                    R.plurals.hardware_sound_limit_error, SoundStore.MAX_SOUNDS, SoundStore.MAX_SOUNDS,
                )
                is SoundImportResult.Failed -> if (result.messageArg.isEmpty()) {
                    context.getString(result.messageRes)
                } else {
                    context.safeString(result.messageRes, result.messageArg)
                }
            }
        },
    )
}

/**
 * Word lists for suggestions, with the language step: a dictionary names its
 * locale when it is an AOSP or Hunspell one, and that seeds the picker.
 * Everything a list carries is written (its pairs and shortcuts too), as the
 * word-list screen does when there is nothing to choose between.
 */
private fun dictionariesProposal(
    found: List<CustomDictionaries.ImportCandidate>,
    repository: SettingsRepository,
    context: android.content.Context,
): ImportProposal {
    val words = found.sumOf { it.words.size }
    return ImportProposal(
        titleRes = R.string.import_name_title,
        titleArg = found.first().description ?: found.first().name,
        body = context.resources.safeQuantityString(R.plurals.import_dictionary_body, words, words),
        language = guessFileLanguage(found.firstNotNullOfOrNull { it.locale }),
        applyWithLanguage = { langId ->
            val written = withContext(Dispatchers.IO) {
                found.sumOf {
                    CustomDictionaries.write(context.filesDir, langId, it, CustomDictionaries.ImportParts.ALL).words
                }
            }
            repository.bumpCustomDictVersion()
            context.resources.safeQuantityString(
                R.plurals.customdict_import_added_words, written, written, LanguageRegistry.byId(langId).displayName,
            )
        },
    )
}

/**
 * The language to seed the picker with for a file that may name a [locale]
 * (`en_US`, `pt-BR`, `de`), or else the phone's own, or else English. Only a
 * language this build has counts: `byId` falls back for anything else.
 */
private fun guessFileLanguage(locale: String?): String {
    val candidates = listOfNotNull(locale, java.util.Locale.getDefault().toLanguageTag())
        .flatMap { tag ->
            val dashed = tag.replace('_', '-')
            listOf(dashed, dashed.lowercase(), dashed.substringBefore('-').lowercase())
        }
    return candidates.firstOrNull { LanguageRegistry.byId(it).id == it } ?: "en"
}

/**
 * [offer] with what saves [read] as a vocabulary pack, after the language
 * step when its language is a question, as on the packs screen (#1594).
 */
private fun vocabProposal(
    context: android.content.Context,
    read: VocabPacks.ReadResult.Read,
    offer: ImportProposal,
): ImportProposal {
    val plan = VocabImportLanguage.plan(listOf(vocabImportItem(read)))
    val save: suspend (String) -> String = { chosen ->
        val result = withContext(Dispatchers.IO) {
            runCatching { VocabPacks.save(context.filesDir, plan.languageOf(0, chosen), read) }.getOrNull()
        }
        when (result) {
            is VocabPacks.ImportResult.Imported -> context.resources.safeQuantityString(
                R.plurals.import_vocab_done, result.wordCount, result.wordCount,
            )
            else -> context.getString(R.string.import_vocab_error)
        }
    }
    val start = plan.start ?: return offer.copy(apply = { save(VocabImportLanguage.DEFAULT) })
    return offer.copy(language = start, applyWithLanguage = save)
}

/**
 * Turns a read file into what the dialog should say and do. Every branch mirrors
 * the equivalent in-app import so an opened file and a picked file behave the
 * same — including reading first and asking before anything is written.
 */
@Composable
private fun rememberProposal(
    state: WMFileTypes.Opened,
    repository: SettingsRepository,
    context: android.content.Context,
    uri: Uri,
    plugin: PluginPackage?,
    onImported: () -> Unit,
): ImportProposal = remember(state, plugin) { proposalFor(state, repository, context, uri, plugin, onImported) }

/**
 * The proposal itself, outside composition: the dialog remembers it, and the
 * keyboard's file preview words a file with it ([describeForKeyboard]).
 * [plugin] is the file's check, when it is a plugin: the dialog builds this
 * while it is being drawn, so the check can't be done in here.
 */
private fun proposalFor(
    state: WMFileTypes.Opened,
    repository: SettingsRepository,
    context: android.content.Context,
    uri: Uri,
    plugin: PluginPackage?,
    onImported: () -> Unit,
): ImportProposal = run {
    when (state) {
        is WMFileTypes.Opened.Theme -> {
            val themeName = state.theme.name
                .ifBlank { context.getString(R.string.import_theme_fallback_name) }
            ImportProposal(
                titleRes = R.string.import_name_title,
                titleArg = themeName,
                body = context.getString(R.string.import_theme_body),
                apply = {
                    val unpacked = withContext(Dispatchers.IO) {
                        UnpackedTheme.of(context, state.theme, "custom_${System.currentTimeMillis()}")
                    }
                    repository.upsertCustomTheme(unpacked.theme)
                    repository.setKeyboardThemeId(unpacked.lookId(state.openLook))
                    themeImportedMessage(context, themeName, unpacked)
                },
            )
        }

        is WMFileTypes.Opened.FlorisTheme -> florisProposal(state.result, repository, context)

        is WMFileTypes.Opened.GboardThemeFile -> gboardProposal(state.result, repository, context)

        is WMFileTypes.Opened.FutoThemeFile -> futoThemeProposal(state.result, repository, context)

        is WMFileTypes.Opened.KeymanPackageFile ->
            keymanProposal(state.contents, repository, context)

        is WMFileTypes.Opened.Layout -> ImportProposal(
            titleRes = R.string.import_name_title,
            titleArg = state.layout.layout.name,
            body = context.getString(R.string.import_layout_body),
            // The repair lines are resource-backed; the file was read off the
            // main thread, so they are worded here rather than there.
            repairs = state.layout.repairNotes.map { it.format(context.resources) },
            apply = {
                // The Your icons pictures its keys wear, carried in the file.
                withContext(Dispatchers.IO) { adoptLayoutIcons(context, state.layout.icons) }
                repository.upsertCustomLayout(
                    state.layout.layout.copy(id = "custom_${System.currentTimeMillis()}"),
                )
                context.safeString(R.string.import_done_name, state.layout.layout.name)
            },
        )

        is WMFileTypes.Opened.FutoLayout -> ImportProposal(
            titleRes = R.string.import_name_title,
            titleArg = state.converted.layout.name,
            body = context.getString(R.string.import_futo_body),
            repairs = state.converted.notes.map { it.format(context.resources) },
            language = state.converted.guessedLangId,
            applyWithLanguage = { langId ->
                // withLanguage is the only supported way out of a conversion,
                // for the reason its own comment gives: a blank langId is
                // migrated to English on the next read, which would give a
                // Georgian grid an English dictionary with nothing to say why.
                repository.upsertCustomLayout(
                    state.converted.withLanguage(langId)
                        .copy(id = "custom_${System.currentTimeMillis()}"),
                )
                context.safeString(R.string.import_done_name, state.converted.layout.name)
            },
        )

        is WMFileTypes.Opened.KeysCafeLayout -> ImportProposal(
            titleRes = R.string.import_name_title,
            titleArg = state.converted.layout.name,
            body = context.getString(R.string.import_keyscafe_body),
            repairs = state.converted.notes.map { it.format(context.resources) },
            language = state.converted.guessedLangId,
            applyWithLanguage = { langId ->
                repository.upsertCustomLayout(
                    state.converted.withLanguage(langId)
                        .copy(id = "custom_${System.currentTimeMillis()}"),
                )
                context.safeString(R.string.import_done_name, state.converted.layout.name)
            },
        )

        is WMFileTypes.Opened.UnexpectedLayout -> ImportProposal(
            titleRes = R.string.import_name_title,
            titleArg = state.converted.layout.name,
            body = context.getString(R.string.import_unexpected_body),
            repairs = state.converted.notes.map { it.format(context.resources) },
            language = state.converted.guessedLangId,
            applyWithLanguage = { langId ->
                repository.upsertCustomLayout(
                    state.converted.withLanguage(langId)
                        .copy(id = "custom_${System.currentTimeMillis()}"),
                )
                context.safeString(R.string.import_done_name, state.converted.layout.name)
            },
        )

        is WMFileTypes.Opened.MultilingFile -> multilingProposal(state, repository, context)

        is WMFileTypes.Opened.DesktopLayoutFile -> desktopProposal(state.layouts, repository, context)

        is WMFileTypes.Opened.Keyboard3LayoutFile -> keyboard3Proposal(state.layouts, repository, context)

        // Drawn by ForeignBackupDialog before this is reached; here only so the
        // list stays exhaustive.
        is WMFileTypes.Opened.ForeignBackupFile -> ImportProposal(
            titleRes = R.string.foreign_backup_title_generic,
            body = "",
        )

        is WMFileTypes.Opened.Font -> fontProposal(state.emoji, repository, context, uri)

        WMFileTypes.Opened.KeySound -> keySoundProposal(repository, context, uri)

        is WMFileTypes.Opened.FlorisLanguagePack -> ImportProposal(
            titleRes = R.string.import_flex_language_title,
            body = context.safeString(
                R.string.import_flex_language_body,
                state.schemas.joinToString(", ").ifEmpty { "?" },
            ),
            apply = {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.requireInputStream(uri).use {
                            FlexLanguagePack.import(it, context.filesDir, context.cacheDir)
                        }
                    }.getOrDefault(FlexLanguagePack.Result.Unreadable)
                }
                // A new pack on disk changes the state token the keyboard checks.
                CjkDictDownloadManager.refresh(context.filesDir)
                when (result) {
                    is FlexLanguagePack.Result.Imported ->
                        context.safeString(R.string.languages_cjk_flex_import_done, result.schema, result.rows)
                    is FlexLanguagePack.Result.NoUsableTable ->
                        context.safeString(R.string.languages_cjk_flex_import_unusable, result.schemas.joinToString(", "))
                    FlexLanguagePack.Result.NotALanguagePack ->
                        context.getString(R.string.languages_cjk_flex_import_not_a_pack)
                    FlexLanguagePack.Result.Unreadable ->
                        context.getString(R.string.languages_cjk_flex_import_unreadable)
                }
            },
        )

        is WMFileTypes.Opened.HeliThemeFile -> {
            val result = state.result
            ImportProposal(
                titleRes = R.string.import_name_title,
                titleArg = result.theme.name,
                body = context.getString(R.string.import_heli_file_body),
                repairs = result.dropped.map { heliDroppedLine(context, it) },
                apply = {
                    // Saved, not switched to, as the theme gallery's own import
                    // does: a converted theme is the thing worth looking at first.
                    val stored = result.theme.copy(id = "custom_${System.currentTimeMillis()}")
                    repository.upsertCustomTheme(stored)
                    context.safeString(R.string.import_heli_done, stored.name, result.coloursUsed, result.coloursRead)
                },
            )
        }

        is WMFileTypes.Opened.ClinkThemeFile -> {
            val result = state.result
            ImportProposal(
                titleRes = R.string.import_name_title,
                titleArg = result.theme.familyName ?: result.theme.name,
                body = context.getString(R.string.import_clink_file_body),
                repairs = result.dropped.map { clinkDroppedLine(context, it) },
                apply = {
                    // Saved, not switched to, like every converted theme. A
                    // light-and-dark pair is a family, so its variant needs an id too.
                    val stored = result.theme.withFreshIds("custom_${System.currentTimeMillis()}")
                    repository.upsertCustomTheme(stored)
                    context.safeString(R.string.import_clink_done, stored.familyName ?: stored.name)
                },
            )
        }

        is WMFileTypes.Opened.ForeignLayout -> ImportProposal(
            titleRes = R.string.import_name_title,
            titleArg = state.converted.layout.name,
            body = context.getString(R.string.import_foreign_layout_body),
            repairs = state.converted.notes.map { it.format(context.resources) },
            language = state.converted.guessedLangId,
            applyWithLanguage = { langId ->
                repository.upsertCustomLayout(
                    state.converted.withLanguage(langId)
                        .copy(id = "custom_${System.currentTimeMillis()}"),
                )
                context.safeString(R.string.import_done_name, state.converted.layout.name)
            },
        )

        is WMFileTypes.Opened.KaomojiFile -> {
            val preview = state.preview
            ImportProposal(
                titleRes = if (preview.fromEmotic) {
                    R.string.langemoji_kaomoji_import_emotic_title
                } else {
                    R.string.langemoji_kaomoji_import_title
                },
                body = buildString {
                    append(
                        context.resources.safeQuantityString(
                            R.plurals.langemoji_kaomoji_import_faces, preview.faces.size, preview.faces.size,
                        ),
                    )
                    if (preview.images.isNotEmpty()) {
                        append("\n\n")
                        append(
                            context.resources.safeQuantityString(
                                R.plurals.langemoji_kaomoji_import_images, preview.images.size, preview.images.size,
                            ),
                        )
                    }
                },
                apply = {
                    // Added to the library rather than replacing it: an opened
                    // file is a gift, and the screen is where to start over.
                    coroutineScope {
                        val model = KaomojiModel(File(context.filesDir, KaomojiStore.FILE_PATH), this, repository)
                        applyKaomojiImport(context, model, preview, replace = false)
                    }
                },
            )
        }

        is WMFileTypes.Opened.DoublePinyinScheme -> ImportProposal(
            titleRes = R.string.import_double_pinyin_title,
            body = context.safeString(
                R.string.import_double_pinyin_body,
                state.name ?: WMFileTypes.displayName(context, uri),
            ),
            apply = {
                repository.setPinyinDoublePinyinCustom(DoublePinyinProfile.withHeader(state.text), select = true)
                context.getString(R.string.import_double_pinyin_done)
            },
        )

        is WMFileTypes.Opened.InputMethod -> {
            val method = state.method
            ImportProposal(
                titleRes = R.string.import_name_title,
                titleArg = method.name,
                body = context.getString(R.string.import_input_method_body) + "\n\n" +
                    InputMethodImport.summary(method).format(context.resources),
                repairs = InputMethodImport.notes(method).map { it.format(context.resources) },
                language = InputMethodImport.guessLanguage(method),
                applyWithLanguage = { langId ->
                    val id = "custom_${System.currentTimeMillis()}"
                    val layout = withContext(Dispatchers.IO) {
                        InputMethodImport.install(context.filesDir, method, langId, id)
                    }
                    if (layout == null) {
                        context.getString(R.string.layout_editor_im_failed)
                    } else {
                        repository.upsertCustomLayout(layout)
                        context.safeString(R.string.layout_editor_import_done_message, layout.name)
                    }
                },
            )
        }

        is WMFileTypes.Opened.Dictionaries -> dictionariesProposal(state.found, repository, context)

        WMFileTypes.Opened.EmojiKeywords -> ImportProposal(
            titleRes = R.string.import_emoji_keywords_title,
            body = context.getString(R.string.import_emoji_keywords_body),
            language = guessFileLanguage(null),
            applyWithLanguage = { langId ->
                val count = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.requireInputStream(uri).use {
                            EmojiKeywordPacks.import(context.filesDir, langId, WMFileTypes.displayName(context, uri), it)
                        }
                    }.getOrDefault(0)
                }
                if (count > 0) repository.bumpEmojiKeywordPackVersion()
                when {
                    count == EmojiKeywordPacks.TOO_LARGE -> context.getString(R.string.customdict_import_too_large_error)
                    count <= 0 -> context.getString(R.string.customdict_emoji_import_empty_error)
                    else -> context.resources.safeQuantityString(
                        R.plurals.customdict_emoji_import_added, count, count, LanguageRegistry.byId(langId).displayName,
                    )
                }
            },
        )

        is WMFileTypes.Opened.AnkiDeck -> when (val read = state.read) {
            is VocabPacks.ReadResult.Read -> vocabProposal(
                context,
                read,
                ImportProposal(
                    titleRes = R.string.import_anki_title,
                    body = context.getString(R.string.import_anki_body),
                ),
            )
            else -> ImportProposal(
                titleRes = R.string.import_anki_title,
                body = context.getString(R.string.import_vocab_error),
            )
        }

        is WMFileTypes.Opened.LanguageModel -> ImportProposal(
            titleRes = R.string.import_name_title,
            titleArg = WMFileTypes.displayName(context, uri),
            body = context.getString(R.string.import_language_model_body),
            language = state.guessedLangId,
            applyWithLanguage = { langId ->
                val name = LanguageRegistry.byId(langId).displayName
                val copied = withContext(Dispatchers.IO) {
                    val staging = File(context.cacheDir, "import-${System.currentTimeMillis()}.wmlm")
                    try {
                        context.contentResolver.requireInputStream(uri).use { input ->
                            staging.outputStream().use { input.copyTo(it) }
                        }
                        ContextModelDownloadManager.install(context.filesDir, langId, staging, imported = true)
                        true
                    } catch (e: java.io.IOException) {
                        false
                    } finally {
                        staging.delete()
                    }
                }
                if (copied) {
                    context.safeString(R.string.import_language_model_done, name)
                } else {
                    context.getString(R.string.import_language_model_error)
                }
            },
        )

        // Drawn by OfflineFilesDialog instead; never reaches here.
        is WMFileTypes.Opened.OfflineFiles -> ImportProposal(
            titleRes = state.kind.titleRes,
            body = "",
        )

        is WMFileTypes.Opened.ForeignSnippets -> foreignSnippetsProposal(state.parsed, context)

        is WMFileTypes.Opened.GboardDictionaryFile -> gboardDictionaryProposal(state.contents, repository, context)

        is WMFileTypes.Opened.Config -> configProposal(
            context = context,
            counts = repository.describeConfig(state.parsed),
            hasSecrets = repository.configContainsSecrets(state.parsed),
            onImported = onImported,
            source = RestoreSource { read ->
                read { state.text.byteInputStream() }
                null
            },
        ) { repository.importConfig(state.text) }

        is WMFileTypes.Opened.ConfigFile -> configProposal(
            context = context,
            counts = state.summary.counts,
            hasSecrets = state.summary.hasSecrets,
            onImported = onImported,
            source = RestoreSource { read ->
                read { context.contentResolver.requireInputStream(uri) }
                null
            },
        ) { repository.importConfig { context.contentResolver.requireInputStream(uri) } }

        WMFileTypes.Opened.EncryptedConfig -> ImportProposal(
            titleRes = R.string.import_encrypted_title,
            body = context.getString(R.string.import_encrypted_body),
            // Nothing can be said about what is inside until it opens, so the
            // usual "this file contains…" summary is not available here. The
            // ordinary confirmation appears afterwards, on the decrypted text.
            applyWithPassphrase = { entered ->
                var result: SettingsRepository.ConfigImportResult? = null
                val problem = encryptedBackupSource(context, uri, entered).read { open ->
                    result = runCancellable { repository.importConfig(open) }.getOrNull()
                }
                problem ?: restoredMessage(context, result, null, onImported)
            },
            choose = { entered -> encryptedBackupSource(context, uri, entered) },
        )

        is WMFileTypes.Opened.Settings -> ImportProposal(
            titleRes = R.string.import_settings_title,
            body = buildString {
                append(
                    context.resources.safeQuantityString(
                        R.plurals.import_settings_overwrite,
                        state.parsed.entries.size,
                        state.parsed.entries.size,
                    ),
                )
                if (state.parsed.containsSecrets) {
                    append("\n\n").append(context.getString(R.string.import_api_keys_note))
                }
                if (state.parsed.skipped > 0) {
                    append("\n\n")
                    append(
                        context.resources.safeQuantityString(
                            R.plurals.import_settings_skipped,
                            state.parsed.skipped,
                            state.parsed.skipped,
                        ),
                    )
                }
            },
            apply = {
                when (val result = repository.importSettings(state.text)) {
                    is SettingsRepository.ImportResult.Applied -> {
                        onImported()
                        context.resources.safeQuantityString(
                            R.plurals.import_settings_restored,
                            result.settings,
                            result.settings,
                        )
                    }
                    SettingsRepository.ImportResult.RolledBack ->
                        context.getString(R.string.import_settings_rolled_back)
                    SettingsRepository.ImportResult.NotABackup ->
                        context.getString(R.string.import_not_a_settings_backup)
                }
            },
            choose = { settingsFileSource(context, state.text) },
        )

        is WMFileTypes.Opened.Snippets -> ImportProposal(
            titlePluralRes = R.plurals.import_snippets_title,
            titleQuantity = state.snippets.snippets.size,
            body = context.getString(R.string.import_snippets_body),
            repairs = state.snippets.repairs.map { it.resolve(context) },
            apply = {
                val store = withContext(Dispatchers.IO) {
                    SnippetStore(File(context.filesDir, "snippets/snippets.json"))
                }
                // Ids in the file are ignored; the store assigns fresh ones, so
                // importing the same pack twice gives two independent sets
                // rather than silently overwriting the first. Whole snippets go
                // in, not a handful of named fields: rebuilding them here is
                // how a file's patterns, its ask-first flag and its folders get
                // dropped on the floor with nothing to say so.
                withContext(Dispatchers.IO) {
                    store.addAll(state.snippets.snippets, state.snippets.folders, images = state.snippets.images)
                    // The adds are in-memory only; save() is what writes the file.
                    store.save()
                }
                context.resources.safeQuantityString(
                    R.plurals.import_snippets_done,
                    state.snippets.snippets.size,
                    state.snippets.snippets.size,
                )
            },
        )

        is WMFileTypes.Opened.Vocabulary -> WMFileTypes.displayName(context, uri).let { name ->
            vocabProposal(
                context,
                VocabPacks.ReadResult.Read(state.pack, name, packFile = true, stated = setOf(state.pack.meta.langId)),
                ImportProposal(
                    titlePluralRes = R.plurals.import_vocab_title,
                    titleQuantity = state.pack.words.size,
                    body = context.safeString(R.string.import_vocab_body, state.pack.meta.name.ifBlank { name }),
                ),
            )
        }

        // Drawn by [StickerFileImport] before a proposal is asked for (see
        // [ImportFileDialog]); a sticker pack is a page to pick from, not one
        // question.
        WMFileTypes.Opened.Stickers, is WMFileTypes.Opened.WhatsAppStickers -> ImportProposal(
            titleRes = R.string.import_stickers_title,
            body = context.getString(R.string.import_stickers_body),
        )

        WMFileTypes.Opened.DynamicStickers -> ImportProposal(
            titleRes = R.string.import_dynstickers_title,
            body = context.getString(R.string.import_dynstickers_body),
            apply = {
                val store = com.wasimaster.wmkeyboard.core.stickers.dynamic.DynStickerStore.get(context)
                val name = WMFileTypes.displayName(context, uri).substringBeforeLast('.')
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.requireInputStream(uri).use {
                            store.importArchive(it, com.wasimaster.wmkeyboard.core.stickers.dynamic.PackSource.USER, name)
                        }
                    }.getOrDefault(com.wasimaster.wmkeyboard.core.stickers.dynamic.DynStickerStore.ImportResult.Failed)
                }
                dynImportMessage(context, result)
            },
        )

        WMFileTypes.Opened.ThemeBundle -> ImportProposal(
            titleRes = R.string.import_theme_bundle_title,
            body = context.getString(R.string.import_theme_bundle_body),
            apply = {
                val read = withContext(Dispatchers.IO) {
                    ThemeBundles.read(context, uri, "custom_${System.currentTimeMillis()}")
                }
                val themes = read.themes
                if (themes.isEmpty()) {
                    context.getString(R.string.theme_import_wrong_file_error)
                } else {
                    // One write for the whole zip, as the theme screen's import
                    // does; none of them is switched to.
                    repository.replaceCustomThemes(emptyList(), themes)
                    buildString {
                        append(context.resources.safeQuantityString(R.plurals.pick_import_summary, themes.size, themes.size))
                        appendLostPictures(context, read.lostPictures, R.plurals.theme_import_lost_pictures)
                    }
                }
            },
        )

        WMFileTypes.Opened.Icons -> ImportProposal(
            titleRes = R.string.import_icons_title,
            body = context.getString(R.string.import_icons_body),
            apply = {
                val store = IconPackStore.get(context)
                // The importer names a pack whose own file gives no name, and it
                // runs off the main thread, so the wording is resolved here.
                val fallbackName = context.getString(IconsR.string.core_icons_pack_imported_label)
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.requireInputStream(uri)
                            .use { IconPackFile.import(it, store, fallbackName) }
                    }.getOrDefault(IconImportResult.Failed)
                }
                if (result is IconImportResult.Imported) repository.setIconPack(result.pack.id)
                describeImport(context, result)
            },
        )

        WMFileTypes.Opened.Plugin -> pluginProposal(context, plugin ?: PluginPackage.UNREADABLE)

        WMFileTypes.Opened.SoundPack -> ImportProposal(
            titleRes = R.string.import_sound_pack_title,
            body = context.getString(R.string.import_sound_pack_body),
            apply = {
                val store = SoundPackStore.get(context)
                // Names a pack whose own manifest gives no name, resolved here
                // because the import runs off the main thread.
                val fallbackName = WMFileTypes.displayName(context, uri)
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.requireInputStream(uri)
                            .use { SoundPackFile.import(it, store, fallbackName) }
                    }.getOrElse { SoundPackImportResult.Failed }
                }
                // Selected on arrival, the way an imported icon pack is: a pack
                // that stays unselected makes no sound and reads as a failure.
                if (result is SoundPackImportResult.Imported) repository.setKeySoundPackId(result.pack.id)
                describeSoundPackImport(context, result)
            },
        )

        WMFileTypes.Opened.Text -> ImportProposal(
            // Its own title rather than the unrecognised one: the file *can* be
            // opened, and a heading saying it is not a WM Keyboard file read as
            // a dead end sitting above a button that is not one.
            titleRes = R.string.import_text_title,
            body = context.safeString(R.string.import_text_body, WMFileTypes.displayName(context, uri)),
            confirmLabelRes = R.string.import_open_editor_action,
            open = { FileEditorActivity.start(context, uri) },
        )

        WMFileTypes.Opened.ClinkProtected -> ImportProposal(
            titleRes = R.string.import_unrecognized_title,
            body = context.getString(R.string.import_clink_protected_body),
            apply = null,
        )

        WMFileTypes.Opened.Unrecognized -> ImportProposal(
            titleRes = R.string.import_unrecognized_title,
            body = context.getString(R.string.import_unrecognized_body),
            apply = null,
        )

        WMFileTypes.Opened.Unreadable -> ImportProposal(
            titleRes = R.string.import_unreadable_title,
            body = context.getString(R.string.import_unreadable_body),
            apply = null,
        )
    }
}

/**
 * The confirmation for an Espanso match file or a table of snippets.
 *
 * Worded as a conversion, like the FlorisBoard one below and unlike the app's
 * own snippet file: Espanso can say things this app has no equivalent for, and
 * the notes listing what did not survive are the reason the dialog exists.
 *
 * The snippets land in one folder named after the file, which is what gives an
 * imported pack a single off switch — the same rule the Text Expander screen's
 * own Espanso import follows.
 */
private fun foreignSnippetsProposal(
    parsed: SnippetPayload.Parsed,
    context: android.content.Context,
): ImportProposal {
    val table = parsed.source == SnippetPayload.Source.CSV
    val plain = parsed.source == SnippetPayload.Source.TEXT
    val folderName = parsed.suggestedName.trim()
    if (parsed.snippets.isEmpty()) {
        return ImportProposal(
            titleRes = R.string.import_espanso_title,
            body = context.getString(
                when {
                    plain -> R.string.import_text_none
                    table -> R.string.import_csv_none
                    else -> R.string.import_espanso_none
                },
            ),
            repairs = parsed.notes.map { it.resolve(context) },
            apply = null,
        )
    }
    return ImportProposal(
        titlePluralRes = R.plurals.import_snippets_title,
        titleQuantity = parsed.snippets.size,
        body = context.safeString(
            when {
                plain -> R.string.import_snippet_text_body
                table -> R.string.import_csv_body
                else -> R.string.import_espanso_body
            },
            folderName.ifEmpty {
                context.getString(if (table || plain) R.string.import_csv_folder_fallback else R.string.import_espanso_folder_fallback)
            },
        ),
        repairs = parsed.notes.map { it.resolve(context) },
        apply = {
            val store = withContext(Dispatchers.IO) {
                SnippetStore(File(context.filesDir, "snippets/snippets.json"))
            }
            withContext(Dispatchers.IO) {
                val target = folderName.takeIf { it.isNotEmpty() }?.let { store.addFolder(it).id } ?: 0L
                // Whole snippets, not a handful of named fields, and fresh ids
                // from the store: importing the same pack twice gives two
                // independent sets rather than silently overwriting the first.
                // An Espanso package's pictures come too (its image matches).
                store.addAll(parsed.snippets, parsed.folders, fallbackFolderId = target, images = parsed.images)
                // The adds are in-memory only; save() is what writes the file.
                store.save()
            }
            context.resources.safeQuantityString(
                R.plurals.import_snippets_done,
                parsed.snippets.size,
                parsed.snippets.size,
            )
        },
    )
}

/**
 * The confirmation for Gboard's personal dictionary export.
 *
 * Every part goes in on one press, because all of it is what the file is: the
 * words with no shortcut join the personal dictionary as words added by hand,
 * the shortcuts become snippets in a folder of their own, which gives the set
 * one off switch, and the Japanese words filed under a kana reading become a
 * Japanese word list, which the built-in engine and Mozc both offer as
 * conversion candidates, as Gboard does (#1254). Each part is counted in the
 * body, so a file that holds only one of them says so.
 */
private fun gboardDictionaryProposal(
    contents: GboardDictionary.Contents,
    repository: SettingsRepository,
    context: android.content.Context,
): ImportProposal {
    val words = contents.words
    val converted = GboardDictionary.toSnippets(contents)
    val snippets = converted.snippets
    val readings = contents.readings
    if (words.isEmpty() && snippets.isEmpty() && readings.isEmpty()) {
        return ImportProposal(
            titleRes = R.string.import_gboard_dictionary_title,
            body = context.getString(R.string.import_gboard_dictionary_empty),
        )
    }
    val res = context.resources
    return ImportProposal(
        titleRes = R.string.import_gboard_dictionary_title,
        body = buildString {
            if (words.isNotEmpty()) {
                append(res.safeQuantityString(R.plurals.import_gboard_dictionary_words, words.size, words.size))
            }
            if (snippets.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append(
                    res.safeQuantityString(
                        R.plurals.import_gboard_dictionary_shortcuts,
                        snippets.size,
                        snippets.size,
                        GboardDictionary.FOLDER_NAME,
                    ),
                )
            }
            if (readings.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append(res.safeQuantityString(R.plurals.import_gboard_dictionary_readings, readings.size, readings.size))
            }
        },
        repairs = converted.notes.map { it.resolve(context) },
        apply = {
            if (words.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    val lexicon = UserLexicon(File(context.filesDir, "learning/user_lexicon.json"))
                    // Added by hand there, so added by hand here, and a capital
                    // the user wrote is kept, as Android's own import does. A
                    // word Gboard filed under a locale we carry is filed under
                    // that language (#930); the rest belong to every language.
                    for ((word, locale) in contents.localizedWords) {
                        lexicon.addWord(word, caseEvidence = word != word.lowercase())
                        LanguageRegistry.byLocale(locale)?.let { lexicon.setLanguage(word, it.id) }
                    }
                    lexicon.save()
                }
                repository.bumpLexiconVersion()
            }
            if (snippets.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    val store = SnippetStore(File(context.filesDir, "snippets/snippets.json"))
                    val folder = store.addFolder(GboardDictionary.FOLDER_NAME).id
                    store.addAll(snippets, fallbackFolderId = folder)
                    store.save()
                }
            }
            // The readings join the Japanese word list this file made last
            // time, if there is one, so a second import adds only what is new.
            val readingsAdded = if (readings.isEmpty()) {
                0
            } else {
                withContext(Dispatchers.IO) {
                    val dir = CustomDictionaries.languageDir(context.filesDir, GboardDictionary.READINGS_LANGUAGE)
                    dir.mkdirs()
                    val list = File(dir, GboardDictionary.READINGS_LIST)
                    val existing = if (list.isFile) list.readLines() else emptyList()
                    val lines = GboardDictionary.readingList(contents, existing)
                    if (lines.isNotEmpty()) {
                        val head = if (existing.isEmpty()) "# Gboard personal dictionary: reading<TAB>word\n" else ""
                        val gap = if (existing.isNotEmpty() && list.length() > 0 && !list.readText().endsWith("\n")) "\n" else ""
                        list.appendText(head + gap + lines.joinToString("\n", postfix = "\n"))
                    }
                    lines.size
                }
            }
            buildString {
                if (words.isNotEmpty()) {
                    append(res.safeQuantityString(R.plurals.import_gboard_dictionary_words_done, words.size, words.size))
                }
                if (snippets.isNotEmpty()) {
                    if (isNotEmpty()) append("\n\n")
                    append(res.safeQuantityString(R.plurals.import_snippets_done, snippets.size, snippets.size))
                }
                if (readings.isNotEmpty()) {
                    if (isNotEmpty()) append("\n\n")
                    append(res.safeQuantityString(R.plurals.import_gboard_dictionary_readings_done, readingsAdded, readingsAdded))
                }
            }
        },
    )
}

/**
 * The confirmation for a FlorisBoard theme extension.
 *
 * Worded as a conversion throughout, and never as an ordinary theme import. The
 * user's file describes a keyboard this app is not, so the dialog leads with the
 * count of style rules that had somewhere to go and lists what did not, rather
 * than showing a theme name and implying the file came across whole.
 *
 * The themes are saved but not switched to. A native theme import activates
 * immediately because there is nothing to check; a converted one is exactly the
 * thing worth looking at before it becomes the keyboard, and the theme editor is
 * where the parts that could not be carried get finished.
 */
private fun florisProposal(
    result: FlexResult,
    repository: SettingsRepository,
    context: android.content.Context,
): ImportProposal = when (result) {
    is FlexResult.Converted -> ImportProposal(
        titleRes = R.string.import_floris_title,
        body = buildString {
            append(
                context.safeString(
                    R.string.import_floris_body,
                    result.mappedRuleCount,
                    result.ruleCount,
                ),
            )
            val credit = result.authors.joinToString().takeIf { it.isNotBlank() }
            if (credit != null || result.license.isNotBlank()) {
                append("\n\n")
                append(
                    context.safeString(
                        R.string.import_floris_credit,
                        credit ?: context.getString(R.string.import_floris_credit_unknown),
                        result.license.ifBlank { context.getString(R.string.import_floris_credit_unknown) },
                    ),
                )
            }
        },
        repairs = result.dropped.map { florisDroppedLine(it, result, context) },
        apply = {
            val dir = withContext(Dispatchers.IO) {
                File(context.filesDir, "theme_images").apply { mkdirs() }
            }
            val base = "custom_${System.currentTimeMillis()}"
            val stored = withContext(Dispatchers.IO) {
                result.themes.mapIndexed { index, converted ->
                    // One id per theme, and distinct: a day and night pair would
                    // otherwise write their images over each other, since the
                    // extracted file names are keyed on the id.
                    converted.stored(
                        if (index == 0) base else "${base}_v$index",
                        dir,
                        FontStore.get(context),
                    )
                }
            }
            // One entry, not N: an extension's themes are the looks of one
            // theme, named after the extension itself.
            val entry = groupAsFamily(stored, result.title)
            repository.upsertCustomTheme(entry)
            if (stored.size >= 2) {
                context.safeString(
                    R.string.import_floris_done_family,
                    themeFamilyName(context, entry),
                    stored.size,
                )
            } else {
                context.resources.safeQuantityString(
                    R.plurals.import_floris_done,
                    stored.size,
                    stored.size,
                )
            }
        },
    )

    FlexResult.NotAFlex, FlexResult.Unreadable -> ImportProposal(
        titleRes = R.string.import_unrecognized_title,
        body = context.getString(R.string.import_floris_unreadable_body),
        apply = null,
    )
}

/**
 * The confirmation for a FUTO Keyboard theme.
 *
 * Worded as a conversion, like the FlorisBoard one: what did not come across
 * is listed, and the theme is saved but not switched on.
 */
private fun futoThemeProposal(
    result: FutoThemeResult.Converted,
    repository: SettingsRepository,
    context: android.content.Context,
): ImportProposal = ImportProposal(
    titleRes = R.string.import_futo_theme_title,
    body = buildString {
        append(context.getString(R.string.import_futo_theme_body))
        if (result.author.isNotBlank()) {
            append("\n\n").append(context.safeString(R.string.import_futo_theme_credit, result.author))
        }
    },
    repairs = result.dropped.map { futoThemeDroppedLine(context, it) },
    apply = { saveFutoTheme(context, repository, result) },
)

/**
 * Stores a converted FUTO theme, its picture and its font, and says so. Shared
 * by the file dialog and the button on the themes screen.
 */
internal suspend fun saveFutoTheme(
    context: android.content.Context,
    repository: SettingsRepository,
    result: FutoThemeResult.Converted,
    id: String = "custom_${System.currentTimeMillis()}",
): String {
    val stored = withContext(Dispatchers.IO) {
        result.converted.stored(
            id,
            File(context.filesDir, "theme_images").apply { mkdirs() },
            FontStore.get(context),
        )
    }
    repository.upsertCustomTheme(stored)
    return buildString {
        append(context.safeString(R.string.import_futo_theme_done, stored.name))
        if (result.dropped.isNotEmpty()) {
            append("\n\n").append(context.getString(R.string.import_repairs_title))
            for (line in result.dropped) append("\n• ").append(futoThemeDroppedLine(context, line))
        }
    }
}

/** One line of the "what the app changed" list of a FUTO theme import. */
internal fun futoThemeDroppedLine(context: android.content.Context, dropped: FutoThemeUnsupported): String =
    context.getString(
        when (dropped) {
            FutoThemeUnsupported.KEY_PICTURES -> R.string.import_futo_theme_dropped_pictures
            FutoThemeUnsupported.WALLPAPER_COLOURS -> R.string.import_futo_theme_dropped_wallpaper
            FutoThemeUnsupported.WALLPAPER_STAND_IN -> R.string.import_futo_theme_dropped_wallpaper_stand_in
            FutoThemeUnsupported.SHADER -> R.string.import_futo_theme_dropped_shader
            FutoThemeUnsupported.KEY_POSITIONS -> R.string.import_futo_theme_dropped_positions
            FutoThemeUnsupported.KEY_STATES -> R.string.import_futo_theme_dropped_states
        },
    )

/**
 * The confirmation for a Gboard theme ZIP or an Rboard pack.
 *
 * Worded as a conversion, like the FlorisBoard one: the rule count leads, the
 * named losses follow, and nothing is switched on. A pack has no list to pick
 * from here — this dialog is one question — so it imports every theme in it,
 * each as its own entry, and says so before the button is pressed.
 */
private fun gboardProposal(
    result: GboardResult,
    repository: SettingsRepository,
    context: android.content.Context,
): ImportProposal {
    if (result !is GboardResult.Converted) {
        return ImportProposal(
            titleRes = R.string.import_unrecognized_title,
            body = gboardFailureMessage(context, result),
            apply = null,
        )
    }
    val single = result.themes.singleOrNull()?.takeIf { !result.isPack }
    if (single != null) {
        return ImportProposal(
            titleRes = R.string.import_gboard_title,
            body = gboardThemeBody(context, single, author = ""),
            repairs = single.dropped.map { gboardDroppedLine(context, it) },
            apply = {
                saveGboardTheme(context, repository, single)
                gboardSavedMessage(context, single)
            },
        )
    }
    val count = result.themes.size
    return ImportProposal(
        titleRes = R.string.import_name_title,
        titleArg = result.packName.ifBlank { context.getString(R.string.import_gboard_pack_fallback_title) },
        body = buildString {
            append(context.resources.safeQuantityString(R.plurals.import_gboard_pack_file_body, count, count))
            if (result.skipped > 0) {
                append("\n\n")
                append(
                    context.resources.safeQuantityString(
                        R.plurals.import_gboard_pack_skipped,
                        result.skipped,
                        result.skipped,
                    ),
                )
            }
            if (result.packAuthor.isNotBlank()) {
                append("\n\n").append(context.safeString(R.string.import_gboard_credit, result.packAuthor))
            }
        },
        repairs = result.themes.flatMap { it.dropped }.distinct().map { gboardDroppedLine(context, it) },
        apply = { saveGboardPack(context, repository, result.themes) },
    )
}

/**
 * A converted theme as one this app can store: image bytes base64'd into the
 * fields the theme format carries them in, then written out to app-private
 * storage by the same call a native theme import uses.
 *
 * The base64 hop looks redundant next to writing the bytes straight to disk, and
 * is not: `withExtractedImages` owns the file naming and the rule that a theme
 * may only ever point inside our own storage. Going around it would mean a
 * second place that decides where a theme's images live.
 */
internal fun ConvertedTheme.stored(
    id: String,
    dir: File,
    fontStore: FontStore? = null,
): ThemeSpec {
    fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    val spec = theme.copy(
        id = id,
        backgroundImageBase64 = images[FlexTheme.IMAGE_BACKGROUND]?.let(::encode),
        // Only a Gboard theme carries a separate landscape photo.
        backgroundImageLandscapeBase64 = images[GboardTheme.IMAGE_BACKGROUND_LANDSCAPE]?.let(::encode),
        assets = images.filterKeys { it != FlexTheme.IMAGE_BACKGROUND && it != GboardTheme.IMAGE_BACKGROUND_LANDSCAPE }
            .mapValues { (_, bytes) -> encode(bytes) },
    ).withExtractedImages(dir)
    val installed = fontStore?.let { installConvertedFont(font, it) } ?: return spec
    return spec.copy(fontId = installed)
}

/**
 * Installs a typeface a `.flex` carried, and gives back the id a theme names it
 * by, or null when there was none or it would not load.
 *
 * A font cannot ride inside a [ThemeSpec] the way an image can: here a font is
 * an add-on in its own right, listed on the fonts screen and shared between
 * themes, and [ThemeSpec.fontId] is only a reference to one. So it is installed
 * through the same call the fonts screen uses, which is also what checks that
 * Android can actually load the file.
 *
 * A failure is deliberately quiet. The theme still converted, and every other
 * thing about it is worth having; a dialog about a typeface would be the only
 * thing standing between the user and a theme they asked for.
 */
private fun installConvertedFont(font: ConvertedFont?, store: FontStore): String? {
    if (font == null) return null
    val result = runCatching {
        font.bytes.inputStream().use { input ->
            FontFile.import(input = input, store = store, name = font.name, reuseSame = true)
        }
    }.getOrNull()
    return (result as? FontImportResult.Imported)?.font?.id?.let(FontStore::fontIdFor)
}

@StringRes
/**
 * One line of the "what will change" list.
 *
 * All but one are a fixed sentence. The unknown-element line names the parts
 * instead: "some parts of the file" was true of every theme and told the user
 * nothing, and the file's own words for them are what they can match against
 * the stylesheet they are looking at.
 */
private fun florisDroppedLine(
    dropped: FlexUnsupported,
    result: FlexResult.Converted,
    context: android.content.Context,
): String {
    // This phone may have no wallpaper palette at all, in which case those
    // colours came from stock Material and saying "your wallpaper" is false.
    if (dropped == FlexUnsupported.DYNAMIC_COLOR && !result.wallpaperColours) {
        return context.getString(R.string.import_floris_dropped_dynamic_baseline)
    }
    if (dropped != FlexUnsupported.UNKNOWN_ELEMENT || result.unknownElements.isEmpty()) {
        return context.getString(florisDroppedRes(dropped))
    }
    val named = result.unknownElements.take(MAX_NAMED_ELEMENTS).joinToString(", ")
    val rest = result.unknownElements.size - MAX_NAMED_ELEMENTS
    return if (rest > 0) {
        context.resources.safeQuantityString(
            R.plurals.import_floris_dropped_unknown_named_more,
            rest,
            named,
            rest,
        )
    } else {
        context.safeString(R.string.import_floris_dropped_unknown_named, named)
    }
}

/** Enough to recognise the file, short enough to stay one line of prose. */
private const val MAX_NAMED_ELEMENTS = 4

/**
 * One line of the "what will change" list, for a HeliBoard theme.
 *
 * The contrast line is the FlorisBoard one word for word, because it is the
 * same thing happening — the same guard, in the same place, for the same
 * reason.
 */
internal fun heliDroppedLine(context: android.content.Context, dropped: HeliUnsupported): String =
    context.getString(
        when (dropped) {
            HeliUnsupported.DERIVED_COLOURS -> R.string.import_heli_dropped_derived
            HeliUnsupported.UNUSED_COLOURS -> R.string.import_heli_dropped_unused
            HeliUnsupported.LOW_CONTRAST_FALLBACK -> R.string.import_floris_dropped_contrast
        },
    )

/** One line of the "what the app changed" list of a Clink theme import. */
internal fun clinkDroppedLine(context: android.content.Context, dropped: ClinkUnsupported): String =
    context.getString(dropped.messageRes)

/** One line of the "what the app changed" list of a Kinetica theme import. */
internal fun kineticaDroppedLine(context: android.content.Context, dropped: KineticaUnsupported): String =
    context.getString(
        when (dropped) {
            KineticaUnsupported.RAINBOW_TRAIL -> R.string.import_kinetica_dropped_rainbow
            KineticaUnsupported.LIT_KEYS -> R.string.import_kinetica_dropped_lit_keys
        },
    )

/** One line of the "what the app changed" list of a Multiling O theme import. */
internal fun multilingDroppedLine(context: android.content.Context, dropped: MultilingUnsupported): String =
    context.getString(
        when (dropped) {
            MultilingUnsupported.TEXT_SHADOWS -> R.string.import_multiling_dropped_text_shadows
            MultilingUnsupported.WALLPAPER -> R.string.import_multiling_dropped_wallpaper
            MultilingUnsupported.UNUSED_COLOURS -> R.string.import_multiling_dropped_unused
        },
    )

private fun florisDroppedRes(dropped: FlexUnsupported): Int = when (dropped) {
    FlexUnsupported.SHADOW_COLOR -> R.string.import_floris_dropped_shadow_color
    FlexUnsupported.PER_CORNER_RADIUS -> R.string.import_floris_dropped_corners
    FlexUnsupported.PER_ELEMENT_SPACING -> R.string.import_floris_dropped_spacing
    FlexUnsupported.FONT -> R.string.import_floris_dropped_font
    FlexUnsupported.DYNAMIC_COLOR -> R.string.import_floris_dropped_dynamic_follows
    FlexUnsupported.UNKNOWN_ELEMENT -> R.string.import_floris_dropped_unknown
    FlexUnsupported.LOW_CONTRAST_FALLBACK -> R.string.import_floris_dropped_contrast
}

/** The selection actions a plugin adds, as a paragraph for its install disclosure; empty for none. */
internal fun pluginActionsLine(context: android.content.Context, names: List<String>): String =
    if (names.isEmpty()) {
        ""
    } else {
        names.joinToString(
            prefix = "\n\n" + context.getString(R.string.plugins_install_actions_intro) + "\n",
            separator = "\n",
        ) { "• $it" }
    }

/**
 * The confirmation for installing a plugin from a file.
 *
 * Says what the plugin claims to be and what it would be allowed to do *before*
 * offering to install it, because this is the one import where the payload is
 * somebody else's code rather than somebody else's data. [plugin] has been
 * read and checked already, and Install installs that same copy. No script in
 * it runs until the user opens the plugin.
 */
private fun pluginProposal(context: android.content.Context, plugin: PluginPackage): ImportProposal {
    val read = plugin.manifest

    if (!PluginStore.get(context).subsystemEnabled()) {
        return ImportProposal(
            titleRes = R.string.import_plugin_off_title,
            body = context.getString(R.string.import_plugin_off_body),
            apply = null,
        )
    }

    val manifest = (read as? PluginManifestResult.Ok)
        ?: return ImportProposal(
            titleRes = R.string.import_plugin_rejected_title,
            body = (read as? PluginManifestResult.Rejected)?.reasonText?.resolve(context)
                ?: context.getString(R.string.import_not_a_plugin),
            apply = null,
        )

    val capabilities = (if (manifest.permissions.isEmpty()) {
        context.getString(R.string.import_plugin_no_permissions)
    } else {
        manifest.permissions.joinToString(
            prefix = context.getString(R.string.import_plugin_permissions_intro) + "\n",
            separator = "\n",
        ) { "• " + context.getString(it.labelRes) }
    }) + pluginActionsLine(context, manifest.manifest.actions.map { it.name })

    return ImportProposal(
        titleRes = R.string.import_plugin_install_title,
        titleArg = manifest.manifest.name,
        body = buildString {
            append(
                manifest.manifest.description.ifBlank {
                    context.getString(R.string.import_plugin_default_description)
                },
            )
            append("\n\n")
            append(
                if (manifest.manifest.author.isNotBlank()) {
                    context.safeString(
                        R.string.import_plugin_version_by_author,
                        manifest.manifest.pluginVersion,
                        manifest.manifest.author,
                    )
                } else {
                    context.safeString(
                        R.string.import_plugin_version,
                        manifest.manifest.pluginVersion,
                    )
                },
            )
            append("\n\n").append(capabilities)
            append("\n\n").append(context.getString(R.string.import_plugin_sandbox_note))
        },
        apply = {
            val store = PluginStore.get(context)
            val result = withContext(Dispatchers.IO) {
                runCatching { PluginFile.install(plugin, store) }.getOrDefault(PluginImportResult.Failed)
            }
            if (result is PluginImportResult.Imported && !result.replaced && result.plugin.panel && result.plugin.tool.tile) {
                SettingsRepository(context).offerPluginTool(result.plugin.id)
            }
            when (result) {
                is PluginImportResult.Imported ->
                    if (result.replaced) {
                        context.safeString(R.string.import_plugin_updated, result.plugin.name)
                    } else {
                        context.safeString(R.string.import_plugin_installed, result.plugin.name)
                    }

                is PluginImportResult.Rejected -> result.reasonText.resolve(context)
                PluginImportResult.NotAPlugin -> context.getString(R.string.import_not_a_plugin)
                PluginImportResult.TooManyPlugins ->
                    context.resources.safeQuantityString(
                        R.plurals.import_plugin_too_many,
                        PluginStore.MAX_PLUGINS,
                        PluginStore.MAX_PLUGINS,
                    )

                PluginImportResult.Failed -> context.getString(R.string.import_plugin_failed)
            }
        },
    )
}

/**
 * The confirmation for one of our own bundles: what it holds, then [restore].
 * The same dialog whether the bundle was read into memory or is restored from
 * its file a section at a time (#1080). A null from [restore] is a file that
 * stopped reading between the summary and the restore.
 */
private fun configProposal(
    context: android.content.Context,
    counts: Map<ConfigBackup.Section, Int>,
    hasSecrets: Boolean,
    onImported: () -> Unit,
    source: RestoreSource,
    restore: suspend () -> SettingsRepository.ConfigImportResult,
): ImportProposal = ImportProposal(
    titleRes = R.string.import_backup_title,
    body = buildString {
        append(context.getString(R.string.import_backup_contains))
        append("\n")
        for ((section, count) in counts) {
            append("\n")
            append(
                context.safeString(
                    R.string.import_backup_section_line,
                    sectionLabel(context, section),
                    sectionSummary(context, section, count),
                ),
            )
        }
        append("\n\n").append(context.getString(R.string.import_backup_merge_note))
        if (hasSecrets) {
            append("\n\n").append(context.getString(R.string.import_api_keys_note))
        }
    },
    apply = { restoredMessage(context, runCancellable { restore() }.getOrNull(), null, onImported) },
    choose = { source },
)

/**
 * What a restore of one of our bundles did, for the dialog's last page.
 * [choice] is what was picked of it, or null for a restore of everything.
 */
private fun restoredMessage(
    context: android.content.Context,
    result: SettingsRepository.ConfigImportResult?,
    choice: SelectiveRestore.Choice?,
    onImported: () -> Unit,
): String = when (result) {
    is SettingsRepository.ConfigImportResult.Applied -> buildString {
        if (result.restored.isNotEmpty() && !result.settingsFailed) onImported()
        if (result.restored.isEmpty()) {
            append(context.getString(R.string.import_backup_nothing))
        } else {
            append(context.safeString(R.string.import_backup_restored, restoredNames(context, result.restored, choice)))
        }
        if (result.settingsFailed) {
            append("\n\n")
            append(context.getString(R.string.import_backup_settings_failed))
        }
    }
    SettingsRepository.ConfigImportResult.NotABackup -> context.getString(R.string.import_not_a_backup)
    null -> context.getString(R.string.import_file_unreadable)
}

private const val DECRYPTED_PREFIX = "restore-decrypted"

/**
 * A passphrase-protected bundle, opened with [passphrase] each time it is read.
 *
 * Into a file in the cache a piece at a time, every tag checked, and read from
 * there a section at a time: the bundle is never held whole (#1080). Nothing is
 * read from a file that failed a tag anywhere.
 */
private fun encryptedBackupSource(
    context: android.content.Context,
    uri: Uri,
    passphrase: String,
): RestoreSource = RestoreSource { read ->
    // Its own name each time: a list closed while it was still being decrypted
    // deletes its file late, and must not take the next one's. What a killed
    // process left goes first.
    val plain = withContext(Dispatchers.IO) {
        context.cacheDir.listFiles { file -> file.name.startsWith(DECRYPTED_PREFIX) }?.forEach { it.delete() }
        File(context.cacheDir, "$DECRYPTED_PREFIX-${java.util.UUID.randomUUID()}.wmconfig.json")
    }
    try {
        val decrypted = withContext(Dispatchers.IO) {
            runCancellable {
                context.contentResolver.requireInputStream(uri).use { input ->
                    plain.outputStream().buffered().use { out ->
                        BackupCrypto.decryptTo(input, passphrase.toCharArray(), out)
                    }
                }
            }.getOrElse { BackupCrypto.DecryptResult.BadPassphraseOrCorrupt }
        }
        // The tag cannot tell a wrong passphrase from a damaged file, and
        // pretending otherwise would be a lie in one of the two cases. Say both.
        if (decrypted == BackupCrypto.DecryptResult.UnsupportedVersion) {
            // Not the passphrase: a later build wrote this file in a way this
            // one cannot read yet.
            context.getString(R.string.import_encrypted_newer)
        } else if (decrypted != null) {
            context.getString(R.string.import_encrypted_failed)
        } else {
            read { plain.inputStream() }
            null
        }
    } finally {
        // Plaintext of a backup the user protected: never left behind.
        withContext(NonCancellable + Dispatchers.IO) { plain.delete() }
    }
}

/**
 * What the Files tool's preview shows for a file this app imports: the
 * dialog's own heading, wording, notes and picture of the contents, read the
 * way opening the file from a file manager reads it. Null for anything the
 * dialog would only open in the editor, turn down, or (a recording) offer as
 * a key sound. Blocking; the keyboard calls it off the main thread.
 */
internal fun describeForKeyboard(
    context: android.content.Context,
    uri: Uri,
    name: String,
): com.wasimaster.wmkeyboard.ime.files.ImportableFiles.Found? {
    val state = WMFileTypes.identify(context, uri, name)
    when (state) {
        WMFileTypes.Opened.Text,
        WMFileTypes.Opened.Unrecognized,
        WMFileTypes.Opened.Unreadable,
        WMFileTypes.Opened.KeySound,
        WMFileTypes.Opened.ClinkProtected,
        -> return null
        else -> Unit
    }
    // Another keyboard's backup is a list to tick in a dialog of its own, so
    // its placeholder proposal says nothing: the keyboard and what is in it.
    if (state is WMFileTypes.Opened.ForeignBackupFile) {
        val backup = state.backup
        val parts = listOf(
            R.string.foreign_backup_section_layouts to backup.layouts.size,
            R.string.foreign_backup_section_themes to backup.themes.size,
            R.string.foreign_backup_section_languages to backup.languages.size,
            R.string.foreign_backup_section_words to backup.dictionaries.size + backup.personalWords.size,
            R.string.foreign_backup_section_settings to backup.settings.size,
        ).filter { it.second > 0 }.map { (res, n) -> "${context.getString(res)}: $n" }
        return com.wasimaster.wmkeyboard.ime.files.ImportableFiles.Found(
            title = context.safeString(R.string.foreign_backup_title, keyboardName(context, backup.keyboard)),
            body = context.getString(R.string.foreign_backup_intro),
            notes = parts,
            visual = null,
        )
    }
    // Only the wording is used: the work in it runs in the import dialog,
    // which reads the file again when Import opens it.
    // Called off the main thread, so a plugin can be checked right here.
    val plugin = if (state == WMFileTypes.Opened.Plugin) {
        PluginCheck.readNow { context.contentResolver.requireInputStream(uri) }
    } else {
        null
    }
    val proposal = proposalFor(state, SettingsRepository(context.applicationContext), context, uri, plugin) {}
    // Sticker packs and the download screens' files open dialogs of their
    // own, so their proposals carry no work; any other proposal without
    // work is a file that would only be turned down.
    val ownDialog = state == WMFileTypes.Opened.Stickers || state is WMFileTypes.Opened.WhatsAppStickers ||
        state is WMFileTypes.Opened.OfflineFiles
    if (!proposal.actionable && !ownDialog) return null
    val title = when {
        proposal.titlePluralRes != 0 ->
            context.resources.safeQuantityString(proposal.titlePluralRes, proposal.titleQuantity, proposal.titleQuantity)
        proposal.titleArg != null -> context.safeString(proposal.titleRes, proposal.titleArg)
        else -> context.getString(proposal.titleRes)
    }
    return com.wasimaster.wmkeyboard.ime.files.ImportableFiles.Found(
        title = title,
        body = proposal.body,
        notes = proposal.repairs,
        visual = { ImportFilePreview(state, uri) },
    )
}

