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

        if (snapshot.raceMode.isFreeRide) {
            val distKm = snapshot.player.distanceMeters / 1000f
            return when {
                distKm >= 20f -> SarcasticResultComment(
                    headline = "Open-Road Odyssey",
                    quip = "Cruised %.1f km on ${lap.displayName} at ${avgW}W with zero bots forcing your hand. Pure aerobic zen.".format(distKm)
                )
                ftpRatio >= 0.88f -> SarcasticResultComment(
                    headline = "\"Easy\" Free Ride, Apparently",
                    quip = "Called it a Free Ride and still averaged ${avgW}W (${(ftpRatio * 100f).roundToInt()}% FTP). Your recovery day has trust issues."
                )
                else -> SarcasticResultComment(
                    headline = "Scenic Loop Complete",
                    quip = "Logged %.1f km on ${lap.displayName} at ${avgW}W. No sprint primes, no KOM drama — just honest indoor miles.".format(distKm)
                )
            }
        }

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

    /**
     * Recalculates estimated FTP from a completed 20 km Time Trial based on sustained average power
     * and effort duration (95% for sub-25 min bursts, 97% for 25–38 min TTs, 100% for 38+ min TTs).
     */
    fun estimateFtpFrom20KmTimeTrial(avgWatts: Int, elapsedMs: Long): Int {
        if (avgWatts < 60) return 0
        val factor = when {
            elapsedMs < 25L * 60_000L -> 0.95f
            elapsedMs < 38L * 60_000L -> 0.97f
            else -> 1.00f
        }
        return (avgWatts * factor).roundToInt().coerceIn(80, 550)
    }

    /**
     * Generates live, roasting-style sarcastic commentary during a 20 km Time Trial.
     */
    fun generateTimeTrialLiveRoast(
        snapshot: RaceSnapshot,
        playerFtpWatts: Int,
        roastIndex: Int
    ): String {
        val player = snapshot.player
        val watts = player.powerWatts
        val ftp = playerFtpWatts.coerceAtLeast(80)
        val remainingMeters = (snapshot.targetDistanceMeters - player.distanceMeters).coerceAtLeast(0f)
        val grade = snapshot.playerGradePercent
        val ghost = snapshot.riders.firstOrNull { it.isGhost }
        val ghostDeltaMeters = if (ghost != null) player.distanceMeters - ghost.distanceMeters else 0f

        val pool: List<String> = when {
            watts <= 10 -> listOf(
                "🔥 ROAST: Did you get off the bike to make tea? The ghost isn't waiting.",
                "🔥 ROAST: Zero watts detected. Even the indoor fan is working harder than you.",
                "🔥 ROAST: Bold strategy — trying to win a 20 km time trial by pure meditation."
            )
            remainingMeters <= 2000f -> listOf(
                "🔥 ROAST: Final 2 km! Pretend the coffee shop closes in ninety seconds.",
                "🔥 ROAST: Almost done! Your legs are screaming, and honestly, it's hilarious.",
                "🔥 ROAST: Last stretch! Empty the tank — you can crawl off the trainer shortly."
            )
            grade >= 4.0f -> listOf(
                "🔥 ROAST: ${"%.1f".format(grade)}% incline. Gravity called — it's winning this debate.",
                "🔥 ROAST: Standing up won't make this hill shorter, just dramatically louder.",
                "🔥 ROAST: Your knees just sent an urgent email to HR about this gradient."
            )
            watts > (ftp * 1.12f).toInt() -> listOf(
                "🔥 ROAST: ${watts}W?! Calm down, Pogačar — you've still got ${(remainingMeters / 1000f).let { "%.1f".format(it) }} km left.",
                "🔥 ROAST: Cooking yourself at ${watts}W. Can't wait to watch the spectacular blow-up in 4 minutes.",
                "🔥 ROAST: Way over FTP! Either you're a pro or you sandbagged your last ramp test."
            )
            watts < (ftp * 0.72f).toInt() -> listOf(
                "🔥 ROAST: ${watts}W? Is this a 20 km Time Trial or a scenic bakery run?",
                "🔥 ROAST: At ${watts}W, your smart trainer is wondering if it should switch to screensaver mode.",
                "🔥 ROAST: Lovely recovery spin! Shame it's supposed to be a time trial."
            )
            ghostDeltaMeters < -35f -> listOf(
                "🔥 ROAST: Your FTP Ghost is ${(-ghostDeltaMeters).roundToInt()}m ahead and ordering an espresso without you.",
                "🔥 ROAST: Getting dropped by a glowing cyan math equation of your own legs. Rough.",
                "🔥 ROAST: The ghost is now in a different postcode. Wave goodbye!"
            )
            ghostDeltaMeters > 35f -> listOf(
                "🔥 ROAST: ${ghostDeltaMeters.roundToInt()}m ahead of your ghost! Admit it — you sandbagged your FTP.",
                "🔥 ROAST: Dropping your past self! Your FTP is about to get a rude upgrade.",
                "🔥 ROAST: Look at you, bullying an imaginary hologram. Keep those watts coming!"
            )
            else -> listOf(
                "🔥 ROAST: Steady ${watts}W. Boringly efficient — the accountants of cycling salute you.",
                "🔥 ROAST: Holding threshold! Your legs have officially filed a noise complaint.",
                "🔥 ROAST: ${watts}W at ${player.cadenceRpm} RPM. Sweat level: indoor monsoon.",
                "🔥 ROAST: Lap ${snapshot.currentLap}/${snapshot.totalLaps} — only ${(remainingMeters / 1000f).let { "%.1f".format(it) }} km of voluntary suffering to go!"
            )
        }

        return pool[roastIndex.mod(pool.size)]
    }
}
