package com.wasimaster.wmkeyboard.core.settings

import androidx.annotation.StringRes
import com.wasimaster.wmkeyboard.settings.R

/**
 * What arms data saving by itself, on top of the manual switch.
 *
 * The default is [OFF], like [PowerSavingTrigger.OFF]: data saving holds
 * features back, and a keyboard that stops working on its own reads as broken.
 * Android also reports plenty of Wi-Fi and every VPN as metered (#142), so a
 * metered default fired for people who never were on mobile data. Those who
 * pay by the megabyte pick a trigger here.
 */
enum class DataSaverTrigger(@StringRes val labelRes: Int) {
    /** Nothing but the manual switch. */
    OFF(R.string.core_settings_data_saver_trigger_off_label),

    /** The active network is metered — mobile data, or a metered hotspot. */
    METERED(R.string.core_settings_data_saver_trigger_metered_label),

    /** Metered *and* roaming: the strictest of the automatic triggers. */
    ROAMING(R.string.core_settings_data_saver_trigger_roaming_label),

    /** Android's own Data Saver is on. */
    SYSTEM_SAVER(R.string.core_settings_data_saver_trigger_system_label),

    /** Any of the three above. */
    EITHER(R.string.core_settings_data_saver_trigger_either_label),
}

/**
 * What one feature may do while data saving is in force.
 *
 * Three states rather than a switch because the honest answer differs by
 * feature and by person: a GIF grid is worth its megabytes to someone on an
 * unlimited plan, worth asking about on a countable one, and never worth it
 * while roaming. [ASK] is what makes the middle case expressible — the feature
 * still works, it just stops happening without the user saying so.
 */
enum class MeteredPolicy(@StringRes val labelRes: Int) {
    /** Data saving does not touch this feature. */
    ALLOW(R.string.core_settings_metered_policy_allow_label),

    /**
     * Hold the fetch and offer it: the panel says why it is empty and carries a
     * one-tap "use mobile data", which grants the feature for the rest of the
     * session (see `DataSaverStatus.grants`).
     */
    ASK(R.string.core_settings_metered_policy_ask_label),

    /** The feature is off for as long as data saving is in force. */
    BLOCK(R.string.core_settings_metered_policy_block_label),
}

/**
 * Whether this policy stops a fetch that nobody is watching.
 *
 * Background work has no one to ask — there is no panel on screen and a
 * notification for a link preview would be worse than the preview — so [ASK]
 * collapses to [BLOCK] there. The settings screen offers those rows only two
 * choices; this makes an [ASK] that arrives from an imported backup behave.
 */
val MeteredPolicy.stopsBackgroundWork: Boolean
    get() = this != MeteredPolicy.ALLOW

/** The choices a row is offered: everything, or the two that mean something. */
val backgroundPolicies: List<MeteredPolicy> =
    listOf(MeteredPolicy.ALLOW, MeteredPolicy.BLOCK)

/**
 * What the device's network situation is right now, as the keyboard sees it.
 *
 * A plain value for the same reason as [DevicePowerState]: the decision
 * ([DataSaverSettings.appliesTo]) stays a pure function of settings and state,
 * testable without a `Context` or a `ConnectivityManager`.
 * `core.net.NetworkWatcher` is what fills it in on device.
 *
 * [online] defaults true and [metered] defaults false so that a state built
 * before the first callback — unit tests, the first frame — never restricts
 * anything: an unknown network must not read as an expensive one.
 */
data class DeviceNetworkState(
    val online: Boolean = true,
    val metered: Boolean = false,
    val roaming: Boolean = false,
    val systemDataSaver: Boolean = false,
)

/**
 * Data saving: stop the keyboard spending a mobile allowance on things the
 * user did not ask for, and ask before it spends one on things they did.
 *
 * Grouped into its own class rather than sitting flat on [KeyboardSettings]
 * because that class's primary constructor is at the JVM's 255-argument
 * ceiling (see [ToolbarBehavior]). Each field still persists under its own
 * DataStore key via the matching setter.
 *
 * The split between the first block and the second is the whole design: the
 * background fetches are things the keyboard does on its own, so they are off
 * by default and get no [MeteredPolicy.ASK] (nobody is there to answer). The
 * rest are things the user opened a panel or pressed a button to start, and
 * they are allowed by default — the same rule as Android's own Data Saver,
 * which restricts background data and lets the foreground through. The two
 * exceptions ask: a download, which can run to hundreds of megabytes, and an
 * animated emoji, whose preview plays before anything was sent. A GIF grid
 * that comes up empty, or a search that needs a second tap, read as bugs on a
 * mode most people turn on once and forget.
 */
data class DataSaverSettings(
    /**
     * Turned on by hand, from settings. Persisted, so it holds on any network
     * until the user turns it off — the way to say "I am on a hotspot the
     * system thinks is free".
     */
    val manual: Boolean = false,
    /** What switches it on by itself. */
    val trigger: DataSaverTrigger = DataSaverTrigger.OFF,

    /**
     * Link previews: the page title and thumbnail fetched for a copied URL and
     * for a scanned QR code. One request per copy, none of it asked for.
     */
    val linkPreviews: MeteredPolicy = MeteredPolicy.BLOCK,
    /** The dictionary and Wikipedia look-up that runs when a word is selected. */
    val dictionaryLookup: MeteredPolicy = MeteredPolicy.BLOCK,
    /**
     * Refilling the rotating photo-background pool. Full-screen photos are the
     * largest automatic download the keyboard makes.
     */
    val photoBackgrounds: MeteredPolicy = MeteredPolicy.BLOCK,
    /** The forecast behind the weather chip, refreshed as you type about rain. */
    val weatherChip: MeteredPolicy = MeteredPolicy.BLOCK,
    /**
     * The Wiktionary recording behind the vocabulary card's speaker button.
     * Allowed by default: one tap, a 30 KB clip. Blocking it falls back to the
     * platform synthesiser, which is the cheap answer for anyone who sets it.
     */
    val vocabAudio: MeteredPolicy = MeteredPolicy.ALLOW,
    /**
     * Exchange-rate tables for the currency chip and converter. Allowed by
     * default: a few hundred bytes, cached for hours, and a converter showing
     * last week's rate is worse than the fetch.
     */
    val currencyRates: MeteredPolicy = MeteredPolicy.ALLOW,
    /** Re-reading addon repository indexes to find updates. */
    val addonRefresh: MeteredPolicy = MeteredPolicy.BLOCK,

    /** GIF and sticker search, including the trending grid a panel opens on. */
    val mediaSearch: MeteredPolicy = MeteredPolicy.ALLOW,
    /** Web and image search results, and the thumbnails an image grid loads. */
    val webSearch: MeteredPolicy = MeteredPolicy.ALLOW,
    /** Fetching the animated version of a held emoji to send as a GIF. */
    val animatedEmoji: MeteredPolicy = MeteredPolicy.ASK,
    /**
     * Downloads: language data, dictionaries, emoji keyword packs, addons and
     * the on-device speech and language models. The largest of these run to
     * hundreds of megabytes, which is why the default asks rather than blocks —
     * a download refused with no word said looks broken.
     */
    val downloads: MeteredPolicy = MeteredPolicy.ASK,
    /**
     * Cloud AI: chat, the AI actions, and translation through a paid API.
     * Small payloads, so this is about the bill and about roaming rather than
     * about bytes — and the roaming trigger is the place to say so.
     */
    val cloudAi: MeteredPolicy = MeteredPolicy.ALLOW,
    /**
     * Dictation sent to a transcription server (#286): about 32 KB per second
     * of speech, up to a megabyte a clip. Allowed by default like [cloudAi] —
     * the user picked the server engine on purpose, and a mic that silently
     * stops working on mobile data reads as broken.
     */
    val cloudVoice: MeteredPolicy = MeteredPolicy.ALLOW,
    /**
     * A file the Send files tool uploads to a Send instance or fetches from a
     * link (#729): whole files, so the one feature here that can move gigabytes
     * on a metered connection. Asked, like [downloads].
     */
    val fileSend: MeteredPolicy = MeteredPolicy.ASK,
    /**
     * Grammar checks sent to a LanguageTool server: the field's text, a few
     * kilobytes, again after each pause in typing. Allowed by default like
     * [cloudAi], since the user switched LanguageTool on themself. Offered
     * two answers, like the background rows: a check runs on every pause, so
     * there is no one moment to ask at. Held, the grammar tool uses Harper
     * where it can and says so where it cannot.
     */
    val cloudGrammar: MeteredPolicy = MeteredPolicy.ALLOW,

    /**
     * A clip from the microphone sent to a song recognition service: a few
     * hundred kilobytes as Opus, a third of a megabyte as WAV, once per tap
     * on Listen. Asked, like [cloudVoice]: the tap is the moment to ask at.
     */
    val cloudMusic: MeteredPolicy = MeteredPolicy.ASK,

    /**
     * A run of the speed test, which moves more data than anything else the
     * keyboard does (a hundred megabytes or more on a fast line). Asks by
     * default: the panel says how much a run is likely to cost before it goes.
     */
    val speedTest: MeteredPolicy = MeteredPolicy.ASK,

    /**
     * Pages in the Browser tool (#1783): a few megabytes each, and far more
     * with a video in one. Asks by default, once for as long as the grant
     * lasts and not for each page.
     */
    val browser: MeteredPolicy = MeteredPolicy.ASK,

    /**
     * With no connection, or with the server not answering, dictation, the AI
     * actions and the Translate tool use the on-device model instead of the
     * server they are set to (#452), where one is downloaded. Not a data-saving
     * policy but the other half of the same question, what the keyboard does
     * about the network, so it lives here. Off by default: it changes which
     * engine answers, and the user picked the server on purpose.
     */
    val offlineFallback: Boolean = false,
) {
    /** Whether data saving should be in force given the device's [state]. */
    fun appliesTo(state: DeviceNetworkState): Boolean {
        if (manual) return true
        return when (trigger) {
            DataSaverTrigger.OFF -> false
            DataSaverTrigger.METERED -> state.metered
            DataSaverTrigger.ROAMING -> state.roaming
            DataSaverTrigger.SYSTEM_SAVER -> state.systemDataSaver
            DataSaverTrigger.EITHER ->
                state.metered || state.roaming || state.systemDataSaver
        }
    }

    /** Whether anything is actually held back — a saver that restricts nothing is inert. */
    val restrictsAnything: Boolean
        get() = listOf(
            linkPreviews, dictionaryLookup, photoBackgrounds, weatherChip,
            currencyRates, addonRefresh, mediaSearch, webSearch, animatedEmoji,
            downloads, cloudAi, cloudVoice, fileSend, cloudGrammar, cloudMusic,
            vocabAudio, speedTest, browser,
        ).any { it != MeteredPolicy.ALLOW }
}

/**
 * The features whose gate cannot be expressed as a settings field, because
 * they are moments rather than states: a search the user just ran, a download
 * they just started, a request about to go out.
 *
 * The [DataSaverSettings] fields that *are* settings-shaped — link previews,
 * the dictionary look-up, the photo pool, the weather chip — never appear here;
 * they are switched off in [onMeteredNetwork] instead, so their call sites stay
 * ignorant of data saving entirely.
 */
enum class MeteredFeature {
    MEDIA_SEARCH,
    WEB_SEARCH,
    ANIMATED_EMOJI,
    DOWNLOADS,
    CLOUD_AI,
    CURRENCY_RATES,
    ADDON_REFRESH,

    /** The online look-up that fills in a word added to a vocabulary list. */
    DICTIONARY_LOOKUP,

    /** The vocabulary card's Wiktionary recording. */
    VOCAB_AUDIO,

    /** A dictation clip uploaded to the user's transcription server. */
    CLOUD_VOICE,

    /** A file going up to a Send instance or coming down from a link (#729). */
    FILE_SEND,

    /** The field's text sent to a LanguageTool server for a grammar check. */
    CLOUD_GRAMMAR,

    /** A clip from the microphone sent to a song recognition service. */
    CLOUD_MUSIC,
    /** A run of the speed test: tens to hundreds of megabytes, on purpose. */
    SPEED_TEST,

    /** Pages in the Browser tool (#1783). */
    BROWSER,
}

/** What may happen to one [MeteredFeature] right now. */
enum class MeteredDecision {
    /** Go ahead: data saving is off, the policy allows it, or it was granted. */
    ALLOWED,

    /** Hold, and offer it: the caller shows the notice with its "use data" action. */
    ASK,

    /** Do not go, and do not offer: the user has already answered for this one. */
    BLOCKED,
}

/**
 * Data saving as the running keyboard sees it: the decision, the settings it
 * came from, and what the user has already said yes to.
 *
 * [grants] is deliberately session state, never persisted, and dropped
 * whenever the network changes underneath it. A yes given on the train home is
 * an answer about that connection; carrying it into next month's roaming would
 * be answering a question the user was never asked.
 */
data class DataSaverStatus(
    val active: Boolean = false,
    val settings: DataSaverSettings = DataSaverSettings(),
    val grants: Set<MeteredFeature> = emptySet(),
) {
    fun policyFor(feature: MeteredFeature): MeteredPolicy = when (feature) {
        MeteredFeature.MEDIA_SEARCH -> settings.mediaSearch
        MeteredFeature.WEB_SEARCH -> settings.webSearch
        MeteredFeature.ANIMATED_EMOJI -> settings.animatedEmoji
        MeteredFeature.DOWNLOADS -> settings.downloads
        MeteredFeature.CLOUD_AI -> settings.cloudAi
        MeteredFeature.CURRENCY_RATES -> settings.currencyRates
        MeteredFeature.ADDON_REFRESH -> settings.addonRefresh
        MeteredFeature.DICTIONARY_LOOKUP -> settings.dictionaryLookup
        MeteredFeature.VOCAB_AUDIO -> settings.vocabAudio
        MeteredFeature.CLOUD_VOICE -> settings.cloudVoice
        MeteredFeature.FILE_SEND -> settings.fileSend
        MeteredFeature.CLOUD_GRAMMAR -> settings.cloudGrammar
        MeteredFeature.CLOUD_MUSIC -> settings.cloudMusic
        MeteredFeature.SPEED_TEST -> settings.speedTest
        MeteredFeature.BROWSER -> settings.browser
    }

    fun decide(feature: MeteredFeature): MeteredDecision = when {
        !active -> MeteredDecision.ALLOWED
        feature in grants -> MeteredDecision.ALLOWED
        else -> when (policyFor(feature)) {
            MeteredPolicy.ALLOW -> MeteredDecision.ALLOWED
            MeteredPolicy.ASK -> MeteredDecision.ASK
            MeteredPolicy.BLOCK -> MeteredDecision.BLOCKED
        }
    }

    /** Shorthand for the call sites that only care whether they may go now. */
    fun allows(feature: MeteredFeature): Boolean =
        decide(feature) == MeteredDecision.ALLOWED

    /** The same status with [feature] granted for the rest of this session. */
    fun granting(feature: MeteredFeature): DataSaverStatus =
        copy(grants = grants + feature)
}

/**
 * The settings as they apply while data saving is in force.
 *
 * Written the same way as [underPowerSaving] and [restrictedToDirectBoot]: a
 * view applied on the way out of the repository, never persisted, so the
 * moment the phone is back on Wi-Fi every setting the user actually chose is
 * back without anything having been rewritten.
 *
 * Only the background fetches are here. Everything the user starts by hand is
 * decided at the moment they start it, through [DataSaverStatus], because
 * those need the third answer — asking — which a settings field cannot hold.
 */
fun KeyboardSettings.onMeteredNetwork(): KeyboardSettings {
    val ds = dataSaver
    return copy(
        clipboard = if (ds.linkPreviews.stopsBackgroundWork) {
            clipboard.copy(linkPreviews = false)
        } else {
            clipboard
        },
        scanner = if (ds.linkPreviews.stopsBackgroundWork) {
            scanner.copy(qrScanLinkPreviews = false)
        } else {
            scanner
        },
        dictionaryAutoLookup =
        if (ds.dictionaryLookup.stopsBackgroundWork) false else dictionaryAutoLookup,
        // Translate's word at the caret is the same unasked look-up (#1085).
        translate = if (ds.dictionaryLookup.stopsBackgroundWork) translate.copy(wordAtCaret = false) else translate,
        // The photo pool already has its own metered switch, which the pool's
        // own `mayFetch` reads. Clearing it here means one decision reaches
        // both the rotation and the top-up, and the user's own choice comes
        // back untouched the moment the network is free again.
        photoBackground = if (ds.photoBackgrounds.stopsBackgroundWork) {
            photoBackground.copy(fetchOnMetered = false)
        } else {
            photoBackground
        },
        smartChips = if (ds.weatherChip.stopsBackgroundWork) {
            smartChips.copy(weather = false)
        } else {
            smartChips
        },
    )
}
