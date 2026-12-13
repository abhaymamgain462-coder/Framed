package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

private const val TAG = "CompositionAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiCompositionTarget(
    val id: String,
    val label: String,
    val yMin: Float, // normalized 0..1
    val xMin: Float, // normalized 0..1
    val yMax: Float, // normalized 0..1
    val xMax: Float, // normalized 0..1
    val recommendedZoom: Float,
    val compositionTip: String,
    val compositionRule: String,
    val score: Int
)

data class AiSceneAnalysis(
    val sceneSummary: String,
    val frames: List<AiCompositionTarget>
)

class CompositionAiService {

    private val frameItemSchema = Schema.obj(
        properties = mapOf(
            "label" to Schema.string(
                description = "Calm, poetic lowercase 2-4 word subject label, e.g. 'sunlit palm crown', 'quiet window geometry', 'warm shadow corridor'"
            ),
            "bounding_box" to Schema.array(
                items = Schema.integer(description = "Normalized coordinate 0 to 1000"),
                description = "Precise framing box [ymin, xmin, ymax, xmax] scaled 0..1000 tightly aligned to the real subject and composition edges"
            ),
            "recommended_zoom" to Schema.double(
                description = "Ideal lens zoom factor between 0.5 and 5.0 (e.g. 0.5 for ultra-wide sweep, 1.0 for editorial hero, 2.2 or 3.5 for tight telephoto compression)"
            ),
            "composition_tip" to Schema.string(
                description = "Calm lowercase 3-6 word actionable cue, e.g. 'clean rim light, hold steady' or 'drop to 0.5x for full sweep'"
            ),
            "composition_rule" to Schema.string(
                description = "1-3 word photographic principle: 'Golden Ratio', 'Rule of Thirds', 'Leading Lines', 'Ultra-Wide Sweep', 'Telephoto Detail', 'Negative Space', 'Frame in Frame', 'Symmetry', 'Chiaroscuro'"
            ),
            "score" to Schema.integer(
                description = "Honest editorial composition score from 74 to 99, strictly differentiated across frames"
            )
        )
    )

    private val multiFrameSchema = Schema.obj(
        properties = mapOf(
            "scene_summary" to Schema.string(
                description = "2-4 word lowercase description of light quality and atmosphere"
            ),
            "frames" to Schema.array(
                items = frameItemSchema,
                description = "4 to 5 genuinely distinct, publication-grade photographic compositions discovered in this scene, ordered from highest score to lowest"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = multiFrameSchema
        maxOutputTokens = 6144
        temperature = 0.35f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val systemPrompt = content {
        text(
            "You are Framed, an elite Magnum & Leica editorial director of photography and real-time composition engine. " +
                "Inspect the viewfinder photograph with a master cinematographer's eye for directional light, shadow geometry, " +
                "rim highlights, reflections, foreground-midground-background depth layering, architectural or natural leading lines, " +
                "color harmony, negative space, visual tension, and expressive human gaze or posture. " +
                "ALWAYS discover 4 to 5 genuinely distinct, award-worthy compositions across different focal lengths and crops " +
                "(never repeat overlapping or generic centered boxes): " +
                "1) Signature Hero Frame (1.0x-1.5x): the single strongest balanced editorial shot in the scene; " +
                "2) Ultra-Wide Perspective (0.5x-0.8x): an expansive architectural, environmental, or dramatic leading-lines sweep that leverages the 0.5x lens whenever space, scale, or lines reward wider context; " +
                "3) Telephoto Compression / Intimate Detail (1.8x-4.0x): a tighter artistic crop isolating texture, light falloff, reflection, or detail with clean separation; " +
                "4) Dynamic Rule-of-Thirds / Negative Space: an off-center composition placing the focal point on a power intersection with intentional breathing room; " +
                "5) Hidden Gem: an unexpected secondary subject, silhouette, shadow pattern, or frame-within-a-frame that most photographers miss. " +
                "Ground every bounding_box [ymin, xmin, ymax, xmax] in 0..1000 coordinates precisely on real visible visual anchors " +
                "(enforce ymax > ymin + 100 and xmax > xmin + 100, and harmonize box proportions with the active aspect ratio). " +
                "Write every label and composition_tip in calm, conversational lowercase. " +
                "Score honestly from 74 to 99 with clear differentiation, sorted strictly highest to lowest."
        )
    }

    // Flagship Gemini 4 Hydrogen primary for best-in-class spatial localization and editorial composition judgment
    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    // Ultra-fast multimodal failover on transient rate-limits or timeouts
    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary flagship model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary flagship model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzeLiveScene(
        previewBitmap: Bitmap,
        currentZoom: Float,
        aspectRatioLabel: String = "3:4"
    ): AiSceneAnalysis {
        val zoomFormatted = String.format(Locale.US, "%.1fx", currentZoom)
        val prompt = content {
            image(previewBitmap)
            text(
                "Viewfinder frame captured at $zoomFormatted zoom, aspect ratio $aspectRatioLabel " +
                    "(available camera range: 0.5x ultra-wide through 5.0x telephoto). " +
                    "Find the 4 to 5 absolute best, genuinely distinct photographic frames hidden in this scene, " +
                    "spanning ultra-wide, editorial, and telephoto detail perspectives where appropriate, and rank them strictly by artistic merit."
            )
        }

        val rawResponse = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        val cleanedJson = rawResponse.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        if (cleanedJson.isBlank()) {
            throw IllegalStateException("Vision coach returned an empty response.")
        }

        val json = JSONObject(cleanedJson)
        val sceneSummary = json.optString("scene_summary", "natural light")
            .trim()
            .lowercase(Locale.US)
            .ifEmpty { "natural light" }
        val framesArray = json.optJSONArray("frames")

        val parsedFrames = mutableListOf<AiCompositionTarget>()
        if (framesArray != null) {
            val timestamp = System.currentTimeMillis()
            for (i in 0 until framesArray.length()) {
                val obj = framesArray.optJSONObject(i) ?: continue
                val label = obj.optString("label", "frame ${i + 1}")
                    .trim()
                    .lowercase(Locale.US)
                    .ifEmpty { "frame ${i + 1}" }
                val tip = obj.optString("composition_tip", "beautiful light, hold steady")
                    .trim()
                    .lowercase(Locale.US)
                    .ifEmpty { "beautiful light, hold steady" }
                val rule = obj.optString("composition_rule", "Rule of Thirds")
                    .trim()
                    .ifEmpty { "Rule of Thirds" }
                val score = obj.optInt("score", (96 - i * 4).coerceAtLeast(74)).coerceIn(60, 99)
                val rawZoom = obj.optDouble("recommended_zoom", currentZoom.toDouble())
                    .toFloat()
                    .coerceIn(0.5f, 5.0f)
                val recZoom = ((rawZoom * 10f).roundToInt() / 10f).coerceIn(0.5f, 5.0f)

                val boxArr = obj.optJSONArray("bounding_box")
                var yMin = 0.20f
                var xMin = 0.20f
                var yMax = 0.80f
                var xMax = 0.80f
                if (boxArr != null && boxArr.length() >= 4) {
                    val rawY1 = boxArr.optDouble(0, 200.0).toFloat()
                    val rawX1 = boxArr.optDouble(1, 200.0).toFloat()
                    val rawY2 = boxArr.optDouble(2, 800.0).toFloat()
                    val rawX2 = boxArr.optDouble(3, 800.0).toFloat()
                    val divisor = if (maxOf(rawY1, rawX1, rawY2, rawX2) > 1.5f) 1000f else 1f
                    yMin = (rawY1 / divisor).coerceIn(0.03f, 0.86f)
                    xMin = (rawX1 / divisor).coerceIn(0.03f, 0.86f)
                    yMax = (rawY2 / divisor).coerceIn((yMin + 0.12f).coerceAtMost(0.97f), 0.97f)
                    xMax = (rawX2 / divisor).coerceIn((xMin + 0.12f).coerceAtMost(0.97f), 0.97f)
                }

                parsedFrames.add(
                    AiCompositionTarget(
                        id = "frame_${timestamp}_$i",
                        label = label,
                        yMin = yMin,
                        xMin = xMin,
                        yMax = yMax,
                        xMax = xMax,
                        recommendedZoom = recZoom,
                        compositionTip = tip,
                        compositionRule = rule,
                        score = score
                    )
                )
            }
        }

        if (parsedFrames.isEmpty()) {
            throw IllegalStateException("No frames detected in scene.")
        }

        return AiSceneAnalysis(
            sceneSummary = sceneSummary,
            frames = parsedFrames.sortedByDescending { it.score }.take(5)
        )
    }
}
