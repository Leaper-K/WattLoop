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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.example.training.TrainingZones
import com.example.training.WorkoutBlock

@Composable
fun WorkoutProfileChart(
    blocks: List<WorkoutBlock>,
    modifier: Modifier = Modifier,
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
            val totalSec = blocks.sumOf { it.durationSec.coerceAtLeast(1) }.toFloat()
            val maxPct = (blocks.maxOf { maxOf(it.startPercentFtp, it.endPercentFtp) }
                .coerceAtLeast(115) + 15).toFloat()

            // Horizontal 100% FTP reference line
            val ftpY = size.height * (1f - (100f / maxPct)).coerceIn(0.08f, 0.92f)
            drawLine(
                color = Color(0x44FFFFFF),
                start = Offset(0f, ftpY),
                end = Offset(size.width, ftpY),
                strokeWidth = 1.5f
            )

            var cursorX = 0f
            blocks.forEachIndexed { idx, block ->
                val blockW = (block.durationSec.coerceAtLeast(1) / totalSec) * size.width
                val x0 = cursorX
                val x1 = (cursorX + blockW - 1.5f).coerceAtLeast(x0 + 1f)
                val yStart = size.height * (1f - (block.startPercentFtp / maxPct)).coerceIn(0.06f, 0.94f)
                val yEnd = size.height * (1f - (block.endPercentFtp / maxPct)).coerceIn(0.06f, 0.94f)

                val baseColor = TrainingZones.zoneColor(block.avgPercentFtp)
                val alpha = when {
                    activeBlockIndex < 0 -> 0.88f
                    idx == activeBlockIndex -> 1.0f
                    idx < activeBlockIndex -> 0.35f
                    else -> 0.72f
                }

                val path = Path().apply {
                    moveTo(x0, size.height)
                    lineTo(x0, yStart)
                    lineTo(x1, yEnd)
                    lineTo(x1, size.height)
                    close()
                }
                drawPath(path = path, color = baseColor.copy(alpha = alpha))
                cursorX += blockW
            }

            if (progressFraction != null) {
                val px = (progressFraction.coerceIn(0f, 1f) * size.width)
                drawLine(
                    color = Color.White,
                    start = Offset(px, 0f),
                    end = Offset(px, size.height),
                    strokeWidth = 3.5f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
