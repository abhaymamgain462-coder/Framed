package com.example.camera

import androidx.camera.core.ImageCapture

enum class AspectRatioMode(val label: String, val ratioWidth: Float, val ratioHeight: Float) {
    RATIO_3_4("3:4", 3f, 4f),
    RATIO_4_5("4:5", 4f, 5f),
    RATIO_1_1("1:1", 1f, 1f),
    RATIO_9_16("9:16", 9f, 16f);

    fun next(): AspectRatioMode {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }
}

enum class FlashModeOption(val label: String, val cameraXMode: Int) {
    OFF("Off", ImageCapture.FLASH_MODE_OFF),
    AUTO("Auto", ImageCapture.FLASH_MODE_AUTO),
    ON("On", ImageCapture.FLASH_MODE_ON);

    fun next(): FlashModeOption {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }
}

data class ProManualState(
    val isDrawerOpen: Boolean = false,
    val isManualExposure: Boolean = false,
    val iso: Int = 200,
    val minIso: Int = 50,
    val maxIso: Int = 3200,
    val shutterSpeedNs: Long = 10_000_000L, // 1/100s
    val minShutterNs: Long = 125_000L,      // 1/8000s
    val maxShutterNs: Long = 500_000_000L,  // 1/2s
    val evIndex: Int = 0,
    val minEvIndex: Int = -6,
    val maxEvIndex: Int = 6,
    val evStep: Float = 0.333f
) {
    val evDisplayValue: Float get() = evIndex * evStep

    fun formattedShutter(): String {
        val seconds = shutterSpeedNs / 1_000_000_000.0
        return if (seconds >= 0.5) {
            String.format(java.util.Locale.US, "%.1fs", seconds)
        } else {
            val denom = (1.0 / seconds.coerceAtLeast(1e-5)).toInt().coerceAtLeast(1)
            "1/${denom}s"
        }
    }

    fun formattedEv(): String {
        val v = evDisplayValue
        return if (v >= 0f) String.format(java.util.Locale.US, "+%.1f", v)
        else String.format(java.util.Locale.US, "%.1f", v)
    }
}

data class ZoomCapabilities(
    val minZoom: Float = 0.5f,
    val maxZoom: Float = 5f,
    val currentZoom: Float = 1f,
    val hasHardwareUltraWide: Boolean = false
) {
    val presetZooms: List<Float>
        get() {
            val base = buildList {
                if (minZoom <= 0.65f) add(0.5f)
                add(1f)
                if (maxZoom >= 2f) add(2f)
                if (maxZoom >= 4.5f) add(5f) else if (maxZoom > 2.4f) add(maxZoom)
            }
            return base.distinct()
        }
}

data class TapFocusEvent(
    val x: Float,
    val y: Float,
    val timestamp: Long = System.currentTimeMillis()
)

data class SensorOpticsInfo(
    val focalLengthMm: Float = 24f,
    val aperture: Float = 1.8f,
    val isRawSupported: Boolean = false
)
