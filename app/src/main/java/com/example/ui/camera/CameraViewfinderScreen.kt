package com.example.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.camera.AspectRatioMode
import com.example.camera.FlashModeOption
import com.example.camera.FramedCameraController
import com.example.camera.ProManualState
import com.example.data.PhotoRecord
import com.example.poses.PoseGuide
import com.example.poses.PoseOverlayCanvas
import com.example.tracking.CandidateFrame
import com.example.tracking.CompositionCoachState
import com.example.tracking.NormalizedBox
import com.example.ui.components.ThinCameraFlipIcon
import com.example.ui.components.ThinCheckIcon
import com.example.ui.components.ThinFlashIcon
import com.example.ui.components.ThinPoseIcon
import com.example.ui.components.ThinSlidersIcon
import com.example.ui.components.ThinSparkleIcon
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DarkroomSurface
import com.example.ui.theme.ElevatedGraphite
import com.example.ui.theme.GlassHighlight
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LockEmerald
import com.example.ui.theme.MachinedGraphite
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.Obsidian
import com.example.ui.theme.ReticleGold
import com.example.ui.theme.WarmSilver
import com.example.viewmodel.CameraScreenState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln

@Composable
fun CameraViewfinderScreen(
    state: CameraScreenState,
    coachStateFlow: StateFlow<CompositionCoachState>,
    latestPhoto: PhotoRecord?,
    cameraController: FramedCameraController,
    onSelectAspectRatio: (AspectRatioMode) -> Unit,
    onTriggerInstantScan: () -> Unit,
    onToggleRaw: () -> Unit,
    onCycleFlash: () -> Unit,
    onToggleProDrawer: () -> Unit,
    onUpdateIso: (Int) -> Unit,
    onUpdateShutter: (Long) -> Unit,
    onUpdateEv: (Int) -> Unit,
    onResetProAuto: () -> Unit,
    onSetZoom: (Float) -> Unit,
    onTapFocus: (Float, Float) -> Unit,
    onSelectCandidate: (Int) -> Unit,
    onManualBoxDrawn: (NormalizedBox) -> Unit,
    onAdjustActiveBox: (NormalizedBox) -> Unit,
    onClearCoach: () -> Unit,
    onOpenPosePicker: () -> Unit,
    onDismissPosePicker: () -> Unit,
    onSelectPose: (PoseGuide?) -> Unit,
    onPoseOpacityChange: (Float) -> Unit,
    onTogglePoseFlip: () -> Unit,
    onCaptureShutter: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenLibrary: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionGate(
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenLibrary = onOpenLibrary
        )
        return
    }

    // PERFORMANCE mode uses hardware SurfaceView zero-copy rendering for locked 60fps viewfinder smoothness
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
    }

    var isPinchingOnViewfinder by remember { mutableStateOf(false) }
    var isAspectPopoverOpen by remember { mutableStateOf(false) }

    LaunchedEffect(state.isFrontCamera, lifecycleOwner) {
        cameraController.bindCamera(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            isFrontCamera = state.isFrontCamera,
            flashMode = state.flashMode,
            isRawRequested = state.isRawEnabled,
            proState = state.proManual
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Obsidian)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // BAND 1: Compact & Floating Minimalist Top Bar (zero idle animations)
            TopMinimalCameraBar(
                aspectLabel = state.aspectRatio.label,
                isRawEnabled = state.isRawEnabled,
                flashMode = state.flashMode,
                isProOpen = state.proManual.isDrawerOpen,
                isManualActive = state.proManual.isManualExposure,
                isPopoverOpen = isAspectPopoverOpen,
                onToggleAspectPopover = { isAspectPopoverOpen = !isAspectPopoverOpen },
                onCycleFlash = onCycleFlash,
                onTogglePro = onToggleProDrawer
            )

            // BAND 2: Center Viewfinder (Full Focus — sharp aspect crop framed by pure #000000 bars)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Obsidian),
                contentAlignment = Alignment.Center
            ) {
                val frameRatio = state.aspectRatio.ratioWidth / state.aspectRatio.ratioHeight
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(frameRatio, matchHeightConstraintsFirst = false)
                        .background(Obsidian)
                ) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (state.activePose != null) {
                        PoseOverlayCanvas(
                            pose = state.activePose,
                            opacity = state.poseOpacity,
                            flipHorizontal = state.poseFlipped,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // High-frequency 60fps tracking overlay (isolated collection)
                    CompositionInteractiveOverlay(
                        coachStateFlow = coachStateFlow,
                        tapFocus = state.tapFocus,
                        zoomCapabilities = state.zoomCapabilities,
                        baseFocalLengthMm = state.opticsInfo.focalLengthMm,
                        onTapFocus = onTapFocus,
                        onPinchZoom = onSetZoom,
                        onPinchingStateChanged = { isPinchingOnViewfinder = it },
                        onSelectCandidate = onSelectCandidate,
                        onManualBoxDrawn = onManualBoxDrawn,
                        onAdjustActiveBox = onAdjustActiveBox,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (state.activePose != null) {
                        ActivePoseQuickBar(
                            poseTitle = state.activePose.title,
                            opacity = state.poseOpacity,
                            flipped = state.poseFlipped,
                            onOpacityChange = onPoseOpacityChange,
                            onToggleFlip = onTogglePoseFlip,
                            onClearPose = { onSelectPose(null) },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    } else {
                        CandidateFramesStripHost(
                            coachStateFlow = coachStateFlow,
                            onSelectCandidate = onSelectCandidate,
                            onClearCoach = onClearCoach,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = state.proManual.isDrawerOpen,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                ProManualDrawer(
                    proState = state.proManual,
                    onUpdateIso = onUpdateIso,
                    onUpdateShutter = onUpdateShutter,
                    onUpdateEv = onUpdateEv,
                    onResetAuto = onResetProAuto
                )
            }

            // BAND 3: Bottom Control Deck
            BottomMinimalDeck(
                state = state,
                coachStateFlow = coachStateFlow,
                latestPhoto = latestPhoto,
                isPinchingOnViewfinder = isPinchingOnViewfinder,
                onSetZoom = onSetZoom,
                onTriggerInstantScan = onTriggerInstantScan,
                onCaptureShutter = onCaptureShutter,
                onOpenPosePicker = onOpenPosePicker,
                onSwitchCamera = onSwitchCamera,
                onOpenLibrary = onOpenLibrary
            )
        }

        // Floating Dark Aspect Ratio + ProRAW Popover Menu
        AnimatedVisibility(
            visible = isAspectPopoverOpen,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(110))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { isAspectPopoverOpen = false }
            ) {
                AspectAndRawPopover(
                    selectedAspect = state.aspectRatio,
                    isRawEnabled = state.isRawEnabled,
                    isRawSupported = state.opticsInfo.isRawSupported,
                    onSelectAspect = { mode ->
                        onSelectAspectRatio(mode)
                        isAspectPopoverOpen = false
                    },
                    onToggleRaw = onToggleRaw,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(top = 54.dp, start = 16.dp)
                )
            }
        }

        if (state.isCapturing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.22f))
            )
        }
    }

    if (state.isPosePickerOpen) {
        PosePickerBottomSheet(
            activePose = state.activePose,
            poseOpacity = state.poseOpacity,
            poseFlipped = state.poseFlipped,
            onSelectPose = onSelectPose,
            onOpacityChange = onPoseOpacityChange,
            onToggleFlip = onTogglePoseFlip,
            onDismiss = onDismissPosePicker
        )
    }
}

@Composable
private fun TopMinimalCameraBar(
    aspectLabel: String,
    isRawEnabled: Boolean,
    flashMode: FlashModeOption,
    isProOpen: Boolean,
    isManualActive: Boolean,
    isPopoverOpen: Boolean,
    onToggleAspectPopover: () -> Unit,
    onCycleFlash: () -> Unit,
    onTogglePro: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Aspect Ratio + ProRAW popover trigger pill
        Surface(
            color = GlassSurface,
            shape = RoundedCornerShape(100.dp),
            border = BorderStroke(1.dp, if (isPopoverOpen) ReticleGold.copy(alpha = 0.7f) else GlassHighlight),
            modifier = Modifier
                .clip(RoundedCornerShape(100.dp))
                .clickable(onClick = onToggleAspectPopover)
                .testTag("aspect_ratio_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = aspectLabel,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    color = CrispWhite
                )
                if (isRawEnabled) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "ProRAW",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        color = ReticleGold
                    )
                }
            }
        }

        // Right: Ultra-thin Flash & Pro manual icon triggers
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = GlassSurface,
                shape = CircleShape,
                border = BorderStroke(1.dp, GlassHighlight),
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCycleFlash)
                    .testTag("flash_toggle_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val modeInt = when (flashMode) {
                        FlashModeOption.OFF -> 0
                        FlashModeOption.AUTO -> 1
                        FlashModeOption.ON -> 2
                    }
                    ThinFlashIcon(
                        mode = modeInt,
                        tint = if (flashMode == FlashModeOption.ON) ReticleGold else CrispWhite,
                        contentDescription = "Flash ${flashMode.label}",
                        size = 16.dp
                    )
                }
            }

            Surface(
                color = GlassSurface,
                shape = CircleShape,
                border = BorderStroke(
                    1.dp,
                    if (isProOpen || isManualActive) ReticleGold.copy(alpha = 0.7f) else GlassHighlight
                ),
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onTogglePro)
                    .testTag("pro_drawer_toggle")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    ThinSlidersIcon(
                        tint = if (isProOpen || isManualActive) ReticleGold else CrispWhite,
                        contentDescription = "Pro manual controls",
                        size = 16.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun CandidateFramesStripHost(
    coachStateFlow: StateFlow<CompositionCoachState>,
    onSelectCandidate: (Int) -> Unit,
    onClearCoach: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Only recompose when the discovered candidate list or selection index changes (NOT on 60fps box coordinates!)
    val stripModel by remember(coachStateFlow) {
        coachStateFlow
            .map { state ->
                Triple(
                    state.candidates.map { Triple(it.id, it.label, it.recommendedZoom) },
                    state.selectedCandidateIndex,
                    state.isUserFrame to (state.box != null)
                )
            }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = Triple(emptyList(), 0, false to false))

    val (items, selectedIdx, flags) = stripModel
    val (isUserFrame, hasBox) = flags

    if (items.size > 1 && !isUserFrame) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = modifier
                .fillMaxWidth()
                .testTag("live_best_frames_strip")
        ) {
            itemsIndexed(items, key = { _, item -> item.first }) { idx, (_, label, recZoom) ->
                val selected = idx == selectedIdx
                val zoomLabel = if (kotlin.math.abs(recZoom - 0.5f) < 0.06f) {
                    ".5x"
                } else {
                    formatExactTenthZoom(recZoom)
                }
                Surface(
                    color = GlassSurface,
                    shape = RoundedCornerShape(100.dp),
                    border = BorderStroke(
                        1.dp,
                        if (selected) ReticleGold.copy(alpha = 0.8f) else GlassHighlight
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .clickable { onSelectCandidate(idx) }
                        .testTag("candidate_frame_pill_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(if (selected) ReticleGold else MutedSteel)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = label.lowercase(Locale.US),
                            fontFamily = InterFontFamily,
                            fontSize = 11.sp,
                            color = if (selected) CrispWhite else WarmSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = zoomLabel,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = if (selected) ReticleGold else MutedSteel,
                            maxLines = 1
                        )
                    }
                }
            }
            item(key = "clear_scan_pill") {
                Surface(
                    color = GlassSurface,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, GlassHighlight),
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClearCoach)
                        .testTag("clear_coach_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear frame",
                            tint = WarmSilver,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    } else if (hasBox) {
        Surface(
            color = GlassSurface,
            shape = RoundedCornerShape(100.dp),
            border = BorderStroke(1.dp, GlassHighlight),
            modifier = modifier
                .clip(RoundedCornerShape(100.dp))
                .clickable(onClick = onClearCoach)
                .testTag("clear_coach_button")
        ) {
            Text(
                text = "clear frame",
                fontFamily = InterFontFamily,
                fontSize = 11.sp,
                color = WarmSilver,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun AspectAndRawPopover(
    selectedAspect: AspectRatioMode,
    isRawEnabled: Boolean,
    isRawSupported: Boolean,
    onSelectAspect: (AspectRatioMode) -> Unit,
    onToggleRaw: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xEB121212),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, GlassHighlight),
        modifier = modifier
            .width(196.dp)
            .testTag("aspect_popover_menu")
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            AspectRatioMode.entries.forEach { mode ->
                val isSelected = mode == selectedAspect
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectAspect(mode) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("aspect_option_${mode.label}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = mode.label,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                        fontSize = 13.sp,
                        color = if (isSelected) CrispWhite else WarmSilver
                    )
                    if (isSelected) {
                        ThinCheckIcon(
                            tint = ReticleGold,
                            contentDescription = "Selected aspect ratio",
                            size = 14.dp
                        )
                    }
                }
            }

            HorizontalDivider(
                color = HairlineBorder,
                thickness = 1.dp,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleRaw)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("raw_toggle_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "ProRAW",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = if (isRawEnabled) ReticleGold else CrispWhite
                    )
                    if (!isRawSupported) {
                        Text(
                            text = "jpeg fallback",
                            fontFamily = InterFontFamily,
                            fontSize = 10.sp,
                            color = MutedSteel
                        )
                    }
                }
                Switch(
                    checked = isRawEnabled,
                    onCheckedChange = { onToggleRaw() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Obsidian,
                        checkedTrackColor = ReticleGold,
                        uncheckedThumbColor = WarmSilver,
                        uncheckedTrackColor = ElevatedGraphite,
                        uncheckedBorderColor = Color.Transparent
                    )
                )
            }
        }
    }
}

@Composable
private fun ActivePoseQuickBar(
    poseTitle: String,
    opacity: Float,
    flipped: Boolean,
    onOpacityChange: (Float) -> Unit,
    onToggleFlip: () -> Unit,
    onClearPose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = GlassSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, GlassHighlight),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = poseTitle.lowercase(Locale.US),
                fontFamily = InterFontFamily,
                fontSize = 11.sp,
                color = ReticleGold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(84.dp)
            )
            Slider(
                value = opacity,
                onValueChange = onOpacityChange,
                valueRange = 0.15f..1.0f,
                colors = SliderDefaults.colors(
                    thumbColor = CrispWhite,
                    activeTrackColor = CrispWhite,
                    inactiveTrackColor = HairlineBorder
                ),
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onToggleFlip, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Default.Flip,
                    contentDescription = "Flip pose",
                    tint = if (flipped) ReticleGold else CrispWhite,
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(onClick = onClearPose, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Remove pose guide",
                    tint = WarmSilver,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ProManualDrawer(
    proState: ProManualState,
    onUpdateIso: (Int) -> Unit,
    onUpdateShutter: (Long) -> Unit,
    onUpdateEv: (Int) -> Unit,
    onResetAuto: () -> Unit
) {
    var activeDial by remember { mutableIntStateOf(0) }

    Surface(
        color = DarkroomSurface,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pro_manual_drawer")
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ProMinimalTab("EV ${proState.formattedEv()}", activeDial == 0, { activeDial = 0 }, "pro_tab_ev")
                    ProMinimalTab("ISO ${proState.iso}", activeDial == 1, { activeDial = 1 }, "pro_tab_iso")
                    ProMinimalTab("S ${proState.formattedShutter()}", activeDial == 2, { activeDial = 2 }, "pro_tab_shutter")
                }

                Text(
                    text = if (proState.isManualExposure) "AUTO" else "AE",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = if (proState.isManualExposure) ReticleGold else LockEmerald,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onResetAuto)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("pro_auto_reset_button")
                )
            }

            when (activeDial) {
                0 -> {
                    Slider(
                        value = proState.evIndex.toFloat(),
                        onValueChange = { onUpdateEv(it.toInt()) },
                        valueRange = proState.minEvIndex.toFloat()..proState.maxEvIndex.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = CrispWhite,
                            activeTrackColor = ReticleGold,
                            inactiveTrackColor = HairlineBorder
                        ),
                        modifier = Modifier.testTag("pro_ev_slider")
                    )
                }

                1 -> {
                    val logMin = ln(proState.minIso.toFloat().coerceAtLeast(1f))
                    val logMax = ln(proState.maxIso.toFloat().coerceAtLeast(proState.minIso + 1f))
                    val currentLog = ln(proState.iso.toFloat().coerceAtLeast(1f)).coerceIn(logMin, logMax)
                    Slider(
                        value = currentLog,
                        onValueChange = { v -> onUpdateIso(exp(v).toInt()) },
                        valueRange = logMin..logMax,
                        colors = SliderDefaults.colors(
                            thumbColor = CrispWhite,
                            activeTrackColor = ReticleGold,
                            inactiveTrackColor = HairlineBorder
                        ),
                        modifier = Modifier.testTag("pro_iso_slider")
                    )
                }

                2 -> {
                    val logMin = ln(proState.minShutterNs.toDouble().coerceAtLeast(1.0)).toFloat()
                    val logMax = ln(proState.maxShutterNs.toDouble().coerceAtLeast(proState.minShutterNs + 1.0)).toFloat()
                    val currentLog = ln(proState.shutterSpeedNs.toDouble().coerceAtLeast(1.0)).toFloat().coerceIn(logMin, logMax)
                    Slider(
                        value = currentLog,
                        onValueChange = { v -> onUpdateShutter(exp(v.toDouble()).toLong()) },
                        valueRange = logMin..logMax,
                        colors = SliderDefaults.colors(
                            thumbColor = CrispWhite,
                            activeTrackColor = ReticleGold,
                            inactiveTrackColor = HairlineBorder
                        ),
                        modifier = Modifier.testTag("pro_shutter_slider")
                    )
                }
            }
        }
    }
}

@Composable
private fun ProMinimalTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Text(
        text = label,
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        fontSize = 11.sp,
        color = if (selected) ReticleGold else MutedSteel,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(testTag)
    )
}

@Composable
private fun BottomMinimalDeck(
    state: CameraScreenState,
    coachStateFlow: StateFlow<CompositionCoachState>,
    latestPhoto: PhotoRecord?,
    isPinchingOnViewfinder: Boolean,
    onSetZoom: (Float) -> Unit,
    onTriggerInstantScan: () -> Unit,
    onCaptureShutter: () -> Unit,
    onOpenPosePicker: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenLibrary: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Obsidian)
            .navigationBarsPadding()
            .padding(top = 12.dp, bottom = 18.dp, start = 20.dp, end = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PrecisionOpticalZoomControl(
            zoomCapabilities = state.zoomCapabilities,
            baseFocalLengthMm = state.opticsInfo.focalLengthMm,
            isExternalPinching = isPinchingOnViewfinder,
            onSetZoom = onSetZoom
        )

        Spacer(Modifier.height(18.dp))

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            // Left Flanking Pair: Library Thumbnail + On-Demand ✦ Scan Button
            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MachinedGraphite)
                        .border(1.dp, GlassHighlight, RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenLibrary)
                        .testTag("library_thumbnail_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (latestPhoto != null) {
                        AsyncImage(
                            model = File(latestPhoto.thumbnailPath),
                            contentDescription = "Open photo library",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .border(1.2.dp, WarmSilver, RoundedCornerShape(3.dp))
                        )
                    }
                }

                ScanTriggerButton(
                    coachStateFlow = coachStateFlow,
                    onClick = onTriggerInstantScan
                )
            }

            // Dead-Center Classic Tactile Circular Shutter (only recomposes when lock boolean flips!)
            TactileShutterButton(
                coachStateFlow = coachStateFlow,
                isCapturing = state.isCapturing,
                onClick = onCaptureShutter
            )

            // Right Flanking Pair: Pose + Camera Flip
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = GlassSurface,
                    shape = CircleShape,
                    border = BorderStroke(
                        1.dp,
                        if (state.activePose != null) ReticleGold else GlassHighlight
                    ),
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenPosePicker)
                        .testTag("pose_overlay_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        ThinPoseIcon(
                            tint = if (state.activePose != null) ReticleGold else CrispWhite,
                            contentDescription = stringResource(R.string.pose_button_label),
                            size = 19.dp
                        )
                    }
                }

                Surface(
                    color = GlassSurface,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, GlassHighlight),
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onSwitchCamera)
                        .testTag("camera_switch_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        ThinCameraFlipIcon(
                            tint = CrispWhite,
                            contentDescription = "Switch front or rear camera",
                            size = 19.dp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanTriggerButton(
    coachStateFlow: StateFlow<CompositionCoachState>,
    onClick: () -> Unit
) {
    val isScanning by remember(coachStateFlow) {
        coachStateFlow.map { it.isScanning }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)

    Surface(
        color = GlassSurface,
        shape = CircleShape,
        border = BorderStroke(1.dp, if (isScanning) ReticleGold else GlassHighlight),
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .clickable(enabled = !isScanning, onClick = onClick)
            .testTag("scan_ai_button")
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isScanning) {
                CircularProgressIndicator(
                    color = ReticleGold,
                    strokeWidth = 1.5.dp,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                ThinSparkleIcon(
                    tint = ReticleGold,
                    contentDescription = "Scan scene for best frame",
                    size = 19.dp
                )
            }
        }
    }
}

@Composable
private fun TactileShutterButton(
    coachStateFlow: StateFlow<CompositionCoachState>,
    isCapturing: Boolean,
    onClick: () -> Unit
) {
    val isLocked by remember(coachStateFlow) {
        coachStateFlow.map { it.isLocked }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)

    val shutterInnerColor by animateColorAsState(
        targetValue = if (isLocked) LockEmerald else CrispWhite,
        animationSpec = tween(200),
        label = "shutter_disc"
    )
    val shutterRingColor by animateColorAsState(
        targetValue = if (isLocked) LockEmerald else CrispWhite.copy(alpha = 0.90f),
        animationSpec = tween(200),
        label = "shutter_ring"
    )

    // Only allocate an infinite pulse animation when ACTUALLY locked (zero idle frame churn!)
    val glowScale = if (isLocked) {
        val pulse = rememberInfiniteTransition(label = "lock_glow")
        val s by pulse.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = tween(620, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "glow_scale"
        )
        s
    } else {
        1.0f
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.graphicsLayer {
            scaleX = glowScale
            scaleY = glowScale
        }
    ) {
        if (isLocked) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(LockEmerald.copy(alpha = 0.34f), Color.Transparent)
                        )
                    )
            )
        }
        Box(
            modifier = Modifier
                .size(74.dp)
                .clip(CircleShape)
                .border(width = 2.dp, color = shutterRingColor, shape = CircleShape)
                .padding(5.dp)
                .clip(CircleShape)
                .background(shutterInnerColor)
                .clickable(enabled = !isCapturing, onClick = onClick)
                .testTag("shutter_button"),
            contentAlignment = Alignment.Center
        ) {
            if (isCapturing) {
                CircularProgressIndicator(
                    color = Obsidian,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun CameraPermissionGate(
    onRequestPermission: () -> Unit,
    onOpenLibrary: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Obsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = DarkroomSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, GlassHighlight)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ThinSparkleIcon(
                    tint = ReticleGold,
                    contentDescription = null,
                    size = 32.dp
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "camera access",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 18.sp,
                    color = CrispWhite
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "allow camera access to frame shots with ai guidance and film emulation.",
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    color = WarmSilver,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = onRequestPermission,
                    colors = ButtonDefaults.buttonColors(containerColor = ReticleGold, contentColor = Obsidian),
                    shape = RoundedCornerShape(100.dp),
                    modifier = Modifier.testTag("grant_camera_permission_button")
                ) {
                    Text(
                        text = "Enable Camera",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "open library",
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    color = WarmSilver,
                    modifier = Modifier
                        .clickable(onClick = onOpenLibrary)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}
