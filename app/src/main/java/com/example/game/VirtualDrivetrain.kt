package com.example.game

import kotlin.math.abs

data class VirtualGear(
    val index: Int,          // 1-based sequential gear number (1..N)
    val chainringTeeth: Int, // 34 or 50
    val cogTeeth: Int,       // 11..34
    val ratio: Float
) {
    val label: String get() = "G$index · ${chainringTeeth}×${cogTeeth}"
    val shortLabel: String get() = "G$index"
}

/**
 * Deduplicated sequential Virtual Shifting drivetrain based on a compact 50/34T chainset
 * paired with an 11-34T 12-speed cassette.
 *
 * - Discounts cross-chaining (34×11, 34×12, 50×30, 50×34).
 * - Filters out minor ratio overlaps (< 4.5% step difference) so every shift feels crisp and distinct.
 */
object VirtualDrivetrain {
    private val CHAINRINGS = listOf(34, 50)
    private val CASSETTE = listOf(34, 30, 27, 24, 21, 19, 17, 15, 14, 13, 12, 11)

    val GEARS: List<VirtualGear> = buildGearTable()

    val DEFAULT_GEAR_INDEX: Int = (GEARS.size / 2).coerceIn(0, GEARS.lastIndex)

    private fun buildGearTable(): List<VirtualGear> {
        data class RawCombo(val front: Int, val rear: Int, val ratio: Float)

        val candidates = mutableListOf<RawCombo>()
        for (front in CHAINRINGS) {
            for (rear in CASSETTE) {
                // Discount cross-chaining extremes
                if (front == 34 && rear <= 12) continue
                if (front == 50 && rear >= 30) continue
                candidates += RawCombo(front, rear, front.toFloat() / rear.toFloat())
            }
        }

        // Sort ascending by ratio; prefer 50T big ring on near-ties once above 2.30 ratio
        val sorted = candidates.sortedWith(
            compareBy<RawCombo> { it.ratio }.thenByDescending { it.front }
        )

        val kept = mutableListOf<RawCombo>()
        for (combo in sorted) {
            val prev = kept.lastOrNull()
            if (prev == null) {
                kept += combo
            } else {
                val pctDiff = abs(combo.ratio - prev.ratio) / prev.ratio
                if (pctDiff >= 0.045f) {
                    kept += combo
                } else if (combo.ratio >= 2.30f && combo.front == 50 && prev.front == 34) {
                    // Swap in big-ring equivalent when ratios overlap in mid-range
                    kept[kept.lastIndex] = combo
                }
            }
        }

        return kept.mapIndexed { idx, c ->
            VirtualGear(
                index = idx + 1,
                chainringTeeth = c.front,
                cogTeeth = c.rear,
                ratio = c.ratio
            )
        }
    }

    fun gearAt(zeroBasedIndex: Int): VirtualGear =
        GEARS[zeroBasedIndex.coerceIn(0, GEARS.lastIndex)]

    fun shift(zeroBasedIndex: Int, delta: Int): Int =
        (zeroBasedIndex + delta).coerceIn(0, GEARS.lastIndex)

    /**
     * Converts the current virtual gear into an FTMS simulated grade offset (%).
     * Neutral middle gear returns 0%. Easier gears reduce resistance (negative %),
     * harder gears increase resistance (positive %) while preserving road gradient feel.
     */
    fun ftmsGradeOffsetPercent(zeroBasedIndex: Int): Float {
        val clamped = zeroBasedIndex.coerceIn(0, GEARS.lastIndex)
        val stepsFromNeutral = clamped - DEFAULT_GEAR_INDEX
        return (stepsFromNeutral * 0.85f).coerceIn(-7.5f, 7.5f)
    }
}
