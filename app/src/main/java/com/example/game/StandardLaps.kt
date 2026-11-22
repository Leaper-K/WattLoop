package com.example.game

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class StandardLap(
    val displayName: String,
    val badge: String,
    val description: String,
    val canonicalSeed: Long,
    val isCustomSeed: Boolean = false
) {
    PANCAKE_ALLEY(
        displayName = "Pancake Alley",
        badge = "FLAT <1%",
        description = "Flatter than a dropped bidon. Zero hills, zero excuses.",
        canonicalSeed = 10101L
    ),
    GRANNYS_STROLL(
        displayName = "Granny's Sunday Stroll",
        badge = "GENTLE <4%",
        description = "A couple of polite rolling hills under 4% that still feel personal.",
        canonicalSeed = 20202L
    ),
    QUAD_BUSTER(
        displayName = "Quad-Buster Quartet",
        badge = "4x 5-10%",
        description = "Four short sharp climbs between 5% and 10%. Say goodbye to your knees.",
        canonicalSeed = 30303L
    ),
    OXYGEN_DEBT(
        displayName = "The Oxygen Debt Express",
        badge = "~2KM ALPINE",
        description = "A relentless 2 km alpine climb before gravity finally takes pity.",
        canonicalSeed = 40404L
    ),
    SEASICK_ROLLERCOASTER(
        displayName = "The Seasick Rollercoaster",
        badge = "5% WAVES",
        description = "Undulating 5% up-and-down rollers. Never flat, never peaceful.",
        canonicalSeed = 50505L
    ),
    COL_DU_WATT(
        displayName = "Col du Watt KOM",
        badge = "3x KOM SUMMITS",
        description = "Three categorized mountain passes with polka-dot sprint arches for King of the Mountains glory.",
        canonicalSeed = 60606L
    ),
    MYSTERY_CHAOS(
        displayName = "Mystery Chaos Loop",
        badge = "RANDOM SEED",
        description = "Procedural dice-roll terrain for riders who hate predictability.",
        canonicalSeed = 4207L,
        isCustomSeed = true
    );

    companion object {
        val standardFive: List<StandardLap> = listOf(
            PANCAKE_ALLEY,
            GRANNYS_STROLL,
            QUAD_BUSTER,
            OXYGEN_DEBT,
            SEASICK_ROLLERCOASTER
        )

        fun fromNameOrDefault(raw: String?): StandardLap =
            entries.firstOrNull { it.name == raw } ?: PANCAKE_ALLEY
    }
}

data class KomSummit(
    val index: Int,
    val name: String,
    val categoryLabel: String,
    val distanceMeters: Float
)

internal object LapElevationProfiles {

    val colDuWattSummits = listOf(
        KomSummit(1, "Côte de Battersea", "CAT 3", 1150f),
        KomSummit(2, "Mur de Watts", "CAT 2", 2650f),
        KomSummit(3, "Col du Watt HC", "CAT 1 HC", 4150f)
    )

    fun generateElevationProfile(
        lap: StandardLap,
        rng: Random,
        biome: CircuitBiome,
        sampleCount: Int,
        circuitLengthMeters: Float
    ): FloatArray {
        val raw = FloatArray(sampleCount)
        when (lap) {
            StandardLap.PANCAKE_ALLEY -> {
                // Essentially flat with micro 0.25% road ripples
                for (s in 0 until sampleCount) {
                    val phi = (s.toDouble() / sampleCount) * 2.0 * PI
                    raw[s] = (0.45 * sin(2.0 * phi) + 0.25 * cos(3.0 * phi)).toFloat()
                }
            }

            StandardLap.GRANNYS_STROLL -> {
                // Two gentle rolling hills strictly under 4% max grade (~2.8%–3.4%)
                for (s in 0 until sampleCount) {
                    val d = (s.toFloat() / sampleCount) * circuitLengthMeters
                    val h1 = 16.5f * gaussianWrap(d, center = 1350f, sigma = 320f, loopLen = circuitLengthMeters)
                    val h2 = 19.0f * gaussianWrap(d, center = 3550f, sigma = 350f, loopLen = circuitLengthMeters)
                    raw[s] = h1 + h2
                }
            }

            StandardLap.QUAD_BUSTER -> {
                // 4 distinct short, sharp climbs reaching 6.5%–9.2% (strictly between 5% and 10%)
                val centers = listOf(650f, 1850f, 3050f, 4220f)
                val heights = listOf(18.5f, 20.5f, 19.2f, 21.0f)
                for (s in 0 until sampleCount) {
                    val d = (s.toFloat() / sampleCount) * circuitLengthMeters
                    var h = 0f
                    for (k in centers.indices) {
                        h += heights[k] * gaussianWrap(d, center = centers[k], sigma = 140f, loopLen = circuitLengthMeters)
                    }
                    raw[s] = h
                }
            }

            StandardLap.OXYGEN_DEBT -> {
                // Continuous ~2 km Alpine climb (450m -> 2450m) followed by smooth descent
                // Uses piecewise C1-smooth cubic ramps over normalized distance
                for (s in 0 until sampleCount) {
                    val d = (s.toFloat() / sampleCount) * circuitLengthMeters
                    raw[s] = when {
                        d < 450f -> 0f
                        d < 2450f -> {
                            val t = (d - 450f) / 2000f
                            128f * smoothStep(t)
                        }
                        d < 2750f -> 128f
                        d < 4650f -> {
                            val t = (d - 2750f) / 1900f
                            128f * (1f - smoothStep(t))
                        }
                        else -> 0f
                    }
                }
            }

            StandardLap.SEASICK_ROLLERCOASTER -> {
                // Continuous undulating lap peaking right around ~5.0% grade up and down
                // Derivative of A * sin(k * 2pi * d / L) has max slope A * k * 2pi / L.
                // With L = 5000m and k = 6 waves, max slope = 0.050 => A = 0.050 * 5000 / (12 * pi) = 6.63m
                val amplitude = 6.63
                for (s in 0 until sampleCount) {
                    val phi = (s.toDouble() / sampleCount) * 2.0 * PI
                    raw[s] = (amplitude * sin(6.0 * phi)).toFloat()
                }
            }

            StandardLap.COL_DU_WATT -> {
                // Three mountain passes (Cat 3 at 1150m, Cat 2 at 2650m, Cat 1 HC at 4150m)
                val centers = listOf(1150f, 2650f, 4150f)
                val heights = listOf(45f, 72f, 108f)
                val sigmas = listOf(220f, 260f, 320f)
                for (s in 0 until sampleCount) {
                    val d = (s.toFloat() / sampleCount) * circuitLengthMeters
                    var h = 0f
                    for (k in centers.indices) {
                        h += heights[k] * gaussianWrap(d, center = centers[k], sigma = sigmas[k], loopLen = circuitLengthMeters)
                    }
                    raw[s] = h
                }
            }

            StandardLap.MYSTERY_CHAOS -> {
                val elevScale = when (biome) {
                    CircuitBiome.ALPINE_SWITCHBACKS -> 1.35
                    CircuitBiome.SUNNY_TOYBOX -> 1.0
                    CircuitBiome.COASTAL_BOARDWALK -> 0.78
                }
                val eA1 = rng.nextDouble(-14.0, 14.0) * elevScale
                val eB1 = rng.nextDouble(-14.0, 14.0) * elevScale
                val eA2 = rng.nextDouble(-12.0, 12.0) * elevScale
                val eB2 = rng.nextDouble(-12.0, 12.0) * elevScale
                val eA3 = rng.nextDouble(-8.0, 8.0) * elevScale
                val eB3 = rng.nextDouble(-8.0, 8.0) * elevScale
                val eA5 = rng.nextDouble(-4.5, 4.5) * elevScale
                val eB5 = rng.nextDouble(-4.5, 4.5) * elevScale

                for (s in 0 until sampleCount) {
                    val phi = (s.toDouble() / sampleCount) * 2.0 * PI
                    raw[s] = (
                        eA1 * cos(phi) + eB1 * sin(phi) +
                            eA2 * cos(2 * phi) + eB2 * sin(2 * phi) +
                            eA3 * cos(3 * phi) + eB3 * sin(3 * phi) +
                            eA5 * cos(5 * phi) + eB5 * sin(5 * phi)
                        ).toFloat()
                }
            }
        }
        return raw
    }

    private fun gaussianWrap(d: Float, center: Float, sigma: Float, loopLen: Float): Float {
        var delta = d - center
        if (delta > loopLen * 0.5f) delta -= loopLen
        if (delta < -loopLen * 0.5f) delta += loopLen
        val z = delta / sigma
        return exp(-0.5f * z * z)
    }

    private fun smoothStep(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }
}
