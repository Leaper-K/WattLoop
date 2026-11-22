package com.example.ui.components

import androidx.compose.foundation.Canvas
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
import com.example.data.AvatarEyewear
import com.example.data.AvatarHairStyle
import com.example.data.AvatarVibe
import com.example.data.RiderProfile
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.OutlineStroke
import com.example.ui.theme.SkyCyan

@Composable
fun CartoonAvatarCanvas(
    profile: RiderProfile,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) * 0.44f
        val strokeW = (r * 0.085f).coerceAtLeast(2f)

        // Backdrop circle
        drawCircle(
            color = profile.jerseyColor.jersey.copy(alpha = 0.24f),
            radius = minOf(w, h) * 0.48f,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = OutlineStroke,
            radius = minOf(w, h) * 0.48f,
            center = Offset(cx, cy),
            style = Stroke(width = strokeW)
        )

        // Jersey shoulders
        val shoulderTop = cy + r * 0.56f
        val shoulderPath = Path().apply {
            moveTo(cx - r * 0.84f, cy + r * 1.02f)
            quadraticTo(cx - r * 0.72f, shoulderTop, cx, shoulderTop)
            quadraticTo(cx + r * 0.72f, shoulderTop, cx + r * 0.84f, cy + r * 1.02f)
            close()
        }
        drawPath(path = shoulderPath, color = profile.jerseyColor.jersey)
        drawPath(
            path = shoulderPath,
            color = OutlineStroke,
            style = Stroke(width = strokeW, join = StrokeJoin.Round)
        )

        // Neck
        drawRoundRect(
            color = profile.skinTone.shadow,
            topLeft = Offset(cx - r * 0.20f, cy + r * 0.36f),
            size = Size(r * 0.40f, r * 0.30f),
            cornerRadius = CornerRadius(r * 0.1f, r * 0.1f)
        )

        // Ears
        drawCircle(
            color = profile.skinTone.shadow,
            radius = r * 0.15f,
            center = Offset(cx - r * 0.56f, cy + r * 0.05f)
        )
        drawCircle(
            color = profile.skinTone.shadow,
            radius = r * 0.15f,
            center = Offset(cx + r * 0.56f, cy + r * 0.05f)
        )

        // Head
        val headRectTopLeft = Offset(cx - r * 0.54f, cy - r * 0.52f)
        val headSize = Size(r * 1.08f, r * 1.06f)
        drawOval(color = profile.skinTone.fill, topLeft = headRectTopLeft, size = headSize)
        drawOval(
            color = OutlineStroke,
            topLeft = headRectTopLeft,
            size = headSize,
            style = Stroke(width = strokeW)
        )

        // Hair / Facial Hair traits
        when (profile.hairStyle) {
            AvatarHairStyle.WINDY_HAIR -> {
                val tuftPath = Path().apply {
                    moveTo(cx - r * 0.52f, cy - r * 0.12f)
                    quadraticTo(cx - r * 0.78f, cy - r * 0.28f, cx - r * 0.50f, cy - r * 0.36f)
                    quadraticTo(cx - r * 0.72f, cy - r * 0.48f, cx - r * 0.38f, cy - r * 0.50f)
                    close()
                }
                drawPath(tuftPath, color = Color(0xFF3E2B22))
                drawPath(tuftPath, color = OutlineStroke, style = Stroke(width = strokeW * 0.75f))
            }
            AvatarHairStyle.BEARD -> {
                val beardPath = Path().apply {
                    moveTo(cx - r * 0.49f, cy + r * 0.12f)
                    quadraticTo(cx - r * 0.48f, cy + r * 0.62f, cx, cy + r * 0.64f)
                    quadraticTo(cx + r * 0.48f, cy + r * 0.62f, cx + r * 0.49f, cy + r * 0.12f)
                    quadraticTo(cx, cy + r * 0.36f, cx - r * 0.49f, cy + r * 0.12f)
                    close()
                }
                drawPath(beardPath, color = Color(0xFF3E2B22))
                drawPath(beardPath, color = OutlineStroke, style = Stroke(width = strokeW * 0.7f))
            }
            AvatarHairStyle.MUSTACHE -> {
                val stache = Path().apply {
                    moveTo(cx, cy + r * 0.17f)
                    quadraticTo(cx - r * 0.22f, cy + r * 0.10f, cx - r * 0.32f, cy + r * 0.25f)
                    quadraticTo(cx - r * 0.14f, cy + r * 0.28f, cx, cy + r * 0.21f)
                    quadraticTo(cx + r * 0.14f, cy + r * 0.28f, cx + r * 0.32f, cy + r * 0.25f)
                    quadraticTo(cx + r * 0.22f, cy + r * 0.10f, cx, cy + r * 0.17f)
                    close()
                }
                drawPath(stache, color = Color(0xFF3E2B22))
            }
            AvatarHairStyle.CLEAN -> Unit
        }

        // Eyes & Vibe Expression
        val eyeY = cy - r * 0.04f
        val leftEyeX = cx - r * 0.21f
        val rightEyeX = cx + r * 0.21f

        when (profile.vibe) {
            AvatarVibe.WINK -> {
                drawCircle(color = OutlineStroke, radius = r * 0.07f, center = Offset(leftEyeX, eyeY))
                drawArc(
                    color = OutlineStroke,
                    startAngle = 190f,
                    sweepAngle = 160f,
                    useCenter = false,
                    topLeft = Offset(rightEyeX - r * 0.09f, eyeY - r * 0.05f),
                    size = Size(r * 0.18f, r * 0.12f),
                    style = Stroke(width = strokeW * 0.85f, cap = StrokeCap.Round)
                )
            }
            AvatarVibe.FOCUSED -> {
                drawCircle(color = OutlineStroke, radius = r * 0.07f, center = Offset(leftEyeX, eyeY))
                drawCircle(color = OutlineStroke, radius = r * 0.07f, center = Offset(rightEyeX, eyeY))
                drawLine(
                    color = OutlineStroke,
                    start = Offset(leftEyeX - r * 0.11f, eyeY - r * 0.14f),
                    end = Offset(leftEyeX + r * 0.10f, eyeY - r * 0.08f),
                    strokeWidth = strokeW * 0.8f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = OutlineStroke,
                    start = Offset(rightEyeX + r * 0.11f, eyeY - r * 0.14f),
                    end = Offset(rightEyeX - r * 0.10f, eyeY - r * 0.08f),
                    strokeWidth = strokeW * 0.8f,
                    cap = StrokeCap.Round
                )
            }
            else -> {
                drawCircle(color = OutlineStroke, radius = r * 0.07f, center = Offset(leftEyeX, eyeY))
                drawCircle(color = OutlineStroke, radius = r * 0.07f, center = Offset(rightEyeX, eyeY))
                drawCircle(
                    color = Color.White,
                    radius = r * 0.025f,
                    center = Offset(leftEyeX - r * 0.02f, eyeY - r * 0.02f)
                )
                drawCircle(
                    color = Color.White,
                    radius = r * 0.025f,
                    center = Offset(rightEyeX - r * 0.02f, eyeY - r * 0.02f)
                )
            }
        }

        // Mouth
        val mouthY = cy + r * 0.24f
        when (profile.vibe) {
            AvatarVibe.GRIN, AvatarVibe.WINK -> {
                drawArc(
                    color = Color.White,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(cx - r * 0.22f, mouthY - r * 0.08f),
                    size = Size(r * 0.44f, r * 0.24f)
                )
                drawArc(
                    color = OutlineStroke,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(cx - r * 0.22f, mouthY - r * 0.08f),
                    size = Size(r * 0.44f, r * 0.24f),
                    style = Stroke(width = strokeW * 0.7f, join = StrokeJoin.Round)
                )
            }
            AvatarVibe.TONGUE_OUT -> {
                drawArc(
                    color = OutlineStroke,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(cx - r * 0.20f, mouthY - r * 0.07f),
                    size = Size(r * 0.40f, r * 0.22f)
                )
                drawOval(
                    color = CoralClimb,
                    topLeft = Offset(cx - r * 0.10f, mouthY + r * 0.03f),
                    size = Size(r * 0.20f, r * 0.16f)
                )
            }
            AvatarVibe.FOCUSED -> {
                drawLine(
                    color = OutlineStroke,
                    start = Offset(cx - r * 0.16f, mouthY + r * 0.04f),
                    end = Offset(cx + r * 0.16f, mouthY + r * 0.01f),
                    strokeWidth = strokeW * 0.85f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Eyewear
        when (profile.eyewear) {
            AvatarEyewear.AERO_SHADES -> {
                val visorPath = Path().apply {
                    moveTo(cx - r * 0.50f, eyeY - r * 0.14f)
                    lineTo(cx + r * 0.50f, eyeY - r * 0.14f)
                    lineTo(cx + r * 0.44f, eyeY + r * 0.14f)
                    lineTo(cx + r * 0.08f, eyeY + r * 0.08f)
                    lineTo(cx - r * 0.08f, eyeY + r * 0.08f)
                    lineTo(cx - r * 0.44f, eyeY + r * 0.14f)
                    close()
                }
                drawPath(visorPath, color = SkyCyan)
                drawPath(visorPath, color = OutlineStroke, style = Stroke(width = strokeW * 0.85f, join = StrokeJoin.Round))
                drawLine(
                    color = Color.White.copy(alpha = 0.65f),
                    start = Offset(cx - r * 0.34f, eyeY - r * 0.08f),
                    end = Offset(cx - r * 0.16f, eyeY + r * 0.06f),
                    strokeWidth = strokeW * 0.7f,
                    cap = StrokeCap.Round
                )
            }
            AvatarEyewear.ROUND_SPECS -> {
                drawCircle(
                    color = OutlineStroke,
                    radius = r * 0.17f,
                    center = Offset(leftEyeX, eyeY),
                    style = Stroke(width = strokeW * 0.75f)
                )
                drawCircle(
                    color = OutlineStroke,
                    radius = r * 0.17f,
                    center = Offset(rightEyeX, eyeY),
                    style = Stroke(width = strokeW * 0.75f)
                )
                drawLine(
                    color = OutlineStroke,
                    start = Offset(leftEyeX + r * 0.17f, eyeY),
                    end = Offset(rightEyeX - r * 0.17f, eyeY),
                    strokeWidth = strokeW * 0.75f
                )
            }
            AvatarEyewear.GOGGLES -> {
                drawRoundRect(
                    color = Color(0x88FF8C24),
                    topLeft = Offset(cx - r * 0.48f, eyeY - r * 0.14f),
                    size = Size(r * 0.96f, r * 0.28f),
                    cornerRadius = CornerRadius(r * 0.10f, r * 0.10f)
                )
                drawRoundRect(
                    color = OutlineStroke,
                    topLeft = Offset(cx - r * 0.48f, eyeY - r * 0.14f),
                    size = Size(r * 0.96f, r * 0.28f),
                    cornerRadius = CornerRadius(r * 0.10f, r * 0.10f),
                    style = Stroke(width = strokeW * 0.8f)
                )
            }
            AvatarEyewear.NONE -> Unit
        }

        // Aero Cycling Helmet
        val helmetPath = Path().apply {
            moveTo(cx - r * 0.60f, cy - r * 0.20f)
            quadraticTo(cx - r * 0.56f, cy - r * 0.84f, cx, cy - r * 0.86f)
            quadraticTo(cx + r * 0.58f, cy - r * 0.84f, cx + r * 0.60f, cy - r * 0.20f)
            quadraticTo(cx, cy - r * 0.34f, cx - r * 0.60f, cy - r * 0.20f)
            close()
        }
        drawPath(helmetPath, color = profile.jerseyColor.helmet)
        drawPath(
            helmetPath,
            color = OutlineStroke,
            style = Stroke(width = strokeW, join = StrokeJoin.Round)
        )

        // Helmet racing center stripe
        drawRoundRect(
            color = profile.jerseyColor.jersey,
            topLeft = Offset(cx - r * 0.10f, cy - r * 0.84f),
            size = Size(r * 0.20f, r * 0.52f),
            cornerRadius = CornerRadius(r * 0.08f, r * 0.08f)
        )
    }
}
