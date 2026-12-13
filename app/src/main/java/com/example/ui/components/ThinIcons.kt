package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Ultra-thin 1.5dp stroke minimal line icons with zero drop shadows or heavy fills.
 */
@Composable
fun ThinSparkleIcon(
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 19.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val r = w * 0.42f
        val inner = w * 0.11f
        val path = Path().apply {
            moveTo(cx, cy - r)
            quadraticTo(cx + inner, cy - inner, cx + r, cy)
            quadraticTo(cx + inner, cy + inner, cx, cy + r)
            quadraticTo(cx - inner, cy + inner, cx - r, cy)
            quadraticTo(cx - inner, cy - inner, cx, cy - r)
            close()
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun ThinFlashIcon(
    mode: Int, // 0 off, 1 auto, 2 on
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
    ) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val bolt = Path().apply {
            moveTo(w * 0.58f, h * 0.12f)
            lineTo(w * 0.28f, h * 0.54f)
            lineTo(w * 0.52f, h * 0.54f)
            lineTo(w * 0.42f, h * 0.88f)
            lineTo(w * 0.74f, h * 0.44f)
            lineTo(w * 0.50f, h * 0.44f)
            close()
        }
        drawPath(bolt, color = tint, style = stroke)
        if (mode == 0) {
            drawLine(
                color = tint,
                start = Offset(w * 0.16f, h * 0.18f),
                end = Offset(w * 0.84f, h * 0.84f),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        } else if (mode == 1) {
            drawCircle(
                color = tint,
                radius = 1.8.dp.toPx(),
                center = Offset(w * 0.82f, h * 0.78f)
            )
        }
    }
}

@Composable
fun ThinSlidersIcon(
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
    ) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.5.dp.toPx()
        val y1 = h * 0.28f
        val y2 = h * 0.52f
        val y3 = h * 0.76f
        drawLine(tint, Offset(w * 0.15f, y1), Offset(w * 0.85f, y1), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.15f, y2), Offset(w * 0.85f, y2), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.15f, y3), Offset(w * 0.85f, y3), sw, StrokeCap.Round)
        drawCircle(tint, radius = 2.4.dp.toPx(), center = Offset(w * 0.36f, y1))
        drawCircle(tint, radius = 2.4.dp.toPx(), center = Offset(w * 0.66f, y2))
        drawCircle(tint, radius = 2.4.dp.toPx(), center = Offset(w * 0.44f, y3))
    }
}

@Composable
fun ThinPoseIcon(
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 19.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
    ) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.5.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Head
        drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.5f, h * 0.22f), style = stroke)
        // Shoulders & Arms
        drawLine(tint, Offset(w * 0.24f, h * 0.44f), Offset(w * 0.76f, h * 0.44f), sw, StrokeCap.Round)
        // Torso
        drawLine(tint, Offset(w * 0.5f, h * 0.34f), Offset(w * 0.5f, h * 0.63f), sw, StrokeCap.Round)
        // Legs
        drawLine(tint, Offset(w * 0.5f, h * 0.63f), Offset(w * 0.34f, h * 0.88f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.5f, h * 0.63f), Offset(w * 0.66f, h * 0.88f), sw, StrokeCap.Round)
    }
}

@Composable
fun ThinCameraFlipIcon(
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 19.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
    ) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.5.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val inset = w * 0.18f
        drawArc(
            color = tint,
            startAngle = -155f,
            sweepAngle = 125f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(w - inset * 2, h - inset * 2),
            style = stroke
        )
        drawArc(
            color = tint,
            startAngle = 25f,
            sweepAngle = 125f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(w - inset * 2, h - inset * 2),
            style = stroke
        )
        // Arrowheads
        drawLine(tint, Offset(w * 0.77f, h * 0.33f), Offset(w * 0.84f, h * 0.22f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.77f, h * 0.33f), Offset(w * 0.65f, h * 0.31f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.23f, h * 0.67f), Offset(w * 0.16f, h * 0.78f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.23f, h * 0.67f), Offset(w * 0.35f, h * 0.69f), sw, StrokeCap.Round)
    }
}

@Composable
fun ThinCheckIcon(
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
    ) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.16f, h * 0.54f)
            lineTo(w * 0.40f, h * 0.78f)
            lineTo(w * 0.85f, h * 0.26f)
        }
        drawPath(path, tint, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun ThinBackArrowIcon(
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 19.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
    ) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.5.dp.toPx()
        val path = Path().apply {
            moveTo(w * 0.56f, h * 0.22f)
            lineTo(w * 0.26f, h * 0.50f)
            lineTo(w * 0.56f, h * 0.78f)
        }
        drawPath(path, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(tint, Offset(w * 0.28f, h * 0.50f), Offset(w * 0.80f, h * 0.50f), sw, StrokeCap.Round)
    }
}

@Composable
fun ThinExportIcon(
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
    ) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.5.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Tray
        val tray = Path().apply {
            moveTo(w * 0.20f, h * 0.58f)
            lineTo(w * 0.20f, h * 0.80f)
            lineTo(w * 0.80f, h * 0.80f)
            lineTo(w * 0.80f, h * 0.58f)
        }
        drawPath(tray, tint, style = stroke)
        // Down arrow
        drawLine(tint, Offset(w * 0.50f, h * 0.16f), Offset(w * 0.50f, h * 0.62f), sw, StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.34f, h * 0.46f)
            lineTo(w * 0.50f, h * 0.62f)
            lineTo(w * 0.66f, h * 0.46f)
        }
        drawPath(head, tint, style = stroke)
    }
}

@Composable
fun ThinShareIcon(
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
    ) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.5.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val tray = Path().apply {
            moveTo(w * 0.20f, h * 0.52f)
            lineTo(w * 0.20f, h * 0.82f)
            lineTo(w * 0.80f, h * 0.82f)
            lineTo(w * 0.80f, h * 0.52f)
        }
        drawPath(tray, tint, style = stroke)
        drawLine(tint, Offset(w * 0.50f, h * 0.18f), Offset(w * 0.50f, h * 0.62f), sw, StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.34f, h * 0.34f)
            lineTo(w * 0.50f, h * 0.18f)
            lineTo(w * 0.66f, h * 0.34f)
        }
        drawPath(head, tint, style = stroke)
    }
}

@Composable
fun ThinPlusFrameIcon(
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 17.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
    ) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.5.dp.toPx()
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.14f, h * 0.14f),
            size = Size(w * 0.72f, h * 0.72f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = sw)
        )
        drawLine(tint, Offset(w * 0.50f, h * 0.32f), Offset(w * 0.50f, h * 0.68f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.32f, h * 0.50f), Offset(w * 0.68f, h * 0.50f), sw, StrokeCap.Round)
    }
}
