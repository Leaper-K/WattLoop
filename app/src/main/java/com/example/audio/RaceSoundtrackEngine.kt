package com.example.audio

import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural In-Game Soundtrack & Crowd Sound Engine for WattLoop.
 *
 * Recreates the iconic 1983 Kraftwerk "Tour de France" electronic aesthetic:
 * - Sequenced 16th-note analog electro bassline (D minor progression).
 * - Retro electro 808-style drum rhythm (kick, snare/clap, 16th hi-hats).
 * - The signature climbing synthesizer lead melody from Tour de France.
 * - Rhythmic cyclist breathing and derailleur freehub mechanical clicks.
 * - Dynamic roadside Tour de France crowd cheering and alpine cowbells that swell during sprints & summits.
 *
 * Runs efficiently via Android AudioTrack with pre-rendered synth waveforms to ensure zero CPU overhead.
 */
class RaceSoundtrackEngine(
    private val scope: CoroutineScope
) {
    companion object {
        const val SAMPLE_RATE = 22_050
        private const val BPM = 126
        // Samples per 16th note at 126 BPM
        private const val SAMPLES_PER_STEP = (SAMPLE_RATE * 60) / (BPM * 4) // 2625 samples (~0.119s)
        private const val TOTAL_STEPS = 64 // 4 bars of 16 steps (or 8 bars of 8 steps)
        private const val LOOP_SAMPLE_COUNT = TOTAL_STEPS * SAMPLES_PER_STEP // 168,000 samples (~7.62s)
        private const val CHUNK_SIZE = 2048
    }

    private val _isAudioEnabled = MutableStateFlow(true)
    val isAudioEnabled: StateFlow<Boolean> = _isAudioEnabled.asStateFlow()

    @Volatile
    private var crowdIntensity: Float = 0.35f // 0.0f = calm, 1.0f = full roadside frenzy

    @Volatile
    private var cowbellTriggerCount: Int = 0

    @Volatile
    private var isRunning: Boolean = false

    private val audioLock = Any()
    private var audioTrack: AudioTrack? = null
    private var playJob: Job? = null

    // Pre-rendered Kraftwerk music loop (336 KB of PCM audio in RAM)
    private val musicLoopBuffer: ShortArray by lazy {
        generateKraftwerkLoop()
    }

    fun toggleAudio() {
        _isAudioEnabled.value = !_isAudioEnabled.value
    }

    fun setAudioEnabled(enabled: Boolean) {
        _isAudioEnabled.value = enabled
    }

    fun setCrowdIntensity(intensity: Float) {
        crowdIntensity = intensity.coerceIn(0f, 1f)
    }

    fun triggerCowbell() {
        cowbellTriggerCount = 4
    }

    fun start() {
        synchronized(audioLock) {
            if (isRunning && playJob?.isActive == true) return
            stopInternal()

            try {
                val minBufSize = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(CHUNK_SIZE * 4)

                val track = AudioTrack(
                    AudioManager.STREAM_MUSIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBufSize,
                    AudioTrack.MODE_STREAM
                )

                if (track.state == AudioTrack.STATE_INITIALIZED) {
                    track.play()
                    audioTrack = track
                    isRunning = true
                    startAudioStreamLoop()
                } else {
                    try { track.release() } catch (_: Exception) {}
                }
            } catch (_: Exception) {
                stopInternal()
            }
        }
    }

    fun pause() {
        synchronized(audioLock) {
            try {
                val track = audioTrack
                if (track != null && track.state == AudioTrack.STATE_INITIALIZED && track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                }
            } catch (_: Exception) {}
        }
    }

    fun resume() {
        synchronized(audioLock) {
            try {
                val track = audioTrack
                if (track != null && track.state == AudioTrack.STATE_INITIALIZED && track.playState == AudioTrack.PLAYSTATE_PAUSED) {
                    track.play()
                }
            } catch (_: Exception) {}
        }
    }

    fun stop() {
        synchronized(audioLock) {
            stopInternal()
        }
    }

    private fun stopInternal() {
        isRunning = false
        playJob?.cancel()
        playJob = null
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
        } catch (_: Exception) {}
        try {
            audioTrack?.release()
        } catch (_: Exception) {}
        audioTrack = null
    }

    private fun startAudioStreamLoop() {
        playJob = scope.launch(Dispatchers.IO) {
            val chunk = ShortArray(CHUNK_SIZE)
            var loopIdx = 0
            val loopLen = musicLoopBuffer.size

            // Crowd noise filter states (pink/brown noise generator)
            var crowdFilter1 = 0f
            var crowdFilter2 = 0f
            var lfoPhase = 0f
            var cowbellSamplePos = 99999
            var cowbellFreq = 587f

            val random = Random(42)

            while (isActive && isRunning) {
                val enabled = _isAudioEnabled.value
                val intensity = crowdIntensity

                for (i in 0 until CHUNK_SIZE) {
                    if (!enabled) {
                        chunk[i] = 0
                        continue
                    }

                    // 1. Music component from pre-rendered Kraftwerk loop
                    val musicSample = musicLoopBuffer[loopIdx].toFloat()
                    loopIdx = (loopIdx + 1) % loopLen

                    // 2. Crowd Cheering Synthesis (roadside cycling fans)
                    lfoPhase += 0.00015f
                    if (lfoPhase > 2f * PI) lfoPhase -= (2f * PI).toFloat()
                    val crowdSwell = (0.75f + 0.25f * sin(lfoPhase * 3f)) * intensity

                    // Filtered noise for spectator applause/shouting
                    val whiteNoise = (random.nextFloat() * 2f - 1f)
                    crowdFilter1 = crowdFilter1 * 0.92f + whiteNoise * 0.08f
                    crowdFilter2 = crowdFilter2 * 0.94f + crowdFilter1 * 0.06f
                    val crowdSample = crowdFilter2 * crowdSwell * 6500f

                    // 3. Alpine Cowbells
                    if (cowbellTriggerCount > 0 && cowbellSamplePos > 4000) {
                        cowbellTriggerCount--
                        cowbellSamplePos = 0
                        cowbellFreq = if (random.nextBoolean()) 587f else 880f // D5 or A5
                    } else if (random.nextFloat() < (0.0003f + intensity * 0.0008f) && cowbellSamplePos > 5000) {
                        cowbellSamplePos = 0
                        cowbellFreq = if (random.nextBoolean()) 587f else 880f
                    }

                    var cowbellSample = 0f
                    if (cowbellSamplePos < 4500) {
                        val t = cowbellSamplePos.toFloat() / SAMPLE_RATE.toFloat()
                        val decay = exp(-26f * t)
                        val tone1 = sin(2f * PI.toFloat() * cowbellFreq * t)
                        val tone2 = sin(2f * PI.toFloat() * (cowbellFreq * 1.48f) * t) * 0.6f
                        cowbellSample = (tone1 + tone2) * decay * (3800f + intensity * 4200f)
                        cowbellSamplePos++
                    }

                    // Combined output with soft-clipping
                    val mixed = (musicSample * 0.82f + crowdSample * 0.40f + cowbellSample * 0.55f)
                    chunk[i] = mixed.coerceIn(-32767f, 32767f).toInt().toShort()
                }

                // Write chunk safely within synchronized lock
                synchronized(audioLock) {
                    if (!isActive || !isRunning) return@launch
                    val track = audioTrack ?: return@launch
                    try {
                        if (track.state == AudioTrack.STATE_INITIALIZED) {
                            track.write(chunk, 0, CHUNK_SIZE)
                        }
                    } catch (_: Exception) {
                        return@launch
                    }
                }
            }
        }
    }

    /**
     * Synthesizes the 4-bar Kraftwerk Tour de France electro sequence into PCM:
     * - Sequenced 16th-note analog bassline in D minor.
     * - Tight 808-style electro beat (punchy kick on 1, 2, 3, 4; crisp snare/clap on 2 & 4; 16th-note hi-hats).
     * - Iconic climbing Tour de France synth melody (A4, F4, G4, A4, Bb4, D5...).
     * - Synchronized rhythmic cyclist breath and derailleur ratchet clicks.
     */
    private fun generateKraftwerkLoop(): ShortArray {
        val buffer = ShortArray(LOOP_SAMPLE_COUNT)
        val random = Random(1983)

        // D minor frequencies
        val D2 = 73.42f
        val F2 = 87.31f
        val G2 = 98.00f
        val A2 = 110.00f
        val Bb1 = 58.27f
        val C2 = 65.41f
        val C3 = 130.81f
        val E2 = 82.41f

        // 64-step Bassline Sequence (16 steps per bar * 4 bars)
        val bassPitches = FloatArray(TOTAL_STEPS) { step ->
            val bar = step / 16
            val s = step % 16
            when (bar) {
                0 -> when (s) {
                    0, 1, 2, 3 -> D2
                    4 -> F2
                    5 -> D2
                    6 -> G2
                    7 -> F2
                    8, 9 -> D2
                    10 -> C2
                    11 -> D2
                    12 -> F2
                    13 -> G2
                    14 -> A2
                    else -> F2
                }
                1 -> when (s) {
                    0, 1, 2, 3 -> D2
                    4 -> F2
                    5 -> D2
                    6 -> G2
                    7 -> F2
                    8, 9 -> D2
                    10 -> C2
                    11 -> D2
                    12 -> F2
                    13 -> G2
                    14 -> F2
                    else -> E2
                }
                2 -> when (s) {
                    0, 1, 2, 3 -> Bb1
                    4 -> D2
                    5 -> Bb1
                    6 -> F2
                    7 -> D2
                    8, 9, 10, 11 -> C2
                    12 -> E2
                    13 -> C2
                    14 -> G2
                    else -> E2
                }
                else -> when (s) {
                    0, 1, 2, 3 -> D2
                    4 -> F2
                    5 -> D2
                    6 -> G2
                    7 -> F2
                    8, 9 -> D2
                    10 -> C3
                    11 -> D2
                    12 -> F2
                    13 -> E2
                    14 -> C2
                    else -> D2
                }
            }
        }

        // Tour de France Synthesizer Lead Motif (step -> (frequency, durationSteps))
        val D4 = 293.66f
        val E4 = 329.63f
        val F4 = 349.23f
        val G4 = 392.00f
        val A4 = 440.00f
        val Bb4 = 466.16f
        val C5 = 523.25f
        val D5 = 587.33f

        // Map step to melody note: pair of (freq, lengthInSteps)
        val melodyNotes = mutableMapOf<Int, Pair<Float, Int>>(
            // Bar 1
            0 to Pair(A4, 4),
            4 to Pair(F4, 2),
            6 to Pair(G4, 2),
            8 to Pair(A4, 4),
            12 to Pair(Bb4, 2),
            14 to Pair(A4, 2),
            // Bar 2
            16 to Pair(G4, 4),
            20 to Pair(F4, 2),
            22 to Pair(E4, 2),
            24 to Pair(D4, 4),
            28 to Pair(F4, 2),
            30 to Pair(E4, 2),
            // Bar 3
            32 to Pair(D4, 2),
            34 to Pair(F4, 2),
            36 to Pair(A4, 2),
            38 to Pair(D5, 4),
            42 to Pair(C5, 2),
            44 to Pair(Bb4, 2),
            46 to Pair(A4, 2),
            // Bar 4
            48 to Pair(G4, 4),
            52 to Pair(A4, 2),
            54 to Pair(Bb4, 2),
            56 to Pair(A4, 4),
            60 to Pair(E4, 2),
            62 to Pair(D4, 2)
        )

        var bassPhase = 0f
        var leadPhase1 = 0f
        var leadPhase2 = 0f
        var kickPhase = 0f

        var currentLeadFreq = 0f
        var currentLeadRemainingSamples = 0
        var currentLeadTotalSamples = 1

        for (sampleIdx in 0 until LOOP_SAMPLE_COUNT) {
            val step = (sampleIdx / SAMPLES_PER_STEP).coerceIn(0, TOTAL_STEPS - 1)
            val stepSampleIdx = sampleIdx % SAMPLES_PER_STEP
            val tStep = stepSampleIdx.toFloat() / SAMPLE_RATE.toFloat()

            // 1. Sequenced Kraftwerk Bass Synth
            val bassFreq = bassPitches[step]
            val bassStepPhaseInc = (2f * PI.toFloat() * bassFreq) / SAMPLE_RATE.toFloat()
            bassPhase += bassStepPhaseInc
            if (bassPhase > 2f * PI) bassPhase -= (2f * PI).toFloat()

            // Punchy analog sawtooth + square wave with exponential envelope
            val saw = 2f * (bassPhase / (2f * PI.toFloat()) - 0.5f)
            val sq = if (bassPhase < PI) 1f else -1f
            val rawBass = 0.65f * saw + 0.35f * sq
            val bassEnv = exp(-19f * tStep)
            val bassOut = rawBass * bassEnv * 8200f

            // 2. Electro Drum Rhythm
            var drumOut = 0f
            val beatStep = step % 4
            val barStep = step % 16

            // 808 Kick on every quarter note (step 0, 4, 8, 12)
            if (beatStep == 0) {
                if (stepSampleIdx == 0) kickPhase = 0f
                val kickT = tStep
                val kickFreq = 42f + 85f * exp(-32f * kickT)
                kickPhase += (2f * PI.toFloat() * kickFreq) / SAMPLE_RATE.toFloat()
                val kickAmp = exp(-17f * kickT)
                drumOut += sin(kickPhase) * kickAmp * 10500f
            }

            // Electro Snare / Handclap on beats 2 and 4 (step 4 and 12)
            if (barStep == 4 || barStep == 12) {
                val snareT = tStep
                val snareNoise = (random.nextFloat() * 2f - 1f) * 0.7f
                val snareTone = sin(2f * PI.toFloat() * 195f * snareT) * 0.3f
                val snareAmp = exp(-23f * snareT)
                drumOut += (snareNoise + snareTone) * snareAmp * 7800f
            }

            // 16th-note Electro Hi-Hat
            val hhNoise = (random.nextFloat() - random.nextFloat())
            val hhAmp = exp(-95f * tStep) * (if (step % 2 == 1) 1.2f else 0.8f)
            drumOut += hhNoise * hhAmp * 3200f

            // 3. Tour de France Synthesizer Lead Melody
            if (melodyNotes.containsKey(step) && stepSampleIdx == 0) {
                val (freq, durSteps) = melodyNotes[step]!!
                currentLeadFreq = freq
                currentLeadRemainingSamples = durSteps * SAMPLES_PER_STEP
                currentLeadTotalSamples = currentLeadRemainingSamples
            }

            var leadOut = 0f
            if (currentLeadRemainingSamples > 0 && currentLeadFreq > 0f) {
                val leadT = (currentLeadTotalSamples - currentLeadRemainingSamples).toFloat() / SAMPLE_RATE.toFloat()
                val vibrato = 1f + 0.004f * sin(2f * PI.toFloat() * 5.5f * leadT)
                val freq1 = currentLeadFreq * vibrato
                val freq2 = currentLeadFreq * 1.003f * vibrato

                leadPhase1 += (2f * PI.toFloat() * freq1) / SAMPLE_RATE.toFloat()
                leadPhase2 += (2f * PI.toFloat() * freq2) / SAMPLE_RATE.toFloat()
                if (leadPhase1 > 2f * PI) leadPhase1 -= (2f * PI).toFloat()
                if (leadPhase2 > 2f * PI) leadPhase2 -= (2f * PI).toFloat()

                val attack = (leadT / 0.018f).coerceAtMost(1f)
                val release = (currentLeadRemainingSamples.toFloat() / (0.04f * SAMPLE_RATE.toFloat())).coerceIn(0f, 1f)
                val leadAmp = attack * release

                val s1 = sin(leadPhase1)
                val s2 = sin(leadPhase2) * 0.5f
                leadOut = (s1 + s2) * leadAmp * 6200f
                currentLeadRemainingSamples--
            }

            // 4. Mechanical Cyclist Freehub Clicks & Rhythmic Breathing
            var bikeFxOut = 0f
            // Freehub / Derailleur clicks on offbeats (step % 4 == 2)
            if (beatStep == 2 && stepSampleIdx < 280) {
                val clickT = stepSampleIdx.toFloat() / SAMPLE_RATE.toFloat()
                bikeFxOut += sin(2f * PI.toFloat() * 3800f * clickT) * exp(-140f * clickT) * 3100f
            }

            // Cyclist breathing (inhale / exhale cycle across 8 steps)
            val breathCycleStep = step % 8
            val breathNoise = (random.nextFloat() * 2f - 1f)
            val breathAmp = if (breathCycleStep < 4) {
                sin(PI.toFloat() * (stepSampleIdx + breathCycleStep * SAMPLES_PER_STEP).toFloat() / (4f * SAMPLES_PER_STEP.toFloat()))
            } else {
                sin(PI.toFloat() * (stepSampleIdx + (breathCycleStep - 4) * SAMPLES_PER_STEP).toFloat() / (4f * SAMPLES_PER_STEP.toFloat())) * 0.8f
            }
            bikeFxOut += breathNoise * breathAmp * 1200f

            // Sum channels
            val totalMix = (bassOut + drumOut + leadOut + bikeFxOut)
            buffer[sampleIdx] = totalMix.coerceIn(-32767f, 32767f).toInt().toShort()
        }

        return buffer
    }
}
