package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.CompositionAiService
import com.example.camera.AspectRatioMode
import com.example.camera.FlashModeOption
import com.example.camera.FramedCameraController
import com.example.camera.ProManualState
import com.example.camera.SensorOpticsInfo
import com.example.camera.TapFocusEvent
import com.example.camera.ZoomCapabilities
import com.example.data.PhotoRecord
import com.example.data.PhotoRepository
import com.example.data.local.FramedDatabase
import com.example.data.model.EditRecipe
import com.example.data.model.FilmPresets
import com.example.poses.PoseGuide
import com.example.tracking.CandidateFrame
import com.example.tracking.CoachPhase
import com.example.tracking.CompositionCoachState
import com.example.tracking.MotionFusedTracker
import com.example.tracking.NormalizedBox
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "FramedViewModel"

sealed interface FramedRoute {
    data object Camera : FramedRoute
    data object Library : FramedRoute
    data class FilmLab(val photoId: Long) : FramedRoute
}

/**
 * Low-frequency camera UI state (isolated from 60fps tracking updates to eliminate UI recomposition jank).
 */
data class CameraScreenState(
    val aspectRatio: AspectRatioMode = AspectRatioMode.RATIO_3_4,
    val flashMode: FlashModeOption = FlashModeOption.OFF,
    val isFrontCamera: Boolean = false,
    val isRawEnabled: Boolean = false,
    val opticsInfo: SensorOpticsInfo = SensorOpticsInfo(),
    val zoomCapabilities: ZoomCapabilities = ZoomCapabilities(),
    val proManual: ProManualState = ProManualState(),
    val tapFocus: TapFocusEvent? = null,
    val isCapturing: Boolean = false,
    val activePose: PoseGuide? = null,
    val poseOpacity: Float = 0.62f,
    val poseFlipped: Boolean = false,
    val isPosePickerOpen: Boolean = false
)

data class FilmLabUiState(
    val photo: PhotoRecord? = null,
    val previewBitmap: Bitmap? = null,
    val recipe: EditRecipe = EditRecipe(),
    val isComparingOriginal: Boolean = false,
    val isBusy: Boolean = false
)

sealed interface OneShotEvent {
    data class ToastMessage(val message: String) : OneShotEvent
    data class ShareImage(val contentUri: Uri, val preferInstagram: Boolean) : OneShotEvent
    data object TriggerLockHaptic : OneShotEvent
}

class FramedViewModel(application: Application) : AndroidViewModel(application) {

    private val database = FramedDatabase.getInstance(application)
    val repository = PhotoRepository(application, database.photoDao())
    val cameraController = FramedCameraController(application)
    private val aiService = CompositionAiService()
    private val tracker = MotionFusedTracker(application)

    private val _route = MutableStateFlow<FramedRoute>(FramedRoute.Camera)
    val route: StateFlow<FramedRoute> = _route.asStateFlow()

    private val _cameraState = MutableStateFlow(CameraScreenState())
    val cameraState: StateFlow<CameraScreenState> = _cameraState.asStateFlow()

    // Dedicated high-frequency flow for the target box overlay ONLY (keeps rest of UI at 0 recompositions/sec!)
    private val _coachState = MutableStateFlow(CompositionCoachState())
    val coachState: StateFlow<CompositionCoachState> = _coachState.asStateFlow()

    private val _labState = MutableStateFlow(FilmLabUiState())
    val labState: StateFlow<FilmLabUiState> = _labState.asStateFlow()

    private val _events = MutableSharedFlow<OneShotEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<OneShotEvent> = _events.asSharedFlow()

    val libraryPhotos: StateFlow<List<PhotoRecord>> = repository.allPhotos
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var wasLockedPreviously = false
    private var previousRouteBeforeLab: FramedRoute = FramedRoute.Camera
    private var activeScanJob: Job? = null

    init {
        cameraController.isTrackingActive = { tracker.hasActiveTarget }

        cameraController.onZoomStateChanged = { caps ->
            tracker.updateCurrentZoom(caps.currentZoom)
            _cameraState.update { state ->
                if (state.zoomCapabilities == caps) state else state.copy(zoomCapabilities = caps)
            }
        }

        cameraController.onHardwareProRangesChanged = { proRanges, optics ->
            _cameraState.update {
                it.copy(
                    proManual = proRanges.copy(isDrawerOpen = it.proManual.isDrawerOpen),
                    opticsInfo = optics
                )
            }
        }

        cameraController.onFrameForTracker = { packet ->
            val currentZoom = _cameraState.value.zoomCapabilities.currentZoom
            val updatedCoach = tracker.processFrame(packet, currentZoom)
            if (updatedCoach != null) {
                if (updatedCoach.isLocked && !wasLockedPreviously) {
                    wasLockedPreviously = true
                    _events.tryEmit(OneShotEvent.TriggerLockHaptic)
                } else if (!updatedCoach.isLocked) {
                    wasLockedPreviously = false
                }
                _coachState.value = updatedCoach
            }
        }
    }

    /**
     * Tap-triggered AI Scene Scan (runs ONLY when the user explicitly taps the ✦ Scan button).
     */
    fun triggerInstantScan() {
        if (activeScanJob?.isActive == true) return
        activeScanJob = viewModelScope.launch {
            _coachState.update {
                it.copy(
                    phase = CoachPhase.SCANNING,
                    isScanning = true,
                    directionalCue = "finding your shot…",
                    errorMessage = null
                )
            }

            val previewBmp = cameraController.captureNextPreviewBitmapForAi(maxDimension = 896)
            if (previewBmp == null) {
                _coachState.update {
                    it.copy(
                        phase = if (it.box != null) CoachPhase.TRACKING else CoachPhase.IDLE,
                        isScanning = false,
                        errorMessage = "camera frame not ready"
                    )
                }
                return@launch
            }

            val camState = _cameraState.value
            val currentZoom = camState.zoomCapabilities.currentZoom
            val aspectRatioLabel = camState.aspectRatio.label
            try {
                val analysis = withContext(Dispatchers.IO) {
                    aiService.analyzeLiveScene(previewBmp, currentZoom, aspectRatioLabel)
                }
                val candidateFrames = analysis.frames.mapIndexed { idx, t ->
                    CandidateFrame(
                        id = t.id,
                        rank = idx + 1,
                        label = t.label,
                        box = NormalizedBox(t.xMin, t.yMin, t.xMax, t.yMax).clamped(),
                        recommendedZoom = t.recommendedZoom,
                        compositionTip = t.compositionTip,
                        compositionRule = t.compositionRule,
                        score = t.score
                    )
                }

                val updated = tracker.setLiveCandidates(
                    newSceneSummary = analysis.sceneSummary,
                    newCandidates = candidateFrames,
                    selectIndex = 0,
                    currentZoom = _cameraState.value.zoomCapabilities.currentZoom
                )
                wasLockedPreviously = updated.isLocked
                if (updated.isLocked) {
                    _events.tryEmit(OneShotEvent.TriggerLockHaptic)
                }
                _coachState.value = updated.copy(isScanning = false)
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "AI scan timed out", e)
                _coachState.update {
                    it.copy(
                        isScanning = false,
                        phase = if (it.box != null) CoachPhase.TRACKING else CoachPhase.ERROR,
                        errorMessage = "scan timed out — tap ✦ to retry"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI scan failed", e)
                _coachState.update {
                    it.copy(
                        isScanning = false,
                        phase = if (it.box != null) CoachPhase.TRACKING else CoachPhase.ERROR,
                        errorMessage = e.localizedMessage ?: "scan unavailable"
                    )
                }
            } finally {
                previewBmp.recycle()
            }
        }
    }

    // --- Navigation ---
    fun navigateToLibrary() {
        tracker.stopSensors()
        _route.value = FramedRoute.Library
    }

    fun navigateBackFromLibrary() {
        if (tracker.hasActiveTarget) tracker.startSensors()
        _route.value = FramedRoute.Camera
    }

    fun openFilmLab(photoId: Long, fromRoute: FramedRoute = _route.value) {
        tracker.stopSensors()
        previousRouteBeforeLab = fromRoute
        _route.value = FramedRoute.FilmLab(photoId)
        viewModelScope.launch {
            _labState.update { it.copy(isBusy = true) }
            val record = repository.getPhotoById(photoId)
            if (record == null) {
                _labState.update { it.copy(isBusy = false) }
                _route.value = FramedRoute.Camera
                return@launch
            }
            val bmp = repository.loadPreviewBitmap(record.originalPath, maxDimension = 1080)
            _labState.value = FilmLabUiState(
                photo = record,
                previewBitmap = bmp,
                recipe = record.recipe,
                isComparingOriginal = false,
                isBusy = false
            )
        }
    }

    fun closeFilmLab() {
        val oldBmp = _labState.value.previewBitmap
        _labState.value = FilmLabUiState()
        oldBmp?.recycle()
        _route.value = previousRouteBeforeLab
        if (previousRouteBeforeLab == FramedRoute.Camera && tracker.hasActiveTarget) {
            tracker.startSensors()
        }
    }

    // --- Camera Controls ---
    fun setAspectRatio(mode: AspectRatioMode) {
        _cameraState.update { it.copy(aspectRatio = mode) }
    }

    fun cycleFlashMode() {
        _cameraState.update { state ->
            val next = state.flashMode.next()
            cameraController.setFlashMode(next)
            state.copy(flashMode = next)
        }
    }

    fun toggleRawMode() {
        val state = _cameraState.value
        if (!state.opticsInfo.isRawSupported) {
            _events.tryEmit(OneShotEvent.ToastMessage("ProRAW unavailable on this sensor"))
            return
        }
        _cameraState.update { it.copy(isRawEnabled = !it.isRawEnabled) }
    }

    fun toggleFrontBackCamera() {
        activeScanJob?.cancel()
        tracker.clear()
        wasLockedPreviously = false
        _coachState.value = CompositionCoachState()
        _cameraState.update { state -> state.copy(isFrontCamera = !state.isFrontCamera) }
    }

    fun toggleProDrawer() {
        _cameraState.update { it.copy(proManual = it.proManual.copy(isDrawerOpen = !it.proManual.isDrawerOpen)) }
    }

    fun updateManualIso(iso: Int) {
        _cameraState.update { state ->
            val updated = state.proManual.copy(
                isManualExposure = true,
                iso = iso.coerceIn(state.proManual.minIso, state.proManual.maxIso)
            )
            cameraController.applyProControls(updated)
            state.copy(proManual = updated)
        }
    }

    fun updateManualShutter(shutterNs: Long) {
        _cameraState.update { state ->
            val updated = state.proManual.copy(
                isManualExposure = true,
                shutterSpeedNs = shutterNs.coerceIn(state.proManual.minShutterNs, state.proManual.maxShutterNs)
            )
            cameraController.applyProControls(updated)
            state.copy(proManual = updated)
        }
    }

    fun updateEvIndex(evIndex: Int) {
        _cameraState.update { state ->
            val updated = state.proManual.copy(
                isManualExposure = false,
                evIndex = evIndex.coerceIn(state.proManual.minEvIndex, state.proManual.maxEvIndex)
            )
            cameraController.applyProControls(updated)
            state.copy(proManual = updated)
        }
    }

    fun resetProToAuto() {
        _cameraState.update { state ->
            val updated = state.proManual.copy(
                isManualExposure = false,
                evIndex = 0
            )
            cameraController.applyProControls(updated)
            state.copy(proManual = updated)
        }
    }

    fun setZoom(zoom: Float) {
        val caps = _cameraState.value.zoomCapabilities
        val clamped = zoom.coerceIn(caps.minZoom, caps.maxZoom)
        cameraController.setZoomRatio(clamped)
    }

    fun onTapToFocus(x: Float, y: Float) {
        cameraController.tapToFocus(x, y)
        _cameraState.update { it.copy(tapFocus = TapFocusEvent(x, y)) }
    }

    // --- Candidate Frame & Manual Framing ---
    fun selectCandidateFrame(index: Int) {
        val currentZoom = _cameraState.value.zoomCapabilities.currentZoom
        val updated = tracker.selectCandidate(index, currentZoom) ?: return
        wasLockedPreviously = updated.isLocked
        if (updated.isLocked) {
            _events.tryEmit(OneShotEvent.TriggerLockHaptic)
        }
        _coachState.value = updated
    }

    fun setManualUserFrame(box: NormalizedBox) {
        val currentZoom = _cameraState.value.zoomCapabilities.currentZoom
        wasLockedPreviously = false
        _coachState.value = tracker.startManualUserFrame(box, currentZoom)
    }

    fun adjustActiveBox(updatedBox: NormalizedBox) {
        val currentZoom = _cameraState.value.zoomCapabilities.currentZoom
        _coachState.value = tracker.updateManualBox(updatedBox, currentZoom)
    }

    fun clearCoach() {
        activeScanJob?.cancel()
        tracker.clear()
        wasLockedPreviously = false
        _coachState.value = CompositionCoachState()
    }

    // --- Live Pose Guides ---
    fun setPosePickerOpen(open: Boolean) {
        _cameraState.update { it.copy(isPosePickerOpen = open) }
    }

    fun selectPose(pose: PoseGuide?) {
        _cameraState.update { it.copy(activePose = pose, isPosePickerOpen = false) }
    }

    fun setPoseOpacity(opacity: Float) {
        _cameraState.update { it.copy(poseOpacity = opacity.coerceIn(0.10f, 1.0f)) }
    }

    fun togglePoseFlip() {
        _cameraState.update { it.copy(poseFlipped = !it.poseFlipped) }
    }

    // --- Shutter Capture ---
    fun captureShutter() {
        val state = _cameraState.value
        if (state.isCapturing) return
        _cameraState.update { it.copy(isCapturing = true) }

        viewModelScope.launch {
            try {
                val outFile = repository.createCaptureOutputFile()
                val captureFiles = cameraController.capturePhoto(
                    outputJpegFile = outFile,
                    aspectRatioMode = state.aspectRatio,
                    proState = state.proManual,
                    opticsInfo = state.opticsInfo,
                    currentZoom = state.zoomCapabilities.currentZoom,
                    isRawEnabled = state.isRawEnabled
                )
                val record = repository.saveCapturedPhoto(
                    jpegFile = captureFiles.jpegFile,
                    rawFile = captureFiles.rawFile,
                    fallbackExif = captureFiles.exif,
                    aspectRatio = state.aspectRatio.label,
                    aiLabel = _coachState.value.label.takeIf { it.isNotBlank() }
                )
                _cameraState.update { it.copy(isCapturing = false) }
                openFilmLab(record.id, fromRoute = FramedRoute.Camera)
            } catch (e: Exception) {
                Log.e(TAG, "Capture failed", e)
                _cameraState.update { it.copy(isCapturing = false) }
                _events.tryEmit(OneShotEvent.ToastMessage("Capture failed"))
            }
        }
    }

    // --- Library Import ---
    fun importPhotoFromGallery(uri: Uri) {
        viewModelScope.launch {
            try {
                val imported = repository.importFromGalleryUri(uri)
                openFilmLab(imported.id, fromRoute = FramedRoute.Library)
            } catch (e: Exception) {
                Log.e(TAG, "Import failed", e)
                _events.tryEmit(OneShotEvent.ToastMessage("Import failed"))
            }
        }
    }

    // --- Film Lab Non-Destructive Editing ---
    fun applyFilmLook(lookId: String) {
        _labState.update { state ->
            val stamp = state.recipe.dateStampText
            val preserveFrame = state.recipe.frameStyle
            val preserveStamp = state.recipe.dateStampEnabled
            val presetRecipe = FilmPresets.recipeForLook(lookId, stamp).copy(
                frameStyle = preserveFrame,
                dateStampEnabled = if (lookId == "ALBUM") true else preserveStamp
            )
            state.copy(recipe = presetRecipe)
        }
    }

    fun updateRecipe(transform: (EditRecipe) -> EditRecipe) {
        _labState.update { it.copy(recipe = transform(it.recipe)) }
    }

    fun setCompareOriginal(comparing: Boolean) {
        _labState.update { it.copy(isComparingOriginal = comparing) }
    }

    fun saveLabRecipeAndClose() {
        val current = _labState.value
        val photo = current.photo ?: return
        viewModelScope.launch {
            _labState.update { it.copy(isBusy = true) }
            try {
                repository.saveNonDestructiveRecipe(photo, current.recipe)
                _events.tryEmit(OneShotEvent.ToastMessage("Saved to library"))
                closeFilmLab()
            } catch (e: Exception) {
                _labState.update { it.copy(isBusy = false) }
                _events.tryEmit(OneShotEvent.ToastMessage("Save failed"))
            }
        }
    }

    fun deleteEditingPhoto() {
        val photo = _labState.value.photo ?: return
        viewModelScope.launch {
            repository.deletePhoto(photo)
            _events.tryEmit(OneShotEvent.ToastMessage("Deleted"))
            closeFilmLab()
        }
    }

    fun exportToGallery() {
        val current = _labState.value
        val photo = current.photo ?: return
        if (current.isBusy) return
        viewModelScope.launch {
            _labState.update { it.copy(isBusy = true) }
            try {
                repository.saveNonDestructiveRecipe(photo, current.recipe)
                repository.exportToCameraRoll(photo, current.recipe)
                _events.tryEmit(OneShotEvent.ToastMessage("Saved to gallery"))
            } catch (e: Exception) {
                Log.e(TAG, "Export failed", e)
                _events.tryEmit(OneShotEvent.ToastMessage("Export failed"))
            } finally {
                _labState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun sharePhoto(preferInstagram: Boolean) {
        val current = _labState.value
        val photo = current.photo ?: return
        if (current.isBusy) return
        viewModelScope.launch {
            _labState.update { it.copy(isBusy = true) }
            try {
                repository.saveNonDestructiveRecipe(photo, current.recipe)
                val uri = repository.renderShareFileUri(photo, current.recipe)
                _events.tryEmit(OneShotEvent.ShareImage(uri, preferInstagram))
            } catch (e: Exception) {
                Log.e(TAG, "Share preparation failed", e)
                _events.tryEmit(OneShotEvent.ToastMessage("Share failed"))
            } finally {
                _labState.update { it.copy(isBusy = false) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeScanJob?.cancel()
        tracker.stopSensors()
        cameraController.release()
        _labState.value.previewBitmap?.recycle()
    }
}
