package com.example.filmlab

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.data.model.EditRecipe
import com.example.data.model.ExifMetadata
import com.example.data.model.FrameStyle
import com.example.data.model.HslColorBand
import com.example.data.model.LightLeakStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Full-resolution non-destructive Bitmap Film Processor + Analog Frame & EXIF Specs Renderer.
 * Matches the AGSL RuntimeShader math for high-resolution MediaStore exports, Instagram sharing,
 * film preset thumbnails, and API 24-32 preview fallback.
 */
object FilmLabProcessor {

    fun renderFullOutput(
        source: Bitmap,
        recipe: EditRecipe,
        exif: ExifMetadata,
        includeFrame: Boolean = true
    ): Bitmap {
        val developed = applyFilmRecipe(source, recipe)
        if (recipe.dateStampEnabled) {
            drawDateStamp(developed, recipe.dateStampText)
        }
        if (!includeFrame || recipe.frameStyle == FrameStyle.PLAIN.id) {
            return developed
        }
        val framed = renderFrame(developed, recipe.frameStyle, exif)
        if (framed !== developed) {
            developed.recycle()
        }
        return framed
    }

    fun applyFilmRecipe(source: Bitmap, recipe: EditRecipe): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val expMult = 2.0.pow(recipe.exposure.toDouble()).toFloat()
        val cFactor = 1f + recipe.contrast * 0.72f
        val tempR = 1f + recipe.temperature * 0.18f + recipe.tint * 0.06f
        val tempG = 1f - recipe.tint * 0.12f
        val tempB = 1f - recipe.temperature * 0.18f + recipe.tint * 0.06f

        val lc = recipe.toneCurves.luma
        val lp0 = lc.getOrElse(0) { 0f }
        val lp1 = lc.getOrElse(1) { 0.25f }
        val lp2 = lc.getOrElse(2) { 0.5f }
        val lp3 = lc.getOrElse(3) { 0.75f }
        val lp4 = lc.getOrElse(4) { 1f }
        val rMidShift = recipe.toneCurves.red.getOrElse(2) { 0.5f } - 0.5f
        val gMidShift = recipe.toneCurves.green.getOrElse(2) { 0.5f } - 0.5f
        val bMidShift = recipe.toneCurves.blue.getOrElse(2) { 0.5f } - 0.5f

        val hslArr = HslColorBand.entries.map { recipe.hslFor(it) }
        val hasHsl = hslArr.any { abs(it.hue) > 0.005f || abs(it.saturation) > 0.005f || abs(it.luminance) > 0.005f }
        val centers = floatArrayOf(0f, 30f, 60f, 120f, 180f, 230f, 275f, 320f)

        val shTint = gradeVector(recipe.colorGrading.shadows.hue, recipe.colorGrading.shadows.saturation)
        val mdTint = gradeVector(recipe.colorGrading.midtones.hue, recipe.colorGrading.midtones.saturation)
        val hiTint = gradeVector(recipe.colorGrading.highlights.hue, recipe.colorGrading.highlights.saturation)
        val hasGrading = recipe.colorGrading.shadows.saturation > 0.005f ||
            recipe.colorGrading.midtones.saturation > 0.005f ||
            recipe.colorGrading.highlights.saturation > 0.005f

        val invW = 1f / max(1, w)
        val invH = 1f / max(1, h)
        val grainCell = max(0.8f, recipe.grainSize)

        val outPixels = IntArray(w * h)
        val hsv = FloatArray(3)

        for (y in 0 until h) {
            val uvY = y * invH
            val rowOff = y * w
            for (x in 0 until w) {
                val uvX = x * invW
                val argb = pixels[rowOff + x]
                var r = ((argb ushr 16) and 0xFF) / 255f
                var g = ((argb ushr 8) and 0xFF) / 255f
                var b = (argb and 0xFF) / 255f

                // Exposure & White balance
                r *= expMult * tempR
                g *= expMult * tempG
                b *= expMult * tempB

                // Highlights / Shadows / Whites / Blacks
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val clLum = lum.coerceIn(0f, 1f)
                val shMask = (1f - clLum) * (1f - clLum)
                val hiMask = clLum * clLum
                val deltaTone = recipe.shadows * 0.32f * shMask +
                    recipe.highlights * 0.30f * hiMask +
                    recipe.whites * 0.22f * smoothstep(0.65f, 1.0f, clLum) +
                    recipe.blacks * 0.22f * (1f - smoothstep(0f, 0.35f, clLum))
                r += deltaTone
                g += deltaTone
                b += deltaTone

                // Contrast
                r = ((r - 0.5f) * cFactor + 0.5f).coerceIn(0f, 1f)
                g = ((g - 0.5f) * cFactor + 0.5f).coerceIn(0f, 1f)
                b = ((b - 0.5f) * cFactor + 0.5f).coerceIn(0f, 1f)

                // Luma + RGB tone curves
                val lumAfter = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val curvedLum = evalCurve5(lumAfter, lp0, lp1, lp2, lp3, lp4)
                val lumRatio = 1f + ((curvedLum / max(lumAfter, 0.001f)) - 1f) * 0.85f
                val midW = 4f * lumAfter * (1f - lumAfter)
                r = (r * lumRatio + rMidShift * midW * 0.8f).coerceIn(0f, 1f)
                g = (g * lumRatio + gMidShift * midW * 0.8f).coerceIn(0f, 1f)
                b = (b * lumRatio + bMidShift * midW * 0.8f).coerceIn(0f, 1f)

                // RGB Primary calibration
                val cal = recipe.rgbCalibration
                r = (r + cal.redHue * 0.08f * g + cal.redSat * 0.15f * (r - lumAfter)).coerceIn(0f, 1f)
                g = (g + cal.greenHue * 0.08f * b + cal.greenSat * 0.15f * (g - lumAfter)).coerceIn(0f, 1f)
                b = (b + cal.blueHue * 0.08f * r + cal.blueSat * 0.15f * (b - lumAfter)).coerceIn(0f, 1f)

                // 8-channel HSL mixer
                if (hasHsl) {
                    Color.RGBToHSV((r * 255f).toInt(), (g * 255f).toInt(), (b * 255f).toInt(), hsv)
                    if (hsv[1] > 0.02f) {
                        val hDeg = hsv[0]
                        var dH = 0f
                        var dS = 0f
                        var dL = 0f
                        for (i in 0 until 8) {
                            var dist = abs(hDeg - centers[i])
                            dist = min(dist, 360f - dist)
                            val wt = max(0f, 1f - dist / 42f)
                            val w2 = wt * wt
                            val ch = hslArr[i]
                            dH += ch.hue * w2
                            dS += ch.saturation * w2
                            dL += ch.luminance * w2
                        }
                        hsv[0] = (hsv[0] + dH * 30f + 360f) % 360f
                        hsv[1] = (hsv[1] * (1f + dS)).coerceIn(0f, 1f)
                        hsv[2] = (hsv[2] * (1f + dL * 0.45f)).coerceIn(0f, 1f)
                        val cInt = Color.HSVToColor(hsv)
                        r = ((cInt ushr 16) and 0xFF) / 255f
                        g = ((cInt ushr 8) and 0xFF) / 255f
                        b = (cInt and 0xFF) / 255f
                    }
                }

                // Global Saturation
                val gLum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val satMul = 1f + recipe.saturation
                r = gLum + (r - gLum) * satMul
                g = gLum + (g - gLum) * satMul
                b = gLum + (b - gLum) * satMul

                // 3-Way Color Grading
                if (hasGrading) {
                    val sW = (1f - gLum.coerceIn(0f, 1f)).pow(1.8f)
                    val hW = gLum.coerceIn(0f, 1f).pow(1.8f)
                    val mW = max(0f, 1f - sW - hW)
                    r += shTint[0] * sW * 0.28f + mdTint[0] * mW * 0.22f + hiTint[0] * hW * 0.28f
                    g += shTint[1] * sW * 0.28f + mdTint[1] * mW * 0.22f + hiTint[1] * hW * 0.28f
                    b += shTint[2] * sW * 0.28f + mdTint[2] * mW * 0.22f + hiTint[2] * hW * 0.28f
                }

                // Fade
                if (recipe.fade > 0.005f) {
                    val ft = recipe.fade * 0.72f
                    r = r * (1f - ft) + (0.11f + r * 0.84f) * ft
                    g = g * (1f - ft) + (0.108f + g * 0.84f) * ft
                    b = b * (1f - ft) + (0.115f + b * 0.84f) * ft
                }

                // Halation highlight warm bloom approximation
                if (recipe.halation > 0.01f && gLum > 0.65f) {
                    val hm = smoothstep(0.65f, 0.98f, gLum) * recipe.halation * 0.45f
                    r += 1.0f * hm
                    g += 0.28f * hm
                    b += 0.08f * hm
                }

                // Procedural Film Grain
                if (recipe.grainAmount > 0.01f) {
                    val gx = floor(x / grainCell)
                    val gy = floor(y / grainCell)
                    val n1 = hash21(gx, gy) - 0.5f
                    val n2 = hash21(gx * 0.5f + 17.3f, gy * 0.5f + 17.3f) - 0.5f
                    val grain = n1 + (n2 - n1) * (recipe.grainRoughness * 0.65f)
                    val midResp = 1f - abs(gLum - 0.5f) * 0.85f
                    val dg = grain * recipe.grainAmount * 0.25f * midResp
                    r += dg
                    g += dg
                    b += dg
                }

                // Vignette
                if (recipe.vignette > 0.01f) {
                    val dx = (uvX - 0.5f) * 1.414f
                    val dy = (uvY - 0.5f) * 1.414f
                    val v = smoothstep(0.35f, 1.15f, sqrt(dx * dx + dy * dy))
                    val vm = 1f - v * recipe.vignette * 0.78f
                    r *= vm
                    g *= vm
                    b *= vm
                }

                val ri = (r.coerceIn(0f, 1f) * 255f).toInt()
                val gi = (g.coerceIn(0f, 1f) * 255f).toInt()
                val bi = (b.coerceIn(0f, 1f) * 255f).toInt()
                outPixels[rowOff + x] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
            }
        }

        val outBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        outBitmap.setPixels(outPixels, 0, w, 0, 0, w, h)

        // Apply canvas-accelerated Light Leaks, Glow, and Dust/Scratches overlays
        val canvas = Canvas(outBitmap)
        if (recipe.lightLeakIntensity > 0.01f && recipe.lightLeakStyle != LightLeakStyle.NONE.id) {
            drawLightLeakOverlay(canvas, w.toFloat(), h.toFloat(), recipe.lightLeakStyle, recipe.lightLeakIntensity)
        }
        if (recipe.dustScratches > 0.01f) {
            drawDustAndScratches(canvas, w.toFloat(), h.toFloat(), recipe.dustScratches)
        }
        return outBitmap
    }

    private fun drawLightLeakOverlay(
        canvas: Canvas,
        w: Float,
        h: Float,
        style: String,
        intensity: Float
    ) {
        val alpha = (intensity * 165f).toInt().coerceIn(0, 215)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (style) {
            LightLeakStyle.WARM_LEFT.id -> {
                paint.shader = LinearGradient(
                    0f, 0f, w * 0.58f, 0f,
                    intArrayOf(
                        Color.argb(alpha, 255, 92, 24),
                        Color.argb((alpha * 0.45f).toInt(), 255, 160, 48),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            LightLeakStyle.AMBER_BURN.id -> {
                paint.shader = RadialGradient(
                    w * 0.88f, h * 0.16f, max(w, h) * 0.65f,
                    intArrayOf(
                        Color.argb(alpha, 255, 148, 36),
                        Color.argb((alpha * 0.35f).toInt(), 255, 76, 18),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            LightLeakStyle.PRISM_EDGE.id -> {
                paint.shader = LinearGradient(
                    w * 0.25f, 0f, w, h * 0.45f,
                    intArrayOf(
                        Color.argb(alpha, 255, 64, 128),
                        Color.argb((alpha * 0.6f).toInt(), 64, 165, 255),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            else -> {
                paint.shader = RadialGradient(
                    w * 0.14f, h * 0.84f, max(w, h) * 0.65f,
                    intArrayOf(
                        Color.argb(alpha, 250, 76, 118),
                        Color.argb((alpha * 0.35f).toInt(), 255, 130, 82),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
        }
        canvas.drawRect(0f, 0f, w, h, paint)
    }

    private fun drawDustAndScratches(canvas: Canvas, w: Float, h: Float, intensity: Float) {
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((intensity * 120f).toInt().coerceIn(0, 150), 240, 236, 224)
            strokeWidth = max(1f, w * 0.0014f)
        }
        val scratchCount = (intensity * 7).toInt().coerceAtLeast(1)
        for (i in 0 until scratchCount) {
            val sx = hash21(i * 13.7f, 4.1f) * w
            val sy1 = hash21(i * 7.3f, 2.9f) * h * 0.5f
            val sy2 = sy1 + (0.25f + hash21(i * 5.1f, 8.3f) * 0.55f) * h
            canvas.drawLine(sx, sy1, sx, min(h, sy2), linePaint)
        }
        val speckCount = (intensity * 42).toInt()
        for (i in 0 until speckCount) {
            val dx = hash21(i * 19.1f, 11.4f) * w
            val dy = hash21(i * 23.7f, 3.2f) * h
            val r = max(0.8f, w * 0.0018f * (0.4f + hash21(i.toFloat(), 6.2f)))
            canvas.drawCircle(dx, dy, r, linePaint)
        }
    }

    /**
     * Retro glowing orange-red LCD quartz film date stamp (e.g. "'26 12 12")
     */
    fun drawDateStamp(bitmap: Bitmap, stampText: String) {
        val canvas = Canvas(bitmap)
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val textSizePx = max(16f, min(w, h) * 0.042f)
        val padX = w * 0.065f
        val padY = h * 0.06f

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(170, 255, 62, 16)
            textSize = textSizePx
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.14f
            textAlign = Paint.Align.RIGHT
            maskFilter = BlurMaskFilter(textSizePx * 0.22f, BlurMaskFilter.Blur.NORMAL)
        }
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(242, 255, 134, 42)
            textSize = textSizePx
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.14f
            textAlign = Paint.Align.RIGHT
        }

        val x = w - padX
        val y = h - padY
        canvas.drawText(stampText, x, y, glowPaint)
        canvas.drawText(stampText, x, y, corePaint)
    }

    /**
     * Analog & Gallery Frame Finishing Renderer:
     * WHITE, PAPER, BLACK, NEGATIVE (35mm sprockets), and SPECS (EXIF telemetry bottom bar).
     */
    fun renderFrame(photo: Bitmap, frameStyleId: String, exif: ExifMetadata): Bitmap {
        val w = photo.width
        val h = photo.height
        val sidePad = (min(w, h) * 0.065f).toInt().coerceAtLeast(16)

        return when (frameStyleId) {
            FrameStyle.WHITE.id -> {
                val out = Bitmap.createBitmap(w + sidePad * 2, h + sidePad * 2, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                c.drawColor(Color.rgb(248, 248, 246))
                c.drawBitmap(photo, sidePad.toFloat(), sidePad.toFloat(), null)
                out
            }

            FrameStyle.PAPER.id -> {
                val pad = (min(w, h) * 0.085f).toInt().coerceAtLeast(20)
                val out = Bitmap.createBitmap(w + pad * 2, h + pad * 2, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                c.drawColor(Color.rgb(239, 233, 221))
                // Fine-art archival cotton paper fibers
                val grainPaint = Paint().apply { color = Color.argb(20, 120, 108, 90) }
                for (i in 0 until 260) {
                    val px = hash21(i * 3.7f, 1.9f) * out.width
                    val py = hash21(i * 8.1f, 5.4f) * out.height
                    c.drawCircle(px, py, max(1f, pad * 0.025f), grainPaint)
                }
                // Subtle museum bevel border
                val bevel = Paint().apply {
                    style = Paint.Style.STROKE
                    color = Color.argb(55, 80, 72, 60)
                    strokeWidth = max(1f, pad * 0.03f)
                }
                c.drawRect(
                    RectF(pad - 2f, pad - 2f, (pad + w + 2).toFloat(), (pad + h + 2).toFloat()),
                    bevel
                )
                c.drawBitmap(photo, pad.toFloat(), pad.toFloat(), null)
                out
            }

            FrameStyle.BLACK.id -> {
                val out = Bitmap.createBitmap(w + sidePad * 2, h + sidePad * 2, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                c.drawColor(Color.rgb(10, 10, 12))
                val hairline = Paint().apply {
                    style = Paint.Style.STROKE
                    color = Color.argb(70, 220, 220, 230)
                    strokeWidth = max(1f, sidePad * 0.03f)
                }
                c.drawRect(
                    RectF(sidePad - 1f, sidePad - 1f, (sidePad + w + 1).toFloat(), (sidePad + h + 1).toFloat()),
                    hairline
                )
                c.drawBitmap(photo, sidePad.toFloat(), sidePad.toFloat(), null)
                out
            }

            FrameStyle.NEGATIVE.id -> {
                val stripPadY = (min(w, h) * 0.135f).toInt().coerceAtLeast(36)
                val stripPadX = (min(w, h) * 0.04f).toInt().coerceAtLeast(12)
                val outW = w + stripPadX * 2
                val outH = h + stripPadY * 2
                val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                c.drawColor(Color.rgb(16, 14, 13))

                // 35mm sprocket holes along top and bottom film edges
                val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(238, 235, 228) }
                val holeW = (outW * 0.052f).coerceAtLeast(10f)
                val holeH = (stripPadY * 0.44f).coerceAtLeast(10f)
                val holeCount = 8
                val stepX = outW.toFloat() / holeCount
                val cornerR = holeW * 0.18f
                for (i in 0 until holeCount) {
                    val left = i * stepX + (stepX - holeW) * 0.5f
                    c.drawRoundRect(
                        RectF(left, stripPadY * 0.24f, left + holeW, stripPadY * 0.24f + holeH),
                        cornerR, cornerR, holePaint
                    )
                    c.drawRoundRect(
                        RectF(left, outH - stripPadY * 0.24f - holeH, left + holeW, outH - stripPadY * 0.24f),
                        cornerR, cornerR, holePaint
                    )
                }

                // Authentic amber film edge markings
                val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(236, 158, 56)
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    textSize = (stripPadY * 0.20f).coerceAtLeast(10f)
                    letterSpacing = 0.12f
                }
                c.drawText("FRAMED 400", stripPadX.toFloat(), stripPadY * 0.88f, edgePaint)
                c.drawText("24A  ▸", outW - stripPadX - edgePaint.measureText("24A  ▸"), outH - stripPadY * 0.72f, edgePaint)

                c.drawBitmap(photo, stripPadX.toFloat(), stripPadY.toFloat(), null)
                out
            }

            FrameStyle.SPECS.id -> {
                val topSide = (min(w, h) * 0.045f).toInt().coerceAtLeast(14)
                val bottomBar = (min(w, h) * 0.16f).toInt().coerceAtLeast(56)
                val outW = w + topSide * 2
                val outH = h + topSide + bottomBar
                val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                c.drawColor(Color.rgb(252, 252, 250))
                c.drawBitmap(photo, topSide.toFloat(), topSide.toFloat(), null)

                val centerY = topSide + h + bottomBar * 0.44f
                val modelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(18, 18, 22)
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textSize = (bottomBar * 0.22f).coerceAtLeast(12f)
                    letterSpacing = 0.08f
                }
                val specsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(104, 104, 114)
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                    textSize = (bottomBar * 0.18f).coerceAtLeast(10f)
                    letterSpacing = 0.04f
                }
                val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(245, 196, 56)
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textSize = (bottomBar * 0.17f).coerceAtLeast(10f)
                    textAlign = Paint.Align.RIGHT
                    letterSpacing = 0.16f
                }

                c.drawText(exif.deviceModel.take(26), topSide.toFloat(), centerY, modelPaint)
                c.drawText(exif.formattedSpecsLine(), topSide.toFloat(), centerY + bottomBar * 0.27f, specsPaint)
                c.drawText("FRAMED", (outW - topSide).toFloat(), centerY + bottomBar * 0.10f, brandPaint)

                // Subtle separator hairline
                val sep = Paint().apply {
                    color = Color.rgb(228, 228, 232)
                    strokeWidth = max(1f, bottomBar * 0.015f)
                }
                c.drawLine(
                    topSide.toFloat(),
                    (topSide + h + bottomBar * 0.12f),
                    (outW - topSide).toFloat(),
                    (topSide + h + bottomBar * 0.12f),
                    sep
                )
                out
            }

            else -> photo
        }
    }

    private fun evalCurve5(x: Float, p0: Float, p1: Float, p2: Float, p3: Float, p4: Float): Float {
        val t = x.coerceIn(0f, 1f) * 4f
        return when {
            t < 1f -> p0 + (p1 - p0) * t
            t < 2f -> p1 + (p2 - p1) * (t - 1f)
            t < 3f -> p2 + (p3 - p2) * (t - 2f)
            else -> p3 + (p4 - p3) * (t - 3f)
        }
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun hash21(px: Float, py: Float): Float {
        var x = (px * 123.34f) % 1f
        var y = (py * 456.21f) % 1f
        if (x < 0f) x += 1f
        if (y < 0f) y += 1f
        val d = x * (x + 45.32f) + y * (y + 45.32f)
        x += d
        y += d
        val v = (x * y) % 1f
        return if (v < 0f) v + 1f else v
    }

    private fun gradeVector(hueDeg: Float, sat: Float): FloatArray {
        if (sat <= 0.001f) return floatArrayOf(0f, 0f, 0f)
        val rad = hueDeg * (PI / 180.0)
        val r = (0.5 + 0.5 * cos(rad)).toFloat() - 0.5f
        val g = (0.5 + 0.5 * cos(rad - 2.094395)).toFloat() - 0.5f
        val b = (0.5 + 0.5 * cos(rad - 4.18879)).toFloat() - 0.5f
        return floatArrayOf(r * sat * 2f, g * sat * 2f, b * sat * 2f)
    }
}
