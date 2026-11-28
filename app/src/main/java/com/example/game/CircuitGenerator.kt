package com.example.game

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

enum class CircuitBiome(
    val displayName: String,
    val subtitle: String,
    val grassPrimary: Color,
    val grassSecondary: Color,
    val roadColor: Color,
    val roadEdgeColor: Color,
    val curbColorA: Color,
    val curbColorB: Color,
    val waterColor: Color,
    val treePrimary: Color,
    val treeHighlight: Color
) {
    SUNNY_TOYBOX(
        displayName = "Sunny Toybox",
        subtitle = "Rolling meadows & picnic bends",
        grassPrimary = Color(0xFF63D457),
        grassSecondary = Color(0xFF54C248),
        roadColor = Color(0xFF333947),
        roadEdgeColor = Color(0xFF1F242E),
        curbColorA = Color(0xFFFF4B3A),
        curbColorB = Color(0xFFFFFFFF),
        waterColor = Color(0xFF3EC6FF),
        treePrimary = Color(0xFF28963A),
        treeHighlight = Color(0xFF44BD4C)
    ),
    ALPINE_SWITCHBACKS(
        displayName = "Alpine Ridge",
        subtitle = "Crisp pine climbs & fast chutes",
        grassPrimary = Color(0xFF4BB57B),
        grassSecondary = Color(0xFF3EA16B),
        roadColor = Color(0xFF373D4A),
        roadEdgeColor = Color(0xFF1E222B),
        curbColorA = Color(0xFFFFC933),
        curbColorB = Color(0xFF1E222B),
        waterColor = Color(0xFF2FA8FF),
        treePrimary = Color(0xFF1A6D49),
        treeHighlight = Color(0xFF2E8E63)
    ),
    COASTAL_BOARDWALK(
        displayName = "Coastal Loop",
        subtitle = "Breezy boardwalk & harbor turns",
        grassPrimary = Color(0xFF83D966),
        grassSecondary = Color(0xFFF3DB94),
        roadColor = Color(0xFF3E4554),
        roadEdgeColor = Color(0xFF222733),
        curbColorA = Color(0xFF166AFE),
        curbColorB = Color(0xFFFFFFFF),
        waterColor = Color(0xFF1DB8FF),
        treePrimary = Color(0xFF2EA44F),
        treeHighlight = Color(0xFF56C96E)
    )
}

enum class TerrainPropType {
    PINE_TREE,
    ROUND_TREE,
    COTTAGE,
    SPECTATOR_TENT,
    BOULDER,
    POND,
    WINDMILL,
    SPECTATOR_FAN,
    CROWD_BARRIER,
    TEAM_CAR,
    HAY_BALE,
    GIANT_BIKE_WHEEL
}

data class TerrainProp(
    val xMeters: Float,
    val yMeters: Float,
    val scale: Float,
    val rotationRad: Float,
    val type: TerrainPropType,
    val accentColor: Color
)

data class TrackSample(
    val distanceMeters: Float,
    val xMeters: Float,
    val yMeters: Float,
    val tangentRad: Float,
    val curvature: Float,
    val elevationMeters: Float,
    val gradePercent: Float
)

data class BoostPad(
    val distanceMeters: Float,
    val lateralOffsetMeters: Float,
    val widthMeters: Float = 2.2f,
    val lengthMeters: Float = 18.0f
)

data class CircuitTrack(
    val seed: Long,
    val biome: CircuitBiome,
    val lap: StandardLap = StandardLap.PANCAKE_ALLEY,
    val totalLengthMeters: Float,
    val roadWidthMeters: Float,
    val samples: List<TrackSample>,
    val props: List<TerrainProp>,
    val minElevationMeters: Float,
    val maxElevationMeters: Float,
    val maxGradePercent: Float,
    val komSummits: List<KomSummit> = if (lap == StandardLap.COL_DU_WATT) LapElevationProfiles.colDuWattSummits else emptyList(),
    val boostPads: List<BoostPad> = emptyList()
) {
    fun sampleAtDistance(distanceMeters: Float): TrackSample {
        val wrapped = ((distanceMeters % totalLengthMeters) + totalLengthMeters) % totalLengthMeters
        val segLen = totalLengthMeters / samples.size
        val exactIdx = wrapped / segLen
        val idx0 = exactIdx.toInt().coerceIn(0, samples.lastIndex)
        val idx1 = (idx0 + 1) % samples.size
        val t = exactIdx - idx0

        val s0 = samples[idx0]
        val s1 = samples[idx1]

        // Shortest angular interpolation
        var dAngle = s1.tangentRad - s0.tangentRad
        while (dAngle > PI) dAngle -= (2.0 * PI).toFloat()
        while (dAngle < -PI) dAngle += (2.0 * PI).toFloat()

        return TrackSample(
            distanceMeters = wrapped,
            xMeters = s0.xMeters + (s1.xMeters - s0.xMeters) * t,
            yMeters = s0.yMeters + (s1.yMeters - s0.yMeters) * t,
            tangentRad = s0.tangentRad + dAngle * t,
            curvature = s0.curvature + (s1.curvature - s0.curvature) * t,
            elevationMeters = s0.elevationMeters + (s1.elevationMeters - s0.elevationMeters) * t,
            gradePercent = s0.gradePercent + (s1.gradePercent - s0.gradePercent) * t
        )
    }
}

object CircuitGenerator {
    const val CIRCUIT_LENGTH_METERS = 5000f
    private const val SAMPLE_COUNT = 500
    private const val RAW_STEPS = 2000

    fun generate(
        seed: Long,
        biome: CircuitBiome,
        lap: StandardLap = StandardLap.MYSTERY_CHAOS
    ): CircuitTrack {
        val rng = Random(seed)

        // Generate guaranteed non-self-intersecting radial harmonics
        val a2 = rng.nextDouble(-0.18, 0.18)
        val b2 = rng.nextDouble(-0.18, 0.18)
        val a3 = rng.nextDouble(-0.16, 0.16)
        val b3 = rng.nextDouble(-0.16, 0.16)
        val a4 = rng.nextDouble(-0.11, 0.11)
        val b4 = rng.nextDouble(-0.11, 0.11)
        val a5 = rng.nextDouble(-0.07, 0.07)
        val b5 = rng.nextDouble(-0.07, 0.07)
        val a6 = rng.nextDouble(-0.04, 0.04)
        val b6 = rng.nextDouble(-0.04, 0.04)

        val rawX = DoubleArray(RAW_STEPS)
        val rawY = DoubleArray(RAW_STEPS)
        val cumLen = DoubleArray(RAW_STEPS + 1)

        for (i in 0 until RAW_STEPS) {
            val theta = (i.toDouble() / RAW_STEPS) * 2.0 * PI
            val rNorm = 1.0 +
                a2 * cos(2 * theta) + b2 * sin(2 * theta) +
                a3 * cos(3 * theta) + b3 * sin(3 * theta) +
                a4 * cos(4 * theta) + b4 * sin(4 * theta) +
                a5 * cos(5 * theta) + b5 * sin(5 * theta) +
                a6 * cos(6 * theta) + b6 * sin(6 * theta)
            val r = rNorm.coerceAtLeast(0.45)
            rawX[i] = r * cos(theta)
            rawY[i] = r * sin(theta)
        }

        var totalRawLen = 0.0
        for (i in 0 until RAW_STEPS) {
            val next = (i + 1) % RAW_STEPS
            val seg = hypot(rawX[next] - rawX[i], rawY[next] - rawY[i])
            totalRawLen += seg
            cumLen[i + 1] = totalRawLen
        }

        val scale = CIRCUIT_LENGTH_METERS.toDouble() / totalRawLen

        // Resample at exact 10m intervals around the 5km loop
        val posX = FloatArray(SAMPLE_COUNT)
        val posY = FloatArray(SAMPLE_COUNT)
        var rawIdx = 0
        for (s in 0 until SAMPLE_COUNT) {
            val targetRaw = (s.toDouble() / SAMPLE_COUNT) * totalRawLen
            while (rawIdx < RAW_STEPS - 1 && cumLen[rawIdx + 1] < targetRaw) {
                rawIdx++
            }
            val segStart = cumLen[rawIdx]
            val segEnd = cumLen[rawIdx + 1]
            val frac = if (segEnd > segStart) (targetRaw - segStart) / (segEnd - segStart) else 0.0
            val nextRaw = (rawIdx + 1) % RAW_STEPS
            val x = rawX[rawIdx] + (rawX[nextRaw] - rawX[rawIdx]) * frac
            val y = rawY[rawIdx] + (rawY[nextRaw] - rawY[rawIdx]) * frac
            posX[s] = (x * scale).toFloat()
            posY[s] = (y * scale).toFloat()
        }

        // Elevation profile driven by the chosen standard lap (or procedural mystery seed)
        val rawElev = LapElevationProfiles.generateElevationProfile(
            lap = lap,
            rng = rng,
            biome = biome,
            sampleCount = SAMPLE_COUNT,
            circuitLengthMeters = CIRCUIT_LENGTH_METERS
        )
        val minElev = rawElev.minOrNull() ?: 0f

        val samples = ArrayList<TrackSample>(SAMPLE_COUNT)
        val stepMeters = CIRCUIT_LENGTH_METERS / SAMPLE_COUNT
        var maxElev = Float.MIN_VALUE
        var maxGrade = 0f

        for (s in 0 until SAMPLE_COUNT) {
            val prev = (s - 1 + SAMPLE_COUNT) % SAMPLE_COUNT
            val next = (s + 1) % SAMPLE_COUNT

            val dx = posX[next] - posX[prev]
            val dy = posY[next] - posY[prev]
            val tangent = atan2(dy, dx)

            val dx1 = posX[s] - posX[prev]
            val dy1 = posY[s] - posY[prev]
            val dx2 = posX[next] - posX[s]
            val dy2 = posY[next] - posY[s]
            val a1 = atan2(dy1, dx1)
            val a2Cur = atan2(dy2, dx2)
            var dTheta = a2Cur - a1
            while (dTheta > PI) dTheta -= (2.0 * PI).toFloat()
            while (dTheta < -PI) dTheta += (2.0 * PI).toFloat()
            val curvature = dTheta / stepMeters

            val elev = rawElev[s] - minElev + 4f
            val dh = rawElev[next] - rawElev[prev]
            val gradePct = ((dh / (2f * stepMeters)) * 100f).coerceIn(-10.5f, 12.0f)

            if (elev > maxElev) maxElev = elev
            if (kotlin.math.abs(gradePct) > maxGrade) maxGrade = kotlin.math.abs(gradePct)

            samples.add(
                TrackSample(
                    distanceMeters = s * stepMeters,
                    xMeters = posX[s],
                    yMeters = posY[s],
                    tangentRad = tangent,
                    curvature = curvature,
                    elevationMeters = elev,
                    gradePercent = gradePct
                )
            )
        }

        val roadWidth = 14f
        val props = generateProps(rng, biome, samples, roadWidth)
        val lanePattern = listOf(-2.6f, 2.6f, 0f, -2.5f, 2.5f, 0f)
        val boostPads = lanePattern.mapIndexed { idx, laneOffset ->
            BoostPad(
                distanceMeters = 450f + idx * 780f,
                lateralOffsetMeters = laneOffset
            )
        }

        return CircuitTrack(
            seed = seed,
            biome = biome,
            lap = lap,
            totalLengthMeters = CIRCUIT_LENGTH_METERS,
            roadWidthMeters = roadWidth,
            samples = samples,
            props = props,
            minElevationMeters = 4f,
            maxElevationMeters = maxElev,
            maxGradePercent = maxGrade,
            boostPads = boostPads
        )
    }

    private fun generateProps(
        rng: Random,
        biome: CircuitBiome,
        samples: List<TrackSample>,
        roadWidth: Float
    ): List<TerrainProp> {
        val minX = samples.minOf { it.xMeters } - 180f
        val maxX = samples.maxOf { it.xMeters } + 180f
        val minY = samples.minOf { it.yMeters } - 180f
        val maxY = samples.maxOf { it.yMeters } + 180f

        val tentColors = listOf(
            Color(0xFFFF5A36),
            Color(0xFF166AFE),
            Color(0xFFFFC933),
            Color(0xFFA259FF),
            Color(0xFF10B981),
            Color(0xFFC8F526)
        )

        val props = ArrayList<TerrainProp>(620)
        val halfRoad = roadWidth * 0.5f

        // 1. Trackside Fan Zones, Barriers, Waving Spectators & Cycling Props (visible in Chase Cam!)
        for (i in samples.indices) {
            val s = samples[i]
            val dist = s.distanceMeters
            val nearStartFinish = dist <= 180f || dist >= CIRCUIT_LENGTH_METERS - 220f
            val inSprintKilometer = dist in (CIRCUIT_LENGTH_METERS - 1020f)..(CIRCUIT_LENGTH_METERS - 220f)
            val onSteepClimb = s.gradePercent >= 3.2f
            val sharpCorner = kotlin.math.abs(s.curvature) >= 0.0075f

            // Crowd barriers along finish straight and steep KOM fan corridors
            if ((nearStartFinish && i % 2 == 0) || (onSteepClimb && i % 5 == 0)) {
                for (side in listOf(-1f, 1f)) {
                    if (!nearStartFinish && rng.nextFloat() < 0.35f) continue
                    val barrierOffset = halfRoad + 1.65f
                    val nx = -sin(s.tangentRad) * side
                    val ny = cos(s.tangentRad) * side
                    val bx = s.xMeters + nx * barrierOffset
                    val by = s.yMeters + ny * barrierOffset
                    if (isClearOfRoad(bx, by, samples, halfRoad + 1.0f)) {
                        props.add(
                            TerrainProp(
                                xMeters = bx,
                                yMeters = by,
                                scale = 1.0f,
                                rotationRad = s.tangentRad,
                                type = TerrainPropType.CROWD_BARRIER,
                                accentColor = tentColors[rng.nextInt(tentColors.size)]
                            )
                        )
                    }
                }
            }

            // Animated waving spectators lining start/finish, climbs, sprint zone, and scenic corners
            val fanChance = when {
                nearStartFinish -> 0.85f
                onSteepClimb -> 0.65f
                inSprintKilometer -> 0.55f
                i % 7 == 0 -> 0.45f
                else -> 0f
            }
            if (fanChance > 0f && rng.nextFloat() < fanChance) {
                val bothSides = nearStartFinish || (onSteepClimb && rng.nextBoolean())
                val sides = if (bothSides) listOf(-1f, 1f) else listOf(if (rng.nextBoolean()) 1f else -1f)
                for (side in sides) {
                    val fanCount = if (nearStartFinish) 2 else 1
                    repeat(fanCount) { fi ->
                        val alongJitter = (fi - 0.5f) * 3.2f
                        val fanOffset = halfRoad + 2.8f + rng.nextFloat() * 2.6f
                        val nx = -sin(s.tangentRad) * side
                        val ny = cos(s.tangentRad) * side
                        val fx = s.xMeters + cos(s.tangentRad) * alongJitter + nx * fanOffset
                        val fy = s.yMeters + sin(s.tangentRad) * alongJitter + ny * fanOffset
                        if (isClearOfRoad(fx, fy, samples, halfRoad + 2.1f)) {
                            // Face toward the road centerline
                            val faceAngle = s.tangentRad + (if (side > 0f) -PI.toFloat() * 0.5f else PI.toFloat() * 0.5f)
                            props.add(
                                TerrainProp(
                                    xMeters = fx,
                                    yMeters = fy,
                                    scale = rng.nextFloat() * 0.22f + 0.92f,
                                    rotationRad = faceAngle,
                                    type = TerrainPropType.SPECTATOR_FAN,
                                    accentColor = tentColors[rng.nextInt(tentColors.size)]
                                )
                            )
                        }
                    }
                }
            }

            // Hay bales on sharp outside corners
            if (sharpCorner && i % 3 == 0) {
                val outside = if (s.curvature > 0f) -1f else 1f
                val baleOffset = halfRoad + 2.5f + rng.nextFloat() * 1.4f
                val nx = -sin(s.tangentRad) * outside
                val ny = cos(s.tangentRad) * outside
                val hx = s.xMeters + nx * baleOffset
                val hy = s.yMeters + ny * baleOffset
                if (isClearOfRoad(hx, hy, samples, halfRoad + 1.8f)) {
                    props.add(
                        TerrainProp(
                            xMeters = hx,
                            yMeters = hy,
                            scale = rng.nextFloat() * 0.25f + 0.9f,
                            rotationRad = rng.nextFloat() * PI.toFloat(),
                            type = TerrainPropType.HAY_BALE,
                            accentColor = Color(0xFFF59E0B)
                        )
                    )
                }
            }
        }

        // 2. Roadside Cycling Landmarks: Team Support Cars, Giant Bike Wheels, Tents, Cottages & Windmills
        for (i in samples.indices step 14) {
            val s = samples[i]
            val side = if (rng.nextBoolean()) 1f else -1f
            val isCarSpot = i % 42 == 14
            val isBikeMonument = i % 56 == 28
            val offset = when {
                isCarSpot -> halfRoad + 4.4f
                isBikeMonument -> halfRoad + 7.5f
                else -> halfRoad + rng.nextFloat() * 11f + 9f
            }
            val nx = -sin(s.tangentRad) * side
            val ny = cos(s.tangentRad) * side
            val px = s.xMeters + nx * offset
            val py = s.yMeters + ny * offset
            val clearance = if (isCarSpot) halfRoad + 3.2f else halfRoad + 6.5f
            if (isClearOfRoad(px, py, samples, clearance)) {
                val type = when {
                    isCarSpot -> TerrainPropType.TEAM_CAR
                    isBikeMonument -> TerrainPropType.GIANT_BIKE_WHEEL
                    i % 28 == 0 -> TerrainPropType.SPECTATOR_TENT
                    s.gradePercent > 3.2f -> TerrainPropType.WINDMILL
                    else -> TerrainPropType.COTTAGE
                }
                props.add(
                    TerrainProp(
                        xMeters = px,
                        yMeters = py,
                        scale = rng.nextFloat() * 0.28f + 0.88f,
                        rotationRad = s.tangentRad,
                        type = type,
                        accentColor = tentColors[rng.nextInt(tentColors.size)]
                    )
                )
            }
        }

        // 3. Dense Roadside Tree Groves (10.5m..26m from road centerline so Chase Cam feels lush & alive)
        for (i in samples.indices step 3) {
            val s = samples[i]
            for (side in listOf(-1f, 1f)) {
                if (rng.nextFloat() < 0.32f) continue
                val treeOffset = halfRoad + 4.8f + rng.nextFloat() * 15.5f
                val jitterAlong = (rng.nextFloat() - 0.5f) * 6f
                val nx = -sin(s.tangentRad) * side
                val ny = cos(s.tangentRad) * side
                val tx = s.xMeters + cos(s.tangentRad) * jitterAlong + nx * treeOffset
                val ty = s.yMeters + sin(s.tangentRad) * jitterAlong + ny * treeOffset
                if (!isClearOfRoad(tx, ty, samples, halfRoad + 4.2f)) continue
                val treeType = when {
                    rng.nextFloat() < 0.12f -> TerrainPropType.BOULDER
                    biome == CircuitBiome.ALPINE_SWITCHBACKS && rng.nextFloat() < 0.72f -> TerrainPropType.PINE_TREE
                    rng.nextBoolean() -> TerrainPropType.PINE_TREE
                    else -> TerrainPropType.ROUND_TREE
                }
                props.add(
                    TerrainProp(
                        xMeters = tx,
                        yMeters = ty,
                        scale = rng.nextFloat() * 0.50f + 0.72f,
                        rotationRad = rng.nextFloat() * (2f * PI.toFloat()),
                        type = treeType,
                        accentColor = tentColors[rng.nextInt(tentColors.size)]
                    )
                )
            }
        }

        // 4. Scatter background terrain props across the broader miniature world for Overview Cam
        var attempts = 0
        val targetTotalProps = props.size + 190
        while (props.size < targetTotalProps && attempts < 1400) {
            attempts++
            val px = rng.nextFloat() * (maxX - minX) + minX
            val py = rng.nextFloat() * (maxY - minY) + minY
            if (!isClearOfRoad(px, py, samples, halfRoad + 14f)) continue

            val roll = rng.nextFloat()
            val type = when {
                roll < 0.36f -> TerrainPropType.PINE_TREE
                roll < 0.70f -> TerrainPropType.ROUND_TREE
                roll < 0.82f -> TerrainPropType.BOULDER
                roll < 0.90f -> TerrainPropType.POND
                roll < 0.96f -> TerrainPropType.COTTAGE
                else -> TerrainPropType.WINDMILL
            }

            if (type == TerrainPropType.POND && !isClearOfRoad(px, py, samples, halfRoad + 26f)) {
                continue
            }

            props.add(
                TerrainProp(
                    xMeters = px,
                    yMeters = py,
                    scale = rng.nextFloat() * 0.55f + 0.75f,
                    rotationRad = rng.nextFloat() * (2f * PI.toFloat()),
                    type = type,
                    accentColor = if (biome == CircuitBiome.COASTAL_BOARDWALK) {
                        Color(0xFF166AFE)
                    } else {
                        tentColors[rng.nextInt(tentColors.size)]
                    }
                )
            )
        }
        return props
    }

    private fun isClearOfRoad(
        x: Float,
        y: Float,
        samples: List<TrackSample>,
        minClearance: Float
    ): Boolean {
        val minSq = minClearance * minClearance
        for (i in samples.indices step 2) {
            val s = samples[i]
            val dx = x - s.xMeters
            val dy = y - s.yMeters
            if (dx * dx + dy * dy < minSq) return false
        }
        return true
    }
}
