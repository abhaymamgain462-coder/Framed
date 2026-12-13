package com.example.tracking

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.example.camera.FramePacket
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class NormalizedBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0.08f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.08f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f

    fun clamped(): NormalizedBox {
        val w = width.coerceIn(0.10f, 0.94f)
        val h = height.coerceIn(0.10f, 0.94f)
        val l = left.coerceIn(0.02f, 0.98f - w)
        val t = top.coerceIn(0.02f, 0.98f - h)
        return NormalizedBox(l, t, l + w, t + h)
    }
}

data class CandidateFrame(
    val id: String,
    val rank: Int,
    val label: String,
    val box: NormalizedBox,
    val recommendedZoom: Float,
    val compositionTip: String,
    val compositionRule: String,
    val score: Int
)

enum class CoachPhase {
    IDLE,
    SCANNING,
    TRACKING,
    LOCKED,
    ERROR
}

data class CompositionCoachState(
    val phase: CoachPhase = CoachPhase.IDLE,
    val isScanning: Boolean = false,
    val sceneSummary: String = "",
    val candidates: List<CandidateFrame> = emptyList(),
    val selectedCandidateIndex: Int = 0,
    val box: NormalizedBox? = null,
    val label: String = "",
    val compositionTip: String = "",
    val compositionRule: String = "",
    val score: Int = 0,
    val directionalCue: String = "",
    val recommendedZoom: Float = 1f,
    val isUserFrame: Boolean = false,
    val alignmentScore: Float = 0f,
    val errorMessage: String? = null
) {
    val isLocked: Boolean get() = phase == CoachPhase.LOCKED
    val isActive: Boolean get() = phase == CoachPhase.TRACKING || phase == CoachPhase.LOCKED
}

/**
 * Zero-allocation 60fps on-device visual template tracker fused with Gyroscope sensors.
 * Only activates sensors & pixel matching while a scanned or user-drawn frame is active.
 */
class MotionFusedTracker(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gyroSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private val lock = Any()
    @Volatile
    private var sensorsRegistered = false

    @Volatile
    var hasActiveTarget: Boolean = false
        private set

    private var trackedBox: NormalizedBox? = null
    private var candidates: List<CandidateFrame> = emptyList()
    private var selectedIndex: Int = 0
    private var sceneSummary: String = ""
    private var targetZoom: Float = 1f
    private var label: String = ""
    private var compositionTip: String = ""
    private var compositionRule: String = ""
    private var score: Int = 0
    private var isUserFrame: Boolean = false

    // Pre-allocated visual template buffers (zero per-frame GC allocations)
    private val patchSize = 10
    private var templatePatch: FloatArray? = null
    private val scratchPatch = FloatArray(patchSize * patchSize)
    private var templateInitialized = false

    // Accumulated gyroscope displacement between camera frames
    private var pendingGyroDx = 0f
    private var pendingGyroDy = 0f
    private var lastGyroTimestampNs = 0L
    private var activeZoom = 1f

    private var lockFramesCount = 0

    fun startSensors() {
        if (sensorsRegistered) return
        gyroSensor?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            sensorsRegistered = true
        }
    }

    fun stopSensors() {
        if (!sensorsRegistered) return
        sensorManager?.unregisterListener(this)
        sensorsRegistered = false
        lastGyroTimestampNs = 0L
    }

    fun setLiveCandidates(
        newSceneSummary: String,
        newCandidates: List<CandidateFrame>,
        selectIndex: Int,
        currentZoom: Float
    ): CompositionCoachState {
        synchronized(lock) {
            val safeIdx = selectIndex.coerceIn(0, (newCandidates.size - 1).coerceAtLeast(0))
            val chosen = newCandidates.getOrNull(safeIdx)
            this.sceneSummary = newSceneSummary
            this.candidates = newCandidates
            this.selectedIndex = safeIdx
            this.activeZoom = currentZoom.coerceAtLeast(0.5f)
            this.isUserFrame = false

            if (chosen == null) {
                this.trackedBox = null
                this.hasActiveTarget = false
                stopSensors()
                return CompositionCoachState(phase = CoachPhase.IDLE)
            }

            val clamped = chosen.box.clamped()
            this.trackedBox = clamped
            this.hasActiveTarget = true
            startSensors()
            this.label = chosen.label
            this.compositionTip = chosen.compositionTip
            this.compositionRule = chosen.compositionRule
            this.score = chosen.score
            this.targetZoom = chosen.recommendedZoom.coerceIn(0.5f, 5.0f)
            this.templatePatch = null
            this.templateInitialized = false
            this.pendingGyroDx = 0f
            this.pendingGyroDy = 0f
            this.lockFramesCount = 0
            return evaluateStateLocked(clamped, activeZoom)
        }
    }

    fun selectCandidate(index: Int, currentZoom: Float): CompositionCoachState? {
        synchronized(lock) {
            val chosen = candidates.getOrNull(index) ?: return null
            this.selectedIndex = index
            this.isUserFrame = false
            val clamped = chosen.box.clamped()
            this.trackedBox = clamped
            this.hasActiveTarget = true
            startSensors()
            this.label = chosen.label
            this.compositionTip = chosen.compositionTip
            this.compositionRule = chosen.compositionRule
            this.score = chosen.score
            this.targetZoom = chosen.recommendedZoom.coerceIn(0.5f, 5.0f)
            this.activeZoom = currentZoom.coerceAtLeast(0.5f)
            this.templatePatch = null
            this.templateInitialized = false
            this.pendingGyroDx = 0f
            this.pendingGyroDy = 0f
            this.lockFramesCount = 0
            return evaluateStateLocked(clamped, activeZoom)
        }
    }

    fun startManualUserFrame(
        box: NormalizedBox,
        currentZoom: Float
    ): CompositionCoachState {
        synchronized(lock) {
            val clamped = box.clamped()
            this.trackedBox = clamped
            this.hasActiveTarget = true
            startSensors()
            this.label = "your frame"
            this.compositionTip = "locked on your frame"
            this.compositionRule = "Manual"
            this.score = 100
            this.targetZoom = currentZoom.coerceIn(0.5f, 5.0f)
            this.activeZoom = currentZoom.coerceAtLeast(0.5f)
            this.isUserFrame = true
            this.templatePatch = null
            this.templateInitialized = false
            this.pendingGyroDx = 0f
            this.pendingGyroDy = 0f
            this.lockFramesCount = 0
            return evaluateStateLocked(clamped, activeZoom)
        }
    }

    fun updateManualBox(newBox: NormalizedBox, currentZoom: Float): CompositionCoachState {
        synchronized(lock) {
            val clamped = newBox.clamped()
            this.trackedBox = clamped
            this.hasActiveTarget = true
            startSensors()
            this.activeZoom = currentZoom.coerceAtLeast(0.5f)
            this.templateInitialized = false
            this.pendingGyroDx = 0f
            this.pendingGyroDy = 0f
            if (!isUserFrame && selectedIndex in candidates.indices) {
                candidates = candidates.mapIndexed { idx, c ->
                    if (idx == selectedIndex) c.copy(box = clamped) else c
                }
            }
            return evaluateStateLocked(clamped, activeZoom)
        }
    }

    fun clear() {
        synchronized(lock) {
            trackedBox = null
            hasActiveTarget = false
            candidates = emptyList()
            selectedIndex = 0
            templatePatch = null
            templateInitialized = false
            pendingGyroDx = 0f
            pendingGyroDy = 0f
            lockFramesCount = 0
            isUserFrame = false
        }
        stopSensors()
    }

    fun updateCurrentZoom(zoom: Float) {
        synchronized(lock) {
            activeZoom = zoom.coerceAtLeast(0.5f)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_GYROSCOPE || !hasActiveTarget) return
        synchronized(lock) {
            if (lastGyroTimestampNs != 0L && trackedBox != null) {
                val dt = ((event.timestamp - lastGyroTimestampNs) * 1e-9f).coerceIn(0f, 0.1f)
                val omegaX = event.values[0]
                val omegaY = event.values[1]
                val fovScale = (activeZoom / 1.05f)
                pendingGyroDx += omegaY * dt * fovScale
                pendingGyroDy -= omegaX * dt * fovScale
            }
            lastGyroTimestampNs = event.timestamp
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun processFrame(packet: FramePacket, currentZoom: Float): CompositionCoachState? {
        if (!hasActiveTarget) return null
        synchronized(lock) {
            val current = trackedBox ?: return null
            activeZoom = currentZoom.coerceAtLeast(0.5f)

            val gyroDx = pendingGyroDx
            val gyroDy = pendingGyroDy
            pendingGyroDx = 0f
            pendingGyroDy = 0f

            val predicted = NormalizedBox(
                left = current.left + gyroDx,
                top = current.top + gyroDy,
                right = current.right + gyroDx,
                bottom = current.bottom + gyroDy
            ).clamped()

            val refined = if (!templateInitialized) {
                templatePatch = samplePatch(packet, predicted)
                templateInitialized = templatePatch != null
                predicted
            } else {
                refineWithVisualMatch(packet, predicted)
            }

            val alpha = 0.62f
            val smoothed = NormalizedBox(
                left = current.left + (refined.left - current.left) * alpha,
                top = current.top + (refined.top - current.top) * alpha,
                right = current.right + (refined.right - current.right) * alpha,
                bottom = current.bottom + (refined.bottom - current.bottom) * alpha
            ).clamped()

            val netDx = smoothed.left - current.left
            val netDy = smoothed.top - current.top

            if (candidates.isNotEmpty() && (abs(netDx) > 0.0005f || abs(netDy) > 0.0005f)) {
                candidates = candidates.mapIndexed { idx, cand ->
                    if (!isUserFrame && idx == selectedIndex) {
                        cand.copy(box = smoothed)
                    } else {
                        val shifted = NormalizedBox(
                            left = cand.box.left + netDx,
                            top = cand.box.top + netDy,
                            right = cand.box.right + netDx,
                            bottom = cand.box.bottom + netDy
                        ).clamped()
                        cand.copy(box = shifted)
                    }
                }
            }

            trackedBox = smoothed
            return evaluateStateLocked(smoothed, activeZoom)
        }
    }

    private fun refineWithVisualMatch(packet: FramePacket, predicted: NormalizedBox): NormalizedBox {
        val template = templatePatch ?: return predicted
        val searchRadius = 0.036f
        val step = 0.018f
        var bestScore = -1f
        var bestDx = 0f
        var bestDy = 0f

        var dy = -searchRadius
        while (dy <= searchRadius + 0.0001f) {
            var dx = -searchRadius
            while (dx <= searchRadius + 0.0001f) {
                val cand = NormalizedBox(
                    left = predicted.left + dx,
                    top = predicted.top + dy,
                    right = predicted.right + dx,
                    bottom = predicted.bottom + dy
                )
                if (fillPatch(packet, cand, scratchPatch)) {
                    val sc = nccScore(template, scratchPatch)
                    if (sc > bestScore) {
                        bestScore = sc
                        bestDx = dx
                        bestDy = dy
                    }
                }
                dx += step
            }
            dy += step
        }

        if (bestScore > 0.55f) {
            val matched = NormalizedBox(
                left = predicted.left + bestDx,
                top = predicted.top + bestDy,
                right = predicted.right + bestDx,
                bottom = predicted.bottom + bestDy
            ).clamped()
            if (bestScore > 0.72f && fillPatch(packet, matched, scratchPatch)) {
                for (i in template.indices) {
                    template[i] = template[i] * 0.90f + scratchPatch[i] * 0.10f
                }
            }
            return matched
        }
        return predicted
    }

    private fun samplePatch(packet: FramePacket, box: NormalizedBox): FloatArray? {
        val out = FloatArray(patchSize * patchSize)
        return if (fillPatch(packet, box, out)) out else null
    }

    private fun fillPatch(packet: FramePacket, box: NormalizedBox, out: FloatArray): Boolean {
        val w = packet.lumaWidth
        val h = packet.lumaHeight
        if (w <= 4 || h <= 4) return false

        var mean = 0f
        var idx = 0
        for (py in 0 until patchSize) {
            val ny = box.top + (py + 0.5f) / patchSize * box.height
            for (px in 0 until patchSize) {
                val nx = box.left + (px + 0.5f) / patchSize * box.width
                val v = sampleNormalizedLuma(packet, nx, ny)
                out[idx++] = v
                mean += v
            }
        }
        mean /= out.size
        var variance = 0f
        for (i in out.indices) {
            val centered = out[i] - mean
            out[i] = centered
            variance += centered * centered
        }
        val norm = sqrt(variance).coerceAtLeast(1e-4f)
        for (i in out.indices) {
            out[i] /= norm
        }
        return variance > 1e-2f
    }

    private fun sampleNormalizedLuma(packet: FramePacket, nx: Float, ny: Float): Float {
        val cx = if (packet.isFrontCamera) 1f - nx else nx
        val cy = ny
        val (sx, sy) = when (packet.rotationDegrees) {
            90 -> cy to (1f - cx)
            270 -> (1f - cy) to cx
            180 -> (1f - cx) to (1f - cy)
            else -> cx to cy
        }
        val ix = (sx * (packet.lumaWidth - 1)).toInt().coerceIn(0, packet.lumaWidth - 1)
        val iy = (sy * (packet.lumaHeight - 1)).toInt().coerceIn(0, packet.lumaHeight - 1)
        return (packet.luma[iy * packet.lumaWidth + ix].toInt() and 0xFF).toFloat()
    }

    private fun nccScore(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
        }
        return dot
    }

    private fun evaluateStateLocked(box: NormalizedBox, currentZoom: Float): CompositionCoachState {
        val targetCenterX = 0.5f
        val targetCenterY = 0.48f

        val dx = box.centerX - targetCenterX
        val dy = box.centerY - targetCenterY

        val centerErr = sqrt(dx * dx + dy * dy)
        val zoomErr = abs(currentZoom - targetZoom) / max(targetZoom, 0.5f)

        val withinCenter = abs(dx) < 0.055f && abs(dy) < 0.055f
        val withinZoom = zoomErr < 0.09f
        val isAlignedNow = withinCenter && withinZoom

        if (isAlignedNow) {
            lockFramesCount = min(lockFramesCount + 1, 10)
        } else {
            lockFramesCount = max(lockFramesCount - 1, 0)
        }

        val locked = isAlignedNow || lockFramesCount >= 3
        val alignmentScore = (1f - (centerErr * 2.4f + zoomErr * 0.9f)).coerceIn(0f, 1f)

        val directionalCue = when {
            locked -> compositionTip
            !withinZoom && abs(dx) < 0.09f && abs(dy) < 0.09f -> {
                val verb = if (currentZoom < targetZoom) "Zoom in to" else "Zoom out to"
                "$verb ${String.format(java.util.Locale.US, "%.1fx", targetZoom)}"
            }
            abs(dx) < 0.08f && abs(dy) < 0.08f -> "Centered — framing up…"
            else -> buildDirectionalPrompt(dx, dy, currentZoom, targetZoom)
        }

        return CompositionCoachState(
            phase = if (locked) CoachPhase.LOCKED else CoachPhase.TRACKING,
            isScanning = false,
            sceneSummary = sceneSummary,
            candidates = candidates,
            selectedCandidateIndex = selectedIndex,
            box = box,
            label = label,
            compositionTip = compositionTip,
            compositionRule = compositionRule,
            score = score,
            directionalCue = directionalCue,
            recommendedZoom = targetZoom,
            isUserFrame = isUserFrame,
            alignmentScore = alignmentScore
        )
    }

    private fun buildDirectionalPrompt(
        dx: Float,
        dy: Float,
        currentZoom: Float,
        targetZoom: Float
    ): String {
        val horiz = when {
            dx > 0.055f -> "right"
            dx < -0.055f -> "left"
            else -> null
        }
        val vert = when {
            dy > 0.055f -> "down"
            dy < -0.055f -> "up"
            else -> null
        }
        return when {
            horiz != null && vert != null -> "Move your phone $horiz & $vert"
            horiz != null -> "Pan $horiz slightly"
            vert != null -> "Tilt $vert slightly"
            abs(currentZoom - targetZoom) > 0.15f -> {
                val verb = if (currentZoom < targetZoom) "Zoom in to" else "Zoom out to"
                "$verb ${String.format(java.util.Locale.US, "%.1fx", targetZoom)}"
            }
            else -> "Centered — framing up…"
        }
    }
}
