package com.example.ui.camera

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.camera.ZoomCapabilities
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.GlassHighlight
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.Obsidian
import com.example.ui.theme.ReticleGold
import com.example.ui.theme.WarmSilver
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ultra-minimalist monospace Zoom Strip (.5x  1x  2x  5x) expanding to exact 0.1x decimals
 * (e.g. 1.8x) and a fine-tick analog optical ruler when pinching or sliding horizontally.
 */
@Composable
fun PrecisionOpticalZoomControl(
    zoomCapabilities: ZoomCapabilities,
    baseFocalLengthMm: Float,
    isExternalPinching: Boolean,
    onSetZoom: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var isRulerExpanded by remember { mutableStateOf(false) }
    var lastInteractionMs by remember { mutableStateOf(0L) }
    var lastHapticTenth by remember { mutableIntStateOf((zoomCapabilities.currentZoom * 10f).roundToInt()) }

    val latestZoomCaps by rememberUpdatedState(zoomCapabilities)
    val latestOnSetZoom by rememberUpdatedState(onSetZoom)

    val currentTenth = (zoomCapabilities.currentZoom * 10f).roundToInt()
    LaunchedEffect(currentTenth) {
        if (currentTenth != lastHapticTenth) {
            lastHapticTenth = currentTenth
            if (isRulerExpanded || isExternalPinching) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    LaunchedEffect(isExternalPinching) {
        if (isExternalPinching) {
            isRulerExpanded = true
            lastInteractionMs = System.currentTimeMillis()
        }
    }
    LaunchedEffect(isRulerExpanded, lastInteractionMs, isExternalPinching) {
        if (isRulerExpanded && !isExternalPinching) {
            delay(2100L)
            if (System.currentTimeMillis() - lastInteractionMs >= 2000L) {
                isRulerExpanded = false
            }
        }
    }

    val currentZ = zoomCapabilities.currentZoom
    val eqMm = (baseFocalLengthMm * currentZ).roundToInt().coerceAtLeast(12)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .testTag("zoom_pill_bar")
    ) {
        AnimatedContent(
            targetState = isRulerExpanded,
            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(140)) },
            label = "zoom_strip_mode"
        ) { expanded ->
            if (expanded) {
                // Fine-tick minimalist 0.1x optical ruler
                Surface(
                    color = GlassSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, GlassHighlight),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { lastInteractionMs = System.currentTimeMillis() },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    lastInteractionMs = System.currentTimeMillis()
                                    val caps = latestZoomCaps
                                    val stepDelta = -dragAmount / 18f * 0.1f
                                    val nextRaw = (caps.currentZoom + stepDelta).coerceIn(caps.minZoom, caps.maxZoom)
                                    val snapped = (nextRaw * 10f).roundToInt() / 10f
                                    latestOnSetZoom(snapped.coerceIn(caps.minZoom, caps.maxZoom))
                                }
                            )
                        }
                        .testTag("precision_zoom_ruler")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(top = 6.dp, bottom = 7.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = formatExactTenthZoom(currentZ),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp,
                                color = ReticleGold
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${eqMm}MM",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = WarmSilver
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                        ) {
                            val w = size.width
                            val h = size.height
                            val centerX = w * 0.5f
                            val pxPerTenth = 12.dp.toPx()

                            val minTenth = (zoomCapabilities.minZoom * 10f).roundToInt()
                            val maxTenth = (zoomCapabilities.maxZoom * 10f).roundToInt()
                            val centerTenthFloat = currentZ * 10f

                            for (t in minTenth..maxTenth) {
                                val dx = (t - centerTenthFloat) * pxPerTenth
                                val x = centerX + dx
                                if (x < 10f || x > w - 10f) continue

                                val edgeFade = (1f - (abs(dx) / (w * 0.48f)).coerceIn(0f, 1f))
                                val isWhole = t % 10 == 0
                                val isHalf = t % 5 == 0
                                val tickH = when {
                                    isWhole -> h * 0.62f
                                    isHalf -> h * 0.44f
                                    else -> h * 0.26f
                                }
                                val tickColor = when {
                                    abs(t - centerTenthFloat) < 0.35f -> ReticleGold
                                    isWhole -> CrispWhite.copy(alpha = 0.72f * edgeFade)
                                    else -> MutedSteel.copy(alpha = 0.50f * edgeFade)
                                }
                                drawLine(
                                    color = tickColor,
                                    start = Offset(x, h - tickH),
                                    end = Offset(x, h),
                                    strokeWidth = if (isWhole) 1.3.dp.toPx() else 0.9.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }

                            // Center hairline indicator
                            drawLine(
                                color = ReticleGold,
                                start = Offset(centerX, 1.dp.toPx()),
                                end = Offset(centerX, h),
                                strokeWidth = 1.6.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }

                        // Nearby 0.1x stepping labels (e.g. 1.2x  1.3x  1.4x  1.5x  1.6x)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val minT = (zoomCapabilities.minZoom * 10f).roundToInt()
                            val maxT = (zoomCapabilities.maxZoom * 10f).roundToInt()
                            val baseT = (currentZ * 10f).roundToInt()
                            listOf(-2, -1, 0, 1, 2).forEach { delta ->
                                val t = baseT + delta
                                if (t in minT..maxT) {
                                    val zVal = t / 10f
                                    val isCenter = delta == 0
                                    Text(
                                        text = formatExactTenthZoom(zVal),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = if (isCenter) ReticleGold else MutedSteel,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                lastInteractionMs = System.currentTimeMillis()
                                                onSetZoom(zVal)
                                            }
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                } else {
                                    Spacer(Modifier.width(26.dp))
                                }
                            }
                        }
                    }
                }
            } else {
                // Tight horizontal pill row: .5x  1x  2x  5x (expands active pill to exact decimal like 1.8x)
                Surface(
                    color = GlassSurface,
                    shape = RoundedCornerShape(100.dp),
                    border = BorderStroke(1.dp, GlassHighlight),
                    modifier = Modifier
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    isRulerExpanded = true
                                    lastInteractionMs = System.currentTimeMillis()
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    lastInteractionMs = System.currentTimeMillis()
                                    val caps = latestZoomCaps
                                    val stepDelta = -dragAmount / 18f * 0.1f
                                    val nextRaw = (caps.currentZoom + stepDelta).coerceIn(caps.minZoom, caps.maxZoom)
                                    val snapped = (nextRaw * 10f).roundToInt() / 10f
                                    latestOnSetZoom(snapped.coerceIn(caps.minZoom, caps.maxZoom))
                                }
                            )
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val presets = zoomCapabilities.presetZooms
                        val nearestPreset = when {
                            currentZ < 0.96f && presets.any { it <= 0.6f } -> 0.5f
                            else -> presets.minByOrNull { abs(it - currentZ) } ?: 1f
                        }

                        presets.forEach { preset ->
                            val isSelected = abs(preset - nearestPreset) < 0.01f
                            val isExactFractional = isSelected && abs(currentZ - preset) >= 0.06f
                            val label = if (isExactFractional) {
                                formatExactTenthZoom(currentZ)
                            } else {
                                formatPresetWithX(preset)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(
                                        when {
                                            isExactFractional -> ReticleGold
                                            isSelected -> Color(0xFF242426)
                                            else -> Color.Transparent
                                        }
                                    )
                                    .clickable {
                                        if (isSelected) {
                                            isRulerExpanded = true
                                            lastInteractionMs = System.currentTimeMillis()
                                        } else {
                                            onSetZoom(preset)
                                        }
                                    }
                                    .padding(horizontal = if (isSelected) 11.dp else 9.dp, vertical = 5.dp)
                                    .testTag("zoom_pill_${preset}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                    fontSize = 11.sp,
                                    color = when {
                                        isExactFractional -> Obsidian
                                        isSelected -> ReticleGold
                                        else -> WarmSilver
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

fun formatExactTenthZoom(zoom: Float): String {
    val snapped = (zoom * 10f).roundToInt() / 10f
    return String.format(Locale.US, "%.1fx", snapped)
}

private fun formatPresetWithX(preset: Float): String {
    return when {
        abs(preset - 0.5f) < 0.08f -> ".5x"
        abs(preset - preset.toInt()) < 0.05f -> "${preset.toInt()}x"
        else -> String.format(Locale.US, "%.1fx", preset)
    }
}
