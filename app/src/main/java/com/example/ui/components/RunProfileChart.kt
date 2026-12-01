package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.running.RunBlock
import com.example.running.RunMath
import com.example.running.Xv9Limits
import com.example.ui.theme.VoltLime

/**
 * Treadmill workout profile: block widths = estimated duration, bar height = belt speed,
 * colour = pace zone (grade-adjusted), lime dashed line = incline level (0–12).
 */
@Composable
fun RunProfileChart(
    blocks: List<RunBlock>,
    ftPaceKmh: Float,
    modifier: Modifier = Modifier,
    maxSpeedKmh: Float = Xv9Limits.MAX_SPEED_KMH,
    progressFraction: Float? = null,
    activeBlockIndex: Int = -1
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF141B29))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (blocks.isEmpty()) return@Canvas
            val durations = blocks.map { it.estimatedDurationSec(ftPaceKmh).coerceAtLeast(1).toFloat() }
            val total = durations.sum()
            val topSpeed = (blocks.maxOf {
                maxOf(
                    RunMath.clampSpeed(it.baseSpeedAt(0f, ftPaceKmh), maxSpeedKmh),
                    RunMath.clampSpeed(it.baseSpeedAt(1f, ftPaceKmh), maxSpeedKmh)
                )
            } * 1.12f).coerceAtLeast(ftPaceKmh * 1.15f)
            fun yForSpeed(kmh: Float) = size.height * (1f - (kmh / topSpeed)).coerceIn(0.05f, 0.95f)

            // FTPace reference line
            val ftY = yForSpeed(ftPaceKmh)
            drawLine(Color(0x44FFFFFF), Offset(0f, ftY), Offset(size.width, ftY), strokeWidth = 1.5f)

            var x = 0f
            val inclinePath = Path()
            blocks.forEachIndexed { idx, b ->
                val w = durations[idx] / total * size.width
                val x0 = x
                val x1 = (x + w - 1.5f).coerceAtLeast(x0 + 1f)
                val s0 = RunMath.clampSpeed(b.baseSpeedAt(0f, ftPaceKmh), maxSpeedKmh)
                val s1 = RunMath.clampSpeed(b.baseSpeedAt(1f, ftPaceKmh), maxSpeedKmh)
                val avgIncline = (b.inclineLevel + b.endInclineLevel) / 2f
                val gap = RunMath.gapSpeed((s0 + s1) / 2f, Xv9Limits.levelToPercent(avgIncline.toInt()))
                val color = RunMath.zoneForSpeed(gap, ftPaceKmh).color
                val alpha = when {
                    activeBlockIndex < 0 -> 0.88f
                    idx == activeBlockIndex -> 1f
                    idx < activeBlockIndex -> 0.35f
                    else -> 0.72f
                }
                drawPath(
                    Path().apply {
                        moveTo(x0, size.height)
                        lineTo(x0, yForSpeed(s0))
                        lineTo(x1, yForSpeed(s1))
                        lineTo(x1, size.height)
                        close()
                    },
                    color = color.copy(alpha = alpha)
                )

                fun yForIncline(level: Int) =
                    size.height * (1f - 0.08f - 0.6f * level / Xv9Limits.MAX_INCLINE_LEVEL.toFloat())
                if (idx == 0) inclinePath.moveTo(x0, yForIncline(b.inclineLevel)) else inclinePath.lineTo(x0, yForIncline(b.inclineLevel))
                inclinePath.lineTo(x + w, yForIncline(b.endInclineLevel))
                x += w
            }

            if (blocks.any { it.inclineLevel > 0 || it.endInclineLevel > 0 }) {
                drawPath(
                    inclinePath,
                    color = VoltLime.copy(alpha = 0.9f),
                    style = Stroke(width = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)))
                )
            }

            if (progressFraction != null) {
                val px = progressFraction.coerceIn(0f, 1f) * size.width
                drawLine(Color.White, Offset(px, 0f), Offset(px, size.height), strokeWidth = 3.5f, cap = StrokeCap.Round)
            }
        }
    }
}
