package com.wasimaster.wmkeyboard.core.media

import android.media.MediaCodecInfo
import android.os.Build

/**
 * Whether [info] runs on the CPU rather than the phone's video hardware.
 * Software decoders are the ones that reliably hand a frame back as YUV
 * planes that can be read.
 */
internal fun isSoftwareCodec(info: MediaCodecInfo): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        info.isSoftwareOnly
    } else {
        info.name.startsWith("OMX.google.") || info.name.startsWith("c2.android.")
    }
