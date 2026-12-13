package com.example.poses

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate

@Composable
fun PoseOverlayCanvas(
    pose: PoseGuide,
    opacity: Float,
    flipHorizontal: Boolean,
    modifier: Modifier = Modifier,
    strokeWidthDp: Float = 2.4f,
    accentColor: Color = Color.White
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val baseStroke = strokeWidthDp * density
        val lineColor = accentColor.copy(alpha = opacity.coerceIn(0.08f, 1f))
        val softShadowColor = Color.Black.copy(alpha = (opacity * 0.45f).coerceIn(0f, 0.5f))

        fun mapPt(pt: Pt): Offset {
            val nx = if (flipHorizontal) 1f - pt.x else pt.x
            return Offset(nx * w, pt.y * h)
        }

        // Draw subtle dashed environmental framing guides (horizon, bench, wall)
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f), 0f)
        pose.propLines.forEach { guide ->
            val p1 = mapPt(guide.start)
            val p2 = mapPt(guide.end)
            drawLine(
                color = lineColor.copy(alpha = lineColor.alpha * 0.55f),
                start = p1,
                end = p2,
                strokeWidth = baseStroke * 0.65f,
                pathEffect = if (guide.dashed) dashEffect else null,
                cap = StrokeCap.Round
            )
        }

        pose.figures.forEach { fig ->
            // Draw soft dark halo first for contrast on bright scenes, then crisp white line-art
            drawArticulatedSilhouette(fig, ::mapPt, softShadowColor, baseStroke + 2.5f, flipHorizontal)
            drawArticulatedSilhouette(fig, ::mapPt, lineColor, baseStroke, flipHorizontal)
        }
    }
}

private fun DrawScope.drawArticulatedSilhouette(
    fig: PoseFigure,
    mapPt: (Pt) -> Offset,
    color: Color,
    strokeWidth: Float,
    flipHorizontal: Boolean
) {
    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val headPos = mapPt(fig.headCenter)
    val headR = fig.headRadius * minOf(size.width, size.height)
    val tilt = if (flipHorizontal) -fig.headTiltDeg else fig.headTiltDeg

    // Head oval contour
    rotate(degrees = tilt, pivot = headPos) {
        drawOval(
            color = color,
            topLeft = Offset(headPos.x - headR * 0.82f, headPos.y - headR * 1.05f),
            size = Size(headR * 1.64f, headR * 2.10f),
            style = stroke
        )
    }

    val neck = mapPt(fig.neck)
    val shL = mapPt(fig.shoulderL)
    val shR = mapPt(fig.shoulderR)
    val elL = mapPt(fig.elbowL)
    val haL = mapPt(fig.handL)
    val elR = mapPt(fig.elbowR)
    val haR = mapPt(fig.handR)
    val waist = mapPt(fig.waist)
    val hipL = mapPt(fig.hipL)
    val hipR = mapPt(fig.hipR)

    // Neck & smooth shoulder-collar arc
    val shoulderPath = Path().apply {
        moveTo(shL.x, shL.y)
        quadraticTo(neck.x, neck.y + headR * 0.12f, shR.x, shR.y)
    }
    drawPath(shoulderPath, color = color, style = stroke)

    // Organic tapered torso silhouette (left ribcage -> waist -> hip -> across pelvis -> right waist -> right shoulder)
    val waistL = Offset(waist.x - (shR.x - shL.x) * 0.34f, waist.y)
    val waistR = Offset(waist.x + (shR.x - shL.x) * 0.34f, waist.y)
    val torsoPath = Path().apply {
        moveTo(shL.x, shL.y)
        quadraticTo(waistL.x, waistL.y, hipL.x, hipL.y)
        quadraticTo((hipL.x + hipR.x) * 0.5f, (hipL.y + hipR.y) * 0.5f + headR * 0.25f, hipR.x, hipR.y)
        quadraticTo(waistR.x, waistR.y, shR.x, shR.y)
    }
    drawPath(torsoPath, color = color, style = stroke)

    // Left arm smooth curve
    val leftArmPath = Path().apply {
        moveTo(shL.x, shL.y)
        quadraticTo(elL.x, elL.y, haL.x, haL.y)
    }
    drawPath(leftArmPath, color = color, style = stroke)

    // Right arm smooth curve
    val rightArmPath = Path().apply {
        moveTo(shR.x, shR.y)
        quadraticTo(elR.x, elR.y, haR.x, haR.y)
    }
    drawPath(rightArmPath, color = color, style = stroke)

    // Subtle hand endpoints
    drawCircle(color = color, radius = strokeWidth * 0.75f, center = haL)
    drawCircle(color = color, radius = strokeWidth * 0.75f, center = haR)

    // Legs (if full-body pose)
    val kL = fig.kneeL?.let(mapPt)
    val fL = fig.footL?.let(mapPt)
    val kR = fig.kneeR?.let(mapPt)
    val fR = fig.footR?.let(mapPt)

    if (kL != null && fL != null) {
        val leftLeg = Path().apply {
            moveTo(hipL.x, hipL.y)
            quadraticTo(kL.x, kL.y, fL.x, fL.y)
        }
        drawPath(leftLeg, color = color, style = stroke)
    }
    if (kR != null && fR != null) {
        val rightLeg = Path().apply {
            moveTo(hipR.x, hipR.y)
            quadraticTo(kR.x, kR.y, fR.x, fR.y)
        }
        drawPath(rightLeg, color = color, style = stroke)
    }
}
