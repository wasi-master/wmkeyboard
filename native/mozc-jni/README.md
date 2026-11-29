# mozc-jni: the Mozc engine for Japanese

[Mozc](https://github.com/google/mozc) is Google's open-source Japanese
input method engine, the one inside Google Japanese Input and Gboard's
Japanese keyboard. This directory builds its converter into `libwmmozc.so`,
one shared library with a small JNI bridge, which the keyboard uses as an
optional engine for Japanese. Kotlin entry point:
`com.wasimaster.wmkeyboard.core.input.mozc.MozcNative` (in
`core/input/src/main`), driven by `MozcRuntime` and `MozcComposer`.

The built library is committed under `core/input/src/mozc/jniLibs/`, so the
app builds without an NDK or Bazel. It never ships inside an APK, though:
Play builds deliver it as the on-demand `:feature:mozc` split, and the GitHub
and F-Droid builds pin it in `assets/native/pins.tsv` under the `mozc` gate
and fetch it from the data repository's `natives` release when someone picks
Mozc. F-Droid deletes the committed copies and builds them with this script
(through `native/build-fdroid-libs.sh`), and so does the release workflow for
the reference APK. Rebuild after you change anything here:

```sh
ANDROID_NDK=/opt/homebrew/share/android-ndk native/mozc-jni/build.sh
```

Mozc builds with Bazel and nothing else, so this does too. The script
takes Bazel at the version Mozc names from `MOZC_BAZEL` or a `bazel` on
PATH (a bazelisk install serves: the pinned version and its SHA-256 are
exported for it), and otherwise, on macOS, fetches bazelisk at a pinned
release, checks its SHA-256 and has it fetch that Bazel, checked as well.
On Linux it builds Bazel from source instead: it fetches Bazel's
distribution archive, checks its SHA-256 and bootstraps it with the
archive's own `compile.sh` (a JDK 21 from `MOZC_JDK`, `JAVA_HOME` or
Debian's `openjdk-21-jdk-headless`, plus `zip`, `unzip`, a C++ compiler
and Python 3). That is the F-Droid path, since F-Droid takes no prebuilt
Bazel ([#964](https://github.com/wasi-master/wmkeyboard/issues/964)), and
the release workflow's reference build takes it too. Nothing prebuilt is
downloaded on that path: the bootstrapped Bazel runs on the JDK found, and
Mozc's build is told to use that JDK and the machine's `python3`
(`--tool_java_runtime_version=local_jdk`,
`--extra_toolchains=@rules_python//python/runtime_env_toolchains:all`)
rather than the JDK and Python that Bazel and rules_python would fetch.
Either way the script then clones Mozc at the pinned tag and checks the
commit, copies this directory into the checkout as the package
`src/wmkeyboard/`, and builds it with Mozc's own Android configuration
(`--config oss_android --config release_build`), the one Mozc's CI builds
`libmozc.so` with. Two edits to the checkout: the NDK is
linked where Mozc's `MODULE.bazel` looks for it, and the API level is set to
24, the keyboard's minimum, where Mozc leaves rules_android_ndk's 31. Bazel
fetches Mozc's module dependencies (Abseil, Protocol Buffers and the rules)
from the Bazel Central Registry, each checked against the hash in the
registry. One ABI takes about 15 minutes on an M-series Mac with nothing
else running; `WMKB_ABIS` narrows the build. The library is linked with
16 KB pages and exports only the `Java_…_MozcNative_*` functions. Bazel runs
every compile with paths relative to its execution root, so no path of the
build machine reaches the library.

`build.sh --data DIR` also builds Mozc's system dictionary, on the host,
since its generators run there, twice: `DIR/mozc.data` and
`DIR/mozc-extended.data`. The data repository publishes them as
`cjk/mozc/mozc-<version>-<extras>.data` and `…-extended.data`, and
`MozcData` pins them by SHA-256: the library opens one from the downloaded
CJK pack instead of carrying it, and it has to come from the same Mozc
release as the library, since its format is the library's.
`MOZC_DATA_ONLY=1` skips the libraries.

Neither of these two files is published yet. `MozcData` still pins
`mozc-3.35.6354.data`, Mozc's own dictionary without the additions.

### What the dictionaries add to Mozc's

Open-source Mozc ships placeholders where Google Japanese Input has internal
data (`docs/about_branding.md`): no web vocabulary, a collocation list of 40
lines, a suggestion filter of one. `extras/build_extras.py` makes open
stand-ins and packs them into one archive, which the data repository
publishes as `cjk/mozc/mozc-extras-<date>.tar.xz` and `build.sh` fetches at
its pinned checksum (`MOZC_EXTRAS=/path` takes a local one):

- `collocation.txt`, replacing the placeholder: bunsetsu pairs
  (`風邪をひく`, `肩がこる`) seen three or more times in the Leipzig Corpora
  Collection's `jpn-jp_web_2020_1M` (CC BY 4.0), cut into bunsetsu with
  MeCab and IPAdic (fugashi) the way Mozc's collocation rewriter looks them
  up: the left one whole, numbers removed, the right one's content word as
  written and, for a verb or adjective, in its dictionary form. Mozc's own
  sample pairs are kept: without them かぜをひく lost 風邪を to 風を.
- `suggestion_filter.txt`, replacing the placeholder: inappropriate-words-ja
  (MIT) less the words with an ordinary or medical use (`ORDINARY_WORDS`).
  Mozc never offers a filtered word as a completion. The data repository's
  `ja_offensive` list is not used: it holds 女, 王 and 曇り.
- `ut.tsv`, appended to `dictionary00.txt` for the extended dictionary only:
  about two million words from the Mozc UT dictionaries (jawiki,
  sudachidict, neologd, edict2, place-names, each at a pinned
  commit) that Mozc lacks, with merge-ut-dictionaries' cleaning and
  Wikipedia-title ranking and Mozc's id for a common noun. The GPL ones
  (skk-jisyo, alt-cannadic) are left out; users import those files
  themselves.

Postal codes need nothing: Mozc's open-source build fetches Japan
Post's files itself (`zip_code_ken_all` in `MODULE.bazel`).

The "Mozc dictionaries" workflow (`.github/workflows/mozc-dictionary.yml`, run
by hand) makes the archive and both dictionaries and uploads them. It then
checks them with `extras/check.py` against a stock build, and runs zenz
through the desktop build of the app's own `libwmllama`. By hand, the archive
is made with:

```sh
pip install fugashi ipadic
python3 native/mozc-jni/extras/build_extras.py --mozc-src MOZC/src --work /tmp/extras \
    --corpus jpn-jp_web_2020_1M-sentences.txt --out mozc-extras-<date>.tar.xz
```

The archive's `SOURCES.tsv` lists every input with its URL, SHA-256 and
licence.

## Provenance

| Component | Version | Licence |
|---|---|---|
| Mozc | `3.35.6354`, commit `0136c35782536cb43d710575c311cd4185982738` | BSD-3-Clause |
| Abseil | `20260107.1` (Mozc's `MODULE.bazel`) | Apache-2.0 |
| Protocol Buffers | `34.1` (Mozc's `MODULE.bazel`) | BSD-3-Clause |
| Bazel | `9.0.2`: on Linux bootstrapped from `bazel-9.0.2-dist.zip`, on macOS through bazelisk `1.30.0` | Apache-2.0, build tool only |
| Mozc dictionary | built from Mozc's `src/data` at the same commit: IPAdic, ICOT, the Okinawa dictionary, Japan Post's postal codes, and the Japanese usage dictionary Mozc's `MODULE.bazel` pins | see the notices |
| Dictionary additions | `mozc-extras-<date>.tar.xz`, made by `extras/build_extras.py` (see above) | CC BY-SA 4.0, CC BY 4.0, Apache-2.0, MIT, public domain; see the notices |

All unmodified but for the dictionary additions. The licences of all of it are in the app as
`app/src/main/assets/licenses/mozc-third-party.txt`.

No Android port of Mozc was used. The bridge is new code over Mozc's own
headers. Mozc's own `android/jni` target was read for how it opens a data
file, and its `EngineConverter` (`src/engine/engine_converter.cc`) for the
order of converter calls the bridge makes.

## Why the converter, not the session

Mozc's session layer, which its own `libmozc.so` exposes through one
protobuf-in, protobuf-out JNI call, keeps a candidate window, a keymap and a
state machine of its own, and the keyboard already has all three. More to the
point, neither the session's output nor `EngineConverter`'s says how much of
the reading a partial suggestion covers. `ConverterInterface` and its
`Segments` do: `Candidate::consumed_key_size` for a partial suggestion, each
segment's `key_len()` for a conversion. That is what the keyboard's prefix
commit needs, so the bridge (`mozc_bridge.cc`) calls the converter directly,
in the order `EngineConverter` does, and keeps one `Segments` across calls
for its history: that is Mozc's context for what comes next, and what its
learning reads when a conversion is finished.

## Contract with Kotlin

Readings go in as hiragana. Romaji the keyboard has not turned into kana yet
go in last as romaji, through Mozc's own table, so its prediction expands
them (`h` to は, ひ, ふ…). Every length that comes back is in characters of
that reading; the Kotlin side maps them back to buffer characters through
the spans of the keyboard's own transducer. Strings cross as UTF-16.

- `nativeStart(dataFile, userDir)` / `nativeStop()`: open Mozc on a
  `mozc.data` with its history under `userDir`, and close it, writing the
  history out.
- `nativeSuggest(reading, preceding, limit, info)`: the typing list, Mozc's
  mobile prediction with partial suggestions.
- `nativeConvert(reading, preceding, ops, limit, info)`: the reading by
  segments, after replaying `ops` (resize the focused segment by one, move
  the focus by one) from Mozc's own split, with the focused segment's
  candidates.
- `nativePredict(preceding, limit, info)`: zero-query suggestions.
- `nativeCommit*`: re-run the same call, then commit candidate `id` the way
  `EngineConverter` would, and finish the conversion so Mozc learns it.
- `nativeSync()`: write the learnt history out. `nativeClearHistory()`
  forgets it.

The menu calls fill `info` with the counts and the focused segment, then
each candidate's id and consumed length, and return the candidate texts
followed by each segment's reading and best text.

## Testing on a desktop

`host-test.sh` builds `mozc_host_test`, which drives `mozc_bridge.cc`
against a real `mozc.data`, the same JNI library for a desktop JVM, and
`mozc.data` itself.

```sh
printf 'suggest きょうはいいてんき\nconvert きょうはいいてんき 1\n' \
    | mozc_host_test mozc.data /tmp/mozc-user
```

prints the typing list for きょうはいいてんき with how much of the reading
each candidate covers, then the reading split into segments with the first
one widened by a character.
