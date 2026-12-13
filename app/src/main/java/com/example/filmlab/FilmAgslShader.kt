package com.example.filmlab

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import com.example.data.model.EditRecipe
import com.example.data.model.HslColorBand
import com.example.data.model.LightLeakStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Real-time GPU AGSL (RuntimeShader) Film Emulation Pipeline for Android 13+ (API 33+).
 * Implements Light, 8-Channel HSL, 3-Way Color Grading, 5-Point Luma+RGB Tone Curves,
 * RGB Calibration, Procedural Film Grain, Halation Bloom, Glow/Diffusion, Light Leaks,
 * Scratches & Dust, Motion Blur, and Optical Vignette at 60fps.
 */
object FilmAgslShader {

    private val AGSL_SOURCE = """
        uniform shader contents;
        uniform float2 resolution;

        // Light
        uniform float exposure;
        uniform float contrast;
        uniform float highlights;
        uniform float shadows;
        uniform float whites;
        uniform float blacks;
        uniform float fade;
        uniform float temperature;
        uniform float tint;
        uniform float saturation;

        // 8-channel HSL (packed as 8 x float3: hue, sat, lum)
        uniform float3 hsl0;
        uniform float3 hsl1;
        uniform float3 hsl2;
        uniform float3 hsl3;
        uniform float3 hsl4;
        uniform float3 hsl5;
        uniform float3 hsl6;
        uniform float3 hsl7;

        // 3-Way Color Grading (RGB tint vectors + strength)
        uniform float3 gradeShadow;
        uniform float3 gradeMid;
        uniform float3 gradeHigh;

        // Luma 5-point curve & RGB midtone curve offsets
        uniform float4 lumaCurve0; // p0, p1, p2, p3
        uniform float lumaCurve4;  // p4
        uniform float3 rgbCurveMid; // rMid, gMid, bMid

        // RGB primary calibration
        uniform float3 rgbCalHue;
        uniform float3 rgbCalSat;

        // Effects
        uniform float grainAmount;
        uniform float grainSize;
        uniform float grainRoughness;
        uniform float halation;
        uniform float glow;
        uniform float lightLeakMode;
        uniform float lightLeakIntensity;
        uniform float dustScratches;
        uniform float motionBlur;
        uniform float vignette;

        float lumaOf(float3 c) {
            return dot(c, float3(0.2126, 0.7152, 0.0722));
        }

        float3 rgb2hsv(float3 c) {
            float4 K = float4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
            float4 p = mix(float4(c.bg, K.wz), float4(c.gb, K.xy), step(c.b, c.g));
            float4 q = mix(float4(p.xyw, c.r), float4(c.r, p.yzx), step(p.x, c.r));
            float d = q.x - min(q.w, q.y);
            float e = 1.0e-5;
            return float3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
        }

        float3 hsv2rgb(float3 c) {
            float4 K = float4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
            float3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
            return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
        }

        float evalCurve5(float x, float p0, float p1, float p2, float p3, float p4) {
            float t = clamp(x, 0.0, 1.0) * 4.0;
            if (t < 1.0) return mix(p0, p1, t);
            if (t < 2.0) return mix(p1, p2, t - 1.0);
            if (t < 3.0) return mix(p2, p3, t - 2.0);
            return mix(p3, p4, t - 3.0);
        }

        float hash21(float2 p) {
            p = fract(p * float2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float3 applyHslMixer(float3 rgb) {
            float3 hsv = rgb2hsv(clamp(rgb, 0.0, 1.0));
            if (hsv.y < 0.02) return rgb;
            float hDeg = hsv.x * 360.0;

            float centers[8];
            centers[0] = 0.0; centers[1] = 30.0; centers[2] = 60.0; centers[3] = 120.0;
            centers[4] = 180.0; centers[5] = 230.0; centers[6] = 275.0; centers[7] = 320.0;

            float3 adjustments[8];
            adjustments[0] = hsl0; adjustments[1] = hsl1; adjustments[2] = hsl2; adjustments[3] = hsl3;
            adjustments[4] = hsl4; adjustments[5] = hsl5; adjustments[6] = hsl6; adjustments[7] = hsl7;

            float dH = 0.0;
            float dS = 0.0;
            float dL = 0.0;
            for (int i = 0; i < 8; i++) {
                float dist = abs(hDeg - centers[i]);
                dist = min(dist, 360.0 - dist);
                float w = max(0.0, 1.0 - dist / 42.0);
                w = w * w;
                dH += adjustments[i].x * w;
                dS += adjustments[i].y * w;
                dL += adjustments[i].z * w;
            }
            hsv.x = fract(hsv.x + dH * 0.085);
            hsv.y = clamp(hsv.y * (1.0 + dS), 0.0, 1.0);
            hsv.z = clamp(hsv.z * (1.0 + dL * 0.45), 0.0, 1.0);
            return hsv2rgb(hsv);
        }

        half4 main(float2 coord) {
            float2 safeRes = max(resolution, float2(1.0, 1.0));
            float2 uv = coord / safeRes;

            // Motion blur sampling if enabled
            float4 baseSample = contents.eval(coord);
            float3 col = baseSample.rgb;
            if (motionBlur > 0.01) {
                float blurPx = motionBlur * 16.0;
                float3 acc = col * 0.34;
                acc += contents.eval(coord + float2(blurPx * 0.5, 0.0)).rgb * 0.22;
                acc += contents.eval(coord - float2(blurPx * 0.5, 0.0)).rgb * 0.22;
                acc += contents.eval(coord + float2(blurPx, 0.0)).rgb * 0.11;
                acc += contents.eval(coord - float2(blurPx, 0.0)).rgb * 0.11;
                col = acc;
            }

            // Halation & Glow multi-tap bright-pass bloom
            if (halation > 0.01 || glow > 0.01) {
                float r1 = 6.0;
                float r2 = 14.0;
                float3 b1 = (
                    contents.eval(coord + float2(r1, 0.0)).rgb +
                    contents.eval(coord - float2(r1, 0.0)).rgb +
                    contents.eval(coord + float2(0.0, r1)).rgb +
                    contents.eval(coord - float2(0.0, r1)).rgb +
                    contents.eval(coord + float2(r2, r2)).rgb +
                    contents.eval(coord + float2(-r2, r2)).rgb +
                    contents.eval(coord + float2(r2, -r2)).rgb +
                    contents.eval(coord + float2(-r2, -r2)).rgb
                ) * 0.125;
                float brightMask = smoothstep(0.62, 0.98, lumaOf(b1));
                if (halation > 0.01) {
                    col += float3(1.0, 0.28, 0.08) * brightMask * halation * 0.55;
                }
                if (glow > 0.01) {
                    col = mix(col, max(col, b1), glow * 0.45 * (0.35 + 0.65 * brightMask));
                }
            }

            // Exposure
            col *= exp2(exposure);

            // White Balance (Temperature & Tint)
            col.r *= (1.0 + temperature * 0.18 + tint * 0.06);
            col.g *= (1.0 - tint * 0.12);
            col.b *= (1.0 - temperature * 0.18 + tint * 0.06);

            // Highlights / Shadows / Whites / Blacks
            float lum = lumaOf(col);
            float shadowMask = pow(1.0 - clamp(lum, 0.0, 1.0), 2.0);
            float highMask = pow(clamp(lum, 0.0, 1.0), 2.0);
            col += shadows * 0.32 * shadowMask;
            col += highlights * 0.30 * highMask;
            col += whites * 0.22 * smoothstep(0.65, 1.0, lum);
            col += blacks * 0.22 * (1.0 - smoothstep(0.0, 0.35, lum));

            // Contrast around mid-gray
            float cFactor = 1.0 + contrast * 0.72;
            col = (col - 0.5) * cFactor + 0.5;

            // Luma & RGB tone curves
            col = clamp(col, 0.0, 1.0);
            float lumAfter = lumaOf(col);
            float curvedLum = evalCurve5(lumAfter, lumaCurve0.x, lumaCurve0.y, lumaCurve0.z, lumaCurve0.w, lumaCurve4);
            float lumRatio = curvedLum / max(lumAfter, 0.001);
            col = clamp(col * mix(1.0, lumRatio, 0.85), 0.0, 1.0);

            // Per-channel RGB midtone curve shift
            float midWeight = 4.0 * lumAfter * (1.0 - lumAfter);
            col += (rgbCurveMid - float3(0.5)) * midWeight * 0.8;
            col = clamp(col, 0.0, 1.0);

            // RGB Primary calibration
            col.r = clamp(col.r + rgbCalHue.r * 0.08 * col.g + rgbCalSat.r * 0.15 * (col.r - lumAfter), 0.0, 1.0);
            col.g = clamp(col.g + rgbCalHue.g * 0.08 * col.b + rgbCalSat.g * 0.15 * (col.g - lumAfter), 0.0, 1.0);
            col.b = clamp(col.b + rgbCalHue.b * 0.08 * col.r + rgbCalSat.b * 0.15 * (col.b - lumAfter), 0.0, 1.0);

            // 8-channel HSL Mixer
            col = applyHslMixer(col);

            // Global Saturation
            float gLum = lumaOf(col);
            col = mix(float3(gLum), col, 1.0 + saturation);

            // 3-Way Color Grading (Shadows / Midtones / Highlights)
            float sW = pow(1.0 - clamp(gLum, 0.0, 1.0), 1.8);
            float hW = pow(clamp(gLum, 0.0, 1.0), 1.8);
            float mW = max(0.0, 1.0 - sW - hW);
            col += gradeShadow * sW * 0.28 + gradeMid * mW * 0.22 + gradeHigh * hW * 0.28;

            // Fade (lifted analog blacks)
            col = mix(col, float3(0.11, 0.108, 0.115) + col * 0.84, fade * 0.72);

            // Light Leaks overlay
            if (lightLeakIntensity > 0.01 && lightLeakMode > 0.5) {
                float3 leak = float3(0.0);
                if (lightLeakMode < 1.5) {
                    // WARM_LEFT
                    float m = smoothstep(0.55, 0.0, uv.x) * (0.65 + 0.35 * sin(uv.y * 3.14159));
                    leak = float3(1.0, 0.38, 0.10) * m;
                } else if (lightLeakMode < 2.5) {
                    // AMBER_BURN
                    float d = length((uv - float2(0.88, 0.16)) * float2(1.2, 1.0));
                    float m = smoothstep(0.68, 0.0, d);
                    leak = float3(1.0, 0.58, 0.14) * m;
                } else if (lightLeakMode < 3.5) {
                    // PRISM_EDGE
                    float m = smoothstep(0.45, 0.0, uv.y) * smoothstep(0.2, 0.9, uv.x);
                    leak = mix(float3(1.0, 0.25, 0.45), float3(0.25, 0.65, 1.0), uv.x) * m;
                } else {
                    // ROSE_FLARE
                    float d = length(uv - float2(0.14, 0.84));
                    float m = smoothstep(0.70, 0.0, d);
                    leak = float3(0.98, 0.30, 0.46) * m;
                }
                col = 1.0 - (1.0 - clamp(col, 0.0, 1.0)) * (1.0 - leak * lightLeakIntensity * 0.85);
            }

            // Procedural Film Grain (size + roughness)
            if (grainAmount > 0.01) {
                float gCell = max(0.6, grainSize);
                float2 gp = floor(coord / gCell);
                float n1 = hash21(gp) - 0.5;
                float n2 = hash21(gp * 0.5 + 17.3) - 0.5;
                float grain = mix(n1, n2, grainRoughness * 0.65);
                float midResponse = 1.0 - abs(gLum - 0.5) * 0.85;
                col += grain * grainAmount * 0.26 * midResponse;
            }

            // Procedural Scratches & Dust
            if (dustScratches > 0.01) {
                float colBand = floor(coord.x * 0.35);
                float scratchRand = hash21(float2(colBand, 9.7));
                float scratchLine = step(0.9965 - dustScratches * 0.004, scratchRand) *
                    smoothstep(0.2, 0.8, hash21(float2(colBand, floor(uv.y * 5.0))));
                float2 speckCell = floor(coord / 5.0);
                float speck = step(0.9982 - dustScratches * 0.0035, hash21(speckCell));
                col = mix(col, float3(0.94, 0.92, 0.88), clamp((scratchLine * 0.45 + speck * 0.7) * dustScratches, 0.0, 0.75));
            }

            // Optical Vignette
            if (vignette > 0.01) {
                float2 d = (uv - 0.5) * 1.414;
                float v = smoothstep(0.35, 1.15, length(d));
                col *= (1.0 - v * vignette * 0.78);
            }

            return half4(clamp(col, 0.0, 1.0), baseSample.a);
        }
    """.trimIndent()

    @Volatile
    private var cachedShader: RuntimeShader? = null

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun buildRenderEffect(recipe: EditRecipe, widthPx: Float, heightPx: Float): RenderEffect {
        val shader = cachedShader ?: RuntimeShader(AGSL_SOURCE).also { cachedShader = it }
        shader.setFloatUniform("resolution", widthPx.coerceAtLeast(1f), heightPx.coerceAtLeast(1f))

        shader.setFloatUniform("exposure", recipe.exposure)
        shader.setFloatUniform("contrast", recipe.contrast)
        shader.setFloatUniform("highlights", recipe.highlights)
        shader.setFloatUniform("shadows", recipe.shadows)
        shader.setFloatUniform("whites", recipe.whites)
        shader.setFloatUniform("blacks", recipe.blacks)
        shader.setFloatUniform("fade", recipe.fade)
        shader.setFloatUniform("temperature", recipe.temperature)
        shader.setFloatUniform("tint", recipe.tint)
        shader.setFloatUniform("saturation", recipe.saturation)

        HslColorBand.entries.forEachIndexed { idx, band ->
            val ch = recipe.hslFor(band)
            shader.setFloatUniform("hsl$idx", ch.hue, ch.saturation, ch.luminance)
        }

        val shTint = gradeVector(recipe.colorGrading.shadows.hue, recipe.colorGrading.shadows.saturation)
        val mdTint = gradeVector(recipe.colorGrading.midtones.hue, recipe.colorGrading.midtones.saturation)
        val hiTint = gradeVector(recipe.colorGrading.highlights.hue, recipe.colorGrading.highlights.saturation)
        shader.setFloatUniform("gradeShadow", shTint[0], shTint[1], shTint[2])
        shader.setFloatUniform("gradeMid", mdTint[0], mdTint[1], mdTint[2])
        shader.setFloatUniform("gradeHigh", hiTint[0], hiTint[1], hiTint[2])

        val lc = recipe.toneCurves.luma
        shader.setFloatUniform(
            "lumaCurve0",
            lc.getOrElse(0) { 0f },
            lc.getOrElse(1) { 0.25f },
            lc.getOrElse(2) { 0.5f },
            lc.getOrElse(3) { 0.75f }
        )
        shader.setFloatUniform("lumaCurve4", lc.getOrElse(4) { 1f })
        shader.setFloatUniform(
            "rgbCurveMid",
            recipe.toneCurves.red.getOrElse(2) { 0.5f },
            recipe.toneCurves.green.getOrElse(2) { 0.5f },
            recipe.toneCurves.blue.getOrElse(2) { 0.5f }
        )

        shader.setFloatUniform(
            "rgbCalHue",
            recipe.rgbCalibration.redHue,
            recipe.rgbCalibration.greenHue,
            recipe.rgbCalibration.blueHue
        )
        shader.setFloatUniform(
            "rgbCalSat",
            recipe.rgbCalibration.redSat,
            recipe.rgbCalibration.greenSat,
            recipe.rgbCalibration.blueSat
        )

        shader.setFloatUniform("grainAmount", recipe.grainAmount)
        shader.setFloatUniform("grainSize", recipe.grainSize)
        shader.setFloatUniform("grainRoughness", recipe.grainRoughness)
        shader.setFloatUniform("halation", recipe.halation)
        shader.setFloatUniform("glow", recipe.glow)

        val leakIdx = when (recipe.lightLeakStyle) {
            LightLeakStyle.WARM_LEFT.id -> 1f
            LightLeakStyle.AMBER_BURN.id -> 2f
            LightLeakStyle.PRISM_EDGE.id -> 3f
            LightLeakStyle.ROSE_FLARE.id -> 4f
            else -> 0f
        }
        shader.setFloatUniform("lightLeakMode", leakIdx)
        shader.setFloatUniform("lightLeakIntensity", recipe.lightLeakIntensity)
        shader.setFloatUniform("dustScratches", recipe.dustScratches)
        shader.setFloatUniform("motionBlur", recipe.motionBlur)
        shader.setFloatUniform("vignette", recipe.vignette)

        return RenderEffect.createRuntimeShaderEffect(shader, "contents")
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
