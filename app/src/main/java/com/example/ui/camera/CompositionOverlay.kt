package com.example.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.camera.TapFocusEvent
import com.example.camera.ZoomCapabilities
import com.example.tracking.CoachPhase
import com.example.tracking.CompositionCoachState
import com.example.tracking.NormalizedBox
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.GlassHighlight
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LockEmerald
import com.example.ui.theme.ReticleGold
import com.example.ui.theme.WarmSilver
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class DragHandleMode {
    NONE,
    DRAW_NEW,
    MOVE_BOX,
    RESIZE_TL,
    RESIZE_TR,
    RESIZE_BL,
    RESIZE_BR
}

private val SecondaryDashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

@Composable
fun CompositionInteractiveOverlay(
    coachStateFlow: StateFlow<CompositionCoachState>,
    tapFocus: TapFocusEvent?,
    zoomCapabilities: ZoomCapabilities,
    baseFocalLengthMm: Float,
    onTapFocus: (Float, Float) -> Unit,
    onPinchZoom: (Float) -> Unit,
    onPinchingStateChanged: (Boolean) -> Unit,
    onSelectCandidate: (Int) -> Unit,
    onManualBoxDrawn: (NormalizedBox) -> Unit,
    onAdjustActiveBox: (NormalizedBox) -> Unit,
    modifier: Modifier = Modifier
) {
    // Collect high-frequency 60fps tracking state ONLY in this isolated leaf composable
    val coachState by coachStateFlow.collectAsStateWithLifecycle()

    var containerSize by remember { mutableStateOf(IntSize(1, 1)) }
    var draftBox by remember { mutableStateOf<NormalizedBox?>(null) }
    var isPinchingHudVisible by remember { mutableStateOf(false) }
    var pinchHudZoomValue by remember { mutableFloatStateOf(zoomCapabilities.currentZoom) }
    val density = LocalDensity.current

    val latestCoach by rememberUpdatedState(coachState)
    val latestZoomCaps by rememberUpdatedState(zoomCapabilities)
    val latestOnTapFocus by rememberUpdatedState(onTapFocus)
    val latestOnPinchZoom by rememberUpdatedState(onPinchZoom)
    val latestOnPinchingChanged by rememberUpdatedState(onPinchingStateChanged)
    val latestOnSelectCandidate by rememberUpdatedState(onSelectCandidate)
    val latestOnManualBoxDrawn by rememberUpdatedState(onManualBoxDrawn)
    val latestOnAdjustActiveBox by rememberUpdatedState(onAdjustActiveBox)

    val activeBox = draftBox ?: coachState.box
    val boxColor by animateColorAsState(
        targetValue = if (coachState.isLocked) LockEmerald else ReticleGold,
        animationSpec = tween(220),
        label = "target_box_color"
    )

    LaunchedEffect(isPinchingHudVisible, pinchHudZoomValue) {
        if (isPinchingHudVisible) {
            delay(800L)
            isPinchingHudVisible = false
        }
    }

    val focusAlpha = remember { Animatable(0f) }
    val focusScale = remember { Animatable(1.32f) }
    LaunchedEffect(tapFocus?.timestamp) {
        if (tapFocus != null) {
            focusAlpha.snapTo(1f)
            focusScale.snapTo(1.32f)
            focusScale.animateTo(1.0f, tween(150, easing = FastOutSlowInEasing))
            focusAlpha.animateTo(0f, tween(700, delayMillis = 360))
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startPos = down.position
                    val w = containerSize.width.toFloat().coerceAtLeast(1f)
                    val h = containerSize.height.toFloat().coerceAtLeast(1f)
                    val startNx = (startPos.x / w).coerceIn(0f, 1f)
                    val startNy = (startPos.y / h).coerceIn(0f, 1f)

                    val existing = latestCoach.box
                    var mode = DragHandleMode.NONE
                    val origBox: NormalizedBox? = existing
                    var movedEnough = false
                    var zoomAnchor = latestZoomCaps.currentZoom
                    var pinchHappened = false

                    if (existing != null) {
                        val hitR = 0.085f
                        mode = when {
                            hypot(startNx - existing.left, startNy - existing.top) < hitR -> DragHandleMode.RESIZE_TL
                            hypot(startNx - existing.right, startNy - existing.top) < hitR -> DragHandleMode.RESIZE_TR
                            hypot(startNx - existing.left, startNy - existing.bottom) < hitR -> DragHandleMode.RESIZE_BL
                            hypot(startNx - existing.right, startNy - existing.bottom) < hitR -> DragHandleMode.RESIZE_BR
                            startNx in existing.left..existing.right && startNy in existing.top..existing.bottom -> DragHandleMode.MOVE_BOX
                            else -> DragHandleMode.DRAW_NEW
                        }
                    } else {
                        mode = DragHandleMode.DRAW_NEW
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            if (!pinchHappened) {
                                pinchHappened = true
                                draftBox = null
                                zoomAnchor = latestZoomCaps.currentZoom
                                latestOnPinchingChanged(true)
                            }
                            val zDelta = event.calculateZoom()
                            if (abs(zDelta - 1f) > 0.0015f) {
                                val caps = latestZoomCaps
                                zoomAnchor = (zoomAnchor * zDelta).coerceIn(caps.minZoom, caps.maxZoom)
                                val snappedTenth = ((zoomAnchor * 10f).roundToInt() / 10f)
                                    .coerceIn(caps.minZoom, caps.maxZoom)
                                pinchHudZoomValue = snappedTenth
                                isPinchingHudVisible = true
                                latestOnPinchZoom(snappedTenth)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                            continue
                        }

                        if (pinchHappened) continue

                        val change = pressed.first()
                        val pos = change.position
                        val distPx = hypot(pos.x - startPos.x, pos.y - startPos.y)
                        if (distPx > 26f) {
                            movedEnough = true
                        }
                        if (movedEnough) {
                            val nx = (pos.x / w).coerceIn(0.02f, 0.98f)
                            val ny = (pos.y / h).coerceIn(0.02f, 0.98f)
                            val dx = nx - startNx
                            val dy = ny - startNy

                            val updated = when (mode) {
                                DragHandleMode.DRAW_NEW -> NormalizedBox(
                                    left = min(startNx, nx),
                                    top = min(startNy, ny),
                                    right = max(startNx, nx),
                                    bottom = max(startNy, ny)
                                )
                                DragHandleMode.MOVE_BOX -> origBox?.let { b ->
                                    NormalizedBox(b.left + dx, b.top + dy, b.right + dx, b.bottom + dy).clamped()
                                }
                                DragHandleMode.RESIZE_TL -> origBox?.let { b ->
                                    NormalizedBox(
                                        left = nx.coerceAtMost(b.right - 0.12f),
                                        top = ny.coerceAtMost(b.bottom - 0.12f),
                                        right = b.right,
                                        bottom = b.bottom
                                    ).clamped()
                                }
                                DragHandleMode.RESIZE_TR -> origBox?.let { b ->
                                    NormalizedBox(
                                        left = b.left,
                                        top = ny.coerceAtMost(b.bottom - 0.12f),
                                        right = nx.coerceAtLeast(b.left + 0.12f),
                                        bottom = b.bottom
                                    ).clamped()
                                }
                                DragHandleMode.RESIZE_BL -> origBox?.let { b ->
                                    NormalizedBox(
                                        left = nx.coerceAtMost(b.right - 0.12f),
                                        top = b.top,
                                        right = b.right,
                                        bottom = ny.coerceAtLeast(b.top + 0.12f)
                                    ).clamped()
                                }
                                DragHandleMode.RESIZE_BR -> origBox?.let { b ->
                                    NormalizedBox(
                                        left = b.left,
                                        top = b.top,
                                        right = nx.coerceAtLeast(b.left + 0.12f),
                                        bottom = ny.coerceAtLeast(b.top + 0.12f)
                                    ).clamped()
                                }
                                DragHandleMode.NONE -> null
                            }
                            if (updated != null) {
                                draftBox = updated
                                change.consume()
                            }
                        }
                    }

                    if (pinchHappened) {
                        latestOnPinchingChanged(false)
                    }

                    val finalDraft = draftBox
                    draftBox = null
                    if (!pinchHappened) {
                        if (!movedEnough) {
                            val coachNow = latestCoach
                            val tappedSecondaryIdx = coachNow.candidates.indexOfFirst { cand ->
                                val idx = cand.rank - 1
                                idx != coachNow.selectedCandidateIndex &&
                                    startNx in cand.box.left..cand.box.right &&
                                    startNy in cand.box.top..cand.box.bottom
                            }
                            if (tappedSecondaryIdx >= 0) {
                                latestOnSelectCandidate(tappedSecondaryIdx)
                            } else {
                                latestOnTapFocus(startPos.x, startPos.y)
                            }
                        } else if (finalDraft != null && finalDraft.width > 0.08f && finalDraft.height > 0.08f) {
                            if (mode == DragHandleMode.DRAW_NEW) {
                                latestOnManualBoxDrawn(finalDraft.clamped())
                            } else {
                                latestOnAdjustActiveBox(finalDraft.clamped())
                            }
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            val gridColor = Color.White.copy(alpha = 0.08f)
            val gridStroke = 0.75.dp.toPx()
            drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), gridStroke)
            drawLine(gridColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), gridStroke)
            drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), gridStroke)
            drawLine(gridColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), gridStroke)

            if (draftBox == null && !coachState.isUserFrame) {
                coachState.candidates.forEachIndexed { idx, cand ->
                    if (idx != coachState.selectedCandidateIndex) {
                        val l = cand.box.left * w
                        val t = cand.box.top * h
                        val r = cand.box.right * w
                        val b = cand.box.bottom * h
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.24f),
                            topLeft = Offset(l, t),
                            size = Size(r - l, b - t),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                            style = Stroke(width = 1.dp.toPx(), pathEffect = SecondaryDashEffect)
                        )
                    }
                }
            }

            if (activeBox != null) {
                val left = activeBox.left * w
                val top = activeBox.top * h
                val right = activeBox.right * w
                val bottom = activeBox.bottom * h
                drawRoundRect(
                    color = boxColor,
                    topLeft = Offset(left, top),
                    size = Size(right - left, bottom - top),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    style = Stroke(width = 1.75.dp.toPx())
                )
            }

            if (tapFocus != null && focusAlpha.value > 0.01f) {
                val r = 24.dp.toPx() * focusScale.value
                val fc = Offset(tapFocus.x, tapFocus.y)
                val col = ReticleGold.copy(alpha = focusAlpha.value)
                drawCircle(color = col, radius = r, center = fc, style = Stroke(width = 1.4.dp.toPx()))
                drawCircle(color = col, radius = 1.8.dp.toPx(), center = fc)
            }
        }

        // Perched compact pill tag along the top edge of the target box
        if (activeBox != null && coachState.label.isNotBlank() && draftBox == null && containerSize.width > 1) {
            val estPillHalfW = with(density) { 82.dp.roundToPx() }
            val perchPx = with(density) { 12.dp.roundToPx() }

            Surface(
                color = GlassSurface,
                shape = RoundedCornerShape(100.dp),
                border = BorderStroke(1.dp, boxColor.copy(alpha = 0.65f)),
                modifier = Modifier
                    .offset {
                        val boxCenterX = ((activeBox.left + activeBox.right) * 0.5f * containerSize.width).roundToInt()
                        val tagX = (boxCenterX - estPillHalfW)
                            .coerceIn(12, (containerSize.width - estPillHalfW * 2 - 12).coerceAtLeast(12))
                        val tagY = ((activeBox.top * containerSize.height).roundToInt() - perchPx)
                            .coerceIn(10, (containerSize.height - 40).coerceAtLeast(10))
                        IntOffset(tagX, tagY)
                    }
                    .testTag("target_subject_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(boxColor)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = coachState.label.lowercase(Locale.US),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        color = CrispWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val statusText = when (coachState.phase) {
                CoachPhase.LOCKED -> coachState.compositionTip.lowercase(Locale.US).ifBlank { "beautiful light, stay there" }
                CoachPhase.SCANNING -> "finding your shot…"
                CoachPhase.TRACKING -> coachState.directionalCue.lowercase(Locale.US)
                CoachPhase.ERROR -> coachState.errorMessage?.lowercase(Locale.US) ?: "tap ✦ to scan again"
                CoachPhase.IDLE -> ""
            }
            if (statusText.isNotBlank()) {
                val belowPadPx = with(density) { 10.dp.roundToPx() }
                val abovePadPx = with(density) { 42.dp.roundToPx() }
                val bottomMarginPx = with(density) { 58.dp.roundToPx() }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Surface(
                        color = GlassSurface,
                        shape = RoundedCornerShape(100.dp),
                        border = BorderStroke(1.dp, GlassHighlight),
                        modifier = Modifier
                            .offset {
                                val belowY = (activeBox.bottom * containerSize.height).roundToInt() + belowPadPx
                                val aboveY = (activeBox.top * containerSize.height).roundToInt() - abovePadPx
                                val cueY = if (belowY < containerSize.height - bottomMarginPx) belowY else aboveY.coerceAtLeast(12)
                                IntOffset(0, cueY)
                            }
                            .testTag("coach_status_pill")
                    ) {
                        Text(
                            text = statusText,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 12.sp,
                            color = if (coachState.isLocked) LockEmerald else CrispWhite.copy(alpha = 0.92f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        } else if (draftBox == null) {
            val centerHint = when {
                coachState.phase == CoachPhase.SCANNING || coachState.isScanning -> "finding your shot…"
                coachState.phase == CoachPhase.ERROR -> coachState.errorMessage?.lowercase(Locale.US) ?: "Tap ✦ to scan a new scene"
                else -> "Tap ✦ to scan a new scene"
            }
            Surface(
                color = GlassSurface,
                shape = RoundedCornerShape(100.dp),
                border = BorderStroke(1.dp, GlassHighlight),
                modifier = Modifier
                    .align(Alignment.Center)
                    .testTag("coach_status_pill")
            ) {
                Text(
                    text = centerHint,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.sp,
                    color = if (coachState.isScanning) ReticleGold else WarmSilver,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = isPinchingHudVisible,
            enter = fadeIn(tween(90)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val eqMm = (baseFocalLengthMm * pinchHudZoomValue).roundToInt().coerceAtLeast(12)
            Surface(
                color = GlassSurface,
                shape = RoundedCornerShape(100.dp),
                border = BorderStroke(1.dp, GlassHighlight)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = formatExactTenthZoom(pinchHudZoomValue),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 20.sp,
                        color = ReticleGold
                    )
                    Text(
                        text = "${eqMm}MM",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        letterSpacing = 1.2.sp,
                        color = WarmSilver
                    )
                }
            }
        }
    }
}
