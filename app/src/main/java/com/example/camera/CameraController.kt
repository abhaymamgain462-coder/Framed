package com.example.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.os.Build
import android.util.Log
import android.util.Range
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraFilter
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.camera.core.ZoomState
import com.example.data.model.ExifMetadata
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

private const val TAG = "FramedCameraController"

data class FramePacket(
    val lumaWidth: Int,
    val lumaHeight: Int,
    val luma: ByteArray,
    val rotationDegrees: Int,
    val isFrontCamera: Boolean,
    val timestampNs: Long
)

data class CaptureResultFiles(
    val jpegFile: File,
    val rawFile: File?,
    val exif: ExifMetadata
)

class FramedCameraController(private val context: Context) {

    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val captureExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var previewView: PreviewView? = null
    private var boundLifecycleOwner: LifecycleOwner? = null

    // Multi-lens rear camera discovery for true 0.5x ultra-wide support across all OEMs
    private var primaryRearCameraId: String? = null
    private var ultraWideRearCameraId: String? = null
    private var nativeSupportsSub1xZoom: Boolean = false
    private var isUsingSeparateUltraWideLens: Boolean = false
    private var lastFlashMode: FlashModeOption = FlashModeOption.OFF
    private var lastIsRawRequested: Boolean = false
    private var lastProState: ProManualState = ProManualState()

    // Track logical user zoom (0.5x .. maxZoom) cleanly even when bridging physical ultra-wide <-> main lens
    @Volatile
    private var logicalCurrentZoom: Float = 1.0f
    private var hardwareMaxZoom: Float = 5.0f
    private var observedZoomLiveData: LiveData<ZoomState>? = null
    private var observedZoomObserver: Observer<ZoomState>? = null

    @Volatile
    private var latestIsFront: Boolean = false

    // On-demand single-frame capture request for ✦ Scan (zero continuous background JPEG encoding)
    private val pendingScanRequest = AtomicReference<Pair<Int, CompletableDeferred<Bitmap?>>?>(null)

    // Pre-allocated scratch luma buffer reused across tracking frames (zero per-frame GC churn)
    private var reusableLumaBuffer = ByteArray(0)

    // Fast lock-free check so idle preview does literally ZERO CPU work in ImageAnalysis
    @Volatile
    var isTrackingActive: () -> Boolean = { false }

    var onFrameForTracker: ((FramePacket) -> Unit)? = null
    var onZoomStateChanged: ((ZoomCapabilities) -> Unit)? = null
    var onHardwareProRangesChanged: ((ProManualState, SensorOpticsInfo) -> Unit)? = null

    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        isFrontCamera: Boolean,
        flashMode: FlashModeOption,
        isRawRequested: Boolean,
        proState: ProManualState
    ) {
        this.boundLifecycleOwner = lifecycleOwner
        this.previewView = previewView
        this.latestIsFront = isFrontCamera
        this.lastFlashMode = flashMode
        this.lastIsRawRequested = isRawRequested
        this.lastProState = proState
        this.isUsingSeparateUltraWideLens = false
        this.logicalCurrentZoom = 1.0f

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                cameraProvider = provider
                discoverRearLenses(provider)
                bindUseCases(
                    provider = provider,
                    lifecycleOwner = lifecycleOwner,
                    previewView = previewView,
                    isFrontCamera = isFrontCamera,
                    flashMode = flashMode,
                    isRawRequested = isRawRequested,
                    proState = proState,
                    explicitCameraId = if (!isFrontCamera) primaryRearCameraId else null
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to bind CameraX provider", e)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    /**
     * Discovers whether the rear camera exposes a logical multi-camera with native 0.5x zoom
     * OR a separate physical ultra-wide rear camera ID (shorter focal length).
     */
    @OptIn(ExperimentalCamera2Interop::class)
    private fun discoverRearLenses(provider: ProcessCameraProvider) {
        primaryRearCameraId = null
        ultraWideRearCameraId = null
        nativeSupportsSub1xZoom = false

        val rearInfos = provider.availableCameraInfos.filter { info ->
            val facing = Camera2CameraInfo.from(info)
                .getCameraCharacteristic(CameraCharacteristics.LENS_FACING)
            facing == CameraCharacteristics.LENS_FACING_BACK
        }
        if (rearInfos.isEmpty()) return

        // 1. Prefer any logical multi-camera that natively supports zoomRatio <= 0.65f
        val nativeMulti = rearInfos.firstOrNull { info ->
            val minZ = info.zoomState.value?.minZoomRatio ?: 1f
            minZ <= 0.65f
        }
        if (nativeMulti != null) {
            primaryRearCameraId = Camera2CameraInfo.from(nativeMulti).cameraId
            nativeSupportsSub1xZoom = true
            return
        }

        // 2. Otherwise inspect focal lengths across rear lenses to locate a physical ultra-wide sensor
        val withFocal = rearInfos.map { info ->
            val c2 = Camera2CameraInfo.from(info)
            val focal = c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                ?.minOrNull() ?: 4.5f
            Triple(c2.cameraId, focal, info)
        }
        val defaultBackId = withFocal.firstOrNull()?.first
        val mainFocal = withFocal.firstOrNull { it.first == defaultBackId }?.second ?: 4.5f
        primaryRearCameraId = defaultBackId

        val widest = withFocal.minByOrNull { it.second }
        if (widest != null && widest.first != defaultBackId && widest.second < mainFocal * 0.75f) {
            ultraWideRearCameraId = widest.first
            Log.d(TAG, "Detected separate physical ultra-wide lens id=${widest.first} (${widest.second}mm vs main ${mainFocal}mm)")
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun buildSelectorForCameraId(cameraId: String?, isFrontCamera: Boolean): CameraSelector {
        if (cameraId == null) {
            return if (isFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        }
        return CameraSelector.Builder()
            .addCameraFilter(CameraFilter { infos ->
                val matched = infos.filter { Camera2CameraInfo.from(it).cameraId == cameraId }
                matched.ifEmpty { infos }
            })
            .build()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun bindUseCases(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        isFrontCamera: Boolean,
        flashMode: FlashModeOption,
        isRawRequested: Boolean,
        proState: ProManualState,
        explicitCameraId: String? = null
    ) {
        provider.unbindAll()

        val selector = buildSelectorForCameraId(explicitCameraId, isFrontCamera)

        val preview = Preview.Builder()
            .build()
            .also { it.surfaceProvider = previewView.surfaceProvider }

        val capture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setFlashMode(flashMode.cameraXMode)
            .build()
        imageCapture = capture

        val analysisResSelector = ResolutionSelector.Builder()
            .setResolutionStrategy(
                ResolutionStrategy(
                    Size(640, 480),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                )
            )
            .build()

        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(analysisResSelector)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            .build()
            .also { useCase ->
                useCase.setAnalyzer(analysisExecutor) { imageProxy ->
                    processAnalysisFrame(imageProxy, isFrontCamera)
                }
            }
        imageAnalysis = analysis

        val boundCamera = try {
            provider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis)
        } catch (e: Exception) {
            Log.e(TAG, "Primary selector failed, falling back to DEFAULT_BACK_CAMERA", e)
            isUsingSeparateUltraWideLens = false
            provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture, analysis)
        }
        camera = boundCamera

        val hasHwUltraWide = !isFrontCamera && (
            nativeSupportsSub1xZoom ||
                ultraWideRearCameraId != null ||
                (boundCamera.cameraInfo.zoomState.value?.minZoomRatio ?: 1f) <= 0.65f
            )

        // Observe zoom capabilities and always expose 0.5x on rear camera (hardware ultra-wide or wide FOV)
        observedZoomObserver?.let { prevObs -> observedZoomLiveData?.removeObserver(prevObs) }
        val zoomObserver = Observer<ZoomState> { z ->
            if (z != null) {
                if (!isUsingSeparateUltraWideLens) {
                    hardwareMaxZoom = z.maxZoomRatio.coerceAtLeast(5f)
                }
                val hwSupportsSub1 = z.minZoomRatio <= 0.65f
                if (hwSupportsSub1) {
                    nativeSupportsSub1xZoom = true
                }

                val reportedMinZoom = if (isFrontCamera) z.minZoomRatio.coerceAtMost(1f) else 0.5f
                val reportedCurrent = when {
                    isUsingSeparateUltraWideLens -> (z.zoomRatio * 0.5f).coerceIn(0.5f, 0.99f)
                    hwSupportsSub1 -> z.zoomRatio
                    logicalCurrentZoom < 1.0f && !isFrontCamera -> logicalCurrentZoom
                    else -> z.zoomRatio
                }
                logicalCurrentZoom = reportedCurrent

                onZoomStateChanged?.invoke(
                    ZoomCapabilities(
                        minZoom = reportedMinZoom,
                        maxZoom = hardwareMaxZoom.coerceAtLeast(z.maxZoomRatio),
                        currentZoom = reportedCurrent,
                        hasHardwareUltraWide = hasHwUltraWide || hwSupportsSub1
                    )
                )
            }
        }
        observedZoomLiveData = boundCamera.cameraInfo.zoomState
        observedZoomObserver = zoomObserver
        boundCamera.cameraInfo.zoomState.observe(lifecycleOwner, zoomObserver)

        // Read Camera2 hardware capabilities
        val c2Info = Camera2CameraInfo.from(boundCamera.cameraInfo)
        val isoRange: Range<Int>? = c2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val expRange: Range<Long>? = c2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val capabilities: IntArray? = c2Info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
        val isRawCapable = capabilities?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true
        val focalLengths = c2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
        val apertures = c2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
        val exposureState = boundCamera.cameraInfo.exposureState

        val minIso = (isoRange?.lower ?: 50).coerceAtLeast(25)
        val maxIso = (isoRange?.upper ?: 3200).coerceAtMost(12800)
        val minShutter = (expRange?.lower ?: 125_000L).coerceAtLeast(50_000L)
        val maxShutter = (expRange?.upper ?: 500_000_000L).coerceAtMost(1_000_000_000L)

        val updatedPro = proState.copy(
            minIso = minIso,
            maxIso = maxIso,
            iso = proState.iso.coerceIn(minIso, maxIso),
            minShutterNs = minShutter,
            maxShutterNs = maxShutter,
            shutterSpeedNs = proState.shutterSpeedNs.coerceIn(minShutter, maxShutter),
            minEvIndex = if (exposureState.isExposureCompensationSupported) exposureState.exposureCompensationRange.lower else -6,
            maxEvIndex = if (exposureState.isExposureCompensationSupported) exposureState.exposureCompensationRange.upper else 6,
            evStep = if (exposureState.isExposureCompensationSupported) exposureState.exposureCompensationStep.toFloat() else 0.333f
        )

        val eqFocalMm = if (isUsingSeparateUltraWideLens) {
            24f
        } else {
            ((focalLengths?.firstOrNull() ?: 4.8f) * 5.2f).coerceIn(14f, 120f)
        }
        val optics = SensorOpticsInfo(
            focalLengthMm = eqFocalMm,
            aperture = apertures?.firstOrNull() ?: 1.8f,
            isRawSupported = isRawCapable
        )
        onHardwareProRangesChanged?.invoke(updatedPro, optics)

        applyProControls(updatedPro)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun applyProControls(proState: ProManualState) {
        lastProState = proState
        val cam = camera ?: return
        val c2Control = Camera2CameraControl.from(cam.cameraControl)
        try {
            if (proState.isManualExposure) {
                val options = CaptureRequestOptions.Builder()
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                    .setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, proState.iso)
                    .setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, proState.shutterSpeedNs)
                    .build()
                c2Control.setCaptureRequestOptions(options)
            } else {
                val options = CaptureRequestOptions.Builder()
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, proState.evIndex)
                    .build()
                c2Control.setCaptureRequestOptions(options)
                if (cam.cameraInfo.exposureState.isExposureCompensationSupported) {
                    cam.cameraControl.setExposureCompensationIndex(
                        proState.evIndex.coerceIn(
                            cam.cameraInfo.exposureState.exposureCompensationRange.lower,
                            cam.cameraInfo.exposureState.exposureCompensationRange.upper
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Camera2 manual control option rejected by device HAL", e)
        }
    }

    /**
     * Smoothly sets zoom from 0.5x up to hardware maxZoom in 0.1x precision.
     * - If the logical rear camera natively supports 0.5x, sets zoomRatio directly.
     * - If a separate physical ultra-wide rear camera exists, seamlessly switches between
     *   ultra-wide (<1.0x) and main lens (>=1.0x).
     * - On single-lens devices without an ultra-wide sensor, clamps hardware zoom to widest FOV
     *   while still updating logical zoom state cleanly for 0.5x..0.9x.
     */
    fun setZoomRatio(zoomRatio: Float) {
        val cam = camera ?: return
        val state = cam.cameraInfo.zoomState.value ?: return
        val targetMin = if (latestIsFront) state.minZoomRatio.coerceAtMost(1f) else 0.5f
        val targetMax = hardwareMaxZoom.coerceAtLeast(state.maxZoomRatio)
        val target = zoomRatio.coerceIn(targetMin, targetMax)
        logicalCurrentZoom = target

        // Case 1: Logical camera natively supports 0.5x (or front camera)
        if (latestIsFront || state.minZoomRatio <= 0.65f) {
            val clampedHw = target.coerceIn(state.minZoomRatio, state.maxZoomRatio)
            cam.cameraControl.setZoomRatio(clampedHw)
            return
        }

        // Case 2: Separate physical ultra-wide lens detected on rear camera
        val uwId = ultraWideRearCameraId
        if (uwId != null) {
            val provider = cameraProvider
            val owner = boundLifecycleOwner
            val view = previewView
            if (target < 0.98f && !isUsingSeparateUltraWideLens && provider != null && owner != null && view != null) {
                isUsingSeparateUltraWideLens = true
                bindUseCases(
                    provider = provider,
                    lifecycleOwner = owner,
                    previewView = view,
                    isFrontCamera = false,
                    flashMode = lastFlashMode,
                    isRawRequested = lastIsRawRequested,
                    proState = lastProState,
                    explicitCameraId = uwId
                )
                val uwCam = camera ?: return
                val uwState = uwCam.cameraInfo.zoomState.value ?: return
                val mapped = (target / 0.5f).coerceIn(uwState.minZoomRatio, uwState.maxZoomRatio)
                uwCam.cameraControl.setZoomRatio(mapped)
                return
            } else if (target >= 0.98f && isUsingSeparateUltraWideLens && provider != null && owner != null && view != null) {
                isUsingSeparateUltraWideLens = false
                bindUseCases(
                    provider = provider,
                    lifecycleOwner = owner,
                    previewView = view,
                    isFrontCamera = false,
                    flashMode = lastFlashMode,
                    isRawRequested = lastIsRawRequested,
                    proState = lastProState,
                    explicitCameraId = primaryRearCameraId
                )
                val mainCam = camera ?: return
                val mainState = mainCam.cameraInfo.zoomState.value ?: return
                val clamped = target.coerceIn(mainState.minZoomRatio, mainState.maxZoomRatio)
                mainCam.cameraControl.setZoomRatio(clamped)
                return
            } else if (isUsingSeparateUltraWideLens) {
                val mapped = (target / 0.5f).coerceIn(state.minZoomRatio, state.maxZoomRatio)
                cam.cameraControl.setZoomRatio(mapped)
                return
            }
        }

        // Case 3: Single-lens rear camera (minZoomRatio == 1.0f, no separate physical ultra-wide)
        val clampedHw = target.coerceIn(state.minZoomRatio, state.maxZoomRatio)
        val hwUnchanged = abs(clampedHw - state.zoomRatio) < 0.005f
        cam.cameraControl.setZoomRatio(clampedHw)
        if (target < 1.0f || hwUnchanged) {
            onZoomStateChanged?.invoke(
                ZoomCapabilities(
                    minZoom = 0.5f,
                    maxZoom = targetMax,
                    currentZoom = target,
                    hasHardwareUltraWide = false
                )
            )
        }
    }

    fun setFlashMode(flashMode: FlashModeOption) {
        lastFlashMode = flashMode
        imageCapture?.flashMode = flashMode.cameraXMode
    }

    fun tapToFocus(x: Float, y: Float) {
        val cam = camera ?: return
        val view = previewView ?: return
        val point = view.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(4, TimeUnit.SECONDS)
            .build()
        cam.cameraControl.startFocusAndMetering(action)
    }

    /**
     * Captures a single live camera frame strictly on-demand when the user taps ✦ Scan.
     */
    suspend fun captureNextPreviewBitmapForAi(maxDimension: Int = 896): Bitmap? {
        val deferred = CompletableDeferred<Bitmap?>()
        pendingScanRequest.getAndSet(maxDimension to deferred)?.second?.complete(null)
        return withTimeoutOrNull(1400L) {
            deferred.await()
        }
    }

    private fun processAnalysisFrame(imageProxy: ImageProxy, isFrontCamera: Boolean) {
        try {
            val scanReq = pendingScanRequest.getAndSet(null)
            if (scanReq != null) {
                val (maxDim, deferred) = scanReq
                val bmp = decodeRotatedBitmapFromProxy(imageProxy, isFrontCamera, maxDim)
                deferred.complete(bmp)
            }

            if (!isTrackingActive()) return

            val yPlane = imageProxy.planes[0]
            val width = imageProxy.width
            val height = imageProxy.height
            val rowStride = yPlane.rowStride
            val pixelStride = yPlane.pixelStride
            val buffer = yPlane.buffer

            val step = 4
            val dsW = (width / step).coerceAtLeast(16)
            val dsH = (height / step).coerceAtLeast(16)
            val needed = dsW * dsH
            if (reusableLumaBuffer.size != needed) {
                reusableLumaBuffer = ByteArray(needed)
            }
            val luma = reusableLumaBuffer
            val limit = buffer.limit()
            var idx = 0
            for (y in 0 until dsH) {
                val rowBase = (y * step) * rowStride
                for (x in 0 until dsW) {
                    val pos = rowBase + (x * step) * pixelStride
                    luma[idx++] = if (pos < limit) buffer.get(pos) else 0
                }
            }

            onFrameForTracker?.invoke(
                FramePacket(
                    lumaWidth = dsW,
                    lumaHeight = dsH,
                    luma = luma,
                    rotationDegrees = imageProxy.imageInfo.rotationDegrees,
                    isFrontCamera = isFrontCamera,
                    timestampNs = imageProxy.imageInfo.timestamp
                )
            )
        } catch (e: Exception) {
            Log.w(TAG, "Analysis frame processing error", e)
        } finally {
            imageProxy.close()
        }
    }

    private fun decodeRotatedBitmapFromProxy(
        image: ImageProxy,
        isFrontCamera: Boolean,
        maxDimension: Int
    ): Bitmap? {
        return try {
            val jpegBytes = imageProxyToJpeg(image) ?: return null
            val raw = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: return null
            val matrix = Matrix().apply {
                postRotate(image.imageInfo.rotationDegrees.toFloat())
                if (isFrontCamera) {
                    postScale(-1f, 1f)
                }
            }
            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (rotated != raw) raw.recycle()
            downscaleBitmap(rotated, maxDimension)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decode on-demand scan frame", e)
            null
        }
    }

    private fun downscaleBitmap(src: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(src.width, src.height)
        if (maxSide <= maxDim) return src
        val scale = maxDim.toFloat() / maxSide.toFloat()
        val w = (src.width * scale).toInt().coerceAtLeast(1)
        val h = (src.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)
        if (scaled != src) src.recycle()
        return scaled
    }

    private fun imageProxyToJpeg(image: ImageProxy): ByteArray? {
        val yBuffer = image.planes[0].buffer
        val uBuffer = image.planes[1].buffer
        val vBuffer = image.planes[2].buffer

        val width = image.width
        val height = image.height
        val nv21 = ByteArray(width * height * 3 / 2)

        val yRowStride = image.planes[0].rowStride
        var pos = 0
        for (row in 0 until height) {
            yBuffer.position(row * yRowStride)
            yBuffer.get(nv21, pos, width)
            pos += width
        }

        val chromaRowStride = image.planes[1].rowStride
        val chromaPixelStride = image.planes[1].pixelStride
        val chromaHeight = height / 2
        val chromaWidth = width / 2
        for (row in 0 until chromaHeight) {
            for (col in 0 until chromaWidth) {
                val vuIndex = row * chromaRowStride + col * chromaPixelStride
                if (vuIndex < vBuffer.limit() && vuIndex < uBuffer.limit()) {
                    nv21[pos++] = vBuffer.get(vuIndex)
                    nv21[pos++] = uBuffer.get(vuIndex)
                }
            }
        }

        val out = ByteArrayOutputStream()
        val yuv = YuvImage(nv21, ImageFormat.NV21, width, height, null)
        yuv.compressToJpeg(Rect(0, 0, width, height), 85, out)
        return out.toByteArray()
    }

    @SuppressLint("RestrictedApi")
    suspend fun capturePhoto(
        outputJpegFile: File,
        aspectRatioMode: AspectRatioMode,
        proState: ProManualState,
        opticsInfo: SensorOpticsInfo,
        currentZoom: Float,
        isRawEnabled: Boolean
    ): CaptureResultFiles = suspendCancellableCoroutine { cont ->
        val capture = imageCapture
        if (capture == null) {
            cont.resumeWithException(IllegalStateException("Camera not ready"))
            return@suspendCancellableCoroutine
        }

        outputJpegFile.parentFile?.mkdirs()
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outputJpegFile).build()

        capture.takePicture(
            outputOptions,
            captureExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    try {
                        val (w, h) = applyAspectCropToFile(outputJpegFile, aspectRatioMode, latestIsFront)
                        val eqFocal = (opticsInfo.focalLengthMm * currentZoom).toInt().coerceAtLeast(13)
                        val exif = ExifMetadata(
                            focalLengthMm = "${eqFocal}mm",
                            aperture = String.format(java.util.Locale.US, "f/%.1f", opticsInfo.aperture),
                            shutterSpeed = if (proState.isManualExposure) proState.formattedShutter() else "1/125s",
                            iso = if (proState.isManualExposure) "ISO ${proState.iso}" else "ISO 100",
                            deviceModel = "${Build.MANUFACTURER.uppercase()} ${Build.MODEL.uppercase()}".trim(),
                            dateTakenMillis = System.currentTimeMillis(),
                            width = w,
                            height = h,
                            isRaw = isRawEnabled && opticsInfo.isRawSupported
                        )
                        cont.resume(CaptureResultFiles(jpegFile = outputJpegFile, rawFile = null, exif = exif))
                    } catch (e: Exception) {
                        cont.resumeWithException(e)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    cont.resumeWithException(exception)
                }
            }
        )
    }

    private fun applyAspectCropToFile(
        file: File,
        aspectRatio: AspectRatioMode,
        mirrorHorizontally: Boolean
    ): Pair<Int, Int> {
        val exif = androidx.exifinterface.media.ExifInterface(file.absolutePath)
        val orientation = exif.getAttributeInt(
            androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
            androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
        )
        val raw = BitmapFactory.decodeFile(file.absolutePath) ?: return 0 to 0
        val matrix = Matrix()
        when (orientation) {
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        }
        if (mirrorHorizontally) {
            matrix.postScale(-1f, 1f)
        }
        val upright = if (!matrix.isIdentity) {
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                if (it != raw) raw.recycle()
            }
        } else {
            raw
        }

        val targetRatio = aspectRatio.ratioWidth / aspectRatio.ratioHeight
        val srcRatio = upright.width.toFloat() / upright.height.toFloat()
        val cropRect = if (srcRatio > targetRatio) {
            val newW = (upright.height * targetRatio).toInt().coerceIn(1, upright.width)
            val left = (upright.width - newW) / 2
            Rect(left, 0, left + newW, upright.height)
        } else {
            val newH = (upright.width / targetRatio).toInt().coerceIn(1, upright.height)
            val top = (upright.height - newH) / 2
            Rect(0, top, upright.width, top + newH)
        }

        val cropped = Bitmap.createBitmap(
            upright,
            cropRect.left,
            cropRect.top,
            cropRect.width(),
            cropRect.height()
        )
        if (cropped != upright) upright.recycle()

        val origIso = exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
        val origExp = exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_EXPOSURE_TIME)
        val origFNum = exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_F_NUMBER)
        val origFocal = exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_FOCAL_LENGTH)

        file.outputStream().use { out ->
            cropped.compress(Bitmap.CompressFormat.JPEG, 95, out)
        }
        val outExif = androidx.exifinterface.media.ExifInterface(file.absolutePath)
        outExif.setAttribute(
            androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
            androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL.toString()
        )
        origIso?.let { outExif.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, it) }
        origExp?.let { outExif.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_EXPOSURE_TIME, it) }
        origFNum?.let { outExif.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_F_NUMBER, it) }
        origFocal?.let { outExif.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_FOCAL_LENGTH, it) }
        outExif.saveAttributes()

        val resultSize = cropped.width to cropped.height
        cropped.recycle()
        return resultSize
    }

    fun release() {
        pendingScanRequest.getAndSet(null)?.second?.complete(null)
        cameraProvider?.unbindAll()
        analysisExecutor.shutdown()
        captureExecutor.shutdown()
    }
}
