package com.wasimaster.wmkeyboard.core.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File

/**
 * The phone's GPU, as far as the GPU builds of llama.cpp and whisper.cpp care:
 * an Adreno takes their OpenCL builds (Qualcomm's backend, which refuses every
 * other GPU), anything else with a Vulkan 1.2 driver takes their Vulkan builds
 * (Mali, Xclipse, PowerVR).
 */
object PhoneGpu {

    /** What the package manager reports for Vulkan 1.2, `VK_MAKE_API_VERSION(0, 1, 2, 0)`. */
    private const val VULKAN_1_2 = 0x402000

    /** And for Vulkan 1.1. */
    private const val VULKAN_1_1 = 0x401000

    /**
     * An Adreno GPU: the kgsl device node Qualcomm's driver makes, or the chip
     * maker Android reports.
     */
    val adreno: Boolean by lazy {
        File("/dev/kgsl-3d0").exists() ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && Build.SOC_MANUFACTURER.equals("QTI", ignoreCase = true)) ||
            Build.HARDWARE.equals("qcom", ignoreCase = true)
    }

    /** What the system reports for Vulkan, each version asked for once, when a GPU build is first considered. */
    private class Vulkan(private val context: Context) {
        val has12 by lazy { reports(VULKAN_1_2) }
        val has11 by lazy { reports(VULKAN_1_1) }

        /** True for [version] or anything newer. */
        private fun reports(version: Int): Boolean = runCatching {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, version)
        }.getOrDefault(false)
    }

    @Volatile
    private var reported: Vulkan? = null

    /**
     * Called once per process from `Application.onCreate`, and asks the system
     * nothing yet: that runs on the main thread, and most starts never need
     * the answer. Until then [vulkan] is false, so no Vulkan build is offered
     * before the phone has said it can run one.
     */
    fun attach(context: Context) {
        reported = Vulkan(context.applicationContext ?: context)
    }

    /**
     * A GPU other than an Adreno whose driver speaks Vulkan 1.2, the version
     * ggml's Vulkan backend needs: the phones the Vulkan builds are for.
     */
    val vulkan: Boolean get() = !adreno && reported?.has12 == true

    /** Any GPU, Adreno included, whose driver speaks Vulkan 1.1: ExecuTorch's Vulkan backend. */
    val vulkan11: Boolean get() = reported?.has11 == true
}
