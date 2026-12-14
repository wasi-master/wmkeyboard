package com.wasimaster.wmkeyboard.app

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Mic
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.core.voice.MicCapture
import com.wasimaster.wmkeyboard.core.voice.VoiceMics
import com.wasimaster.wmkeyboard.core.voice.WhisperRecorder
import com.wasimaster.wmkeyboard.core.voice.whisper.WhisperMel
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Test the microphone (#1722): a few seconds recorded the way dictation
 * records them, with the audio source and the gain set
 * above, then how loud the speech was and whether it clipped. Nothing is
 * kept or sent; the samples are measured and dropped. A cheap way to see
 * what a change to those settings does before dictating with it.
 */
@Composable
internal fun VoiceMicTestRow(settings: LiveSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var recorder by remember { mutableStateOf<WhisperRecorder?>(null) }
    var level by remember { mutableFloatStateOf(0f) }
    var result by remember { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.voice_mic_test_failed)
    val denied = stringResource(R.string.voice_mic_test_denied)
    val fellBack = stringResource(R.string.voice_mic_test_fell_back)
    val res = context.resources

    // Leaving the screen mid-test lets go of the microphone.
    DisposableEffect(Unit) {
        onDispose { recorder?.let { r -> Thread { r.stop() }.start() } }
    }

    fun run() {
        val bar = settings.value.voiceBar
        val capture = MicCapture.of(bar.micSource, bar.micGainDb)
        val rec = WhisperRecorder(
            onLevel = { level = it },
            onMaxReached = {},
            preferredDevice = VoiceMics.deviceFor(context, bar.mic),
            maxSeconds = TEST_SECONDS,
            capture = capture,
        )
        result = null
        if (!rec.start()) {
            result = failed
            return
        }
        recorder = rec
        scope.launch {
            delay(TEST_SECONDS * 1000L + 200L)
            val clip = withContext(Dispatchers.IO) { rec.stop() }
            if (recorder !== rec) return@launch
            recorder = null
            level = 0f
            val verdict = MicTestVerdict.of(clip)
            val text = when (verdict.kind) {
                MicTestVerdict.Kind.CLIPPING -> res.safeString(R.string.voice_mic_test_clipping, verdict.peakDb)
                MicTestVerdict.Kind.SILENT -> res.getString(R.string.voice_mic_test_silent)
                MicTestVerdict.Kind.QUIET -> res.safeString(R.string.voice_mic_test_quiet, verdict.speechDb)
                MicTestVerdict.Kind.GOOD -> res.safeString(R.string.voice_mic_test_good, verdict.speechDb, verdict.peakDb)
            }
            result = if (rec.sourceUsed != capture.source) "$text $fellBack" else text
        }
    }

    val grant = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            run()
        } else {
            result = denied
        }
    }
    val testing = recorder != null
    WmRow(
        title = stringResource(R.string.voice_mic_test_title),
        subtitle = when {
            testing -> stringResource(R.string.voice_mic_test_running)
            else -> result ?: stringResource(R.string.voice_mic_test_subtitle)
        },
        icon = Icons.Outlined.Mic,
        highlightKey = R.string.voice_mic_test_title,
        supporting = if (testing) {
            {
                LinearProgressIndicator(
                    progress = { level },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            }
        } else {
            null
        },
        trailing = {
            TextButton(
                enabled = !testing,
                onClick = {
                    val mic = Manifest.permission.RECORD_AUDIO
                    if (context.checkSelfPermission(mic) == PackageManager.PERMISSION_GRANTED) run() else grant.launch(mic)
                },
            ) { Text(stringResource(R.string.voice_mic_test_action)) }
        },
    )
}

/** How long [VoiceMicTestRow] records. */
private const val TEST_SECONDS = 5

/** What a test clip says about the microphone: how loud its speech was, and its loudest sample. */
internal class MicTestVerdict(val kind: Kind, val speechDb: Int, val peakDb: Int) {
    enum class Kind { SILENT, QUIET, GOOD, CLIPPING }

    companion object {
        /** 100 ms at 16 kHz, the chunk the level is measured over. */
        private const val CHUNK = WhisperMel.SAMPLE_RATE / 10

        /** A peak this close to full scale is a clipped sample. */
        private const val CLIP_LEVEL = 0.99f

        /** Speech under this (dBFS) is hard for a model to hear; under [SILENT_DB] there was none. */
        private const val QUIET_DB = -32
        private const val SILENT_DB = -50

        fun of(clip: FloatArray): MicTestVerdict {
            if (clip.isEmpty()) return MicTestVerdict(Kind.SILENT, SILENT_DB, SILENT_DB)
            var peak = 0f
            for (s in clip) peak = maxOf(peak, abs(s))
            // The level of the loudest tenth of the clip: the speech, not
            // the pauses around it.
            val levels = FloatArray((clip.size + CHUNK - 1) / CHUNK) { index ->
                val from = index * CHUNK
                val to = minOf(from + CHUNK, clip.size)
                var sum = 0.0
                for (i in from until to) sum += (clip[i] * clip[i]).toDouble()
                sqrt(sum / (to - from)).toFloat()
            }
            levels.sortDescending()
            val speech = levels[(levels.size / 10).coerceAtMost(levels.size - 1)]
            val speechDb = db(speech)
            val peakDb = db(peak)
            val kind = when {
                peak >= CLIP_LEVEL -> Kind.CLIPPING
                speechDb < SILENT_DB -> Kind.SILENT
                speechDb < QUIET_DB -> Kind.QUIET
                else -> Kind.GOOD
            }
            return MicTestVerdict(kind, speechDb, peakDb)
        }

        private fun db(amplitude: Float): Int =
            if (amplitude <= 0f) -99 else (20 * log10(amplitude.toDouble())).roundToInt().coerceAtLeast(-99)
    }
}
