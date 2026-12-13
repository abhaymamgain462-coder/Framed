package com.example.data.model

import com.squareup.moshi.JsonClass
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class HslColorBand(val displayName: String, val centerHue: Float, val swatchHex: Long) {
    RED("Red", 0f, 0xFFE5484D),
    ORANGE("Orange", 30f, 0xFFF76B15),
    YELLOW("Yellow", 60f, 0xFFF5C438),
    GREEN("Green", 120f, 0xFF30A46C),
    AQUA("Aqua", 180f, 0xFF12A594),
    BLUE("Blue", 230f, 0xFF3B82F6),
    PURPLE("Purple", 275f, 0xFF8E4EC6),
    MAGENTA("Magenta", 320f, 0xFFD6409F)
}

@JsonClass(generateAdapter = true)
data class HslChannel(
    val band: String,
    val hue: Float = 0f,         // -1f..1f (-30..+30 deg)
    val saturation: Float = 0f,  // -1f..1f
    val luminance: Float = 0f    // -1f..1f
)

@JsonClass(generateAdapter = true)
data class GradeWheel(
    val hue: Float = 0f,         // 0..360 deg
    val saturation: Float = 0f   // 0..1
)

@JsonClass(generateAdapter = true)
data class ColorGrading(
    val shadows: GradeWheel = GradeWheel(),
    val midtones: GradeWheel = GradeWheel(),
    val highlights: GradeWheel = GradeWheel()
)

@JsonClass(generateAdapter = true)
data class ToneCurves(
    val luma: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val red: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val green: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val blue: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
)

@JsonClass(generateAdapter = true)
data class RgbCalibration(
    val redHue: Float = 0f,
    val redSat: Float = 0f,
    val greenHue: Float = 0f,
    val greenSat: Float = 0f,
    val blueHue: Float = 0f,
    val blueSat: Float = 0f
)

enum class LightLeakStyle(val id: String, val label: String) {
    NONE("NONE", "None"),
    WARM_LEFT("WARM_LEFT", "Warm Edge"),
    AMBER_BURN("AMBER_BURN", "Amber Burn"),
    PRISM_EDGE("PRISM_EDGE", "Prism Flare"),
    ROSE_FLARE("ROSE_FLARE", "Rose Halide")
}

enum class FrameStyle(val id: String, val label: String) {
    PLAIN("PLAIN", "Plain"),
    WHITE("WHITE", "White"),
    PAPER("PAPER", "Paper"),
    BLACK("BLACK", "Black"),
    NEGATIVE("NEGATIVE", "Negative"),
    SPECS("SPECS", "Specs")
}

@JsonClass(generateAdapter = true)
data class EditRecipe(
    val lookId: String = "Original",
    // Tab 2: Adjust - Light
    val exposure: Float = 0f,       // -2.0 .. 2.0 EV
    val contrast: Float = 0f,       // -1.0 .. 1.0
    val highlights: Float = 0f,     // -1.0 .. 1.0
    val shadows: Float = 0f,        // -1.0 .. 1.0
    val whites: Float = 0f,         // -1.0 .. 1.0
    val blacks: Float = 0f,         // -1.0 .. 1.0
    val fade: Float = 0f,           // 0.0 .. 1.0
    val temperature: Float = 0f,    // -1.0 .. 1.0
    val tint: Float = 0f,           // -1.0 .. 1.0
    val saturation: Float = 0f,     // -1.0 .. 1.0 (for monochrome / muted stocks)
    // Tab 2: Adjust - Color
    val hslChannels: List<HslChannel> = defaultHslChannels(),
    val colorGrading: ColorGrading = ColorGrading(),
    val toneCurves: ToneCurves = ToneCurves(),
    val rgbCalibration: RgbCalibration = RgbCalibration(),
    // Tab 3: Effects
    val grainAmount: Float = 0f,       // 0..1
    val grainSize: Float = 1.2f,       // 0.5..3.0
    val grainRoughness: Float = 0.45f, // 0..1
    val halation: Float = 0f,          // 0..1
    val glow: Float = 0f,              // 0..1
    val lightLeakStyle: String = LightLeakStyle.NONE.id,
    val lightLeakIntensity: Float = 0f,// 0..1
    val dustScratches: Float = 0f,     // 0..1
    val motionBlur: Float = 0f,        // 0..1
    val vignette: Float = 0f,          // 0..1
    // Tab 4: Frames & Finishing
    val frameStyle: String = FrameStyle.PLAIN.id,
    val dateStampEnabled: Boolean = false,
    val dateStampText: String = formatFilmDateStamp(System.currentTimeMillis())
) {
    fun hslFor(band: HslColorBand): HslChannel =
        hslChannels.firstOrNull { it.band == band.name } ?: HslChannel(band.name)

    fun withUpdatedHsl(band: HslColorBand, transform: (HslChannel) -> HslChannel): EditRecipe {
        val current = if (hslChannels.size == HslColorBand.entries.size) hslChannels else defaultHslChannels()
        return copy(
            hslChannels = current.map { ch ->
                if (ch.band == band.name) transform(ch) else ch
            }
        )
    }
}

fun defaultHslChannels(): List<HslChannel> =
    HslColorBand.entries.map { HslChannel(band = it.name) }

fun formatFilmDateStamp(timestampMillis: Long): String {
    val formatter = SimpleDateFormat("''yy MM dd", Locale.US)
    return formatter.format(Date(timestampMillis))
}

@JsonClass(generateAdapter = true)
data class ExifMetadata(
    val focalLengthMm: String = "24mm",
    val aperture: String = "f/1.8",
    val shutterSpeed: String = "1/125s",
    val iso: String = "ISO 100",
    val deviceModel: String = "FRAMED OPTICS",
    val dateTakenMillis: Long = System.currentTimeMillis(),
    val width: Int = 0,
    val height: Int = 0,
    val isRaw: Boolean = false
) {
    fun formattedSpecsLine(): String =
        "$focalLengthMm  ·  $aperture  ·  $shutterSpeed  ·  $iso"
}
