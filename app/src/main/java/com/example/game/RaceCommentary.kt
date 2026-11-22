package com.example.game

import kotlin.math.roundToInt

data class SarcasticResultComment(
    val headline: String,
    val quip: String
)

object RaceCommentary {

    fun generate(
        snapshot: RaceSnapshot,
        playerFtpWatts: Int,
        isOnlineGroupRace: Boolean = false
    ): SarcasticResultComment {
        val rank = snapshot.playerRank
        val total = snapshot.riders.size
        val avgW = snapshot.avgPlayerWatts
        val cadence = snapshot.avgPlayerCadence
        val maxHr = snapshot.maxPlayerHeartRateBpm
        val lap = snapshot.circuit.lap
        val ftpRatio = if (playerFtpWatts > 0) avgW.toFloat() / playerFtpWatts else 1.0f
        val isTimeTrial = snapshot.raceMode == RaceMode.TIME_TRIAL_20KM

        if (isTimeTrial) {
            return when {
                rank == 1 && ftpRatio >= 1.08f -> SarcasticResultComment(
                    headline = "The Ghost Filed a Complaint",
                    quip = "Averaged ${avgW}W against a ${playerFtpWatts}W ghost across 20km. Clearly you were sandbagging your last ramp test."
                )
                rank == 1 -> SarcasticResultComment(
                    headline = "Marginally Faster Than Yourself",
                    quip = "Congrats, you defeated a glowing cyan hallucination of your own FTP. Don't spend the prize money all in one cafe."
                )
                else -> SarcasticResultComment(
                    headline = "Dropped By a Math Equation",
                    quip = "You literally got outsprinted by a steady-state number calculated from your own legs on ${lap.displayName}."
                )
            }
        }

        if (isOnlineGroupRace) {
            return when {
                rank == 1 -> SarcasticResultComment(
                    headline = "Official Group Chat Villain",
                    quip = "First place out of $total real humans at ${avgW}W average. Enjoy bragging about this until next Tuesday."
                )
                rank == total && total > 1 -> SarcasticResultComment(
                    headline = "Lantern Rouge Royalty",
                    quip = "Dead last against actual friends. Tell everyone your Bluetooth dropped on ${lap.displayName} — it's the traditional excuse."
                )
                else -> SarcasticResultComment(
                    headline = "Solidly Mediocre Podium Chase",
                    quip = "Finished P$rank/$total at ${avgW}W. Fast enough to sweat, slow enough to stay polite at the coffee stop."
                )
            }
        }

        // Special telemetry-triggered zingers
        if (cadence in 1..62) {
            return SarcasticResultComment(
                headline = "Human Hydraulic Press",
                quip = "Average cadence ${cadence} RPM on ${lap.displayName}? Your bottom bracket just whispered a prayer for mercy."
            )
        }
        if (cadence >= 104 && rank > 2) {
            return SarcasticResultComment(
                headline = "Peak Hamster Wheel Energy",
                quip = "Spinning ${cadence} RPM to finish P$rank. Lots of leg motion, remarkably modest forward velocity."
            )
        }
        if (maxHr >= 178 && rank >= 4) {
            return SarcasticResultComment(
                headline = "Cardio Without the Trophy",
                quip = "${maxHr} BPM peak heart rate for P$rank? Your lungs thought it was the Tour de France; your bike disagreed."
            )
        }
        if (avgW in 1..130) {
            return SarcasticResultComment(
                headline = "Scenic Recovery Cruise",
                quip = "${avgW}W average on ${lap.displayName}. Nice of you to take the virtual scenery for a gentle walk."
            )
        }

        // Lap + rank flavored sarcasm
        return when (lap) {
            StandardLap.PANCAKE_ALLEY -> when (rank) {
                1 -> SarcasticResultComment(
                    headline = "King of Zero Elevation",
                    quip = "You won a completely flat loop. Gravity didn't even bother clocking in today."
                )
                in 2..3 -> SarcasticResultComment(
                    headline = "Out-Watt-ed on a Table Top",
                    quip = "P$rank on Pancake Alley at ${avgW}W. Nowhere to hide, yet somehow a cartoon robot still snuck past."
                )
                else -> SarcasticResultComment(
                    headline = "Pancake Flattened",
                    quip = "Finished P$rank on a course flatter than your spare tire. At least the wind wasn't real."
                )
            }

            StandardLap.GRANNYS_STROLL -> when (rank) {
                1 -> SarcasticResultComment(
                    headline = "Fearless Sunday Crusher",
                    quip = "P1 on Granny's Sunday Stroll! Watch out, next you'll be sprinting past toddlers on tricycles."
                )
                else -> SarcasticResultComment(
                    headline = "Outclimbed by Polite Bumps",
                    quip = "Every hill was under 4% and you still finished P$rank at ${avgW}W. Wait until you meet an actual mountain."
                )
            }

            StandardLap.QUAD_BUSTER -> when (rank) {
                1 -> SarcasticResultComment(
                    headline = "Knees Still Attached (Mostly)",
                    quip = "Conquered all four 5–10% walls for P1 at ${avgW}W. Stairs tomorrow will be a comedy routine."
                )
                else -> SarcasticResultComment(
                    headline = "Quad-Buster Victim #$rank",
                    quip = "Four tiny climbs between 5% and 10%, and your legs negotiated a ceasefire on climb three."
                )
            }

            StandardLap.OXYGEN_DEBT -> when (rank) {
                1 -> SarcasticResultComment(
                    headline = "Mountain Goat With Wi-Fi",
                    quip = "First over the 2 km summit at ${avgW}W! Somewhere an imaginary mountain fan is waving a foam finger."
                )
                else -> SarcasticResultComment(
                    headline = "Still Waiting at Base Camp",
                    quip = "P$rank on The Oxygen Debt Express. Good news: you saw the mountain. Bad news: you camped on it."
                )
            }

            StandardLap.SEASICK_ROLLERCOASTER -> when (rank) {
                1 -> SarcasticResultComment(
                    headline = "Iron Stomach Champion",
                    quip = "Survived endless ±5% waves for P1 at ${(ftpRatio * 100f).roundToInt()}% of FTP. Dramamine not included."
                )
                else -> SarcasticResultComment(
                    headline = "Motion Sickness Confirmed",
                    quip = "Up 5%, down 5%, P$rank finish. Even the cartoon spectators got dizzy watching that."
                )
            }

            StandardLap.COL_DU_WATT -> when (rank) {
                1 -> SarcasticResultComment(
                    headline = "Polka-Dot Watt Overlord",
                    quip = "Cleaned up the Col du Watt-Everest summits for P1 at ${avgW}W! The virtual mountain goats are filing a formal protest."
                )
                in 2..3 -> SarcasticResultComment(
                    headline = "Podium in Thin Air",
                    quip = "P$rank on the triple mountain pass. You survived the summits, but the winner was already sipping espresso at the top."
                )
                else -> SarcasticResultComment(
                    headline = "Altitude Sickness on Carpet",
                    quip = "Finished P$rank on Col du Watt. Three mountain passes and your legs surrendered on the first false flat."
                )
            }

            StandardLap.MYSTERY_CHAOS -> when (rank) {
                1 -> SarcasticResultComment(
                    headline = "Lord of Random Numbers",
                    quip = "You beat 5 bots on an algorithmically generated fever dream at ${avgW}W. Peak indoor cycling."
                )
                else -> SarcasticResultComment(
                    headline = "Blame the Random Seed",
                    quip = "Finished P$rank on a Mystery Chaos Loop. Clearly the math was rigged against you."
                )
            }
        }
    }
}
