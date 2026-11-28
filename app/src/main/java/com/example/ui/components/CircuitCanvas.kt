package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.example.game.CircuitTrack
import com.example.game.KomSummit
import com.example.game.RaceSnapshot
import com.example.game.RiderState
import com.example.game.TerrainProp
import com.example.game.TerrainPropType
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.InkNavy
import com.example.ui.theme.JakartaFontFamily
import com.example.ui.theme.MintSprint
import com.example.ui.theme.OutlineStroke
import com.example.ui.theme.SunGold
import com.example.ui.theme.VoltLime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CircuitRaceCanvas(
    snapshot: RaceSnapshot,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val circuit = snapshot.circuit
    val biome = circuit.biome
    val isChaseCam = snapshot.isChaseCam

    // Prebuild closed track path in world meters once per circuit seed/lap
    val roadPath = remember(circuit.seed, circuit.biome, circuit.lap) {
        Path().apply {
            val first = circuit.samples.first()
            moveTo(first.xMeters, first.yMeters)
            for (i in 1 until circuit.samples.size) {
                val s = circuit.samples[i]
                lineTo(s.xMeters, s.yMeters)
            }
            close()
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(biome.grassPrimary)
    ) {
        val player = snapshot.player
        val playerSample = circuit.sampleAtDistance(player.distanceMeters)
        val pNormalX = -sin(playerSample.tangentRad)
        val pNormalY = cos(playerSample.tangentRad)
        val playerDeg = (playerSample.tangentRad * 180f / PI.toFloat())

        // Camera mode configuration:
        // Classic: overview top-down, fixed north, player centered
        // Mario Kart Chase Cam: ~2.8x closer zoom, forward-facing rotation, player in lower third, lean banking
        val pxPerMeter: Float
        val anchorX: Float
        val anchorY: Float
        val camWorldX: Float
        val camWorldY: Float
        val rotDeg: Float

        if (isChaseCam) {
            val baseScale = (minOf(size.width, size.height) / 52f).coerceIn(9.0f, 24.0f)
            val speedZoom = (1.0f - (player.speedKmh / 320f)).coerceIn(0.86f, 1.0f)
            pxPerMeter = baseScale * speedZoom
            anchorX = size.width * 0.5f
            anchorY = size.height * 0.70f
            // Player world position exactly at the lower anchor
            camWorldX = playerSample.xMeters + pNormalX * player.lateralOffsetMeters
            camWorldY = playerSample.yMeters + pNormalY * player.lateralOffsetMeters
            // Dynamic forward heading: player moves UP (-90 deg from +X), subtle banking on corners
            val bankingDeg = player.leanAngleDeg * 0.35f
            rotDeg = -playerDeg - 90f + bankingDeg
        } else {
            val baseScale = (minOf(size.width, size.height) / 145f).coerceIn(3.6f, 10.5f)
            val speedZoom = (1.0f - (player.speedKmh / 240f)).coerceIn(0.84f, 1.0f)
            pxPerMeter = baseScale * speedZoom
            anchorX = size.width / 2f
            anchorY = size.height / 2f
            val lookAhead = 14f
            camWorldX = playerSample.xMeters + pNormalX * player.lateralOffsetMeters +
                cos(playerSample.tangentRad) * lookAhead
            camWorldY = playerSample.yMeters + pNormalY * player.lateralOffsetMeters +
                sin(playerSample.tangentRad) * lookAhead
            rotDeg = 0f
        }

        val rotRad = rotDeg * (PI.toFloat() / 180f)

        // Visible world culling bounds (+margin)
        val viewRadiusMeters = (maxOf(size.width, size.height) / pxPerMeter) * 1.15f + 55f

        // Determine live leaders for jersey / halo highlights
        val maxPoints = snapshot.riders.maxOfOrNull { it.points } ?: 0
        val pointsLeaderShortCode = if (snapshot.raceMode.isPointsRace && maxPoints > 0) {
            snapshot.riders.firstOrNull { it.points == maxPoints }?.shortCode
        } else null

        val maxKomPoints = snapshot.riders.maxOfOrNull { it.komPoints } ?: 0
        val komLeaderShortCode = if (snapshot.raceMode.isKomChallenge && maxKomPoints > 0) {
            snapshot.riders.firstOrNull { it.komPoints == maxKomPoints }?.shortCode
        } else null

        withTransform({
            translate(left = anchorX, top = anchorY)
            if (isChaseCam) {
                rotate(rotDeg, pivot = Offset.Zero)
            }
            scale(scaleX = pxPerMeter, scaleY = pxPerMeter, pivot = Offset.Zero)
            translate(left = -camWorldX, top = -camWorldY)
        }) {
            // 1. Alternating subtle cartoon lawn stripes in world space
            drawLawnStripes(
                camX = camWorldX,
                camY = camWorldY,
                radius = viewRadiusMeters,
                stripeColor = biome.grassSecondary
            )

            // 2. Ponds & ground-level props first
            for (prop in circuit.props) {
                if (abs(prop.xMeters - camWorldX) > viewRadiusMeters ||
                    abs(prop.yMeters - camWorldY) > viewRadiusMeters
                ) continue
                if (prop.type == TerrainPropType.POND) {
                    drawTerrainProp(prop, biome.waterColor, biome.treePrimary, biome.treeHighlight, snapshot.elapsedMs)
                }
            }

            // 3. Road drop shadow
            withTransform({ translate(left = 1.6f, top = 2.0f) }) {
                drawPath(
                    path = roadPath,
                    color = Color(0x360E1420),
                    style = Stroke(
                        width = circuit.roadWidthMeters + 2.4f,
                        join = StrokeJoin.Round,
                        cap = StrokeCap.Round
                    )
                )
            }

            // 4. Road outer cartoon ink outline
            drawPath(
                path = roadPath,
                color = biome.roadEdgeColor,
                style = Stroke(
                    width = circuit.roadWidthMeters + 2.2f,
                    join = StrokeJoin.Round,
                    cap = StrokeCap.Round
                )
            )

            // 5. Corner rumble curbs on sharp bends
            drawCornerCurbs(circuit, camWorldX, camWorldY, viewRadiusMeters)

            // 6. Main asphalt ribbon
            drawPath(
                path = roadPath,
                color = biome.roadColor,
                style = Stroke(
                    width = circuit.roadWidthMeters,
                    join = StrokeJoin.Round,
                    cap = StrokeCap.Round
                )
            )

            // 7. Dashed centerline, road chalk slogans & climb/descent chevron markers
            drawPath(
                path = roadPath,
                color = Color(0x99FFFFFF),
                style = Stroke(
                    width = 0.55f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.2f, 4.2f), 0f)
                )
            )
            drawGradeChevrons(circuit, camWorldX, camWorldY, viewRadiusMeters)
            drawRoadClimbChalkStripes(circuit, camWorldX, camWorldY, viewRadiusMeters)

            // 8. Checkered Start / Finish Line, Flamme Rouge (1 km to go) & Sprint Gantry
            drawStartFinishLine(circuit, isPointsRace = snapshot.raceMode.isPointsRace)
            drawFlammeRougeArch(circuit, camWorldX, camWorldY, viewRadiusMeters)

            // 8b. Polka-Dot King of the Mountains Summit Arches
            for (summit in circuit.komSummits) {
                val s = circuit.sampleAtDistance(summit.distanceMeters)
                if (abs(s.xMeters - camWorldX) > viewRadiusMeters ||
                    abs(s.yMeters - camWorldY) > viewRadiusMeters
                ) continue
                drawKomSummitArch(summit, circuit)
            }

            // 8c. Mario Kart-Style Lane Boost Pads (for handlebar steering)
            for (pad in circuit.boostPads) {
                val s = circuit.sampleAtDistance(pad.distanceMeters)
                if (abs(s.xMeters - camWorldX) > viewRadiusMeters ||
                    abs(s.yMeters - camWorldY) > viewRadiusMeters
                ) continue
                val nx = -sin(s.tangentRad)
                val ny = cos(s.tangentRad)
                val cx = s.xMeters + nx * pad.lateralOffsetMeters
                val cy = s.yMeters + ny * pad.lateralOffsetMeters
                val angleDeg = Math.toDegrees(s.tangentRad.toDouble()).toFloat()
                withTransform({
                    translate(left = cx, top = cy)
                    rotate(degrees = angleDeg, pivot = Offset.Zero)
                }) {
                    // Glowing cyan-lime base strip
                    drawRoundRect(
                        color = Color(0xCC06B6D4),
                        topLeft = Offset(-pad.lengthMeters * 0.45f, -pad.widthMeters * 0.48f),
                        size = Size(pad.lengthMeters * 0.9f, pad.widthMeters * 0.96f),
                        cornerRadius = CornerRadius(0.6f, 0.6f)
                    )
                    // Three forward boost chevrons (>>>)
                    for (ci in -1..1) {
                        val ox = ci * (pad.lengthMeters * 0.25f)
                        val chevron = Path().apply {
                            moveTo(ox - 1.2f, -pad.widthMeters * 0.34f)
                            lineTo(ox + 1.1f, 0f)
                            lineTo(ox - 1.2f, pad.widthMeters * 0.34f)
                        }
                        drawPath(
                            path = chevron,
                            color = Color(0xFFC8F526),
                            style = Stroke(width = 0.55f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
            }

            // 9. Trackside 3D-feel cartoon props (trees, cottages, tents, boulders, windmills)
            for (prop in circuit.props) {
                if (prop.type == TerrainPropType.POND) continue
                if (abs(prop.xMeters - camWorldX) > viewRadiusMeters ||
                    abs(prop.yMeters - camWorldY) > viewRadiusMeters
                ) continue
                drawTerrainProp(prop, biome.waterColor, biome.treePrimary, biome.treeHighlight, snapshot.elapsedMs)
            }

            // 10. All 6 Cartoon Cyclists (draw AI first, player on top)
            val orderedRiders = snapshot.riders.sortedBy { if (it.isPlayer) 1 else 0 }
            for (rider in orderedRiders) {
                val rSample = circuit.sampleAtDistance(rider.distanceMeters)
                val nx = -sin(rSample.tangentRad)
                val ny = cos(rSample.tangentRad)
                val rx = rSample.xMeters + nx * rider.lateralOffsetMeters
                val ry = rSample.yMeters + ny * rider.lateralOffsetMeters

                if (abs(rx - camWorldX) > viewRadiusMeters ||
                    abs(ry - camWorldY) > viewRadiusMeters
                ) continue

                drawCartoonCyclist(
                    rider = rider,
                    worldX = rx,
                    worldY = ry,
                    headingRad = rSample.tangentRad,
                    isPointsLeader = rider.shortCode == pointsLeaderShortCode,
                    isKomLeader = rider.shortCode == komLeaderShortCode
                )
            }
        }

        // Screen-space floating mini rider labels so text stays ultra-crisp at any zoom & angle
        for (rider in snapshot.riders) {
            val rSample = circuit.sampleAtDistance(rider.distanceMeters)
            val nx = -sin(rSample.tangentRad)
            val ny = cos(rSample.tangentRad)
            val rx = rSample.xMeters + nx * rider.lateralOffsetMeters
            val ry = rSample.yMeters + ny * rider.lateralOffsetMeters

            val dx = rx - camWorldX
            val dy = ry - camWorldY
            val sx: Float
            val sy: Float

            if (isChaseCam) {
                val cosR = cos(rotRad)
                val sinR = sin(rotRad)
                val rxRot = dx * cosR - dy * sinR
                val ryRot = dx * sinR + dy * cosR
                sx = anchorX + rxRot * pxPerMeter
                sy = anchorY + ryRot * pxPerMeter
            } else {
                sx = anchorX + dx * pxPerMeter
                sy = anchorY + dy * pxPerMeter
            }

            if (sx < -80f || sx > size.width + 80f || sy < -80f || sy > size.height + 80f) continue

            val baseLabel = when {
                snapshot.raceMode.isPointsRace && rider.points > 0 -> "${rider.shortCode} • ${rider.points}p"
                snapshot.raceMode.isKomChallenge && rider.komPoints > 0 -> "${rider.shortCode} • ${rider.komPoints}k"
                else -> rider.shortCode
            }
            val pillLabel = if (rider.isSpeaking) "🎙️ $baseLabel" else baseLabel

            drawRiderNamePill(
                textMeasurer = textMeasurer,
                rider = rider,
                labelText = pillLabel,
                screenX = sx,
                screenY = sy - (5.2f * pxPerMeter),
                isPointsLeader = rider.shortCode == pointsLeaderShortCode,
                isKomLeader = rider.shortCode == komLeaderShortCode
            )
        }
    }
}

private fun DrawScope.drawLawnStripes(
    camX: Float,
    camY: Float,
    radius: Float,
    stripeColor: Color
) {
    val stripeWidth = 22f
    val startIdx = ((camX - radius) / (stripeWidth * 2f)).toInt() - 1
    val endIdx = ((camX + radius) / (stripeWidth * 2f)).toInt() + 1
    val top = camY - radius
    val height = radius * 2f
    for (i in startIdx..endIdx) {
        val x = i * stripeWidth * 2f
        drawRect(
            color = stripeColor,
            topLeft = Offset(x, top),
            size = Size(stripeWidth, height)
        )
    }
}

private fun DrawScope.drawCornerCurbs(
    circuit: CircuitTrack,
    camX: Float,
    camY: Float,
    radius: Float
) {
    val samples = circuit.samples
    val halfCurbOffset = circuit.roadWidthMeters * 0.5f + 0.55f
    for (i in samples.indices) {
        val s = samples[i]
        if (abs(s.curvature) < 0.0055f) continue
        if (abs(s.xMeters - camX) > radius || abs(s.yMeters - camY) > radius) continue

        val next = samples[(i + 1) % samples.size]
        val nx = -sin(s.tangentRad)
        val ny = cos(s.tangentRad)
        val side = if (s.curvature > 0f) 1f else -1f

        val p1 = Offset(s.xMeters + nx * halfCurbOffset * side, s.yMeters + ny * halfCurbOffset * side)
        val p2 = Offset(next.xMeters + nx * halfCurbOffset * side, next.yMeters + ny * halfCurbOffset * side)
        val curbColor = if (i % 2 == 0) circuit.biome.curbColorA else circuit.biome.curbColorB
        drawLine(
            color = curbColor,
            start = p1,
            end = p2,
            strokeWidth = 2.1f,
            cap = StrokeCap.Butt
        )
    }
}

private fun DrawScope.drawGradeChevrons(
    circuit: CircuitTrack,
    camX: Float,
    camY: Float,
    radius: Float
) {
    for (i in circuit.samples.indices step 5) {
        val s = circuit.samples[i]
        if (abs(s.gradePercent) < 3.2f) continue
        if (abs(s.xMeters - camX) > radius || abs(s.yMeters - camY) > radius) continue

        val chevronColor = if (s.gradePercent > 0f) CoralClimb.copy(alpha = 0.72f) else MintSprint.copy(alpha = 0.72f)
        val deg = (s.tangentRad * 180f / PI.toFloat())
        withTransform({
            translate(s.xMeters, s.yMeters)
            rotate(deg, pivot = Offset.Zero)
        }) {
            val path = Path().apply {
                moveTo(-1.8f, -2.5f)
                lineTo(1.6f, 0f)
                lineTo(-1.8f, 2.5f)
            }
            drawPath(
                path = path,
                color = chevronColor,
                style = Stroke(width = 0.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

private fun DrawScope.drawStartFinishLine(circuit: CircuitTrack, isPointsRace: Boolean = false) {
    val start = circuit.samples.first()
    val deg = start.tangentRad * 180f / PI.toFloat()
    val halfW = circuit.roadWidthMeters * 0.48f
    withTransform({
        translate(start.xMeters, start.yMeters)
        rotate(deg, pivot = Offset.Zero)
    }) {
        val cols = 2
        val rows = 8
        val cellW = 1.4f
        val cellH = (halfW * 2f) / rows
        val darkColor = if (isPointsRace) MintSprint else InkNavy
        for (c in 0 until cols) {
            for (r in 0 until rows) {
                val color = if ((c + r) % 2 == 0) Color.White else darkColor
                drawRect(
                    color = color,
                    topLeft = Offset(-cellW + c * cellW, -halfW + r * cellH),
                    size = Size(cellW, cellH)
                )
            }
        }

        // Sprint gantry arch posts on road borders
        drawCircle(color = OutlineStroke, radius = 1.2f, center = Offset(0f, -halfW - 0.7f))
        drawCircle(color = if (isPointsRace) MintSprint else VoltLime, radius = 0.9f, center = Offset(0f, -halfW - 0.7f))
        drawCircle(color = OutlineStroke, radius = 1.2f, center = Offset(0f, halfW + 0.7f))
        drawCircle(color = if (isPointsRace) MintSprint else VoltLime, radius = 0.9f, center = Offset(0f, halfW + 0.7f))
    }
}

private fun DrawScope.drawFlammeRougeArch(
    circuit: CircuitTrack,
    camX: Float,
    camY: Float,
    radius: Float
) {
    val flammeDist = (circuit.totalLengthMeters - 1000f).coerceAtLeast(500f)
    val sample = circuit.sampleAtDistance(flammeDist)
    if (abs(sample.xMeters - camX) > radius || abs(sample.yMeters - camY) > radius) return
    val deg = sample.tangentRad * 180f / PI.toFloat()
    val halfW = circuit.roadWidthMeters * 0.52f

    withTransform({
        translate(sample.xMeters, sample.yMeters)
        rotate(deg, pivot = Offset.Zero)
    }) {
        // Road-painted "1 KM" dash line
        drawLine(
            color = Color(0xCCFF3B30),
            start = Offset(0f, -halfW),
            end = Offset(0f, halfW),
            strokeWidth = 0.85f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.6f, 1.0f), 0f)
        )
        // Overhead inflatable red arch ribbon
        drawRoundRect(
            color = OutlineStroke,
            topLeft = Offset(-1.25f, -halfW - 0.5f),
            size = Size(2.5f, halfW * 2f + 1.0f),
            cornerRadius = CornerRadius(0.9f, 0.9f)
        )
        drawRoundRect(
            color = Color(0xFFE11D48),
            topLeft = Offset(-0.95f, -halfW - 0.2f),
            size = Size(1.9f, halfW * 2f + 0.4f),
            cornerRadius = CornerRadius(0.7f, 0.7f)
        )
        // Iconic red pennant triangle in the center ("Flamme Rouge")
        val pennant = Path().apply {
            moveTo(-0.9f, -1.8f)
            lineTo(2.6f, 0f)
            lineTo(-0.9f, 1.8f)
            close()
        }
        drawPath(pennant, color = Color.White)
        val innerPennant = Path().apply {
            moveTo(-0.6f, -1.2f)
            lineTo(2.0f, 0f)
            lineTo(-0.6f, 1.2f)
            close()
        }
        drawPath(innerPennant, color = Color(0xFFE11D48))
    }
}

private fun DrawScope.drawRoadClimbChalkStripes(
    circuit: CircuitTrack,
    camX: Float,
    camY: Float,
    radius: Float
) {
    for (i in circuit.samples.indices step 16) {
        val s = circuit.samples[i]
        if (s.gradePercent < 2.8f) continue
        if (abs(s.xMeters - camX) > radius || abs(s.yMeters - camY) > radius) continue
        val deg = s.tangentRad * 180f / PI.toFloat()
        withTransform({
            translate(s.xMeters, s.yMeters)
            rotate(deg - 16f, pivot = Offset.Zero)
        }) {
            // Stylized painted fan chalk "ALLEZ" strokes on climb asphalt
            val chalkColor = if (i % 32 == 0) Color(0x55FFFFFF) else Color(0x50FDE047)
            for (bar in -2..2) {
                val y = bar * 1.15f
                drawLine(
                    color = chalkColor,
                    start = Offset(-1.2f, y - 0.35f),
                    end = Offset(1.2f, y + 0.35f),
                    strokeWidth = 0.38f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

private fun DrawScope.drawKomSummitArch(
    summit: KomSummit,
    circuit: CircuitTrack
) {
    val sample = circuit.sampleAtDistance(summit.distanceMeters)
    val deg = sample.tangentRad * 180f / PI.toFloat()
    val halfW = circuit.roadWidthMeters * 0.52f

    withTransform({
        translate(sample.xMeters, sample.yMeters)
        rotate(deg, pivot = Offset.Zero)
    }) {
        // Red and White Polka Dot banner across road
        val archH = 2.4f
        val archW = halfW * 2f

        // Drop shadow
        drawRoundRect(
            color = Color(0x360E1420),
            topLeft = Offset(-archH * 0.5f + 0.8f, -halfW + 0.9f),
            size = Size(archH, archW),
            cornerRadius = CornerRadius(0.6f, 0.6f)
        )

        // Ink outline
        drawRoundRect(
            color = OutlineStroke,
            topLeft = Offset(-archH * 0.5f - 0.25f, -halfW - 0.25f),
            size = Size(archH + 0.5f, archW + 0.5f),
            cornerRadius = CornerRadius(0.8f, 0.8f)
        )

        // White base ribbon
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(-archH * 0.5f, -halfW),
            size = Size(archH, archW),
            cornerRadius = CornerRadius(0.6f, 0.6f)
        )

        // Red Polka Dots pattern
        val dotRadius = 0.55f
        val stepY = 1.6f
        val count = (archW / stepY).toInt()
        for (i in 0..count) {
            val y = -halfW + i * stepY + 0.8f
            if (y < halfW - 0.3f) {
                drawCircle(
                    color = CoralClimb,
                    radius = dotRadius,
                    center = Offset(-0.45f, y)
                )
                drawCircle(
                    color = CoralClimb,
                    radius = dotRadius,
                    center = Offset(0.45f, y + 0.8f)
                )
            }
        }

        // Left and right mountain banner posts
        drawCircle(color = OutlineStroke, radius = 1.3f, center = Offset(0f, -halfW - 0.7f))
        drawCircle(color = CoralClimb, radius = 1.0f, center = Offset(0f, -halfW - 0.7f))
        drawCircle(color = OutlineStroke, radius = 1.3f, center = Offset(0f, halfW + 0.7f))
        drawCircle(color = CoralClimb, radius = 1.0f, center = Offset(0f, halfW + 0.7f))
    }
}

private fun DrawScope.drawTerrainProp(
    prop: TerrainProp,
    waterColor: Color,
    treePrimary: Color,
    treeHighlight: Color,
    elapsedMs: Long
) {
    val s = prop.scale
    when (prop.type) {
        TerrainPropType.POND -> {
            withTransform({
                translate(prop.xMeters, prop.yMeters)
                rotate(prop.rotationRad * 180f / PI.toFloat(), pivot = Offset.Zero)
            }) {
                drawOval(
                    color = OutlineStroke,
                    topLeft = Offset(-13f * s, -8.5f * s),
                    size = Size(26f * s, 17f * s)
                )
                drawOval(
                    color = waterColor,
                    topLeft = Offset(-12f * s, -7.5f * s),
                    size = Size(24f * s, 15f * s)
                )
                drawOval(
                    color = Color(0x55FFFFFF),
                    topLeft = Offset(-7f * s, -4.2f * s),
                    size = Size(11f * s, 5.5f * s)
                )
            }
        }

        TerrainPropType.PINE_TREE -> {
            drawCircle(
                color = Color(0x330E1420),
                radius = 5.4f * s,
                center = Offset(prop.xMeters + 1.3f, prop.yMeters + 1.5f)
            )
            drawCircle(color = OutlineStroke, radius = 5.3f * s, center = Offset(prop.xMeters, prop.yMeters))
            drawCircle(color = treePrimary, radius = 4.6f * s, center = Offset(prop.xMeters, prop.yMeters))
            drawCircle(
                color = treeHighlight,
                radius = 2.8f * s,
                center = Offset(prop.xMeters - 0.8f * s, prop.yMeters - 0.8f * s)
            )
            drawCircle(
                color = Color(0xFF9DF068),
                radius = 1.2f * s,
                center = Offset(prop.xMeters - 1.2f * s, prop.yMeters - 1.2f * s)
            )
        }

        TerrainPropType.ROUND_TREE -> {
            drawCircle(
                color = Color(0x330E1420),
                radius = 5.8f * s,
                center = Offset(prop.xMeters + 1.5f, prop.yMeters + 1.7f)
            )
            drawCircle(color = OutlineStroke, radius = 5.6f * s, center = Offset(prop.xMeters, prop.yMeters))
            drawCircle(color = treeHighlight, radius = 4.9f * s, center = Offset(prop.xMeters, prop.yMeters))
            drawCircle(
                color = Color(0xFF8BE85E),
                radius = 2.5f * s,
                center = Offset(prop.xMeters - 1.1f * s, prop.yMeters - 1.1f * s)
            )
        }

        TerrainPropType.BOULDER -> {
            drawCircle(
                color = Color(0x300E1420),
                radius = 4.2f * s,
                center = Offset(prop.xMeters + 1.1f, prop.yMeters + 1.2f)
            )
            drawCircle(color = OutlineStroke, radius = 4.0f * s, center = Offset(prop.xMeters, prop.yMeters))
            drawCircle(color = Color(0xFF8C96A8), radius = 3.4f * s, center = Offset(prop.xMeters, prop.yMeters))
            drawCircle(
                color = Color(0xFFB3BCCB),
                radius = 1.9f * s,
                center = Offset(prop.xMeters - 0.9f * s, prop.yMeters - 0.9f * s)
            )
        }

        TerrainPropType.COTTAGE -> {
            withTransform({
                translate(prop.xMeters, prop.yMeters)
                rotate(prop.rotationRad * 180f / PI.toFloat(), pivot = Offset.Zero)
            }) {
                drawRoundRect(
                    color = Color(0x360E1420),
                    topLeft = Offset(-5.5f * s + 1.4f, -4.0f * s + 1.6f),
                    size = Size(11f * s, 8f * s),
                    cornerRadius = CornerRadius(1.2f, 1.2f)
                )
                drawRoundRect(
                    color = OutlineStroke,
                    topLeft = Offset(-5.8f * s, -4.3f * s),
                    size = Size(11.6f * s, 8.6f * s),
                    cornerRadius = CornerRadius(1.4f, 1.4f)
                )
                drawRoundRect(
                    color = prop.accentColor,
                    topLeft = Offset(-5.2f * s, -3.7f * s),
                    size = Size(10.4f * s, 7.4f * s),
                    cornerRadius = CornerRadius(1.0f, 1.0f)
                )
                drawLine(
                    color = Color(0xCCFFFFFF),
                    start = Offset(-4.5f * s, 0f),
                    end = Offset(4.5f * s, 0f),
                    strokeWidth = 0.8f * s
                )
            }
        }

        TerrainPropType.SPECTATOR_TENT -> {
            withTransform({
                translate(prop.xMeters, prop.yMeters)
                rotate(prop.rotationRad * 180f / PI.toFloat(), pivot = Offset.Zero)
            }) {
                drawRoundRect(
                    color = OutlineStroke,
                    topLeft = Offset(-5.5f * s, -3.4f * s),
                    size = Size(11f * s, 6.8f * s),
                    cornerRadius = CornerRadius(1.0f, 1.0f)
                )
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(-4.9f * s, -2.8f * s),
                    size = Size(9.8f * s, 5.6f * s),
                    cornerRadius = CornerRadius(0.7f, 0.7f)
                )
                drawRect(
                    color = prop.accentColor,
                    topLeft = Offset(-4.9f * s, -2.8f * s),
                    size = Size(3.2f * s, 5.6f * s)
                )
                drawRect(
                    color = prop.accentColor,
                    topLeft = Offset(1.7f * s, -2.8f * s),
                    size = Size(3.2f * s, 5.6f * s)
                )
            }
        }

        TerrainPropType.WINDMILL -> {
            drawCircle(color = OutlineStroke, radius = 3.5f * s, center = Offset(prop.xMeters, prop.yMeters))
            drawCircle(color = Color.White, radius = 2.9f * s, center = Offset(prop.xMeters, prop.yMeters))
            val spinDeg = (elapsedMs * 0.09f) % 360f
            withTransform({
                translate(prop.xMeters, prop.yMeters)
                rotate(spinDeg, pivot = Offset.Zero)
            }) {
                for (b in 0 until 4) {
                    rotate(b * 90f, pivot = Offset.Zero) {
                        drawRoundRect(
                            color = OutlineStroke,
                            topLeft = Offset(-0.65f * s, -8.5f * s),
                            size = Size(1.3f * s, 8.5f * s),
                            cornerRadius = CornerRadius(0.4f, 0.4f)
                        )
                        drawRoundRect(
                            color = Color(0xFFEAF2FF),
                            topLeft = Offset(-0.4f * s, -8.1f * s),
                            size = Size(0.8f * s, 7.6f * s),
                            cornerRadius = CornerRadius(0.3f, 0.3f)
                        )
                    }
                }
            }
        }

        TerrainPropType.SPECTATOR_FAN -> {
            val phase = (prop.xMeters * 0.37f + prop.yMeters * 0.23f)
            val wave = sin(elapsedMs * 0.0095f + phase)
            val waveDeg = prop.rotationRad * 180f / PI.toFloat()
            withTransform({
                translate(prop.xMeters, prop.yMeters)
                rotate(waveDeg, pivot = Offset.Zero)
            }) {
                // Ground shadow
                drawCircle(
                    color = Color(0x360E1420),
                    radius = 1.45f * s,
                    center = Offset(0.35f, 0.45f)
                )
                // Waving left & right arms reaching toward the riders
                val armReachX = (1.15f + 0.42f * wave) * s
                val armSwingY = 0.55f * wave * s
                drawLine(
                    color = prop.accentColor,
                    start = Offset(0f, -0.85f * s),
                    end = Offset(armReachX, (-1.45f * s) + armSwingY),
                    strokeWidth = 0.55f * s,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = prop.accentColor,
                    start = Offset(0f, 0.85f * s),
                    end = Offset(armReachX, (1.45f * s) - armSwingY),
                    strokeWidth = 0.55f * s,
                    cap = StrokeCap.Round
                )
                // Optional mini cheering pennant on every ~3rd fan
                if (((prop.xMeters.toInt() + prop.yMeters.toInt()) and 3) == 0) {
                    val flagPath = Path().apply {
                        moveTo(armReachX, (-1.45f * s) + armSwingY)
                        lineTo(armReachX + 1.5f * s, (-2.1f * s) + armSwingY * 1.2f)
                        lineTo(armReachX + 0.3f * s, (-2.5f * s) + armSwingY)
                        close()
                    }
                    drawPath(flagPath, color = SunGold)
                }
                // Cartoon shoulders
                drawRoundRect(
                    color = OutlineStroke,
                    topLeft = Offset(-0.95f * s, -1.35f * s),
                    size = Size(1.9f * s, 2.7f * s),
                    cornerRadius = CornerRadius(0.9f * s, 0.9f * s)
                )
                drawRoundRect(
                    color = prop.accentColor,
                    topLeft = Offset(-0.72f * s, -1.12f * s),
                    size = Size(1.44f * s, 2.24f * s),
                    cornerRadius = CornerRadius(0.7f * s, 0.7f * s)
                )
                // Cartoon head / cycling cap
                drawCircle(color = OutlineStroke, radius = 0.86f * s, center = Offset.Zero)
                drawCircle(color = Color(0xFFFFDFC4), radius = 0.65f * s, center = Offset.Zero)
            }
        }

        TerrainPropType.CROWD_BARRIER -> {
            withTransform({
                translate(prop.xMeters, prop.yMeters)
                rotate(prop.rotationRad * 180f / PI.toFloat(), pivot = Offset.Zero)
            }) {
                // Barrier metallic rail + vibrant Tour advertising board
                drawRoundRect(
                    color = OutlineStroke,
                    topLeft = Offset(-4.4f * s, -0.55f * s),
                    size = Size(8.8f * s, 1.1f * s),
                    cornerRadius = CornerRadius(0.35f, 0.35f)
                )
                drawRoundRect(
                    color = prop.accentColor,
                    topLeft = Offset(-4.1f * s, -0.34f * s),
                    size = Size(8.2f * s, 0.68f * s),
                    cornerRadius = CornerRadius(0.25f, 0.25f)
                )
                drawLine(
                    color = Color.White,
                    start = Offset(-2.6f * s, 0f),
                    end = Offset(2.6f * s, 0f),
                    strokeWidth = 0.25f * s,
                    cap = StrokeCap.Round
                )
            }
        }

        TerrainPropType.TEAM_CAR -> {
            withTransform({
                translate(prop.xMeters, prop.yMeters)
                rotate(prop.rotationRad * 180f / PI.toFloat(), pivot = Offset.Zero)
            }) {
                // Drop shadow
                drawRoundRect(
                    color = Color(0x380E1420),
                    topLeft = Offset(-3.9f * s + 0.7f, -1.9f * s + 0.8f),
                    size = Size(7.8f * s, 3.8f * s),
                    cornerRadius = CornerRadius(1.0f, 1.0f)
                )
                // Car chassis outline + team livery body
                drawRoundRect(
                    color = OutlineStroke,
                    topLeft = Offset(-4.1f * s, -2.05f * s),
                    size = Size(8.2f * s, 4.1f * s),
                    cornerRadius = CornerRadius(1.1f, 1.1f)
                )
                drawRoundRect(
                    color = prop.accentColor,
                    topLeft = Offset(-3.75f * s, -1.72f * s),
                    size = Size(7.5f * s, 3.44f * s),
                    cornerRadius = CornerRadius(0.85f, 0.85f)
                )
                // Dark panoramic windshield
                drawRoundRect(
                    color = Color(0xFF1E293B),
                    topLeft = Offset(0.6f * s, -1.4f * s),
                    size = Size(1.9f * s, 2.8f * s),
                    cornerRadius = CornerRadius(0.4f, 0.4f)
                )
                // Roof rack + 2 spare racing bikes mounted on top!
                drawLine(
                    color = Color.White,
                    start = Offset(-3.0f * s, -0.75f * s),
                    end = Offset(0.2f * s, -0.75f * s),
                    strokeWidth = 0.42f * s,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = SunGold,
                    start = Offset(-3.0f * s, 0.75f * s),
                    end = Offset(0.2f * s, 0.75f * s),
                    strokeWidth = 0.42f * s,
                    cap = StrokeCap.Round
                )
            }
        }

        TerrainPropType.HAY_BALE -> {
            drawCircle(
                color = Color(0x330E1420),
                radius = 1.9f * s,
                center = Offset(prop.xMeters + 0.5f, prop.yMeters + 0.6f)
            )
            drawCircle(color = OutlineStroke, radius = 1.85f * s, center = Offset(prop.xMeters, prop.yMeters))
            drawCircle(color = Color(0xFFFBBF24), radius = 1.52f * s, center = Offset(prop.xMeters, prop.yMeters))
            drawCircle(
                color = Color(0xFFD97706),
                radius = 0.75f * s,
                center = Offset(prop.xMeters, prop.yMeters),
                style = Stroke(width = 0.28f * s)
            )
        }

        TerrainPropType.GIANT_BIKE_WHEEL -> {
            val wheelSpin = (elapsedMs * 0.035f) % 360f
            val center = Offset(prop.xMeters, prop.yMeters)
            drawCircle(
                color = Color(0x2E0E1420),
                radius = 4.6f * s,
                center = Offset(prop.xMeters + 0.9f, prop.yMeters + 1.0f)
            )
            // Outer tire & bright inner rim
            drawCircle(color = OutlineStroke, radius = 4.4f * s, center = center, style = Stroke(width = 1.1f * s))
            drawCircle(color = prop.accentColor, radius = 3.7f * s, center = center, style = Stroke(width = 0.55f * s))
            withTransform({
                translate(prop.xMeters, prop.yMeters)
                rotate(wheelSpin, pivot = Offset.Zero)
            }) {
                for (sp in 0 until 8) {
                    val a = (sp * PI / 4.0).toFloat()
                    drawLine(
                        color = Color.White,
                        start = Offset.Zero,
                        end = Offset(cos(a) * 3.6f * s, sin(a) * 3.6f * s),
                        strokeWidth = 0.30f * s
                    )
                }
            }
            drawCircle(color = OutlineStroke, radius = 0.95f * s, center = center)
            drawCircle(color = SunGold, radius = 0.6f * s, center = center)
        }
    }
}

private fun DrawScope.drawCartoonCyclist(
    rider: RiderState,
    worldX: Float,
    worldY: Float,
    headingRad: Float,
    isPointsLeader: Boolean = false,
    isKomLeader: Boolean = false
) {
    val headingDeg = headingRad * 180f / PI.toFloat()
    val pedalStroke = sin(rider.crankPhaseRad) * 0.95f
    val bodyAlpha = if (rider.isGhost) 0.56f else 1f

    // Points / KOM Leader special aura rings
    if (isPointsLeader) {
        drawCircle(
            color = MintSprint.copy(alpha = 0.55f),
            radius = 5.6f,
            center = Offset(worldX, worldY)
        )
    } else if (isKomLeader) {
        drawCircle(
            color = Color.White.copy(alpha = 0.65f),
            radius = 5.8f,
            center = Offset(worldX, worldY)
        )
        drawCircle(
            color = CoralClimb.copy(alpha = 0.70f),
            radius = 5.0f,
            center = Offset(worldX, worldY),
            style = Stroke(width = 0.8f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.6f, 1.6f), 0f))
        )
    }

    // Player highlight aura ring
    if (rider.isPlayer) {
        drawCircle(
            color = VoltLime.copy(alpha = 0.32f),
            radius = 5.0f,
            center = Offset(worldX, worldY)
        )
    } else if (rider.isGhost) {
        drawCircle(
            color = rider.jerseyColor.copy(alpha = 0.26f),
            radius = 4.6f,
            center = Offset(worldX, worldY)
        )
    }

    // Ground drop shadow
    withTransform({
        translate(worldX + 0.8f, worldY + 1.0f)
        rotate(headingDeg, pivot = Offset.Zero)
    }) {
        drawOval(
            color = Color(0x450A0E17),
            topLeft = Offset(-3.2f, -1.6f),
            size = Size(6.4f, 3.2f)
        )
    }

    withTransform({
        translate(worldX, worldY)
        rotate(headingDeg + rider.leanAngleDeg * 0.25f, pivot = Offset.Zero)
    }) {
        // Slipstream / sprint wind streaks when moving fast or drafting
        if (rider.speedKmh > 33f || rider.isDrafting) {
            val streakAlpha = if (rider.isDrafting) 0.72f else 0.40f
            drawLine(
                color = Color.White.copy(alpha = streakAlpha),
                start = Offset(-3.8f, -1.7f),
                end = Offset(-7.2f, -1.7f),
                strokeWidth = 0.35f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White.copy(alpha = streakAlpha),
                start = Offset(-3.8f, 1.7f),
                end = Offset(-6.8f, 1.7f),
                strokeWidth = 0.35f,
                cap = StrokeCap.Round
            )
        }

        // Front and rear tires
        drawRoundRect(
            color = OutlineStroke,
            topLeft = Offset(-3.3f, -0.45f),
            size = Size(2.4f, 0.9f),
            cornerRadius = CornerRadius(0.45f, 0.45f)
        )
        drawRoundRect(
            color = OutlineStroke,
            topLeft = Offset(0.9f, -0.45f),
            size = Size(2.4f, 0.9f),
            cornerRadius = CornerRadius(0.45f, 0.45f)
        )

        // Bike frame top tube
        drawLine(
            color = rider.jerseyColor.copy(alpha = bodyAlpha),
            start = Offset(-1.8f, 0f),
            end = Offset(1.7f, 0f),
            strokeWidth = 0.65f,
            cap = StrokeCap.Round
        )

        // Drop handlebars
        drawLine(
            color = OutlineStroke.copy(alpha = bodyAlpha),
            start = Offset(1.5f, -1.35f),
            end = Offset(1.5f, 1.35f),
            strokeWidth = 0.55f,
            cap = StrokeCap.Round
        )

        // Animated pedaling knees/shoes (oscillating opposite each other)
        drawCircle(
            color = Color(0xFFFFD5B5).copy(alpha = bodyAlpha),
            radius = 0.65f,
            center = Offset(-0.2f + pedalStroke, -1.15f)
        )
        drawCircle(
            color = Color(0xFFFFD5B5).copy(alpha = bodyAlpha),
            radius = 0.65f,
            center = Offset(-0.2f - pedalStroke, 1.15f)
        )

        // Rider jersey shoulders/torso
        drawOval(
            color = OutlineStroke.copy(alpha = bodyAlpha),
            topLeft = Offset(-1.55f, -1.65f),
            size = Size(2.9f, 3.3f)
        )
        drawOval(
            color = if (isPointsLeader) MintSprint else if (isKomLeader) Color.White else rider.jerseyColor.copy(alpha = bodyAlpha),
            topLeft = Offset(-1.25f, -1.35f),
            size = Size(2.3f, 2.7f)
        )

        // Rider arms gripping bars
        drawLine(
            color = OutlineStroke.copy(alpha = bodyAlpha),
            start = Offset(0.2f, -1.2f),
            end = Offset(1.5f, -1.1f),
            strokeWidth = 0.52f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = OutlineStroke.copy(alpha = bodyAlpha),
            start = Offset(0.2f, 1.2f),
            end = Offset(1.5f, 1.1f),
            strokeWidth = 0.52f,
            cap = StrokeCap.Round
        )

        // Aero Helmet + center racing stripe
        drawCircle(
            color = OutlineStroke.copy(alpha = bodyAlpha),
            radius = 1.25f,
            center = Offset(0.25f, 0f)
        )
        drawCircle(
            color = if (isKomLeader) CoralClimb else if (isPointsLeader) MintSprint else rider.helmetColor.copy(alpha = bodyAlpha),
            radius = 0.98f,
            center = Offset(0.25f, 0f)
        )
        drawLine(
            color = if (isKomLeader) Color.White else rider.jerseyColor.copy(alpha = bodyAlpha),
            start = Offset(-0.55f, 0f),
            end = Offset(1.05f, 0f),
            strokeWidth = 0.36f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawRiderNamePill(
    textMeasurer: TextMeasurer,
    rider: RiderState,
    labelText: String,
    screenX: Float,
    screenY: Float,
    isPointsLeader: Boolean = false,
    isKomLeader: Boolean = false
) {
    val layout = textMeasurer.measure(
        text = labelText,
        style = TextStyle(
            fontFamily = JakartaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = if (rider.isPlayer) InkNavy else Color.White
        )
    )
    val padX = 12f
    val padY = 5f
    val pillW = layout.size.width + padX * 2f
    val pillH = layout.size.height + padY * 2f
    val left = screenX - pillW / 2f
    val top = screenY - pillH

    val pillColor = when {
        rider.isPlayer -> VoltLime
        isPointsLeader -> MintSprint
        isKomLeader -> CoralClimb
        else -> rider.jerseyColor
    }

    drawRoundRect(
        color = OutlineStroke,
        topLeft = Offset(left - 2f, top - 2f),
        size = Size(pillW + 4f, pillH + 4f),
        cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
    )
    drawRoundRect(
        color = pillColor,
        topLeft = Offset(left, top),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(left + padX, top + padY)
    )
}

@Composable
fun CircuitMiniMapPreview(
    circuit: CircuitTrack,
    riders: List<RiderState> = emptyList(),
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val samples = circuit.samples
        val minX = samples.minOf { it.xMeters }
        val maxX = samples.maxOf { it.xMeters }
        val minY = samples.minOf { it.yMeters }
        val maxY = samples.maxOf { it.yMeters }
        val spanX = (maxX - minX).coerceAtLeast(1f)
        val spanY = (maxY - minY).coerceAtLeast(1f)
        val pad = 18f
        val scale = minOf((size.width - pad * 2f) / spanX, (size.height - pad * 2f) / spanY)
        val offsetX = (size.width - spanX * scale) / 2f - minX * scale
        val offsetY = (size.height - spanY * scale) / 2f - minY * scale

        val path = Path().apply {
            samples.forEachIndexed { idx, s ->
                val x = s.xMeters * scale + offsetX
                val y = s.yMeters * scale + offsetY
                if (idx == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }

        drawPath(
            path = path,
            color = OutlineStroke,
            style = Stroke(width = 11f, join = StrokeJoin.Round, cap = StrokeCap.Round)
        )
        drawPath(
            path = path,
            color = Color(0xFF3E4554),
            style = Stroke(width = 7f, join = StrokeJoin.Round, cap = StrokeCap.Round)
        )

        // Start/finish dot
        val start = samples.first()
        drawCircle(
            color = VoltLime,
            radius = 5.5f,
            center = Offset(start.xMeters * scale + offsetX, start.yMeters * scale + offsetY)
        )

        // Rider dots if racing
        for (r in riders) {
            val s = circuit.sampleAtDistance(r.distanceMeters)
            val cx = s.xMeters * scale + offsetX
            val cy = s.yMeters * scale + offsetY
            drawCircle(color = OutlineStroke, radius = if (r.isPlayer) 6.5f else 4.8f, center = Offset(cx, cy))
            drawCircle(color = r.jerseyColor, radius = if (r.isPlayer) 4.8f else 3.4f, center = Offset(cx, cy))
        }
    }
}

@Composable
fun ElevationRibbonCanvas(
    circuit: CircuitTrack,
    riders: List<RiderState>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val samples = circuit.samples
        val minE = circuit.minElevationMeters
        val maxE = (circuit.maxElevationMeters).coerceAtLeast(minE + 5f)
        val eSpan = (maxE - minE).coerceAtLeast(1f)
        val w = size.width
        val h = size.height

        val fillPath = Path().apply {
            moveTo(0f, h)
            samples.forEachIndexed { idx, s ->
                val x = (idx.toFloat() / samples.lastIndex) * w
                val y = h - ((s.elevationMeters - minE) / eSpan) * (h * 0.72f) - h * 0.10f
                lineTo(x, y)
            }
            lineTo(w, h)
            close()
        }

        val strokePath = Path().apply {
            samples.forEachIndexed { idx, s ->
                val x = (idx.toFloat() / samples.lastIndex) * w
                val y = h - ((s.elevationMeters - minE) / eSpan) * (h * 0.72f) - h * 0.10f
                if (idx == 0) moveTo(x, y) else lineTo(x, y)
            }
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(Color(0x66166AFE), Color(0x18166AFE))
            )
        )
        drawPath(
            path = strokePath,
            color = Color(0xFF9EC0FF),
            style = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Rider progress markers along current lap of the 5km ribbon
        val ordered = riders.sortedBy { if (it.isPlayer) 1 else 0 }
        for (rider in ordered) {
            val lapDist = if (rider.finished) {
                circuit.totalLengthMeters
            } else {
                rider.distanceMeters % circuit.totalLengthMeters
            }
            val frac = (lapDist / circuit.totalLengthMeters).coerceIn(0f, 1f)
            val s = circuit.sampleAtDistance(rider.distanceMeters)
            val x = frac * w
            val y = h - ((s.elevationMeters - minE) / eSpan) * (h * 0.72f) - h * 0.10f
            drawCircle(
                color = OutlineStroke,
                radius = if (rider.isPlayer) 6.5f else 4.5f,
                center = Offset(x, y)
            )
            drawCircle(
                color = rider.jerseyColor,
                radius = if (rider.isPlayer) 4.8f else 3.2f,
                center = Offset(x, y)
            )
        }
    }
}
