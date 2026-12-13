package com.example.ui.lab

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EditRecipe
import com.example.data.model.ExifMetadata
import com.example.data.model.FilmPresets
import com.example.data.model.FrameStyle
import com.example.data.model.GradeWheel
import com.example.data.model.HslColorBand
import com.example.data.model.LightLeakStyle
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DateStampOrange
import com.example.ui.theme.ElevatedGraphite
import com.example.ui.theme.GlassHighlight
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MachinedGraphite
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.Obsidian
import com.example.ui.theme.ReticleGold
import com.example.ui.theme.WarmSilver
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * LOOKS TAB:
 * Horizontal scrolling carousel of small vertical photo preview cards showing live
 * miniature developed previews of the photo with tiny uppercase monospace names centered underneath.
 */
@Composable
fun LooksTabContent(
    activeLookId: String,
    lookThumbnails: Map<String, Bitmap>,
    fallbackThumb: Bitmap?,
    onSelectLook: (String) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(142.dp)
            .testTag("looks_carousel")
    ) {
        items(FilmPresets.allLooks, key = { it.id }) { preset ->
            val selected = preset.id == activeLookId
            val previewBmp = lookThumbnails[preset.id] ?: fallbackThumb

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(66.dp)
                    .clickable { onSelectLook(preset.id) }
                    .testTag("look_preset_${preset.id.lowercase()}")
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 86.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(MachinedGraphite)
                        .border(
                            width = if (selected) 1.6.dp else 0.75.dp,
                            color = if (selected) ReticleGold else HairlineBorder,
                            shape = RoundedCornerShape(5.dp)
                        )
                ) {
                    if (previewBmp != null) {
                        val imgBmp = remember(previewBmp) { previewBmp.asImageBitmap() }
                        Image(
                            bitmap = imgBmp,
                            contentDescription = preset.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(preset.accentHex).copy(alpha = 0.5f),
                                            Obsidian
                                        )
                                    )
                                )
                        )
                    }
                }
                Spacer(Modifier.height(7.dp))
                Text(
                    text = preset.displayName.uppercase(Locale.US),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    fontSize = 10.sp,
                    letterSpacing = 0.7.sp,
                    color = if (selected) CrispWhite else MutedSteel,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * ADJUST TAB:
 * Flat plain-text sub-tabs (Light, HSL, Grading, Curves, RGB) with minimalist
 * fine-tick analog ruler sliders — zero bulky Material slider thumbs.
 */
@Composable
fun AdjustTabContent(
    recipe: EditRecipe,
    onUpdateRecipe: ((EditRecipe) -> EditRecipe) -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) } // 0 Light, 1 HSL, 2 Grading, 3 Curves, 4 RGB
    val subTabs = listOf("Light", "HSL", "Grading", "Curves", "RGB")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(142.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            subTabs.forEachIndexed { idx, label ->
                val selected = subTab == idx
                Text(
                    text = label,
                    fontFamily = InterFontFamily,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    fontSize = 11.sp,
                    color = if (selected) ReticleGold else MutedSteel,
                    modifier = Modifier
                        .clickable { subTab = idx }
                        .padding(vertical = 2.dp)
                        .testTag("adjust_subtab_${label.lowercase()}")
                )
            }
        }

        when (subTab) {
            0 -> LightFineTickEditor(recipe, onUpdateRecipe)
            1 -> HslFineTickEditor(recipe, onUpdateRecipe)
            2 -> ColorGradingMinimalEditor(recipe, onUpdateRecipe)
            3 -> ToneCurvesMinimalEditor(recipe, onUpdateRecipe)
            4 -> RgbCalibrationFineTickEditor(recipe, onUpdateRecipe)
        }
    }
}

private data class DialParam(
    val id: String,
    val label: String,
    val value: Float,
    val range: ClosedFloatingPointRange<Float>,
    val defaultValue: Float = 0f,
    val formatter: (Float) -> String = { String.format(Locale.US, "%+.0f", it * 100f) },
    val apply: (EditRecipe, Float) -> EditRecipe
)

@Composable
private fun LightFineTickEditor(
    recipe: EditRecipe,
    onUpdateRecipe: ((EditRecipe) -> EditRecipe) -> Unit
) {
    val params = listOf(
        DialParam("exposure", "Exposure", recipe.exposure, -2f..2f, 0f, { String.format(Locale.US, "%+.2f", it) }) { r, v -> r.copy(exposure = v) },
        DialParam("contrast", "Contrast", recipe.contrast, -1f..1f) { r, v -> r.copy(contrast = v) },
        DialParam("highlights", "Highlights", recipe.highlights, -1f..1f) { r, v -> r.copy(highlights = v) },
        DialParam("shadows", "Shadows", recipe.shadows, -1f..1f) { r, v -> r.copy(shadows = v) },
        DialParam("whites", "Whites", recipe.whites, -1f..1f) { r, v -> r.copy(whites = v) },
        DialParam("blacks", "Blacks", recipe.blacks, -1f..1f) { r, v -> r.copy(blacks = v) },
        DialParam("fade", "Fade", recipe.fade, 0f..1f, 0f, { String.format(Locale.US, "%.0f", it * 100f) }) { r, v -> r.copy(fade = v) },
        DialParam("temp", "Temp", recipe.temperature, -1f..1f) { r, v -> r.copy(temperature = v) },
        DialParam("tint", "Tint", recipe.tint, -1f..1f) { r, v -> r.copy(tint = v) },
        DialParam("saturation", "Saturation", recipe.saturation, -1f..1f) { r, v -> r.copy(saturation = v) }
    )
    var selectedIdx by remember { mutableIntStateOf(0) }
    val active = params[selectedIdx.coerceIn(params.indices)]

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(params, key = { _, p -> p.id }) { idx, p ->
                val isSelected = idx == selectedIdx
                val isModified = abs(p.value - p.defaultValue) > 0.01f
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { selectedIdx = idx }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("adjust_param_${p.id}")
                ) {
                    Text(
                        text = p.label,
                        fontFamily = InterFontFamily,
                        fontSize = 11.sp,
                        color = if (isSelected) CrispWhite else MutedSteel
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(3.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isSelected -> ReticleGold
                                    isModified -> WarmSilver
                                    else -> Color.Transparent
                                }
                            )
                    )
                }
            }
        }

        FineTickRulerSlider(
            label = active.label,
            value = active.value,
            range = active.range,
            defaultValue = active.defaultValue,
            formattedValue = active.formatter(active.value),
            onValueChange = { next -> onUpdateRecipe { active.apply(it, next) } },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        )
    }
}

@Composable
private fun HslFineTickEditor(
    recipe: EditRecipe,
    onUpdateRecipe: ((EditRecipe) -> EditRecipe) -> Unit
) {
    var selectedBand by remember { mutableStateOf(HslColorBand.RED) }
    var activeProp by remember { mutableIntStateOf(0) } // 0 Hue, 1 Sat, 2 Lum
    val channel = recipe.hslFor(selectedBand)

    val (propLabel, propVal) = when (activeProp) {
        0 -> "${selectedBand.displayName} Hue" to channel.hue
        1 -> "${selectedBand.displayName} Sat" to channel.saturation
        else -> "${selectedBand.displayName} Lum" to channel.luminance
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HslColorBand.entries.forEach { band ->
                    val isSelected = band == selectedBand
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(band.swatchHex))
                            .border(
                                width = if (isSelected) 1.8.dp else 0.75.dp,
                                color = if (isSelected) CrispWhite else Obsidian,
                                shape = CircleShape
                            )
                            .clickable { selectedBand = band }
                            .testTag("hsl_band_${band.name.lowercase()}")
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("H", "S", "L").forEachIndexed { idx, letter ->
                    Text(
                        text = letter,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = if (activeProp == idx) ReticleGold else MutedSteel,
                        modifier = Modifier
                            .clickable { activeProp = idx }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
        }

        FineTickRulerSlider(
            label = propLabel,
            value = propVal,
            range = -1f..1f,
            defaultValue = 0f,
            formattedValue = String.format(Locale.US, "%+.0f", propVal * 100f),
            onValueChange = { v ->
                onUpdateRecipe { r ->
                    r.withUpdatedHsl(selectedBand) { ch ->
                        when (activeProp) {
                            0 -> ch.copy(hue = v)
                            1 -> ch.copy(saturation = v)
                            else -> ch.copy(luminance = v)
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ColorGradingMinimalEditor(
    recipe: EditRecipe,
    onUpdateRecipe: ((EditRecipe) -> EditRecipe) -> Unit
) {
    var zone by remember { mutableIntStateOf(0) }
    val wheel = when (zone) {
        0 -> recipe.colorGrading.shadows
        1 -> recipe.colorGrading.midtones
        else -> recipe.colorGrading.highlights
    }

    fun updateWheel(newWheel: GradeWheel) {
        onUpdateRecipe { r ->
            val g = r.colorGrading
            r.copy(
                colorGrading = when (zone) {
                    0 -> g.copy(shadows = newWheel)
                    1 -> g.copy(midtones = newWheel)
                    else -> g.copy(highlights = newWheel)
                }
            )
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        ColorWheelPad(
            hueDeg = wheel.hue,
            saturation = wheel.saturation,
            onChanged = { h, s -> updateWheel(GradeWheel(h, s)) },
            modifier = Modifier.size(96.dp)
        )

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf("Shadows", "Midtones", "Highlights").forEachIndexed { idx, label ->
                    Text(
                        text = label,
                        fontFamily = InterFontFamily,
                        fontSize = 11.sp,
                        color = if (zone == idx) CrispWhite else MutedSteel,
                        modifier = Modifier.clickable { zone = idx }
                    )
                }
            }
            Text(
                text = "HUE ${wheel.hue.toInt()}° · SAT ${(wheel.saturation * 100).toInt()}%",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = WarmSilver
            )
            Text(
                text = "reset wheel",
                fontFamily = InterFontFamily,
                fontSize = 11.sp,
                color = ReticleGold,
                modifier = Modifier.clickable { updateWheel(GradeWheel(0f, 0f)) }
            )
        }
    }
}

@Composable
private fun ColorWheelPad(
    hueDeg: Float,
    saturation: Float,
    onChanged: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val rainbowColors = remember {
        listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
    }
    Canvas(
        modifier = modifier
            .clip(CircleShape)
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val r = minOf(cx, cy).coerceAtLeast(1f)
                    val dx = pos.x - cx
                    val dy = pos.y - cy
                    val dist = (hypot(dx, dy) / r).coerceIn(0f, 1f)
                    val angle = ((atan2(dy, dx) * 180.0 / PI) + 360.0).toFloat() % 360f
                    onChanged(angle, dist)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    val pos = change.position
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val r = minOf(cx, cy).coerceAtLeast(1f)
                    val dx = pos.x - cx
                    val dy = pos.y - cy
                    val dist = (hypot(dx, dy) / r).coerceIn(0f, 1f)
                    val angle = ((atan2(dy, dx) * 180.0 / PI) + 360.0).toFloat() % 360f
                    onChanged(angle, dist)
                }
            }
    ) {
        val radius = size.minDimension * 0.5f
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        drawCircle(brush = Brush.sweepGradient(rainbowColors, center), radius = radius, center = center)
        drawCircle(
            brush = Brush.radialGradient(listOf(Color(0xFF1A1A1E), Color.Transparent), center = center, radius = radius),
            radius = radius,
            center = center
        )
        drawCircle(color = HairlineBorder, radius = radius - 1f, center = center, style = Stroke(1.5f))

        val rad = hueDeg * (PI / 180.0)
        val dot = Offset(
            center.x + (cos(rad) * radius * saturation).toFloat(),
            center.y + (sin(rad) * radius * saturation).toFloat()
        )
        drawCircle(color = Obsidian, radius = 6.dp.toPx(), center = dot)
        drawCircle(color = CrispWhite, radius = 4.dp.toPx(), center = dot)
    }
}

@Composable
private fun ToneCurvesMinimalEditor(
    recipe: EditRecipe,
    onUpdateRecipe: ((EditRecipe) -> EditRecipe) -> Unit
) {
    var activeChannel by remember { mutableIntStateOf(0) }
    val channelNames = listOf("RGB", "R", "G", "B")
    val channelColors = listOf(CrispWhite, Color(0xFFE5484D), Color(0xFF34C759), Color(0xFF3B82F6))

    val points = when (activeChannel) {
        0 -> recipe.toneCurves.luma
        1 -> recipe.toneCurves.red
        2 -> recipe.toneCurves.green
        else -> recipe.toneCurves.blue
    }

    fun updatePoint(index: Int, newVal: Float) {
        val updated = points.toMutableList().apply {
            if (index in indices) this[index] = newVal.coerceIn(0f, 1f)
        }
        onUpdateRecipe { r ->
            val tc = r.toneCurves
            r.copy(
                toneCurves = when (activeChannel) {
                    0 -> tc.copy(luma = updated)
                    1 -> tc.copy(red = updated)
                    2 -> tc.copy(green = updated)
                    else -> tc.copy(blue = updated)
                }
            )
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val lineColor = channelColors[activeChannel]
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(96.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF0A0A0A))
                .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
                .pointerInput(activeChannel, points) {
                    detectDragGestures { change, _ ->
                        val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val ny = (1f - change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val nearestIdx = (nx * 4f).toInt().coerceIn(0, 4)
                        updatePoint(nearestIdx, ny)
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            for (i in 1..3) {
                val p = i / 4f
                drawLine(HairlineBorder, Offset(w * p, 0f), Offset(w * p, h), 1f)
                drawLine(HairlineBorder, Offset(0f, h * p), Offset(w, h * p), 1f)
            }
            drawLine(WarmSilver.copy(alpha = 0.22f), Offset(0f, h), Offset(w, 0f), 1.dp.toPx())

            val path = Path()
            points.forEachIndexed { idx, py ->
                val x = (idx / 4f) * w
                val y = (1f - py) * h
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = lineColor, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))

            points.forEachIndexed { idx, py ->
                val x = (idx / 4f) * w
                val y = (1f - py) * h
                drawCircle(color = Obsidian, radius = 4.5.dp.toPx(), center = Offset(x, y))
                drawCircle(color = lineColor, radius = 3.dp.toPx(), center = Offset(x, y))
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                channelNames.forEachIndexed { idx, name ->
                    Text(
                        text = name,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = if (activeChannel == idx) channelColors[idx] else MutedSteel,
                        modifier = Modifier
                            .clickable { activeChannel = idx }
                            .padding(horizontal = 3.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = "reset",
                fontFamily = InterFontFamily,
                fontSize = 11.sp,
                color = ReticleGold,
                modifier = Modifier.clickable {
                    onUpdateRecipe { r ->
                        val reset = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
                        r.copy(
                            toneCurves = when (activeChannel) {
                                0 -> r.toneCurves.copy(luma = reset)
                                1 -> r.toneCurves.copy(red = reset)
                                2 -> r.toneCurves.copy(green = reset)
                                else -> r.toneCurves.copy(blue = reset)
                            }
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun RgbCalibrationFineTickEditor(
    recipe: EditRecipe,
    onUpdateRecipe: ((EditRecipe) -> EditRecipe) -> Unit
) {
    val cal = recipe.rgbCalibration
    val params = listOf(
        DialParam("rh", "Red Hue", cal.redHue, -1f..1f) { r, v -> r.copy(rgbCalibration = r.rgbCalibration.copy(redHue = v)) },
        DialParam("rs", "Red Sat", cal.redSat, -1f..1f) { r, v -> r.copy(rgbCalibration = r.rgbCalibration.copy(redSat = v)) },
        DialParam("gh", "Green Hue", cal.greenHue, -1f..1f) { r, v -> r.copy(rgbCalibration = r.rgbCalibration.copy(greenHue = v)) },
        DialParam("gs", "Green Sat", cal.greenSat, -1f..1f) { r, v -> r.copy(rgbCalibration = r.rgbCalibration.copy(greenSat = v)) },
        DialParam("bh", "Blue Hue", cal.blueHue, -1f..1f) { r, v -> r.copy(rgbCalibration = r.rgbCalibration.copy(blueHue = v)) },
        DialParam("bs", "Blue Sat", cal.blueSat, -1f..1f) { r, v -> r.copy(rgbCalibration = r.rgbCalibration.copy(blueSat = v)) }
    )
    var selectedIdx by remember { mutableIntStateOf(0) }
    val active = params[selectedIdx.coerceIn(params.indices)]

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(params, key = { _, p -> p.id }) { idx, p ->
                Text(
                    text = p.label,
                    fontFamily = InterFontFamily,
                    fontSize = 11.sp,
                    color = if (idx == selectedIdx) CrispWhite else MutedSteel,
                    modifier = Modifier.clickable { selectedIdx = idx }
                )
            }
        }
        FineTickRulerSlider(
            label = active.label,
            value = active.value,
            range = active.range,
            defaultValue = 0f,
            formattedValue = active.formatter(active.value),
            onValueChange = { next -> onUpdateRecipe { active.apply(it, next) } },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        )
    }
}

/**
 * EFFECTS TAB:
 * Minimalist parameter strip + fine-tick analog ruler dial for Grain, Halation, Glow,
 * Light Leaks, Scratches/Dust, Motion Blur, and Vignette.
 */
@Composable
fun EffectsTabContent(
    recipe: EditRecipe,
    onUpdateRecipe: ((EditRecipe) -> EditRecipe) -> Unit
) {
    val params = listOf(
        DialParam("grain", "Grain", recipe.grainAmount, 0f..1f, 0f, { String.format(Locale.US, "%.0f", it * 100f) }) { r, v -> r.copy(grainAmount = v) },
        DialParam("grain_size", "Size", recipe.grainSize, 0.5f..3f, 1.2f, { String.format(Locale.US, "%.1f", it) }) { r, v -> r.copy(grainSize = v) },
        DialParam("grain_rough", "Roughness", recipe.grainRoughness, 0f..1f, 0.5f, { String.format(Locale.US, "%.0f", it * 100f) }) { r, v -> r.copy(grainRoughness = v) },
        DialParam("halation", "Halation", recipe.halation, 0f..1f, 0f, { String.format(Locale.US, "%.0f", it * 100f) }) { r, v -> r.copy(halation = v) },
        DialParam("glow", "Glow", recipe.glow, 0f..1f, 0f, { String.format(Locale.US, "%.0f", it * 100f) }) { r, v -> r.copy(glow = v) },
        DialParam("leak", "Light Leak", recipe.lightLeakIntensity, 0f..1f, 0f, { String.format(Locale.US, "%.0f", it * 100f) }) { r, v ->
            r.copy(
                lightLeakIntensity = v,
                lightLeakStyle = if (v > 0.02f && r.lightLeakStyle == LightLeakStyle.NONE.id) LightLeakStyle.WARM_LEFT.id else r.lightLeakStyle
            )
        },
        DialParam("dust", "Dust", recipe.dustScratches, 0f..1f, 0f, { String.format(Locale.US, "%.0f", it * 100f) }) { r, v -> r.copy(dustScratches = v) },
        DialParam("blur", "Motion", recipe.motionBlur, 0f..1f, 0f, { String.format(Locale.US, "%.0f", it * 100f) }) { r, v -> r.copy(motionBlur = v) },
        DialParam("vignette", "Vignette", recipe.vignette, 0f..1f, 0f, { String.format(Locale.US, "%.0f", it * 100f) }) { r, v -> r.copy(vignette = v) }
    )
    var selectedIdx by remember { mutableIntStateOf(0) }
    val active = params[selectedIdx.coerceIn(params.indices)]

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(142.dp),
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(params, key = { _, p -> p.id }) { idx, p ->
                val isSelected = idx == selectedIdx
                val isModified = abs(p.value - p.defaultValue) > 0.02f
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { selectedIdx = idx }
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .testTag("effect_param_${p.id}")
                ) {
                    Text(
                        text = p.label,
                        fontFamily = InterFontFamily,
                        fontSize = 11.sp,
                        color = if (isSelected) CrispWhite else MutedSteel
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(3.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isSelected -> ReticleGold
                                    isModified -> WarmSilver
                                    else -> Color.Transparent
                                }
                            )
                    )
                }
            }
        }

        // If Light Leak is active, show sleek compact leak-style pill selector above fine-tick ruler
        if (active.id == "leak") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(LightLeakStyle.entries) { style ->
                    val selected = recipe.lightLeakStyle == style.id
                    Text(
                        text = style.label,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = if (selected) ReticleGold else MutedSteel,
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .border(
                                1.dp,
                                if (selected) ReticleGold.copy(alpha = 0.7f) else HairlineBorder,
                                RoundedCornerShape(100.dp)
                            )
                            .clickable {
                                onUpdateRecipe {
                                    it.copy(
                                        lightLeakStyle = style.id,
                                        lightLeakIntensity = if (style == LightLeakStyle.NONE) 0f else it.lightLeakIntensity.coerceAtLeast(0.45f)
                                    )
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        FineTickRulerSlider(
            label = active.label,
            value = active.value,
            range = active.range,
            defaultValue = active.defaultValue,
            formattedValue = active.formatter(active.value),
            onValueChange = { next -> onUpdateRecipe { active.apply(it, next) } },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        )
    }
}

/**
 * FRAMES TAB:
 * Clean horizontal row of compact dark pills (None, White, Paper, Black, Negative, Specs, Date).
 */
@Composable
fun FramesTabContent(
    recipe: EditRecipe,
    exif: ExifMetadata,
    onUpdateRecipe: ((EditRecipe) -> EditRecipe) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(142.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(FrameStyle.entries, key = { it.id }) { style ->
                val selected = recipe.frameStyle == style.id
                val pillLabel = if (style == FrameStyle.PLAIN) "None" else style.label
                Surface(
                    color = if (selected) ElevatedGraphite else GlassSurface,
                    shape = RoundedCornerShape(100.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selected) ReticleGold else GlassHighlight
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .clickable { onUpdateRecipe { it.copy(frameStyle = style.id) } }
                        .testTag("frame_style_${style.id.lowercase()}")
                ) {
                    Text(
                        text = pillLabel,
                        fontFamily = InterFontFamily,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        fontSize = 12.sp,
                        color = if (selected) CrispWhite else WarmSilver,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            // Date Stamp Pill right alongside the frame styles
            item(key = "date_stamp_pill") {
                val active = recipe.dateStampEnabled
                Surface(
                    color = if (active) ElevatedGraphite else GlassSurface,
                    shape = RoundedCornerShape(100.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (active) DateStampOrange else GlassHighlight
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .clickable {
                            onUpdateRecipe { it.copy(dateStampEnabled = !it.dateStampEnabled) }
                        }
                        .testTag("date_stamp_switch")
                ) {
                    Text(
                        text = "Date",
                        fontFamily = InterFontFamily,
                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        fontSize = 12.sp,
                        color = if (active) DateStampOrange else WarmSilver,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Text(
            text = exif.formattedSpecsLine().uppercase(Locale.US),
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            letterSpacing = 0.8.sp,
            color = MutedSteel
        )
    }
}

/**
 * Minimalist Fine-Tick Ruler Slider (analog camera lens dial / Lightroom / VSCO aesthetic).
 * Zero bulky Material slider thumbs — scrub horizontally for smooth continuous adjustment,
 * double-tap anywhere on the ruler to reset cleanly to defaultValue.
 */
@Composable
fun FineTickRulerSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    formattedValue: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val latestValue by rememberUpdatedState(value)
    val latestRange by rememberUpdatedState(range)
    val latestOnChange by rememberUpdatedState(onValueChange)
    var lastHapticBucket by remember { mutableIntStateOf(0) }

    val span = (range.endInclusive - range.start).coerceAtLeast(0.001f)
    val norm = ((value - range.start) / span).coerceIn(0f, 1f)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label.lowercase(Locale.US),
                fontFamily = InterFontFamily,
                fontSize = 11.sp,
                color = WarmSilver
            )
            Text(
                text = formattedValue,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                color = if (abs(value - defaultValue) > 0.01f) ReticleGold else CrispWhite
            )
        }

        Spacer(Modifier.height(6.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(label, range) {
                    detectTapGestures(
                        onDoubleTap = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            latestOnChange(defaultValue)
                        }
                    )
                }
                .pointerInput(label, range) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val r = latestRange
                        val s = (r.endInclusive - r.start).coerceAtLeast(0.001f)
                        val deltaVal = -(dragAmount / (size.width.toFloat().coerceAtLeast(1f) * 0.72f)) * s
                        val next = (latestValue + deltaVal).coerceIn(r.start, r.endInclusive)
                        val bucket = (((next - r.start) / s) * 40f).roundToInt()
                        if (bucket != lastHapticBucket) {
                            lastHapticBucket = bucket
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        latestOnChange(next)
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val centerX = w * 0.5f
            val totalTicks = 40
            val pxPerTick = 9.dp.toPx()
            val activeTickFloat = norm * totalTicks
            val defaultTickFloat = ((defaultValue - range.start) / span).coerceIn(0f, 1f) * totalTicks

            for (i in 0..totalTicks) {
                val dx = (i - activeTickFloat) * pxPerTick
                val x = centerX + dx
                if (x < 4f || x > w - 4f) continue

                val edgeFade = (1f - (abs(dx) / (w * 0.48f)).coerceIn(0f, 1f))
                val isMajor = i % 5 == 0
                val isDefault = abs(i - defaultTickFloat) < 0.4f
                val tickH = when {
                    isDefault -> h * 0.58f
                    isMajor -> h * 0.48f
                    else -> h * 0.28f
                }
                val color = when {
                    abs(i - activeTickFloat) < 0.45f -> ReticleGold
                    isDefault -> CrispWhite.copy(alpha = 0.85f * edgeFade)
                    isMajor -> WarmSilver.copy(alpha = 0.65f * edgeFade)
                    else -> MutedSteel.copy(alpha = 0.40f * edgeFade)
                }
                drawLine(
                    color = color,
                    start = Offset(x, h - tickH),
                    end = Offset(x, h),
                    strokeWidth = if (isMajor || isDefault) 1.3.dp.toPx() else 0.9.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Center fixed hairline needle
            drawLine(
                color = ReticleGold,
                start = Offset(centerX, 2.dp.toPx()),
                end = Offset(centerX, h),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}
