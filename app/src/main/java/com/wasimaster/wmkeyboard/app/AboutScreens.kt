package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import com.wasimaster.wmkeyboard.app.share.AppShareSheet
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.core.util.AppToast as Toast
import androidx.compose.material.icons.Icons
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentCopy
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.BuildConfig
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.voice.OpusEncoder
import com.wasimaster.wmkeyboard.core.voice.VoiceDenoise
import com.wasimaster.wmkeyboard.core.voice.executorch.EtNative
import com.wasimaster.wmkeyboard.core.input.chewing.ChewingRuntime
import com.wasimaster.wmkeyboard.core.input.mozc.MozcRuntime
import com.wasimaster.wmkeyboard.core.input.rime.RimeRuntime
import com.wasimaster.wmkeyboard.core.voice.sherpa.SherpaNative
import com.wasimaster.wmkeyboard.core.voice.whisper.WhisperCatalog
import com.wasimaster.wmkeyboard.app.updates.InstalledReleaseNotesDialog
import com.wasimaster.wmkeyboard.app.updates.AllLanguagesRow
import com.wasimaster.wmkeyboard.app.updates.KeepEnglishOnlyRow
import com.wasimaster.wmkeyboard.app.updates.UpdateSettings
import com.wasimaster.wmkeyboard.app.updates.languageSwitchCanBeDropped
import com.wasimaster.wmkeyboard.core.settings.OnboardingSettings
import com.wasimaster.wmkeyboard.core.settings.PersonaDepth
import com.wasimaster.wmkeyboard.core.settings.PersonaLanguages
import com.wasimaster.wmkeyboard.core.settings.SettingLinkMode
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.TelegramFeedbackRoute
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.isTelevision
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.support.Site
import com.wasimaster.wmkeyboard.core.support.Support
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Attribution and licence notices, in three sections.
 *
 * Every third-party component that ships inside the APK is listed here with
 * its licence, and the full licence texts (or, for aggregated sources, a
 * notice naming each one) are bundled as assets under `assets/licenses/` —
 * Apache-2.0 §4(a) and the MIT/BSD/OFL/Unicode notices all require the text
 * to travel with the binary, not merely a link to it. Data packs the app
 * downloads on demand are listed the same way: their licences (CC BY,
 * CC BY-SA, BSD, …) attach to the data wherever it ends up, bundled or not.
 * Online services the tools call are listed last: no code or data of theirs
 * is distributed, but their terms still ask to be credited.
 */

internal const val SOURCE_URL = Support.SOURCE_URL
/** The docs site: wmkeyboard.app, then the Pages host once that may have lapsed ([Site]). Read per use. */
internal val DOCS_URL: String get() = Site.url()
/**
 * The privacy policy for *this* build, not for the project in general.
 *
 * F-Droid's build is a different app underneath — no ML Kit, no Play
 * libraries and no Google sign-in compiled into it — so it carries a policy of
 * its own, and this row has to open the one that is true of the APK the reader
 * is holding. Opening the wrong one would disclose collection that does not
 * happen, or worse, fail to disclose collection that does.
 *
 * Keyed on what was compiled in (`GOOGLE_SDKS`, false only when the build was
 * made with wmkb.enableFdroid) rather than on where the APK came from: the
 * page is about what the binary can do.
 */
private val PRIVACY_POLICY_URL: String get() = if (!com.wasimaster.wmkeyboard.config.BuildConfig.GOOGLE_SDKS) {
    "$DOCS_URL/privacy/policy-fdroid/"
} else {
    "$DOCS_URL/privacy/policy/"
}
private const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=${BuildConfig.APPLICATION_ID}"
private const val FDROID_URL = "https://f-droid.org/packages/${BuildConfig.APPLICATION_ID}/"

/**
 * Opens the system share sheet with the share blurb and [url].
 *
 * The blurb and the link go out on one line. A newline between them reads
 * better, but a receiving app is free to take the two lines as two parts of a
 * structured share: Messenger sends them on tagged with its own markers, and
 * the friend reads `mp:Try WM Keyboard…ms:https://…`. One line has no seam to
 * split on.
 */
private fun shareLink(context: android.content.Context, url: String) {
    val blurb = context.getString(R.string.about_share_blurb)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "$blurb $url")
    }
    AppShareSheet.start(context, intent, context.getString(R.string.about_share_chooser_title))
}

/**
 * One row in the licences list. [licenseAsset] is a file in `assets/licenses/`.
 *
 * Only [usedRes] is translated. [name], [copyright] and [license] are the legal
 * identity of the component: a product name, a copyright notice and a licence
 * identifier all have to travel verbatim, so they stay in English.
 */
private data class Attribution(
    val name: String,
    @StringRes val usedRes: Int,
    val copyright: String,
    val license: String,
    val licenseAsset: String?,
    val url: String,
)

/**
 * Components whose code or data is bundled into the APK. Gated entries are
 * absent from F-Droid's build, where their libraries are not linked.
 */
private val bundledAttributions: List<Attribution> = buildList {
    add(
        Attribution(
            "AndroidX & Jetpack Compose",
            R.string.about_bundled_androidx_used,
            "Copyright The Android Open Source Project",
            "Apache-2.0", "apache-2.0.txt",
            "https://developer.android.com/jetpack/androidx",
        ),
    )
    add(
        Attribution(
            "Kotlin, coroutines & serialization",
            R.string.about_bundled_kotlin_used,
            "Copyright JetBrains s.r.o. and Kotlin contributors",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/JetBrains/kotlin",
        ),
    )
    add(
        Attribution(
            "Coil",
            R.string.about_bundled_coil_used,
            "Copyright Coil Contributors",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/coil-kt/coil",
        ),
    )
    add(
        Attribution(
            "OkHttp & Okio",
            R.string.about_bundled_okhttp_used,
            "Copyright Square, Inc.",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/square/okhttp",
        ),
    )
    add(
        Attribution(
            "JSch",
            R.string.about_bundled_jsch_used,
            "Copyright (c) 2002-2015 Atsuhiko Yamanaka, JCraft, Inc.; jBCrypt copyright (c) 2006 Damien Miller",
            "BSD-3-Clause", "bsd-jsch.txt",
            "https://github.com/mwiede/jsch",
        ),
    )
    add(
        Attribution(
            "Bouncy Castle",
            R.string.about_bundled_bouncycastle_used,
            "Copyright (c) 2000-2026 The Legion of the Bouncy Castle Inc.",
            "MIT", "mit-bouncycastle.txt",
            "https://www.bouncycastle.org",
        ),
    )
    add(
        Attribution(
            "APNG4Android",
            R.string.about_bundled_apng_used,
            "Copyright Pengfei Zhou",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/penfeizhou/APNG4Android",
        ),
    )
    add(
        Attribution(
            "Lottie for Android",
            R.string.about_bundled_lottie_used,
            "Copyright Airbnb, Inc.",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/airbnb/lottie-android",
        ),
    )
    add(
        Attribution(
            "ZXing",
            R.string.about_bundled_zxing_used,
            "Copyright ZXing authors",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/zxing/zxing",
        ),
    )
    // Numbering plans only (assets/phone/phone_meta.tsv, tools/phonemeta);
    // the library itself is the copy inside Android.
    add(
        Attribution(
            "libphonenumber metadata",
            R.string.about_bundled_libphonenumber_used,
            "Copyright (C) 2009 The Libphonenumber Authors",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/google/libphonenumber",
        ),
    )
    // The interpreter every plugin runs in (native/wm-python), ported from PyMini.
    add(
        Attribution(
            "PyMini",
            R.string.about_bundled_pymini_plugins,
            "Copyright (c) 2026 Anti Limited",
            "MIT", "mit-pymini.txt",
            "https://github.com/anti-ltd/PyMini",
        ),
    )
    // Modules of CPython's standard library the interpreter carries as they
    // are (decimal, pickle, ipaddress, tokenize...): native/wm-python/src/stdlib.
    add(
        Attribution(
            "Python standard library",
            R.string.about_bundled_python_stdlib_used,
            "Copyright (c) 2001 Python Software Foundation; All Rights Reserved",
            "PSF-2.0", "psf-2.0.txt",
            "https://github.com/python/cpython",
        ),
    )
    // Spell checking against an imported Hunspell dictionary, in every build:
    // packaged, pinned for download, or a Play split. See native/hunspell-jni.
    add(
        Attribution(
            "Hunspell",
            R.string.about_bundled_hunspell_used,
            "Copyright (C) 2002-2022 Németh László and Hunspell contributors",
            "MPL-1.1", "mpl-1.1.txt",
            "https://github.com/hunspell/hunspell",
        ),
    )
    // Chinese and Japanese handwriting without ML Kit, in every build:
    // packaged, pinned for download, or a Play split. See native/zinnia-jni.
    add(
        Attribution(
            "zinnia",
            R.string.about_bundled_zinnia_used,
            "Copyright (c) 2005-2007, Taku Kudo",
            "BSD-3-Clause", "bsd-zinnia.txt",
            "https://github.com/taku910/zinnia",
        ),
    )
    // Convert script and Sanskrit in another script: the `lipi` gate, packaged,
    // pinned for download or a Play split in every build. See native/lipi-jni.
    add(
        Attribution(
            "vidyut-lipi",
            R.string.about_bundled_lipi_used,
            "Copyright Arun Prasad, and the respective crate authors",
            "MIT / Apache-2.0 / others", "lipi-third-party.txt",
            "https://github.com/ambuda-org/vidyut",
        ),
    )
    // GiellaLT grammar checkers: divvun-runtime with its VISL CG-3 and HFST
    // ports, a library of its own, never in an APK (downloaded or Play's
    // split). GPL-3.0, unlike the rest of the app. See native/divvungrammar-jni;
    // the checkers themselves are fetched, never shipped.
    add(
        Attribution(
            "divvun-runtime",
            R.string.about_bundled_divvun_runtime_used,
            "Copyright UiT The Arctic University of Norway and divvun-runtime contributors",
            "MIT OR Apache-2.0", "apache-2.0.txt",
            "https://github.com/divvun/divvun-runtime",
        ),
    )
    add(
        Attribution(
            "cg3-rs (VISL CG-3)",
            R.string.about_bundled_divvun_runtime_used,
            "Copyright GrammarSoft ApS, UiT The Arctic University of Norway and contributors",
            "GPL-3.0-or-later", "gpl-3.0.txt",
            "https://github.com/divvun/cg3-rs",
        ),
    )
    add(
        Attribution(
            "hfst-rs (HFST)",
            R.string.about_bundled_divvun_runtime_used,
            "Copyright the HFST team, UiT The Arctic University of Norway and contributors",
            "LGPL-3.0-or-later", "lgpl-3.0.txt",
            "https://github.com/divvun/hfst-rs",
        ),
    )
    // Language detection on builds without ML Kit: a library of its own,
    // never in an APK. See native/cld3-jni and native/fasttext-jni.
    add(
        Attribution(
            "CLD3 and protobuf",
            R.string.about_bundled_cld3_used,
            "Copyright 2016 Google Inc.; protobuf Copyright 2008 Google Inc.",
            "Apache-2.0 / BSD-3-Clause", "apache-2.0.txt",
            "https://github.com/google/cld3",
        ),
    )
    add(
        Attribution(
            "fastText",
            R.string.about_bundled_cld3_used,
            "Copyright 2016-present Facebook, Inc.",
            "MIT", "mit-fasttext.txt",
            "https://github.com/facebookresearch/fastText",
        ),
    )
    add(
        Attribution(
            "fastText language identification model (lid.176)",
            R.string.about_bundled_cld3_used,
            "Copyright Facebook, Inc.; trained on Wikipedia, Tatoeba and SETimes",
            "CC-BY-SA-3.0", "cc-by-sa-3.0.txt",
            "https://fasttext.cc/docs/en/language-identification.html",
        ),
    )
    // GiellaLT spellers, in the same library module as Hunspell. See
    // native/divvunspell-jni; the spellers are fetched, never shipped.
    add(
        Attribution(
            "divvunspell",
            R.string.about_bundled_divvunspell_used,
            "Copyright UiT The Arctic University of Norway and divvunspell contributors",
            "MIT OR Apache-2.0", "divvunspell-third-party.txt",
            "https://github.com/divvun/divvunspell",
        ),
    )
    // Finnish spell checking, beside Hunspell in the same library module but
    // never in an APK: downloaded or Play's split. See native/voikko-jni; the
    // dictionary (voikko-fi, GPL 2+) is fetched, never shipped.
    add(
        Attribution(
            "Voikko",
            R.string.about_bundled_voikko_used,
            "Copyright Harri Pitkänen, Hannu Väisänen, Teemu Likonen and Voikko contributors",
            "MPL-1.1 OR GPL-2.0-or-later OR LGPL-2.1-or-later", "voikko.txt",
            "https://github.com/voikko/corevoikko",
        ),
    )
    if (BuildConfig.ENABLE_GRAMMAR) {
        add(
            Attribution(
                "Harper",
                R.string.about_bundled_harper_used,
                "Copyright Automattic, Inc. and Harper contributors",
                "Apache-2.0", "apache-2.0.txt",
                "https://github.com/automattic/harper",
            ),
        )
        add(
            Attribution(
                "Rust crates used by Harper",
                R.string.about_bundled_rust_crates_used,
                "Copyright the respective crate authors",
                "MIT / Apache-2.0 / others", "harper-third-party.txt",
                "https://crates.io",
            ),
        )
    }
    // Sums with units in the calculator: the `numbat` gate, packaged,
    // pinned for download or a Play split in every build. See native/numbat-jni.
    add(
        Attribution(
            "Numbat",
            R.string.about_bundled_numbat_used,
            "Copyright David Peter and Numbat contributors",
            "MIT OR Apache-2.0", "apache-2.0.txt",
            "https://github.com/sharkdp/numbat",
        ),
    )
    add(
        Attribution(
            "Rust crates used by Numbat",
            R.string.about_bundled_rust_crates_used,
            "Copyright the respective crate authors",
            "MIT / Apache-2.0 / others", "numbat-third-party.txt",
            "https://crates.io",
        ),
    )
    // GGUF models for on-device AI, in every build that has the On-device
    // provider: packaged, pinned for download, or a Play split. See
    // native/llamacpp-jni.
    if (BuildConfig.ENABLE_LOCAL_LLM) {
        add(
            Attribution(
                "llama.cpp and ggml",
                R.string.about_bundled_llama_cpp_used,
                "Copyright (c) 2023-2026 The ggml authors; nlohmann/json Copyright (c) 2013-2025 Niels Lohmann",
                "MIT", "mit-llama-cpp.txt",
                "https://github.com/ggml-org/llama.cpp",
            ),
        )
        // "Larger next-word model" downloads one of these.
        add(
            Attribution(
                "SmolLM2 135M and 360M",
                R.string.about_bundled_next_word_model_used,
                "Copyright Hugging Face; converted to GGUF by ggml-org and mradermacher",
                "Apache-2.0", "apache-2.0.txt",
                "https://huggingface.co/collections/HuggingFaceTB/smollm2",
            ),
        )
        add(
            Attribution(
                "GPT-2",
                R.string.about_bundled_next_word_model_used,
                "Copyright (c) 2019 OpenAI; converted to GGUF by mradermacher",
                "Modified MIT", "modified-mit-gpt2.txt",
                "https://github.com/openai/gpt-2",
            ),
        )
        add(
            Attribution(
                "Gemma 3 270M",
                R.string.about_bundled_next_word_model_used,
                "Copyright Google LLC; converted to GGUF by ggml-org",
                "Gemma Terms of Use", null,
                "https://ai.google.dev/gemma/terms",
            ),
        )
    }
    // Arm's matrix kernels, compiled into the arm64 builds of llama.cpp,
    // whisper.cpp, MNN and ExecuTorch (through XNNPACK), and its image kernels
    // into the document scanner's OpenCV. See native/*/build.sh.
    add(
        Attribution(
            "KleidiAI and KleidiCV",
            R.string.about_bundled_kleidi_used,
            "Copyright 2024-2026 Arm Limited and/or its affiliates",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/ARM-software/kleidiai",
        ),
    )
    // The sticker generator's runtime, in every build: packaged, pinned for
    // download, or a Play split. See native/imagegen-jni.
    add(
        Attribution(
            "MNN",
            R.string.about_bundled_mnn_used,
            "Copyright (C) 2018 Alibaba Group Holding Limited",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/alibaba/MNN",
        ),
    )
    // On-device translation without Google, in every build: packaged, pinned
    // for download, or a Play split. See native/bergamot-jni.
    add(
        Attribution(
            "Bergamot translator",
            R.string.about_bundled_bergamot_used,
            "Copyright Mozilla Foundation, the University of Edinburgh and the Bergamot contributors",
            "MPL-2.0", "mpl-2.0.txt",
            "https://github.com/mozilla/translations",
        ),
    )
    add(
        Attribution(
            "Marian NMT, ruy, SentencePiece, PCRE2, Zstandard and others",
            R.string.about_bundled_bergamot_libs_used,
            "Copyright the respective authors",
            "MIT / Apache-2.0 / BSD / zlib", "bergamot-third-party.txt",
            "https://github.com/mozilla/translations/tree/main/inference",
        ),
    )
    // The NLLB-200 engine's runtime, in every build: packaged, pinned for
    // download, or a Play split. See native/ctranslate2-jni.
    add(
        Attribution(
            "CTranslate2",
            R.string.about_bundled_ct2_used,
            "Copyright (c) 2018- SYSTRAN; Copyright (c) 2019- The OpenNMT Authors",
            "MIT", "ct2-third-party.txt",
            "https://github.com/OpenNMT/CTranslate2",
        ),
    )
    add(
        Attribution(
            "SentencePiece, ruy, Abseil, spdlog and others",
            R.string.about_bundled_ct2_libs_used,
            "Copyright the respective authors",
            "Apache-2.0 / MIT / BSD / zlib", "ct2-third-party.txt",
            "https://github.com/google/sentencepiece",
        ),
    )
    // The built-in document scanner, in every build: packaged, pinned for
    // download, or a Play split. Only OpenCV's core and imgproc modules, with
    // Android's cpufeatures; see native/docscan-jni.
    add(
        Attribution(
            "OpenCV",
            R.string.about_bundled_opencv_used,
            "Copyright (C) 2000-2022 Intel Corporation, 2009-2011 Willow Garage Inc., 2015-2023 OpenCV Foundation and others",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/opencv/opencv",
        ),
    )
    // The QR scanner's reader without ML Kit, in every build: packaged,
    // pinned for download, or a Play split. Readers only, with the libzueci
    // copy upstream carries; see native/zxingcpp-jni.
    add(
        Attribution(
            "zxing-cpp",
            R.string.about_bundled_zxingcpp_used,
            "Copyright 2016 ZXing authors, Nu-book Inc., Axel Waggershauser and zxing-cpp contributors",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/zxing-cpp/zxing-cpp",
        ),
    )
    // The Remote tool's infrared code sets for TVs (#1576), picked by
    // scripts/build_remote_ir_codes.py into assets/remote/ir-tv.json.
    add(
        Attribution(
            "Flipper-IRDB",
            R.string.about_bundled_flipper_irdb_used,
            "Lucaslhm and the Flipper-IRDB contributors, dedicated to the public domain",
            "CC0-1.0", "cc0-1.0.txt",
            "https://github.com/Lucaslhm/Flipper-IRDB",
        ),
    )
    // The calculator's periodic table (#1574), put together by
    // scripts/build_elements.py into ElementList.kt. Nothing comes from the
    // IUPAC text on PubChem's element pages, which has terms of its own.
    add(
        Attribution(
            "PubChem",
            R.string.about_bundled_pubchem_used,
            "National Library of Medicine (US), National Center for Biotechnology Information",
            "NCBI website and data usage policies", null,
            "https://www.ncbi.nlm.nih.gov/home/about/policies/",
        ),
    )
    add(
        Attribution(
            "Wikidata",
            R.string.about_bundled_wikidata_used,
            "The Wikidata contributors, dedicated to the public domain",
            "CC0-1.0", "cc0-1.0.txt",
            "https://www.wikidata.org/wiki/Wikidata:Licensing",
        ),
    )
    // The Remote tool's LG webOS registration manifest, as aiowebostv carries it.
    add(
        Attribution(
            "aiowebostv",
            R.string.about_bundled_aiowebostv_used,
            "Copyright Home Assistant contributors",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/home-assistant-libs/aiowebostv",
        ),
    )
    add(
        Attribution(
            "libzueci",
            R.string.about_bundled_zueci_used,
            "Copyright (C) 2022 gitlost; Copyright (c) 2008-2009 Bjoern Hoehrmann",
            "BSD-3-Clause / MIT", "bsd-3-clause-zueci.txt",
            "https://sourceforge.net/projects/libzueci/",
        ),
    )
    // The animated sticker encoder, in every build's base APK; see
    // native/webp-jni.
    add(
        Attribution(
            "libwebp",
            R.string.about_bundled_libwebp_used,
            "Copyright (c) 2010, Google Inc.",
            "BSD-3-Clause", "bsd-3-clause-libwebp.txt",
            "https://chromium.googlesource.com/webm/libwebp",
        ),
    )
    // The sticker template player, in every build: packaged, pinned for
    // download, or a Play split. Skia's CPU raster with Skottie and the
    // libraries it compiles in; see native/skottie-jni.
    add(
        Attribution(
            "Skia (Skottie)",
            R.string.about_bundled_skia_used,
            "Copyright (c) 2011 Google Inc. and the Skia authors",
            "BSD-3-Clause", "skottie-third-party.txt",
            "https://skia.org",
        ),
    )
    add(
        Attribution(
            "HarfBuzz",
            R.string.about_bundled_harfbuzz_used,
            "Copyright the HarfBuzz authors (Behdad Esfahbod, Google, Red Hat and others)",
            "MIT", "skottie-third-party.txt",
            "https://github.com/harfbuzz/harfbuzz",
        ),
    )
    add(
        Attribution(
            "FreeType",
            R.string.about_bundled_freetype_used,
            "Portions of this software are copyright (C) 2026 The FreeType Project (www.freetype.org). All rights reserved.",
            "FTL", "skottie-third-party.txt",
            "https://freetype.org",
        ),
    )
    add(
        Attribution(
            "libgrapheme, ICU, libpng, libjpeg-turbo, zlib, Expat",
            R.string.about_bundled_skia_deps_used,
            "Copyright their authors. This software is based in part on the work of the Independent JPEG Group.",
            "ISC / Unicode-3.0 / libpng / BSD-3-Clause / IJG / zlib / MIT", "skottie-third-party.txt",
            "https://skia.org",
        ),
    )
    if (BuildConfig.ENABLE_ML_KIT_SCANNERS) {
        // Compiled into one native library for the text scanner; see
        // native/tesseract-jni.
        add(
            Attribution(
                "Tesseract",
                R.string.about_bundled_tesseract_used,
                "Copyright Hewlett-Packard, Google and Tesseract contributors",
                "Apache-2.0", "apache-2.0.txt",
                "https://github.com/tesseract-ocr/tesseract",
            ),
        )
        add(
            Attribution(
                "Leptonica",
                R.string.about_bundled_leptonica_used,
                "Copyright (C) 2001-2020 Leptonica",
                "BSD-2-Clause", "bsd-2-clause-leptonica.txt",
                "http://www.leptonica.org",
            ),
        )
    }
    if (BuildConfig.ENABLE_ML_KIT_HANDWRITING || BuildConfig.ENABLE_ML_KIT_SCANNERS) {
        add(
            Attribution(
                "Google ML Kit",
                R.string.about_bundled_mlkit_used,
                "Copyright Google LLC",
                "Google APIs Terms of Service", null,
                "https://developers.google.com/ml-kit/terms",
            ),
        )
    }
    if (BuildConfig.ENABLE_PLAY_STORE) {
        // Linked only into the Play build, which is the only one where in-app
        // updates can work. Its licence is Google's own SDK terms rather than
        // an open-source licence, so the row opens those terms instead of a
        // bundled text file.
        add(
            Attribution(
                "Play In-App Updates",
                R.string.about_bundled_play_update_used,
                "Copyright Google LLC",
                "Play Core Software Development Kit Terms of Service", null,
                "https://developer.android.com/guide/playcore/license",
            ),
        )
    }
    if (BuildConfig.ENABLE_LITERT_LM) {
        add(
            Attribution(
                "LiteRT-LM",
                R.string.about_bundled_litert_lm_used,
                "Copyright Google LLC",
                "Apache-2.0", "apache-2.0.txt",
                "https://github.com/google-ai-edge/LiteRT-LM",
            ),
        )
    }
    if (BuildConfig.ENABLE_WHISPER) {
        add(
            Attribution(
                "LiteRT",
                R.string.about_bundled_litert_used,
                "Copyright Google LLC",
                "Apache-2.0", "apache-2.0.txt",
                "https://github.com/google-ai-edge/LiteRT",
            ),
        )
        add(
            Attribution(
                "whisper_android",
                R.string.about_bundled_whisper_android_used,
                "Copyright (c) 2023 Vilas Ninawe",
                "MIT", "mit-whisper-android.txt",
                "https://github.com/vilassn/whisper_android",
            ),
        )
        // The other offline engine (#548), in the same builds.
        add(
            Attribution(
                "Cactus Needle and Whistle",
                R.string.about_bundled_whistle_used,
                "Copyright Cactus Compute, Inc.",
                "Apache-2.0", "apache-2.0.txt",
                "https://huggingface.co/Cactus-Compute/whistle",
            ),
        )
    }
    // OpenAI's weights reach both runtimes: LiteRT's graphs in every build but
    // F-Droid's, whisper.cpp's models in every build that has its library (#440).
    if (BuildConfig.ENABLE_WHISPER || WhisperCatalog.cppAvailable) {
        add(
            Attribution(
                "OpenAI Whisper",
                R.string.about_bundled_whisper_used,
                "Copyright (c) 2022 OpenAI",
                "MIT", "mit-whisper.txt",
                "https://github.com/openai/whisper",
            ),
        )
    }
    if (WhisperCatalog.cppAvailable) {
        // The runtime of Offline Whisper's ggml models (#440), and the
        // quantized models it downloads, wherever its library is.
        add(
            Attribution(
                "whisper.cpp and ggml",
                R.string.about_bundled_whisper_cpp_used,
                "Copyright (c) 2023-2026 The ggml authors",
                "MIT", "mit-whisper-cpp.txt",
                "https://github.com/ggml-org/whisper.cpp",
            ),
        )
    }
    if (RimeRuntime.libraryShipped) {
        // The optional RIME engine for Chinese: librime and the libraries it
        // is built with, in one library of its own. The schema packs it
        // downloads carry their own licences inside each pack.
        add(
            Attribution(
                "librime",
                R.string.about_bundled_rime_used,
                "Copyright RIME Developers",
                "BSD-3-Clause", "rime-third-party.txt",
                "https://github.com/rime/librime",
            ),
        )
    }
    if (MozcRuntime.libraryShipped) {
        // The optional Mozc engine for Japanese: Mozc with Abseil and
        // Protocol Buffers in one library, and the notices of the dictionary
        // it downloads, which come from Mozc's sources at the same release.
        add(
            Attribution(
                "Mozc",
                R.string.about_bundled_mozc_used,
                "Copyright 2010-2026 Google Inc.",
                "BSD-3-Clause", "mozc-third-party.txt",
                "https://github.com/google/mozc",
            ),
        )
    }
    if (ChewingRuntime.libraryShipped) {
        // The optional Chewing engine for Zhuyin: libchewing in a library of
        // its own (LGPL, so it can be replaced on its own), and the
        // libchewing-data dictionary it downloads, under the same licence.
        add(
            Attribution(
                "libchewing",
                R.string.about_bundled_chewing_used,
                "Copyright libchewing Core Team",
                "LGPL-2.1-or-later", "lgpl-2.1-chewing.txt",
                "https://github.com/chewing/libchewing",
            ),
        )
    }
    if (EtNative.shipped) {
        // Offline Asr4All (#289): the runtime built into the app, and the
        // models it downloads, which carry their own restricted-use licence.
        add(
            Attribution(
                "ExecuTorch",
                R.string.about_bundled_executorch_used,
                "Copyright (c) Meta Platforms, Inc. and affiliates",
                "BSD-3-Clause", "bsd-executorch.txt",
                "https://github.com/pytorch/executorch",
            ),
        )
        // The glide engine's models, on the same runtime. The weights licence
        // asks for this notice wherever the product says what it is built on.
        add(
            Attribution(
                "FUTO Swipe",
                R.string.about_bundled_futo_swipe_used,
                "FUTO Swipe Model weights, FUTO Holdings, Inc.",
                "FUTO Model Weights License 1.0", "futo-swipe-weights.txt",
                "https://huggingface.co/futo-org/futo-swipe",
            ),
        )
        add(
            Attribution(
                "Asr4All Model",
                R.string.about_bundled_asr4all_used,
                "Asr4All Model weights",
                "Model Weights License (Restricted Use) 1.0", "asr4all-weights.txt",
                "https://huggingface.co/futo-org/asr4all-s",
            ),
        )
        // Offline Parakeet and Offline Moonshine, on the same runtime; their
        // weights download on request.
        add(
            Attribution(
                "NVIDIA Parakeet TDT 0.6B v3",
                R.string.about_bundled_parakeet_used,
                "Copyright NVIDIA Corporation",
                "CC-BY-4.0", "cc-by-4.0-parakeet.txt",
                "https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3",
            ),
        )
        // Parakeets offered only as NPU builds, on a Snapdragon.
        add(
            Attribution(
                "NVIDIA Parakeet TDT 0.6B v2",
                R.string.about_bundled_parakeet_used,
                "Copyright NVIDIA Corporation",
                "CC-BY-4.0", "cc-by-4.0-parakeet.txt",
                "https://huggingface.co/nvidia/parakeet-tdt-0.6b-v2",
            ),
        )
        add(
            Attribution(
                "NVIDIA Parakeet TDT-CTC 110M",
                R.string.about_bundled_parakeet_used,
                "Copyright NVIDIA Corporation",
                "CC-BY-4.0", "cc-by-4.0-parakeet.txt",
                "https://huggingface.co/nvidia/parakeet-tdt_ctc-110m",
            ),
        )
        add(
            Attribution(
                "NVIDIA Parakeet TDT-CTC 0.6B Japanese",
                R.string.about_bundled_parakeet_used,
                "Copyright NVIDIA Corporation",
                "CC-BY-4.0", "cc-by-4.0-parakeet.txt",
                "https://huggingface.co/nvidia/parakeet-tdt_ctc-0.6b-ja",
            ),
        )
        add(
            Attribution(
                "Parakeet Ultra",
                R.string.about_bundled_parakeet_used,
                "Moondream, on NVIDIA's Parakeet TDT 0.6B v3",
                "CC-BY-4.0", "cc-by-4.0-parakeet.txt",
                "https://huggingface.co/moondream/parakeet-ultra",
            ),
        )
        add(
            Attribution(
                "Moonshine",
                R.string.about_bundled_moonshine_used,
                "Copyright (c) 2024 Useful Sensors",
                "MIT", "mit-moonshine.txt",
                "https://github.com/moonshine-ai/moonshine",
            ),
        )
    }
    if (com.wasimaster.wmkeyboard.core.voice.vosk.VoskNative.shipped) {
        // Offline Vosk (#1165): Alpha Cephei's library, fetched from Maven
        // Central, which carries Kaldi and OpenFst, and the models it
        // downloads from alphacephei.com.
        add(
            Attribution(
                "Vosk",
                R.string.about_bundled_vosk_library_used,
                "Copyright 2019-2025 Alpha Cephei Inc.",
                "Apache-2.0", "apache-2.0.txt",
                "https://github.com/alphacep/vosk-api",
            ),
        )
        add(
            Attribution(
                "Kaldi",
                R.string.about_bundled_kaldi_used,
                "Copyright 2009-2025 Johns Hopkins University and the Kaldi authors",
                "Apache-2.0", "apache-2.0.txt",
                "https://github.com/kaldi-asr/kaldi",
            ),
        )
        add(
            Attribution(
                "OpenFst",
                R.string.about_bundled_kaldi_used,
                "Copyright 2005-2025 Google LLC and the OpenFst authors",
                "Apache-2.0", "apache-2.0.txt",
                "https://www.openfst.org",
            ),
        )
    }
    if (VoiceDenoise.shipped) {
        add(
            Attribution(
                "RNNoise",
                R.string.about_bundled_rnnoise_used,
                "Copyright (c) 2017 Mozilla, (c) 2007-2017 Jean-Marc Valin, (c) 2005-2017 Xiph.Org Foundation",
                "BSD-3-Clause", "bsd-rnnoise.txt",
                "https://github.com/xiph/rnnoise",
            ),
        )
    }
    if (OpusEncoder.shipped) {
        add(
            Attribution(
                "Opus",
                R.string.about_bundled_opus_used,
                "Copyright (c) 2001-2023 Xiph.Org, Skype Limited, Octasic, Jean-Marc Valin, Timothy B. Terriberry, " +
                    "CSIRO, Gregory Maxwell, Mark Borgerding, Erik de Castro Lopo, Mozilla, Amazon",
                "BSD-3-Clause", "bsd-opus.txt",
                "https://opus-codec.org",
            ),
        )
    }
    if (SherpaNative.shipped) {
        // Offline Sherpa: Microsoft's runtime, fetched from Maven Central,
        // k2-fsa's toolkit built into the bridge, and the weights it
        // downloads, each under its own licence.
        add(
            Attribution(
                "ONNX Runtime",
                R.string.about_bundled_onnxruntime_used,
                "Copyright (c) Microsoft Corporation",
                "MIT", "mit-onnxruntime.txt",
                "https://github.com/microsoft/onnxruntime",
            ),
        )
        add(
            Attribution(
                "sherpa-onnx",
                R.string.about_bundled_sherpa_used,
                "Copyright (c) 2022-2026 Xiaomi Corporation",
                "Apache-2.0", "apache-2.0.txt",
                "https://github.com/k2-fsa/sherpa-onnx",
            ),
        )
        add(
            Attribution(
                "Kiwi",
                R.string.about_bundled_kiwi_used,
                "Copyright 2017-2026 Minchul Lee and the Kiwi contributors",
                "Apache-2.0", "kiwi-notice.txt",
                "https://github.com/bab2min/Kiwi",
            ),
        )
        add(
            Attribution(
                "WebRTC (webrtc-sdk build)",
                R.string.about_bundled_webrtc_used,
                "Copyright The WebRTC project authors; webrtc-sdk contributors",
                "BSD-3-Clause", "bsd-3-clause.txt",
                "https://github.com/webrtc-sdk/android",
            ),
        )
        add(
            Attribution(
                "Vosk models",
                R.string.about_bundled_vosk_used,
                "Copyright Alpha Cephei Inc.",
                "Apache-2.0", "apache-2.0.txt",
                "https://alphacephei.com/vosk/models",
            ),
        )
        add(
            Attribution(
                "Kroko ASR community models",
                R.string.about_bundled_kroko_used,
                "Copyright Banafo",
                "CC-BY-SA-4.0", "cc-by-sa-4.0.txt",
                "https://huggingface.co/Banafo/Kroko-ASR",
            ),
        )
        // Speech out (Read back, the speaker buttons) on the same runtime:
        // Meta's MMS voices, which the phone fetches after the user accepts
        // their non-commercial licence.
        add(
            Attribution(
                "MMS-TTS voices",
                R.string.about_bundled_mms_used,
                "Copyright Meta Platforms, Inc.; ONNX conversion by Will Wade",
                "CC-BY-NC-4.0", "cc-by-nc-4.0.txt",
                "https://huggingface.co/facebook/mms-tts",
            ),
        )
        // And Kokoro, which reads its seven languages and accents ahead of MMS once fetched.
        add(
            Attribution(
                "Kokoro-82M",
                R.string.about_bundled_kokoro_used,
                "Copyright hexgrad; ONNX conversion by the k2-fsa project",
                "Apache-2.0", "apache-2.0.txt",
                "https://huggingface.co/hexgrad/Kokoro-82M",
            ),
        )
        // Reduce background noise at Strong: the model the phone downloads
        // on request, run by sherpa-onnx's streaming denoiser.
        add(
            Attribution(
                "DPDFNet",
                R.string.about_bundled_dpdfnet_used,
                "Daniel Rika, Nino Sapir and Ido Gus, Ceva",
                "Apache-2.0", "apache-2.0.txt",
                "https://github.com/ceva-ip/DPDFNet",
            ),
        )
        // Add punctuation and capitals: the model the phone downloads on
        // request, run by libwmsherpa's token classifier.
        add(
            Attribution(
                "punctuation-restoration-small",
                R.string.about_bundled_punctuation_used,
                "Horizon Labs, on mmBERT by Johns Hopkins University (MIT)",
                "Apache-2.0", "apache-2.0.txt",
                "https://huggingface.co/Horizon-Labs/punctuation-restoration-small",
            ),
        )
        add(
            Attribution(
                "Omnilingual ASR",
                R.string.about_bundled_omnilingual_used,
                "Copyright 2025 (c) Meta Platforms, Inc. and affiliates",
                "Apache-2.0", "apache-2.0.txt",
                "https://github.com/facebookresearch/omnilingual-asr",
            ),
        )
        add(
            Attribution(
                "Omnilingual WAXAL models",
                R.string.about_bundled_waxal_used,
                "Olufemi et al., The WAXAL ASR Benchmark (2026), on Meta's Omnilingual ASR; converted to ONNX for WM Keyboard",
                "CC-BY-4.0", "cc-by-4.0-waxal.txt",
                "https://huggingface.co/waxal-benchmarking",
            ),
        )
        // Offline Sherpa's models beyond k2-fsa's own Zipformers, each
        // downloaded on request under its own licence.
        add(
            Attribution(
                "Nemotron 3.5 ASR Streaming",
                R.string.about_bundled_nemotron_used,
                "Copyright (c) NVIDIA Corporation; ONNX conversion by the k2-fsa project",
                "OpenMDW-1.1", "openmdw-1.1.txt",
                "https://huggingface.co/nvidia/nemotron-3.5-asr-streaming-0.6b",
            ),
        )
        add(
            Attribution(
                "Addis Scribe Streaming",
                R.string.about_bundled_addis_scribe_used,
                "Addis AI, on NVIDIA's Nemotron 3.5 ASR; all but the Amharic model converted to ONNX for WM Keyboard",
                "OpenMDW-1.1", "openmdw-1.1.txt",
                "https://huggingface.co/addisai/addis-scribe-streaming",
            ),
        )
        add(
            Attribution(
                "Typhoon ASR Streaming",
                R.string.about_bundled_typhoon_used,
                "SCB 10X (Typhoon), on NVIDIA's Nemotron; ONNX conversion by ohmeet-com",
                "OpenMDW-1.1", "openmdw-1.1.txt",
                "https://huggingface.co/typhoon-ai/typhoon-asr-streaming-nemotron-0.6b",
            ),
        )
        add(
            Attribution(
                "Nemotron ASR Streaming Farsi",
                R.string.about_bundled_nemotron_farsi_used,
                "mehdi-hf, on NVIDIA's Nemotron; ONNX conversion by mentisialog",
                "OpenMDW-1.1", "openmdw-1.1.txt",
                "https://huggingface.co/mehdi-hf/nemotron-asr-streaming-farsi",
            ),
        )
        add(
            Attribution(
                "Dolphin",
                R.string.about_bundled_dolphin_used,
                "DataoceanAI and Tsinghua University; ONNX conversion by the k2-fsa project",
                "Apache-2.0", "apache-2.0.txt",
                "https://github.com/DataoceanAI/Dolphin",
            ),
        )
        add(
            Attribution(
                "SenseVoice",
                R.string.about_bundled_sense_voice_used,
                "Copyright (C) 2023-2028 Alibaba Group; ONNX conversion by the k2-fsa project",
                "FunASR Model Open Source License 1.1", "funasr-model-license.txt",
                "https://github.com/FunAudioLLM/SenseVoice",
            ),
        )
        add(
            Attribution(
                "WenetSpeech-Yue U2++ Conformer",
                R.string.about_bundled_wenetspeech_yue_used,
                "ASLP-lab; ONNX conversion by the k2-fsa project",
                "Apache-2.0", "apache-2.0.txt",
                "https://huggingface.co/ASLP-lab/WSYue-ASR",
            ),
        )
        add(
            Attribution(
                "GigaAM v4",
                R.string.about_bundled_gigaam_used,
                "Copyright (c) 2026 Giga (Salute Devices); ONNX conversion by the k2-fsa project",
                "MIT", "mit-gigaam.txt",
                "https://github.com/salute-developers/GigaAM",
            ),
        )
        add(
            Attribution(
                "Parakeet Ultra (Sherpa)",
                R.string.about_bundled_parakeet_redux_used,
                "Moondream, on NVIDIA's Parakeet TDT 0.6B v3; ONNX conversion by Marmalade STT",
                "CC-BY-4.0", "cc-by-4.0-parakeet.txt",
                "https://github.com/maxwhipw/marmalade-stt-engines",
            ),
        )
        add(
            Attribution(
                "Parakeet Redux",
                R.string.about_bundled_parakeet_redux_used,
                "Moondream, on NVIDIA's Parakeet TDT 0.6B v3; ONNX conversion by the k2-fsa project",
                "CC-BY-4.0", "cc-by-4.0-parakeet.txt",
                "https://huggingface.co/moondream/parakeet-redux",
            ),
        )
        add(
            Attribution(
                "X-ASR",
                R.string.about_bundled_xasr_used,
                "Gilgamesh-J; ONNX conversion by the k2-fsa project",
                "Apache-2.0", "apache-2.0.txt",
                "https://github.com/Gilgamesh-J/X-ASR",
            ),
        )
        add(
            Attribution(
                "Moonshine (languages other than English)",
                R.string.about_bundled_moonshine_languages_used,
                "Copyright (c) 2025 Useful Sensors, Inc. (dba Moonshine AI); conversion by the k2-fsa project",
                "Moonshine AI Community License", "moonshine-community-license.txt",
                "https://github.com/moonshine-ai/moonshine",
            ),
        )
        add(
            Attribution(
                "Qwen3-ASR",
                R.string.about_bundled_qwen3_asr_used,
                "Copyright 2026 Alibaba Cloud, the Qwen team",
                "Apache-2.0", "apache-2.0.txt",
                "https://github.com/QwenLM/Qwen3-ASR",
            ),
        )
        add(
            Attribution(
                "Silero VAD",
                R.string.about_bundled_silero_used,
                "Copyright (c) 2020-present Silero Team",
                "MIT", "mit-silero-vad.txt",
                "https://github.com/snakers4/silero-vad",
            ),
        )
        // Phrase end detector (#976): models the phone downloads on request.
        add(
            Attribution(
                "FireRedVAD",
                R.string.about_bundled_firered_vad_used,
                "Copyright 2026 Xiaohongshu (FireRedTeam)",
                "Apache-2.0", "apache-2.0.txt",
                "https://github.com/FireRedTeam/FireRedVAD",
            ),
        )
        add(
            Attribution(
                "Smart Turn",
                R.string.about_bundled_smart_turn_used,
                "Copyright (c) 2024-2025, Daily",
                "BSD-2-Clause", "bsd-2-clause-smart-turn.txt",
                "https://github.com/pipecat-ai/smart-turn",
            ),
        )
    }
    add(
        Attribution(
            "Unicode CLDR, emoji & Han data",
            R.string.about_bundled_unicode_used,
            "Copyright Unicode, Inc.",
            "Unicode License v3", "unicode-3.0.txt",
            "https://www.unicode.org/license.txt",
        ),
    )
    add(
        Attribution(
            "ICU4X",
            R.string.about_bundled_icu4x_used,
            "Copyright © 2020-2024 Unicode, Inc.",
            "Unicode License v3", "unicode-3.0.txt",
            "https://github.com/unicode-org/icu4x",
        ),
    )
    // The search stemmers in wm-engine (native/wm-engine/src/stem): most are
    // ports of Lucene's light stemmers, several of those after Savoy's.
    add(
        Attribution(
            "Apache Lucene light stemmers",
            R.string.about_bundled_lucene_stemmers_used,
            "Copyright The Apache Software Foundation",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/apache/lucene",
        ),
    )
    add(
        Attribution(
            "UniNE light stemmers",
            R.string.about_bundled_savoy_stemmers_used,
            "Copyright (c) 2005, Jacques Savoy",
            "BSD-3-Clause", "bsd-3-clause-savoy.txt",
            "http://members.unine.ch/jacques.savoy/clef/",
        ),
    )
    add(
        Attribution(
            "gemoji",
            R.string.about_bundled_gemoji_used,
            "Copyright (c) 2019 GitHub, Inc.",
            "MIT", "mit-gemoji.txt",
            "https://github.com/github/gemoji",
        ),
    )
    // Dates and names built into assets/holidays/ by scripts/build_holidays.py.
    add(
        Attribution(
            "holidays",
            R.string.about_bundled_holidays_used,
            "Copyright (c) Vacanza Team and individual contributors, dr-prodigy, 2017-2023, ryanss, 2014-2017",
            "MIT", "mit-holidays.txt",
            "https://github.com/vacanza/holidays",
        ),
    )
    add(
        Attribution(
            "BanglaTLit",
            R.string.about_bundled_banglatlit_used,
            "Copyright (c) 2024 Aplycaebous",
            "MIT", "mit-banglatlit.txt",
            "https://github.com/farhanishmam/BanglaTLit",
        ),
    )
    add(
        Attribution(
            "NepType",
            R.string.about_bundled_neptype_used,
            "Copyright (c) 2026 Anup Dhakal and NepType contributors",
            "MIT", "mit-neptype.txt",
            "https://github.com/anuphunt/nep-type",
        ),
    )
    // Shipped unchanged and read by our own code; the file lists every
    // method's authors and licence.
    add(
        Attribution(
            "jquery.ime input methods",
            R.string.about_bundled_jquery_ime_used,
            "Copyright the jquery.ime contributors and each method's authors, listed in the licence",
            "GPL-3.0 / MIT", "jquery-ime.txt",
            "https://github.com/wikimedia/jquery.ime",
        ),
    )
    // Varnam's symbol tables, converted to text under assets/varnam/ with
    // MPL-2.0's notice at the head of each; read by our own code, not govarnam.
    add(
        Attribution(
            "Varnam schemes",
            R.string.about_bundled_varnam_used,
            "Copyright Navaneeth K N, Kumaran Venkataraman, Kishore96in, Raja Reddy Karri, Varun Reddy, Shwetha Thammaiah, Sharath Kr. Battaje",
            "MPL-2.0", "mpl-2.0.txt",
            "https://github.com/varnamproject/schemes",
        ),
    )
    // Converted to this app's layout files; Apache-2.0 asks for the notice.
    add(
        Attribution(
            "Indic Keyboard layouts",
            R.string.about_bundled_indic_keyboard_used,
            "Copyright 2013-2026 Jishnu Mohan, Swathanthra Malayalam Computing, ICFOSS, Arushi Dogra; Mon layout by Talachan",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/smc/Indic-Keyboard",
        ),
    )
    // One row for 862 keyboards. Each carries its own MIT licence differing
    // only in the holder line, so the asset states the shared text once and
    // then names every holder; shipping 862 near-identical LICENSE.md files
    // would be the same obligation met less readably.
    add(
        Attribution(
            "Keyman keyboard layouts",
            R.string.about_bundled_keyman_used,
            "Copyright the individual keyboard authors, listed in the licence",
            "MIT", "mit-keyman.txt",
            "https://github.com/keymanapp/keyboards",
        ),
    )
    // The keysym names in XkbKeysyms.kt, generated from xorgproto's
    // keysymdef.h, whose notice asks to travel with copies.
    add(
        Attribution(
            "X11 keysym table",
            R.string.about_bundled_keysyms_used,
            "Copyright 1987, 1994, 1998 The Open Group; 1987 Digital Equipment Corporation",
            "X11", "x11-keysymdef.txt",
            "https://gitlab.freedesktop.org/xorg/proto/xorgproto",
        ),
    )
    // The layouts added for parity with FUTO Keyboard and FlorisBoard were
    // converted from their layout files, which both projects publish under
    // Apache-2.0 (FUTO's app is source-available; its layout repository is not).
    add(
        Attribution(
            "FUTO Keyboard layouts",
            R.string.about_bundled_futo_layouts_used,
            "Copyright the FUTO Keyboard layout contributors",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/futo-org/futo-keyboard-layouts",
        ),
    )
    add(
        Attribution(
            "FlorisBoard layouts",
            R.string.about_bundled_floris_layouts_used,
            "Copyright The FlorisBoard Contributors",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/florisboard/florisboard",
        ),
    )
    add(
        Attribution(
            "myanmar-tools",
            R.string.about_bundled_myanmar_tools_used,
            "Copyright 2017 Google LLC",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/google/myanmar-tools",
        ),
    )
    // myanmar-tools compiles its converters from CLDR's transform, whose
    // notice travels with the rules.
    add(
        Attribution(
            "CLDR Zawgyi transform",
            R.string.about_bundled_cldr_zawgyi_used,
            "Copyright © 1991-2013 Unicode, Inc.",
            "Unicode License v3", "unicode-3.0.txt",
            "https://github.com/unicode-org/cldr",
        ),
    )
    add(
        Attribution(
            "Khipro",
            R.string.about_bundled_khipro_used,
            "Copyright (c) 2024 rank_coder, (c) 2026 KhiproTeam",
            "MIT", "mit-khipro.txt",
            "https://khipro.khiproteam.com/",
        ),
    )
    add(
        Attribution(
            "Bangla BSTI Mobile",
            R.string.about_bundled_bsti_used,
            "Copyright (c) 2026 Ekushey",
            "CC BY 4.0", "cc-by-4.0-bsti.txt",
            "https://github.com/ekushey-org/bangla-bsti-mobile",
        ),
    )
    // Issue #1409: the letter tables only, read by our own generator
    // (scripts/gen_thumbkey_layouts.py); none of Thumb-Key's code is in the app.
    add(
        Attribution(
            "Thumb-Key",
            R.string.about_bundled_thumbkey_used,
            "Copyright Dessalines and Thumb-Key contributors",
            "AGPL-3.0", null,
            "https://github.com/dessalines/thumb-key",
        ),
    )
    add(
        Attribution(
            "IndicXlit",
            R.string.about_bundled_indicxlit_used,
            "Copyright (c) 2022 AI4Bhārat",
            "MIT", "mit-indicxlit.txt",
            "https://github.com/AI4Bharat/IndicXlit",
        ),
    )
    add(
        Attribution(
            "ibus-avro",
            R.string.about_bundled_avro_used,
            "Copyright (C) OmicronLab",
            "MPL-1.1", "mpl-1.1.txt",
            "https://github.com/omicronlab/ibus-avro",
        ),
    )
    add(
        Attribution(
            "Brave clean-urls list",
            R.string.about_bundled_brave_clean_urls_used,
            "Copyright Brave Software, Inc. and the adblock-lists contributors",
            "MPL-2.0", "mpl-2.0.txt",
            "https://github.com/brave/adblock-lists",
        ),
    )
    add(
        Attribution(
            "OpenCC",
            R.string.about_bundled_opencc_used,
            "Copyright Carbo Kuo and OpenCC contributors",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/BYVoid/OpenCC",
        ),
    )
    add(
        Attribution(
            "LSHK Jyutping table",
            R.string.about_bundled_lshk_used,
            "Copyright the Linguistic Society of Hong Kong",
            "CC BY 4.0", "cc-by-4.0-lshk.txt",
            "https://github.com/lshk-org/jyutping-table",
        ),
    )
    add(
        Attribution(
            "Editor colour palettes",
            R.string.about_bundled_palettes_used,
            "Copyright the respective theme authors",
            "MIT", "mit-color-themes.txt",
            "https://github.com/dracula/dracula-theme",
        ),
    )
    add(
        Attribution(
            "Expressive Keyboard",
            R.string.about_bundled_expressive_used,
            "Copyright (c) 2026 kotlalipopus",
            "MIT", "mit-expressive-keyboard.txt",
            "https://github.com/kotlalipopus/Expressive-Keyboard",
        ),
    )
    add(
        Attribution(
            "Google Fonts",
            R.string.about_bundled_fonts_used,
            "Copyright the respective font authors",
            "SIL Open Font License 1.1", "ofl-1.1.txt",
            "https://fonts.google.com/attribution",
        ),
    )
    // The two faces the settings app itself is set in. Unlike the keyboard's
    // typefaces above, these files are in the APK, so their own notices travel
    // with them rather than the generic licence text.
    add(
        Attribution(
            "Inter & Manrope",
            R.string.about_bundled_ui_fonts_used,
            "Copyright 2020 The Inter Project Authors; Copyright 2018 The Manrope Project Authors",
            "SIL Open Font License 1.1", "ofl-1.1-fonts.txt",
            "https://github.com/rsms/inter",
        ),
    )
    // The dynamic sticker templates' art library (assets/dynstickers/art/
    // art.json): Noto Emoji's colour SVGs converted to Lottie shapes by
    // tools/dynstickers/svg_to_lottie_shapes.py, beside drawings of our own.
    add(
        Attribution(
            "Noto Emoji",
            R.string.about_bundled_noto_emoji_art_used,
            "Copyright Google LLC",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/googlefonts/noto-emoji",
        ),
    )
}

/**
 * Data the app downloads on demand rather than bundling: the CJK conversion
 * packs and the per-language wordlists, offensive lists and emoji keyword
 * dictionaries served from the wmkeyboard-data repository, the sticker
 * editor's own background remover, and the on-device AI models. Their
 * licences attach to the data itself, so they are listed with full notices
 * exactly like the bundled components.
 */
private val dataPackAttributions: List<Attribution> = buildList {
    add(Attribution(
        "Firefox Translations models",
        R.string.about_pack_firefox_translations_used,
        "Copyright Mozilla Foundation",
        "MPL-2.0", "mpl-2.0.txt",
        "https://github.com/mozilla/translations",
    ))
    // The sticker generator's models, fetched only after the user accepts
    // their licences (NativeConsent.OPENRAIL_PP / OPENRAIL_M). SDXS is our MNN
    // conversion in the data repository; the NPU build is Qualcomm's own,
    // fetched from Qualcomm.
    add(Attribution(
        "SDXS-512-DreamShaper",
        R.string.about_pack_sdxs_used,
        "Copyright IDKiro (Yuda Song, Zehao Sun, Xuanwu Yin); distilled from DreamShaper 8 by Lykon; MNN conversion by WM Keyboard",
        "CreativeML Open RAIL++-M", "creativeml-openrail-plus-plus-m.txt",
        "https://huggingface.co/IDKiro/sdxs-512-dreamshaper",
    ))
    add(Attribution(
        "TAESD",
        R.string.about_pack_taesd_used,
        "Copyright (c) 2023 Ollin Boer Bohan",
        "MIT", "mit-taesd.txt",
        "https://github.com/madebyollin/taesd",
    ))
    add(Attribution(
        "Stable Diffusion v1.5 (Qualcomm AI Hub, w8a16)",
        R.string.about_pack_sd15_npu_used,
        "Copyright (c) 2022 Robin Rombach, Patrick Esser and contributors; compiled for Snapdragon by Qualcomm AI Hub",
        "CreativeML Open RAIL-M", "creativeml-openrail-m.txt",
        "https://huggingface.co/qualcomm/Stable-Diffusion-v1.5",
    ))
    // The upscaler's two networks (sticker editor, photo editor, small
    // stickers sent as a 512 square): nagadomi's own weights, exported to MNN
    // by the data repository's export_upscalers_mnn.py.
    add(Attribution(
        "waifu2x UpConv7 (art and photo)",
        R.string.about_pack_waifu2x_used,
        "Copyright (C) 2015 nagadomi; MNN conversion by WM Keyboard",
        "MIT", "mit-waifu2x.txt",
        "https://github.com/nagadomi/waifu2x",
    ))
    add(Attribution(
        "NSFW image detection (Falconsai)",
        R.string.about_pack_nsfw_used,
        "Copyright Falconsai; ViT-Base by Google; MNN conversion by WM Keyboard",
        "Apache-2.0", "apache-2.0.txt",
        "https://huggingface.co/Falconsai/nsfw_image_detection",
    ))
    // Fetched from Hugging Face only after the user accepts this licence
    // (NativeConsent.NLLB); the converted copy keeps Meta's terms.
    add(Attribution(
        "NLLB-200 (distilled 600M)",
        R.string.about_pack_nllb_used,
        "Copyright (c) Meta Platforms, Inc. and affiliates; CTranslate2 conversion by JustFrederik",
        "CC BY-NC 4.0", "cc-by-nc-4.0.txt",
        "https://huggingface.co/facebook/nllb-200-distilled-600M",
    ))
    add(Attribution(
        "Frequency wordlists",
        R.string.about_pack_wordlists_used,
        "Copyright the respective corpus authors",
        "CC BY-SA 4.0 / CC BY 4.0 / MIT / others", "wordlist-sources.txt",
        "https://github.com/wasi-master/wmkeyboard-data",
    ))
    add(Attribution(
        "AOSP LatinIME dictionaries",
        R.string.about_pack_aosp_wordlists_used,
        "Copyright (C) The Android Open Source Project",
        "Apache-2.0", "apache-2.0.txt",
        "https://android.googlesource.com/platform/packages/inputmethods/LatinIME/+/refs/heads/main/dictionaries/",
    ))
    add(Attribution(
        "Offensive word lists",
        R.string.about_pack_offensive_used,
        "Aggregated from LDNOOBW V2, profanity-list and other open lists",
        "CC0 / Unlicense / MIT", "wordlist-sources.txt",
        "https://github.com/wasi-master/wmkeyboard-data",
    ))
    add(Attribution(
        "Emoji keyword dictionaries",
        R.string.about_pack_emoji_keywords_used,
        "Copyright Unicode, Inc. (CLDR annotations and emoji data)",
        "Unicode License v3", "unicode-3.0.txt",
        "https://github.com/KDE/kemoji",
    ))
    add(Attribution(
        "Noto Sans Myanmar",
        R.string.about_pack_noto_myanmar_used,
        "Copyright 2022 The Noto Project Authors",
        "SIL Open Font License 1.1", "ofl-1.1.txt",
        "https://github.com/notofonts/myanmar",
    ))
    add(Attribution(
        "Noto Sans SignWriting",
        R.string.about_pack_noto_signwriting_used,
        "Copyright 2022 The Noto Project Authors",
        "SIL Open Font License 1.1", "ofl-1.1.txt",
        "https://github.com/notofonts/sign-writing",
    ))
    add(Attribution(
        "Noto Animated Emoji",
        R.string.about_pack_animated_emoji_used,
        "Copyright Google LLC",
        "CC BY 4.0", "cc-by-4.0-noto-animated.txt",
        "https://googlefonts.github.io/noto-emoji-animation/",
    ))
    add(Attribution(
        "CC-CEDICT",
        R.string.about_pack_cedict_used,
        "Copyright MDBG and CC-CEDICT contributors",
        "CC BY-SA 4.0", "cc-by-sa-4.0.txt",
        "https://cc-cedict.org/",
    ))
    add(Attribution(
        "mozc",
        R.string.about_pack_mozc_used,
        "Copyright 2010-2021 Google Inc.",
        "BSD-3-Clause", "bsd-3-clause.txt",
        "https://github.com/google/mozc",
    ))
    add(Attribution(
        "hunspell-tr",
        R.string.about_pack_hunspell_tr_used,
        "Copyright Turkish Data Depository",
        "MPL-2.0", "mpl-2.0-hunspell-tr.txt",
        "https://github.com/tdd-ai/hunspell-tr",
    ))
    add(Attribution(
        "Ayaspell",
        R.string.about_pack_ayaspell_used,
        "Copyright Mohamed Kebdani and Taha Zerrouki",
        "MPL-2.0", "mpl-2.0-ayaspell.txt",
        "https://github.com/linuxscout/ayaspell",
    ))
    add(Attribution(
        "CATT",
        R.string.about_pack_catt_used,
        "Copyright Abjad AI",
        "Apache-2.0", "catt-notice.txt",
        "https://github.com/abjadai/catt",
    ))
    add(Attribution(
        "Phonikud & DictaBERT",
        R.string.about_pack_phonikud_used,
        "Copyright the Phonikud authors and Dicta: The Israel Center for Text Analysis",
        "CC BY 4.0", "phonikud-notice.txt",
        "https://github.com/thewh1teagle/phonikud",
    ))
    add(Attribution(
        "eyo-kernel",
        R.string.about_pack_eyo_used,
        "Copyright Denis Seleznev",
        "MIT", "mit-eyo.txt",
        "https://github.com/e2yo/eyo-kernel",
    ))
    add(Attribution(
        "Hazm",
        R.string.about_pack_hazm_used,
        "Copyright Alireza Nourian",
        "MIT", "mit-hazm.txt",
        "https://github.com/roshan-research/hazm",
    ))
    add(Attribution(
        "liblouis",
        R.string.about_pack_louis_used,
        "Copyright the liblouis contributors",
        "LGPL-2.1-or-later", "lgpl-2.1-liblouis.txt",
        "https://github.com/liblouis/liblouis",
    ))
    add(Attribution(
        "Tegaki handwriting models",
        R.string.about_pack_tegaki_used,
        "Copyright the Tegaki and Tomoe project contributors",
        "LGPL-2.1", "lgpl-2.1-tegaki.txt",
        "https://github.com/tegaki/tegaki",
    ))
    add(Attribution(
        "rime-cantonese & CC-Canto",
        R.string.about_pack_cantonese_used,
        "Copyright CanCLID and Pleco Inc.",
        "CC BY 4.0 / CC BY-SA 3.0", "jyutping-sources.txt",
        "https://github.com/rime/rime-cantonese",
    ))
    add(Attribution(
        "Chinese stroke code table",
        R.string.about_pack_stroke_used,
        "Copyright (c) 2021, FeiJiang Ye",
        "BSD-2-Clause", "bsd-2-clause-stroke.txt",
        "https://github.com/yefeijiang/Chinese-characters-code-table",
    ))
    add(Attribution(
        "Kiwi model",
        R.string.about_pack_kiwi_used,
        "Copyright 2017-2026 Minchul Lee and the Kiwi contributors",
        "Apache-2.0", "kiwi-notice.txt",
        "https://github.com/bab2min/Kiwi",
    ))
    add(Attribution(
        "libhangul Hanja table",
        R.string.about_pack_hanja_used,
        "Copyright (c) 2005, 2006 Choe Hwanjin",
        "BSD-3-Clause", "bsd-3-clause-hanja.txt",
        "https://github.com/libhangul/libhangul",
    ))
    add(Attribution(
        "Unicode Unihan database",
        R.string.about_pack_unihan_used,
        "Copyright Unicode, Inc.",
        "Unicode License v3", "unicode-3.0.txt",
        "https://www.unicode.org/",
    ))
    add(Attribution(
        "Jidian Wubi 86 table, ibus-table-chinese",
        R.string.about_pack_wubi_used,
        "Wozy, Chen Xing, Yu Yuwei",
        "Freely redistributable", null,
        "https://github.com/mike-fabian/ibus-table-chinese",
    ))
    // The three below are downloaded by features F-Droid's build lacks, so it
    // does not list what it cannot fetch.
    if (com.wasimaster.wmkeyboard.core.stickers.SubjectCutout.supported) {
        add(Attribution(
            "U\u00b2-Net-P background remover",
            R.string.about_pack_cutout_used,
            "Copyright the U\u00b2-Net authors (Xuebin Qin et al., 2020); rembg's u2netp.onnx, converted with onnx2tf",
            "Apache-2.0", "apache-2.0.txt",
            "https://github.com/xuebinqin/U-2-Net",
        ))
    }
    // Every build: the LiteRT conversion where LiteRT is, our MNN export of
    // the same weights in F-Droid's (the data repository's export_ppocrv5_mnn.py).
    add(Attribution(
        "PaddleOCR PP-OCRv5 models",
        R.string.about_pack_paddle_used,
        if (BuildConfig.ENABLE_WHISPER) {
            "Copyright PaddlePaddle Authors; LiteRT conversion by iFleey (PPOCRv5-Android)"
        } else {
            "Copyright PaddlePaddle Authors"
        },
        "Apache-2.0", "apache-2.0.txt",
        "https://github.com/PaddlePaddle/PaddleOCR",
    ))
    if (BuildConfig.ENABLE_LITERT_LM) {
        add(Attribution(
            "On-device AI models (Gemma, Qwen, SmolLM2)",
            R.string.about_pack_llm_used,
            "Copyright Google LLC, Alibaba Cloud and Hugging Face; mobile builds by Google's litert-community",
            "Apache-2.0 / Gemma Terms of Use", "apache-2.0.txt",
            "https://huggingface.co/litert-community",
        ))
    }
}

/**
 * Services the tools call over the network. Nothing of theirs is bundled, so
 * these are attribution and terms links rather than licence texts.
 */
private val serviceAttributions: List<Attribution> = listOf(
    Attribution(
        "PairDrop", R.string.about_service_pairdrop_used, "",
        "The server's own terms", null,
        "https://pairdrop.net/",
    ),
    Attribution(
        "Brave Search", R.string.about_service_brave_used, "",
        "Brave Search API terms", null,
        "https://brave.com/search/api/",
    ),
    Attribution(
        "Tavily", R.string.about_service_tavily_used, "",
        "Tavily terms of service", null,
        "https://www.tavily.com/terms",
    ),
    Attribution(
        "KLIPY & GIPHY", R.string.about_service_gif_used, "",
        "Provider API terms", null,
        "https://developers.giphy.com/",
    ),
    Attribution(
        "Wikipedia", R.string.about_service_wikipedia_used, "",
        "CC BY-SA (article text keeps its own licence)", null,
        "https://en.wikipedia.org/wiki/Wikipedia:Copyrights",
    ),
    Attribution(
        "Google Translate", R.string.about_service_translate_used, "",
        "Google Cloud terms", null,
        "https://cloud.google.com/terms",
    ),
    Attribution(
        "Open-Meteo", R.string.about_service_weather_used, "",
        "CC BY 4.0", null,
        "https://open-meteo.com/en/license",
    ),
    Attribution(
        "Frankfurter & ExchangeRate-API", R.string.about_service_currency_used, "",
        "Provider terms", null,
        "https://www.frankfurter.app/",
    ),
    Attribution(
        "AllRatesToday", R.string.about_service_currency_used, "",
        "Provider terms", null,
        "https://allratestoday.com/terms/#attribution",
    ),
    Attribution(
        "Coinbase, currency-api & CoinGecko", R.string.about_service_crypto_used, "",
        "Provider terms", null,
        "https://docs.cdp.coinbase.com/",
    ),
    Attribution(
        "Free Dictionary API", R.string.about_service_dictionary_used, "",
        "Provider terms", null,
        "https://dictionaryapi.dev/",
    ),
    Attribution(
        "Urban Dictionary", R.string.about_service_dictionary_used, "",
        "Provider terms", null,
        "https://www.urbandictionary.com/",
    ),
    Attribution(
        "Wiktionary & kaikki.org", R.string.about_service_wiktionary_used, "",
        "CC BY-SA 4.0 and GFDL", null,
        "https://en.wiktionary.org/wiki/Wiktionary:Copyrights",
    ),
    // Downloaded, not called: the Dictionary tool's offline dictionary (#665).
    Attribution(
        "Open English WordNet", R.string.about_service_oewn_used, "",
        "CC BY 4.0", null,
        "https://en-word.net/",
    ),
    Attribution(
        "Datamuse", R.string.about_service_synonyms_used, "",
        "Provider terms", null,
        "https://www.datamuse.com/api/",
    ),
    Attribution(
        "Hugging Face", R.string.about_service_models_used, "",
        "Per-model licence, accepted on the model's page", null,
        "https://huggingface.co/terms-of-service",
    ),
    Attribution(
        "Anthropic", R.string.about_service_byok_used, "",
        "Provider terms, under your own account", null,
        "https://www.anthropic.com/legal/consumer-terms",
    ),
    Attribution(
        "OpenAI", R.string.about_service_byok_used, "",
        "Provider terms, under your own account", null,
        "https://openai.com/policies/terms-of-use/",
    ),
    Attribution(
        "Google AI", R.string.about_service_byok_used, "",
        "Provider terms, under your own account", null,
        "https://ai.google.dev/terms",
    ),
    Attribution(
        "xAI", R.string.about_service_byok_used, "",
        "Provider terms, under your own account", null,
        "https://x.ai/legal/terms-of-service",
    ),
    Attribution(
        "DeepSeek", R.string.about_service_byok_used, "",
        "Provider terms, under your own account", null,
        "https://platform.deepseek.com/downloads/DeepSeek%20Open%20Platform%20Terms%20of%20Service.html",
    ),
    Attribution(
        "Brave Answers", R.string.about_service_byok_used, "",
        "Brave Search API terms, under your own account", null,
        "https://brave.com/search/api/",
    ),
    Attribution(
        "Privatemode AI", R.string.about_service_byok_used, "",
        "Privatemode terms, under your own account", null,
        "https://www.privatemode.ai/terms-of-service",
    ),
    // AiProvider.OPENAI_COMPATIBLE has no fixed endpoint: the address is typed
    // by the user, so the only honest attribution is that whatever they point
    // it at governs itself. The row still needs a destination (an empty URL
    // would throw out of openUri), so it goes to the docs page that explains
    // the escape hatch. Listed last so the named providers stay grouped.
    Attribution(
        "Any other OpenAI-compatible service", R.string.about_service_byok_used, "",
        "Terms of whichever service you point it at", null,
        "$DOCS_URL/tools/ai/#any-other-openai-compatible-service",
    ),
)

/**
 * "A good middle · Several languages", or "Not answered".
 *
 * Depth first, because it is the answer that changes the most: it decides how
 * many tools are pinned, how many wizard pages exist and whether the theme
 * gallery groups families. The privacy answer is left out — it wrote its
 * settings once and they are visible on the Privacy screen, so repeating it
 * here would imply this row still governs them.
 */
@Composable
private fun personaSummary(persona: OnboardingSettings): String {
    val depth = when (persona.personaDepth) {
        PersonaDepth.MINIMAL -> R.string.about_persona_depth_minimal
        PersonaDepth.BALANCED -> R.string.about_persona_depth_balanced
        PersonaDepth.POWER -> R.string.about_persona_depth_power
        PersonaDepth.UNSET -> return stringResource(R.string.about_persona_unset)
    }
    val languages = when (persona.personaLanguages) {
        PersonaLanguages.ONE -> R.string.about_persona_languages_one
        PersonaLanguages.MANY -> R.string.about_persona_languages_many
        PersonaLanguages.UNSET -> return stringResource(depth)
    }
    return stringResource(R.string.about_persona_value, stringResource(depth), stringResource(languages))
}

/**
 * The app's own interface language (#322). "System default" is the empty key
 * and follows the phone; the rest are every translation this build carries,
 * each named in itself with our name for it underneath.
 *
 * Choosing restarts the screen in the new language, so the selection read
 * below is fresh on every visit and needs no state of its own.
 */
@Composable
private fun AppLanguageSetting() {
    val context = LocalContext.current
    val uiLocale = LocalConfiguration.current.locales[0]
    val selected = remember { AppLanguage.selected(context).orEmpty() }
    val systemName = nativeLanguageName(AppLanguage.systemLocale().toLanguageTag())
    val systemLabel = stringResource(R.string.about_app_language_system, systemName)
    val options = remember(uiLocale, systemLabel) {
        val collator = java.text.Collator.getInstance(uiLocale)
        listOf("" to systemLabel) + AppLanguage.available
            .map { it to nativeLanguageName(it) }
            .sortedWith(compareBy(collator) { it.second })
    }
    ChoiceSetting(
        R.string.about_app_language_title,
        subtitle = stringResource(R.string.about_app_language_subtitle),
        info = stringResource(R.string.about_app_language_info),
        options = options,
        selected = selected,
        default = "",
        detail = { tag ->
            if (tag.isEmpty()) {
                null
            } else {
                languageNameIn(tag, uiLocale)
                    .takeIf { it != nativeLanguageName(tag) }
                    ?.let { ChoiceDetail(description = it) }
            }
        },
        // The chosen one again too: that retries a language that did not download.
        onChange = { tag -> AppLanguage.select(context, tag.ifEmpty { null }) },
    )
}

@Composable
internal fun AboutSettings(
    settings: LiveSettings,
    repository: SettingsRepository,
    persona: OnboardingSettings,
    onOpenLicenses: () -> Unit,
    onOpenSupporters: () -> Unit = {},
    onOpenLicenseText: (String) -> Unit,
    onOpenDebugLog: () -> Unit = {},
    onOpenStorage: () -> Unit = {},
    onOpenResources: () -> Unit = {},
    onOpenDebugInfo: () -> Unit = {},
    onOpenImportHub: () -> Unit = {},
    onOpenStatistics: () -> Unit = {},
    onOpenEggGame: () -> Unit = {},
    onReplayOnboarding: () -> Unit = {},
    /** Any other screen by its route: the credit overview (#1382) and the tool dashboard (#1397). */
    onOpenRoute: (String) -> Unit = {},
) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val flavor = BuildConfig.EDITION
    val channel = when {
        BuildConfig.ENABLE_PLAY_STORE -> " · Play Store"
        BuildConfig.ENABLE_FDROID -> " · F-Droid"
        else -> ""
    }

    // Read outside the click handlers: they are plain lambdas, not composables.
    val bugReportSubject = stringResource(R.string.about_bug_report_email_subject)

    SettingsGroup(
        stringResource(R.string.about_community_title),
        info = stringResource(R.string.about_community_body),
    ) {
        item { TelegramRow { uriHandler.openUri(Support.TELEGRAM_URL) } }
        item { SocialStrip() }
        item {
            NavRow(
                R.string.about_supporters_title,
                stringResource(R.string.about_supporters_subtitle),
                route = "supporters",
                onClick = onOpenSupporters,
            )
        }
    }

    // A tap on the version row copies it (#1600). It is also Android's old
    // secret: seven taps in a row open the keycap catcher, counted down from
    // the fourth. Only taps that follow on each other count, so copying the
    // version now and again never starts the countdown.
    var versionTaps by remember { mutableIntStateOf(0) }
    var lastVersionTap by remember { mutableLongStateOf(0L) }
    var versionTapToast by remember { mutableStateOf<Toast?>(null) }

    // The launcher's name for the app lives in PackageManager, not in
    // settings (see LauncherName), and nothing else changes it while this
    // screen is open, so one read per visit is the truth.
    var shortName by remember { mutableStateOf(LauncherName.isShort(context)) }
    var launcherShown by remember { mutableStateOf(LauncherName.isShown(context)) }
    // A TV home screen lists only the television alias, which this never
    // touches, so the switch would do nothing there.
    val television = remember(context) { context.isTelevision() }
    // Read out here because the group's builder below is not composable.
    val canDropLanguageSwitch = !AppLanguage.canChoose && languageSwitchCanBeDropped()

    SettingsGroup(
        stringResource(R.string.about_app_title),
        info = stringResource(R.string.about_free_software_body),
    ) {
        item {
            NavRow(
                R.string.about_version_title,
                listOfNotNull(
                    stringResource(
                        R.string.about_version_subtitle,
                        flavor,
                        BuildConfig.BUILD_TYPE,
                        channel,
                        BuildConfig.VERSION_CODE,
                    ),
                    // The source commit, so a screenshot of this row says
                    // exactly which code a report is about. Blank without git.
                    BuildConfig.GIT_COMMIT.takeIf { it.isNotEmpty() }?.let {
                        stringResource(R.string.about_version_commit, it, BuildConfig.GIT_COMMIT_DATE)
                    },
                ).joinToString("\n"),
                value = BuildConfig.VERSION_NAME,
                endIcon = Icons.Outlined.ContentCopy,
            ) {
                val now = SystemClock.uptimeMillis()
                versionTaps = if (now - lastVersionTap > VERSION_TAP_GAP_MS) 1 else versionTaps + 1
                lastVersionTap = now
                if (versionTaps < 4) copyVersionDetails(context, flavor, channel)
                when {
                    versionTaps >= 7 -> {
                        versionTaps = 0
                        versionTapToast?.cancel()
                        onOpenEggGame()
                    }
                    versionTaps >= 4 -> {
                        val left = 7 - versionTaps
                        versionTapToast?.cancel()
                        versionTapToast = Toast.makeText(
                            context,
                            context.resources.safeQuantityString(
                                R.plurals.egg_version_taps_body, left, left,
                            ),
                            Toast.LENGTH_SHORT,
                        ).also { it.show() }
                    }
                }
            }
        }
        item {
            // The installed version's notes, from the APK (see
            // InstalledReleaseNotes), so a changelog is one tap away on every
            // channel and not only while an update is on offer.
            var showNotes by remember { mutableStateOf(false) }
            if (showNotes) InstalledReleaseNotesDialog { showNotes = false }
            NavRow(
                R.string.update_action_notes,
                stringResource(R.string.about_whats_new_subtitle, BuildConfig.VERSION_NAME),
            ) { showNotes = true }
        }
        item(level = SettingLevel.STANDARD) {
            // The notes above, opened by themselves after an update (#730).
            var on by remember { mutableStateOf(NewSettings.showNotesAfterUpdate(context)) }
            ToggleSetting(
                R.string.about_notes_after_update_title,
                stringResource(R.string.about_notes_after_update_subtitle),
                on,
                default = true,
                info = stringResource(R.string.about_notes_after_update_info),
            ) {
                on = it
                NewSettings.setShowNotesAfterUpdate(context, it)
            }
        }
        item {
            // The bar that walks through what the latest update added (#970)
            // goes for good once it is closed; this brings it back, borders
            // and all, from the first one.
            val added = NewSettings.lastAdded
            NavRow(
                R.string.about_new_settings_title,
                if (added.isEmpty()) {
                    stringResource(R.string.about_new_settings_none)
                } else {
                    pluralStringResource(R.plurals.about_new_settings_subtitle, added.size, added.size)
                },
            ) {
                if (added.isEmpty()) {
                    Toast.makeText(context, R.string.about_new_settings_none, Toast.LENGTH_SHORT).show()
                } else {
                    NewSettings.replay(context)
                }
            }
        }
        item(level = SettingLevel.STANDARD) {
            // The walk above, without the new rows a switch that is off hides (#970).
            ToggleSetting(
                R.string.new_settings_skip_hidden_title,
                stringResource(R.string.new_settings_skip_hidden_subtitle),
                NewSettings.skipHidden,
                default = false,
                info = stringResource(R.string.new_settings_skip_hidden_info),
            ) { NewSettings.setSkipHidden(context, it) }
        }
        item(level = SettingLevel.STANDARD) {
            // The licence identifier and the copyright line travel verbatim.
            NavRow(R.string.about_licence_title, "MIT, © 2026 Wasi Master") {
                onOpenLicenseText("mit-wmkeyboard.txt")
            }
        }
        item(level = SettingLevel.STANDARD) {
            NavRow(
                R.string.about_source_title,
                SOURCE_URL.removePrefix("https://"),
            ) {
                uriHandler.openUri(SOURCE_URL)
            }
        }
    }

    // Directly under the version it is about. What it can offer depends on the
    // channel: a Play build hands off to the Play Store, a direct-download
    // build downloads and installs the new version itself, and an F-Droid
    // build points at F-Droid. A build with no update source reports
    // "unsupported" and this draws nothing.
    UpdateSettings(settings)

    // The screens people come back to: what the keyboard counted, what it
    // keeps and holds, and what to look at when something goes wrong. Above
    // the community and the settings-app switches, which are set once.
    SettingsGroup(stringResource(R.string.about_data_title)) {
        // Owned by the Statistics extension: gone with it.
        item(level = SettingLevel.STANDARD) {
            NavRow(
                R.string.statistics_title,
                stringResource(R.string.statistics_subtitle),
                route = "statistics",
                onClick = onOpenStatistics,
            )
        }
        item(level = SettingLevel.STANDARD) {
            NavRow(
                R.string.about_storage_title,
                stringResource(R.string.about_storage_subtitle),
                route = "storage",
                onClick = onOpenStorage,
            )
        }
        item(level = SettingLevel.STANDARD) {
            NavRow(
                R.string.about_resources_title,
                stringResource(R.string.about_resources_subtitle),
                route = "resources",
                onClick = onOpenResources,
            )
        }
        // What is left with each online service: none to ask in the offline build.
        item(visible = !OfflineBuild.isThisBuild, level = SettingLevel.STANDARD, waitsOnSetting = false) {
            NavRow(
                R.string.providers_credits_title,
                stringResource(R.string.providers_credits_subtitle),
                route = PROVIDER_CREDITS_ROUTE,
                onClick = { onOpenRoute(PROVIDER_CREDITS_ROUTE) },
            )
        }
        item(level = SettingLevel.STANDARD) {
            NavRow(
                R.string.tool_dashboard_title,
                stringResource(R.string.tool_dashboard_subtitle),
                route = TOOL_DASHBOARD_ROUTE,
                onClick = { onOpenRoute(TOOL_DASHBOARD_ROUTE) },
            )
        }
        item(visible = FeatureLibraryList.offered, level = SettingLevel.STANDARD, waitsOnSetting = false) { FeatureLibrariesNavRow() }
        item {
            NavRow(
                R.string.import_hub_title,
                stringResource(R.string.import_hub_subtitle),
                route = "import_hub",
                onClick = onOpenImportHub,
            )
        }
        item(level = SettingLevel.ADVANCED) {
            NavRow(
                R.string.about_diagnostics_title,
                stringResource(R.string.about_diagnostics_subtitle),
                route = "debug_log",
                onClick = onOpenDebugLog,
            )
        }
        item(level = SettingLevel.ADVANCED) {
            NavRow(
                R.string.about_debug_info_title,
                stringResource(R.string.about_debug_info_subtitle),
                route = "debug_info",
                onClick = onOpenDebugInfo,
            )
        }
    }

    SettingsGroup(
        stringResource(R.string.about_feedback_title),
        info = stringResource(R.string.about_feedback_body),
    ) {
        item {
            NavRow(
                R.string.about_report_bug_title,
                stringResource(R.string.about_report_bug_subtitle),
            ) {
                uriHandler.openUri(Support.ISSUES_URL)
            }
        }
        item {
            NavRow(
                R.string.feedback_open_title,
                stringResource(R.string.feedback_open_subtitle),
            ) { FeedbackForm.open() }
        }
        item {
            NavRow(R.string.about_email_developer_title, Support.EMAIL) {
                if (!Support.email(context, bugReportSubject, Support.bugReport())) {
                    Toast.makeText(
                        context,
                        context.safeString(R.string.about_no_email_app_error, Support.EMAIL),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    // Two more ways into the form, for whoever reports often (#1242).
    SettingsGroup(stringResource(R.string.feedback_shortcuts_group), level = SettingLevel.STANDARD) {
        item {
            ToggleSetting(
                R.string.feedback_shake_title,
                stringResource(R.string.feedback_shake_subtitle),
                settings.watch { it.feedbackShortcuts.shake },
                default = SettingsDefaults.feedbackShortcuts.shake,
                info = stringResource(R.string.feedback_shake_info),
            ) { scope.launch { repository.setFeedbackShake(it) } }
        }
        item {
            val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            ToggleSetting(
                R.string.feedback_screenshot_title,
                stringResource(
                    if (supported) R.string.feedback_screenshot_subtitle else R.string.feedback_screenshot_needs_14,
                ),
                supported && settings.watch { it.feedbackShortcuts.screenshot },
                enabled = supported,
                default = SettingsDefaults.feedbackShortcuts.screenshot,
                info = stringResource(R.string.feedback_screenshot_info),
            ) { scope.launch { repository.setFeedbackScreenshot(it) } }
        }
        item {
            ChoiceSetting(
                R.string.feedback_telegram_route_title,
                options = listOf(
                    TelegramFeedbackRoute.SHARE to stringResource(R.string.feedback_telegram_route_share),
                    TelegramFeedbackRoute.TOPIC to stringResource(R.string.feedback_telegram_route_topic),
                ),
                selected = settings.watch { it.feedbackShortcuts.telegramRoute },
                default = SettingsDefaults.feedbackShortcuts.telegramRoute,
                info = stringResource(R.string.feedback_telegram_route_info),
            ) { scope.launch { repository.setFeedbackTelegramRoute(it) } }
        }
    }

    // How this settings app looks and behaves: set once, rarely revisited,
    // so near the bottom. The launcher switches go last of all.
    SettingsGroup(stringResource(R.string.about_settings_app_title)) {
        // An English-only build has nothing to choose between, so the same
        // slot says so and offers the build with every language instead.
        if (AppLanguage.canChoose) {
            item { AppLanguageSetting() }
        } else {
            item {
                AllLanguagesRow(
                    settings,
                    extraLanguages = BuildConfig.TRANSLATED_LANGUAGE_COUNT,
                    englishName = nativeLanguageName("en"),
                )
            }
            item(visible = canDropLanguageSwitch, level = SettingLevel.ADVANCED, waitsOnSetting = false) { KeepEnglishOnlyRow() }
        }
        item(level = SettingLevel.STANDARD) {
            // The quiz answers still decide how many tools are pinned, how the
            // theme gallery is laid out and which pages the wizard even has,
            // and until this row existed there was nowhere in settings that
            // said so or showed what had been answered. Tapping goes to the
            // wizard, whose first question is this one.
            NavRow(
                R.string.about_persona_title,
                stringResource(R.string.about_persona_subtitle),
                value = personaSummary(persona),
                onClick = onReplayOnboarding,
            )
        }
        item(level = SettingLevel.STANDARD) {
            // The wizard's only way back in once it has been finished. A
            // replay never rewrites settings, so the row can promise that.
            NavRow(
                R.string.about_replay_onboarding_title,
                stringResource(R.string.about_replay_onboarding_subtitle),
                onClick = onReplayOnboarding,
            )
        }
        // How much of the settings app shows, and whether what it leaves
        // out is pointed at; see SettingsDepth.kt. Here, with the other rows
        // about the app itself, rather than on every page.
        item {
            val depth = LocalSettingsDepth.current
            ChoiceSetting(
                title = R.string.settings_depth_title,
                subtitle = stringResource(R.string.settings_depth_subtitle),
                info = stringResource(R.string.settings_depth_info),
                options = depthOptions(),
                selected = depth.depth,
                detail = { ChoiceDetail(depthDescription(it)) },
            ) { depth.change(it) }
        }
        item {
            ToggleSetting(
                R.string.settings_hidden_rows_title,
                stringResource(R.string.settings_hidden_rows_subtitle),
                settings.watch { it.appUi.hiddenSettingsRows },
                default = SettingsDefaults.appUi.hiddenSettingsRows,
                info = stringResource(R.string.settings_hidden_rows_info),
            ) { scope.launch { repository.setHiddenSettingsRows(it) } }
        }
        item {
            ToggleSetting(
                R.string.settings_switched_off_rows_title,
                stringResource(R.string.settings_switched_off_rows_subtitle),
                settings.watch { it.appUi.switchedOffRows },
                default = SettingsDefaults.appUi.switchedOffRows,
                info = stringResource(R.string.settings_switched_off_rows_info),
            ) { scope.launch { repository.setSwitchedOffRows(it) } }
        }
        // Rows the user hid themselves (#2015): the list of what is hidden,
        // with a way to bring any back; see SettingsHidden.kt.
        item { HiddenSettingsRow() }
        // The quick buttons beside search on every page (#1579).
        item {
            NavRow(
                R.string.top_bar_screen_title,
                stringResource(R.string.top_bar_nav_subtitle),
                route = TOP_BAR_ROUTE,
            ) { onOpenRoute(TOP_BAR_ROUTE) }
        }
        item {
            ToggleSetting(
                R.string.settings_also_under_title,
                stringResource(R.string.settings_also_under_subtitle),
                settings.watch { it.appUi.alsoUnderLine },
                default = SettingsDefaults.appUi.alsoUnderLine,
                info = stringResource(R.string.settings_also_under_info),
            ) { scope.launch { repository.setAlsoUnderLine(it) } }
        }
        // The pictures above a setting's explanation: how they arrive, and
        // the button that deletes the ones already here.
        item {
            HelpPicturesChoice()
            HelpPicturesDelete()
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.about_launcher_name_title,
                stringResource(R.string.about_launcher_name_subtitle),
                checked = shortName,
                info = stringResource(R.string.about_launcher_name_info),
                default = LauncherName.DEFAULT_SHORT,
                onChange = {
                    shortName = it
                    LauncherName.setShort(context, it)
                },
            )
        }
        item(visible = !television, level = SettingLevel.ADVANCED, waitsOnSetting = false) {
            ToggleSetting(
                R.string.about_launcher_shown_title,
                stringResource(R.string.about_launcher_shown_subtitle),
                checked = launcherShown,
                info = stringResource(R.string.about_launcher_shown_info),
                default = LauncherName.DEFAULT_SHOWN,
                onChange = {
                    launcherShown = it
                    LauncherName.setShown(context, it)
                },
            )
        }
    }

    SettingsGroup(stringResource(R.string.about_documentation_title)) {
        item {
            NavRow(
                R.string.about_user_guide_title,
                DOCS_URL.removePrefix("https://"),
            ) {
                uriHandler.openUri(DOCS_URL)
            }
        }
        item {
            NavRow(
                R.string.about_privacy_policy_title,
                stringResource(R.string.about_privacy_policy_subtitle),
            ) {
                uriHandler.openUri(PRIVACY_POLICY_URL)
            }
        }
        item(level = SettingLevel.ADVANCED) {
            // A web link to one setting, from the setting itself (#646). The
            // rows read the mode through LocalSettingLinks, so this row and
            // its own heading change the moment it is picked.
            ChoiceSetting(
                R.string.about_setting_links_title,
                subtitle = stringResource(R.string.about_setting_links_subtitle),
                info = stringResource(R.string.about_setting_links_info),
                options = listOf(
                    SettingLinkMode.OFF to stringResource(CommonR.string.common_off),
                    SettingLinkMode.HOLD to stringResource(R.string.about_setting_links_hold),
                    SettingLinkMode.BUTTON to stringResource(R.string.about_setting_links_button),
                ),
                selected = settings.watch { it.appUi.settingLinks },
                default = SettingsDefaults.appUi.settingLinks,
            ) { scope.launch { repository.setSettingLinks(it) } }
        }
    }

    SettingsGroup(stringResource(CommonR.string.common_share)) {
        item(visible = !BuildConfig.ENABLE_FDROID, waitsOnSetting = false) {
            NavRow(
                R.string.about_share_play_link,
                PLAY_STORE_URL.removePrefix("https://"),
            ) {
                shareLink(context, PLAY_STORE_URL)
            }
        }
        item(visible = !BuildConfig.ENABLE_PLAY_STORE, waitsOnSetting = false) {
            NavRow(
                R.string.about_share_fdroid_link,
                FDROID_URL.removePrefix("https://"),
            ) {
                shareLink(context, FDROID_URL)
            }
        }
        item(visible = !BuildConfig.ENABLE_PLAY_STORE, level = SettingLevel.ADVANCED, waitsOnSetting = false) {
            NavRow(
                R.string.about_share_github_link,
                SOURCE_URL.removePrefix("https://"),
            ) {
                shareLink(context, SOURCE_URL)
            }
        }
    }

    SettingsGroup(stringResource(R.string.about_third_party_title), level = SettingLevel.STANDARD) {
        item {
            NavRow(
                R.string.about_licences_title,
                stringResource(R.string.about_licences_subtitle),
                route = "licenses",
            ) { onOpenLicenses() }
        }
    }

    SettingsGroup(stringResource(R.string.about_word_lists_title), level = SettingLevel.ADVANCED) {
        item {
            NavRow(
                R.string.about_dictionaries_title,
                stringResource(R.string.about_dictionaries_subtitle),
            ) {}
        }
    }
}

@Composable
internal fun LicensesScreen(onOpenLicenseText: (String) -> Unit) {
    val uriHandler = LocalUriHandler.current

    SettingsGroup(
        stringResource(R.string.about_section_bundled_title),
        info = stringResource(R.string.about_licences_intro_body),
    ) {
        bundledAttributions.forEach { entry ->
            item {
                NavRow(entry.name, licenceRowSubtitle(entry)) {
                    if (entry.licenseAsset != null) onOpenLicenseText(entry.licenseAsset)
                    else uriHandler.openUri(entry.url)
                }
            }
        }
    }
    SettingsGroup(
        stringResource(R.string.about_section_data_packs_title),
        info = stringResource(R.string.about_data_packs_body),
    ) {
        dataPackAttributions.forEach { entry ->
            item {
                NavRow(entry.name, licenceRowSubtitle(entry)) {
                    if (entry.licenseAsset != null) onOpenLicenseText(entry.licenseAsset)
                    else uriHandler.openUri(entry.url)
                }
            }
        }
    }
    SettingsGroup(
        stringResource(R.string.about_section_services_title),
        info = stringResource(R.string.about_services_body),
    ) {
        serviceAttributions.forEach { entry ->
            item {
                val subtitle = stringResource(
                    R.string.about_service_row_subtitle,
                    stringResource(entry.usedRes),
                    entry.license,
                )
                NavRow(entry.name, subtitle) {
                    uriHandler.openUri(entry.url)
                }
            }
        }
    }
}

/** "What it is used for", then the copyright line and the licence name. */
@Composable
private fun licenceRowSubtitle(entry: Attribution): String = stringResource(
    R.string.about_licence_row_subtitle,
    stringResource(entry.usedRes),
    entry.copyright,
    entry.license,
)

/** Renders one bundled licence file verbatim. */
@Composable
internal fun LicenseTextScreen(assetName: String) {
    val context = LocalContext.current
    var text by remember(assetName) { mutableStateOf<String?>(null) }
    LaunchedEffect(assetName) {
        text = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open("licenses/$assetName").use { it.readBytes().decodeToString() }
            }.getOrElse { context.getString(R.string.about_licence_text_error) }
        }
    }
    Column(modifier = Modifier.padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(8.dp))
        // Licence texts are hard-wrapped at 80 columns; scroll sideways rather
        // than reflow, so the original layout stays intact.
        Text(
            text.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        )
    }
}

/**
 * One of the project's accounts, drawn as a brand tile in [SocialStrip].
 * [name] and [handle] are proper nouns and stay in English.
 */
private data class SocialLink(
    val name: String,
    val handle: String,
    val url: String,
    @DrawableRes val glyph: Int,
    /** The brand's own colour. Null for the black-and-white marks, which follow the theme. */
    val brand: Color?,
)

private val socialLinks = listOf(
    SocialLink("X", "@wmkeyboard", Support.X_URL, R.drawable.ic_brand_x, null),
    SocialLink("Reddit", "r/wmkeyboard", Support.REDDIT_URL, R.drawable.ic_brand_reddit, Color(0xFFFF4500)),
    SocialLink("Instagram", "@wmkeyboardapp", Support.INSTAGRAM_URL, R.drawable.ic_brand_instagram, Color(0xFFE4405F)),
    SocialLink("TikTok", "@wmkeyboard", Support.TIKTOK_URL, R.drawable.ic_brand_tiktok, null),
)

private val TelegramBlue = Color(0xFF26A5E4)

/**
 * The Telegram group, as the community group's lead row: a solid Telegram tile
 * where the house rows have a tinted one, so it reads as somewhere to go rather
 * than a setting, and a Join pill that says what the tap does. The pill is
 * drawn, not a second button: the whole row is the target, which keeps one
 * touch target per row the way every other row works.
 */
@Composable
private fun TelegramRow(onClick: () -> Unit) {
    val title = stringResource(R.string.about_telegram_title)
    WmRow(
        title = title,
        subtitle = stringResource(R.string.about_telegram_subtitle),
        highlightKey = R.string.about_telegram_title,
        leading = { BrandTile(R.drawable.ic_brand_telegram, TelegramBlue, size = WmIconTileSize) },
        trailing = {
            Surface(
                shape = CircleShape,
                color = TelegramBlue,
                contentColor = Color.White,
            ) {
                Text(
                    stringResource(R.string.about_telegram_join),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        },
        onClick = onClick,
    )
}

/**
 * "Follow WM Keyboard" and a tile per account, shared across the row's width so
 * four marks sit evenly on any phone. A tap opens the account (the platform's
 * app takes the link when it is installed); a long press copies the link
 * instead, for sharing it somewhere the app is not.
 */
@Composable
private fun SocialStrip() {
    val title = stringResource(R.string.about_follow_title)
    HighlightableRow(title, R.string.about_follow_title) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.about_follow_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                socialLinks.forEach { link ->
                    SocialTile(link, Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SocialTile(link: SocialLink, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val still = LocalReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && !still) 0.9f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "socialTile",
    )
    val description = stringResource(R.string.about_social_cd, link.name, link.handle)
    val copied = stringResource(R.string.about_link_copied)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(),
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    manager?.setPrimaryClip(ClipData.newPlainText(link.name, link.url))
                    // Android 13+ confirms a copy itself; a toast on top would say it twice.
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                    }
                },
                onClick = { uriHandler.openUri(link.url) },
            )
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(vertical = 8.dp),
    ) {
        BrandTile(
            link.glyph,
            link.brand ?: MaterialTheme.colorScheme.onSurface,
            glyphColor = if (link.brand == null) MaterialTheme.colorScheme.surface else Color.White,
            size = 52.dp,
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        )
        Spacer(Modifier.height(6.dp))
        Text(
            link.name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A brand mark on a solid circle of its own colour. */
@Composable
private fun BrandTile(
    @DrawableRes glyph: Int,
    color: Color,
    modifier: Modifier = Modifier,
    glyphColor: Color = Color.White,
    size: Dp,
) {
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(glyph),
            contentDescription = null,
            tint = glyphColor,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

/** The longest wait between two taps on the version row that still count as one run of them. */
private const val VERSION_TAP_GAP_MS = 2_000L

/**
 * What a bug report needs to name this build, as the version row shows it but
 * in English whatever the app's language: the person reading the report is
 * not the one who copied it.
 */
internal fun versionDetails(
    version: String,
    code: Int,
    edition: String,
    buildType: String,
    channel: String,
    commit: String,
    commitDate: String,
): String = listOfNotNull(
    "WM Keyboard $version",
    "$edition build ($buildType$channel), code $code",
    if (commit.isEmpty()) null else listOf("Commit $commit", commitDate).filter { it.isNotEmpty() }.joinToString(" · "),
).joinToString("\n")

/** Puts [versionDetails] on the clipboard, and says so where the system does not. */
private fun copyVersionDetails(context: Context, edition: String, channel: String) {
    val text = versionDetails(
        version = BuildConfig.VERSION_NAME,
        code = BuildConfig.VERSION_CODE,
        edition = edition,
        buildType = BuildConfig.BUILD_TYPE,
        channel = channel,
        commit = BuildConfig.GIT_COMMIT,
        commitDate = BuildConfig.GIT_COMMIT_DATE,
    )
    val copied = runCatching {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.about_version_title), text))
    }.isSuccess
    // Android 13 and later show their own confirmation for every copy.
    if (copied && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, R.string.about_version_copied, Toast.LENGTH_SHORT).show()
    }
}
