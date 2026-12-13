package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.ui.camera.CameraViewfinderScreen
import com.example.ui.lab.FilmLabScreen
import com.example.ui.library.LibraryScreen
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.FramedTheme
import com.example.ui.theme.GlassHighlight
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.Obsidian
import com.example.viewmodel.FramedRoute
import com.example.viewmodel.FramedViewModel
import com.example.viewmodel.OneShotEvent
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            FramedTheme {
                Surface(
                    color = Obsidian,
                    modifier = Modifier.fillMaxSize()
                ) {
                    val vm: FramedViewModel = viewModel()
                    val route by vm.route.collectAsStateWithLifecycle()
                    val cameraState by vm.cameraState.collectAsStateWithLifecycle()
                    val labState by vm.labState.collectAsStateWithLifecycle()
                    val libraryPhotos by vm.libraryPhotos.collectAsStateWithLifecycle()
                    val haptic = LocalHapticFeedback.current

                    var toastText by remember { mutableStateOf<String?>(null) }

                    LaunchedEffect(Unit) {
                        vm.events.collect { event ->
                            when (event) {
                                is OneShotEvent.ToastMessage -> {
                                    toastText = event.message
                                }
                                is OneShotEvent.TriggerLockHaptic -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                is OneShotEvent.ShareImage -> {
                                    launchShareIntent(event.contentUri, event.preferInstagram)
                                }
                            }
                        }
                    }

                    LaunchedEffect(toastText) {
                        if (toastText != null) {
                            delay(2200L)
                            toastText = null
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        when (route) {
                            is FramedRoute.Camera -> {
                                CameraViewfinderScreen(
                                    state = cameraState,
                                    coachStateFlow = vm.coachState,
                                    latestPhoto = libraryPhotos.firstOrNull(),
                                    cameraController = vm.cameraController,
                                    onSelectAspectRatio = vm::setAspectRatio,
                                    onTriggerInstantScan = vm::triggerInstantScan,
                                    onToggleRaw = vm::toggleRawMode,
                                    onCycleFlash = vm::cycleFlashMode,
                                    onToggleProDrawer = vm::toggleProDrawer,
                                    onUpdateIso = vm::updateManualIso,
                                    onUpdateShutter = vm::updateManualShutter,
                                    onUpdateEv = vm::updateEvIndex,
                                    onResetProAuto = vm::resetProToAuto,
                                    onSetZoom = vm::setZoom,
                                    onTapFocus = vm::onTapToFocus,
                                    onSelectCandidate = vm::selectCandidateFrame,
                                    onManualBoxDrawn = vm::setManualUserFrame,
                                    onAdjustActiveBox = vm::adjustActiveBox,
                                    onClearCoach = vm::clearCoach,
                                    onOpenPosePicker = { vm.setPosePickerOpen(true) },
                                    onDismissPosePicker = { vm.setPosePickerOpen(false) },
                                    onSelectPose = vm::selectPose,
                                    onPoseOpacityChange = vm::setPoseOpacity,
                                    onTogglePoseFlip = vm::togglePoseFlip,
                                    onCaptureShutter = vm::captureShutter,
                                    onSwitchCamera = vm::toggleFrontBackCamera,
                                    onOpenLibrary = vm::navigateToLibrary
                                )
                            }

                            is FramedRoute.Library -> {
                                LibraryScreen(
                                    photos = libraryPhotos,
                                    onBack = vm::navigateBackFromLibrary,
                                    onOpenPhoto = { id -> vm.openFilmLab(id, FramedRoute.Library) },
                                    onImportPhotoUri = vm::importPhotoFromGallery
                                )
                            }

                            is FramedRoute.FilmLab -> {
                                FilmLabScreen(
                                    state = labState,
                                    onSelectLook = vm::applyFilmLook,
                                    onUpdateRecipe = vm::updateRecipe,
                                    onCompareOriginal = vm::setCompareOriginal,
                                    onSave = vm::saveLabRecipeAndClose,
                                    onDelete = vm::deleteEditingPhoto,
                                    onExport = vm::exportToGallery,
                                    onShare = vm::sharePhoto,
                                    onBack = vm::closeFilmLab
                                )
                            }
                        }

                        // Subtle sliding top dark capsule toast (e.g., "Saved to library")
                        AnimatedVisibility(
                            visible = toastText != null,
                            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 10.dp)
                        ) {
                            Surface(
                                color = GlassSurface,
                                shape = RoundedCornerShape(100.dp),
                                border = BorderStroke(1.dp, GlassHighlight),
                                modifier = Modifier.testTag("top_toast_pill")
                            ) {
                                Text(
                                    text = toastText.orEmpty(),
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.sp,
                                    color = CrispWhite,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun launchShareIntent(contentUri: Uri, preferInstagram: Boolean) {
        if (preferInstagram) {
            val igIntent = Intent("com.instagram.share.ADD_TO_STORY").apply {
                setDataAndType(contentUri, "image/jpeg")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (igIntent.resolveActivity(packageManager) != null) {
                startActivity(igIntent)
                return
            }
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "Share Framed Print"))
    }
}
