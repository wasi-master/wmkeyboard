pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
// Convention plugins (per-module type-resolved detekt).
includeBuild("build-logic")

val localProperties = java.util.Properties()
file("local.properties").takeIf { it.exists() }?.inputStream()?.use(localProperties::load)

// Same precedence as `flag()` in app/build.gradle.kts: -P, then
// local.properties, then the environment, then the default.
fun wmkbFlag(name: String, env: String, default: Boolean): Boolean =
    (providers.gradleProperty(name).orNull
        ?: localProperties.getProperty(name)
        ?: System.getenv(env)
        ?: default.toString()).toBoolean()

// The BOOX repository is present only for an explicitly enabled non-Play
// build; ordinary and F-Droid resolution never contacts it.
val onyxPen = wmkbFlag("wmkb.enableOnyxPen", "WMKB_ENABLE_ONYX_PEN", default = false) &&
    !wmkbFlag("wmkb.enablePlayStore", "WMKB_ENABLE_PLAY_STORE", default = false)

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // The Google Home APIs SDK, unpacked under feature/ime/libs/googlehome/m2
        // (see the README there): only its two artifacts come from here.
        // F-Droid's recipe deletes from this val to the brace that closes
        // `run`: its scanner reads this file as text and refuses any repository
        // it does not know, so every optional one belongs inside.
        val googleHomeM2 = rootDir.resolve("feature/ime/libs/googlehome/m2")
        run {
            if (googleHomeM2.isDirectory) {
                maven {
                    url = uri(googleHomeM2)
                    content {
                        includeModule("com.google.android.gms", "play-services-home")
                        includeModule("com.google.android.gms", "play-services-home-types")
                    }
                }
            }
            if (onyxPen) {
                maven {
                    url = uri("https://repo.boox.com/repository/maven-public/")
                    content {
                        includeGroup("com.onyx.android.sdk")
                        // Legacy runtime dependencies mirrored by Onyx's repository.
                        includeModule("pub.devrel", "easypermissions")
                        includeModule("com.tencent", "mmkv")
                    }
                }
            }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "WM Keyboard"
include(":app")

// Library modules, layered bottom-up. :core:config carries the build flags and
// API keys every library reads; :core:common the shared utilities; the rest are
// one feature area each. :feature:* sit above :core:settings (they read the
// settings repository), :feature:ime is the keyboard runtime itself.
include(":core:config")
include(":core:common")
include(":core:language")
include(":core:input")
include(":core:keyman")
include(":core:prediction")
include(":core:emoji")
include(":core:theme")
include(":core:icons")
include(":core:tools")
include(":core:kdeconnect")
include(":core:send")
include(":core:homeassistant")
include(":core:smarthome")
include(":core:content")
include(":core:addons")
include(":core:voice")
include(":core:settings")
include(":core:feedback")
include(":core:plugins")
include(":core:intelligence")
include(":core:shell")
include(":feature:tools")
include(":feature:addons")
include(":feature:ime")
// The on-demand gates' Play modules (`:feature:<id>` for every gate of
// native/gates.json with a `play` entry), Play channel only: :app adds the
// same modules to `dynamicFeatures` (the wmkeyboard.native-gates convention).
// A dynamic-feature module that no app registers cannot resolve its own
// `featureName`, so including them unconditionally breaks every non-Play build
// the moment an unqualified task name (`assembleDebug`, and so the whole of
// CI) fans out across every project. They are therefore in the build only
// when the channel that consumes them is. Developers who want them in the IDE
// have wmkb.enablePlayStore=true in local.properties already, since that is
// what building for Play needs.
if (wmkbFlag("wmkb.enablePlayStore", "WMKB_ENABLE_PLAY_STORE", default = false)) {
    @Suppress("UNCHECKED_CAST")
    val gates = (groovy.json.JsonSlurper().parse(file("native/gates.json")) as Map<String, Any?>)["gates"] as List<Map<String, Any?>>
    for (gate in gates) {
        if (gate["play"] == null) continue
        // A gate the build switches off has no module either: the NPU
        // runtime unless wmkb.enableNpu (the flag :core:config reads), the
        // Google Home APIs unless their SDK is unpacked under
        // feature/ime/libs/googlehome (no flag: the SDK being there is the
        // decision).
        val by = gate["enabledBy"] as Map<*, *>?
        if (by != null) {
            val dir = by["requiresDir"] as String?
            if (dir != null && !file(dir).isDirectory) continue
            val flag = by["flag"] as String?
            if (flag != null && !wmkbFlag(flag, by["env"] as String, by["default"] as Boolean)) continue
        }
        include(":feature:${gate["id"]}")
    }
}
// Macrobenchmarks and the baseline profile generator (-Pwmkb.benchmark=true).
// Out of the ordinary build for two reasons. Applying the baselineprofile
// plugin to :app adds two build types to every flavour pair, which every
// configuration, analyser and `./gradlew tasks` then pays for. And this
// module's tests install a release-like build over the app on whichever
// device is connected, which nobody should get by running a task on a whim.
if (wmkbFlag("wmkb.benchmark", "WMKB_BENCHMARK", default = false)) include(":benchmark")
// Host-side dictionary compiler: turns dictionaries-src/*.txt into the .wmdict
// binary assets at build time, sharing the app's own trie/codec sources so the
// written format can never drift from the reader.
include(":tools:dictc")
// Konsist architecture rules over the whole source tree (tests only).
include(":tools:architecture")

// SLIM fork: build-time patches (the tool sets, the language picker, the RU
// word list). Applied from slim/slim-patches.gradle.kts while wmkb.slim is on;
// the flag off gives a fully stock build.
if (wmkbFlag("wmkb.slim", "WMKB_SLIM", default = true)) {
    // Resolve the patch script once, relative to the settings script
    // (i.e. the repository root). Inside `gradle.beforeProject` the
    // receiver is the target Project, so a bare `file(...)` there would
    // resolve against the module directory (app/slim/...) and miss.
    val slimPatchScript = file("slim/slim-patches.gradle.kts")
    require(slimPatchScript.exists()) {
        "slim patch script not found: ${slimPatchScript.absolutePath}"
    }
    gradle.beforeProject {
        if (
            project.path == ":app" ||
            project.path == ":core:common" ||
            project.path == ":core:language" ||
            project.path == ":core:settings" ||
            project.path == ":feature:ime"
        ) {
            project.apply(from = slimPatchScript)
        }
    }
}
