package com.example.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketException
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Real-time In-Game Voice Chat engine for WattLoop.
 *
 * Features:
 * - 16kHz 16-bit mono voice recording with G.711 Mu-law log compression (16 kbps bandwidth).
 * - Automatic Voice Activity Detection (VAD) to filter out heavy trainer pedaling breath.
 * - Push-to-Talk (PTT) and Mute/Unmute toggles.
 * - Low-latency UDP mesh audio broadcast between joined room peers.
 * - Optional local mic-monitoring loopback for pre-race audio testing.
 */
class VoiceChatManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    companion object {
        const val SAMPLE_RATE = 16_000
        const val FRAME_SIZE_SAMPLES = 320 // 20 ms @ 16 kHz
        const val VOICE_PORT = 48_842
        private const val MAGIC_HEADER: Byte = 0x57 // 'W'
        private const val VAD_THRESHOLD_RMS = 1100f
        private const val SILENCE_TIMEOUT_MS = 380L
    }

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _micVolumeRms = MutableStateFlow(0f)
    val micVolumeRms: StateFlow<Float> = _micVolumeRms.asStateFlow()

    private val _isVoiceActive = MutableStateFlow(false)
    val isVoiceActive: StateFlow<Boolean> = _isVoiceActive.asStateFlow()

    private val _peerSpeaking = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val peerSpeaking: StateFlow<Map<String, Boolean>> = _peerSpeaking.asStateFlow()

    private val _loopbackEnabled = MutableStateFlow(false)
    val loopbackEnabled: StateFlow<Boolean> = _loopbackEnabled.asStateFlow()

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var udpSocket: DatagramSocket? = null

    private var recordJob: Job? = null
    private var receiveJob: Job? = null
    private var currentPeerAddresses: List<InetSocketAddress> = emptyList()

    fun hasRecordPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    fun toggleMute() {
        _isMuted.update { !it }
        if (_isMuted.value) {
            _isSpeaking.value = false
        }
    }

    fun setMuted(muted: Boolean) {
        _isMuted.value = muted
        if (muted) {
            _isSpeaking.value = false
        }
    }

    fun toggleLoopback() {
        _loopbackEnabled.update { !it }
    }

    fun updatePeerEndpoints(endpoints: List<String>) {
        val resolved = mutableListOf<InetSocketAddress>()
        for (ep in endpoints) {
            try {
                val parts = ep.split(":")
                if (parts.size == 2) {
                    val host = parts[0]
                    val port = parts[1].toIntOrNull() ?: VOICE_PORT
                    resolved.add(InetSocketAddress(host, port))
                }
            } catch (_: Exception) {}
        }
        currentPeerAddresses = resolved
    }

    @SuppressLint("MissingPermission")
    fun startVoiceChat() {
        if (_isVoiceActive.value) return
        if (!hasRecordPermission()) return

        stopVoiceChat()

        try {
            val minRecordBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAME_SIZE_SAMPLES * 4)

            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minRecordBuf
            )

            val minTrackBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAME_SIZE_SAMPLES * 4)

            audioTrack = AudioTrack(
                AudioManager.STREAM_VOICE_CALL,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minTrackBuf,
                AudioTrack.MODE_STREAM
            )

            try {
                udpSocket = DatagramSocket(VOICE_PORT).apply {
                    broadcast = true
                    soTimeout = 200
                }
            } catch (_: SocketException) {
                // Port might be in use or unavailable; fallback to ephemeral port
                udpSocket = DatagramSocket().apply {
                    broadcast = true
                    soTimeout = 200
                }
            }

            audioTrack?.play()
            audioRecord?.startRecording()
            _isVoiceActive.value = true

            startRecordLoop()
            startReceiveLoop()
        } catch (_: Exception) {
            stopVoiceChat()
        }
    }

    fun stopVoiceChat() {
        recordJob?.cancel()
        receiveJob?.cancel()
        recordJob = null
        receiveJob = null

        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null

        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {}
        audioTrack = null

        try {
            udpSocket?.close()
        } catch (_: Exception) {}
        udpSocket = null

        _isVoiceActive.value = false
        _isSpeaking.value = false
        _micVolumeRms.value = 0f
    }

    private fun startRecordLoop() {
        recordJob = scope.launch(Dispatchers.IO) {
            val record = audioRecord ?: return@launch
            val pcmBuf = ShortArray(FRAME_SIZE_SAMPLES)
            val compressedBuf = ByteArray(FRAME_SIZE_SAMPLES + 4) // 4 byte header + 320 bytes Mu-Law
            compressedBuf[0] = MAGIC_HEADER
            compressedBuf[1] = 0x01 // Version 1

            var lastVoiceTimestamp = 0L

            while (isActive && _isVoiceActive.value) {
                val read = record.read(pcmBuf, 0, FRAME_SIZE_SAMPLES)
                if (read <= 0) continue

                // Compute RMS volume for VAD
                var sumSq = 0.0
                for (i in 0 until read) {
                    val s = pcmBuf[i].toDouble()
                    sumSq += s * s
                }
                val rms = sqrt(sumSq / read).toFloat()
                _micVolumeRms.value = (rms / 8000f).coerceIn(0f, 1f)

                val now = System.currentTimeMillis()
                val speakingNow = !_isMuted.value && rms > VAD_THRESHOLD_RMS
                if (speakingNow) {
                    lastVoiceTimestamp = now
                    _isSpeaking.value = true
                } else if (now - lastVoiceTimestamp > SILENCE_TIMEOUT_MS) {
                    _isSpeaking.value = false
                }

                if (_isSpeaking.value) {
                    // Encode to G.711 Mu-law
                    for (i in 0 until read) {
                        compressedBuf[4 + i] = linearToMuLaw(pcmBuf[i])
                    }

                    // Optional local loopback test
                    if (_loopbackEnabled.value) {
                        audioTrack?.write(pcmBuf, 0, read)
                    }

                    // Broadcast to connected peers
                    val socket = udpSocket
                    if (socket != null && currentPeerAddresses.isNotEmpty()) {
                        for (addr in currentPeerAddresses) {
                            try {
                                val packet = DatagramPacket(
                                    compressedBuf,
                                    compressedBuf.size,
                                    addr.address,
                                    addr.port
                                )
                                socket.send(packet)
                            } catch (_: Exception) {}
                        }
                    }
                }
            }
        }
    }

    private fun startReceiveLoop() {
        receiveJob = scope.launch(Dispatchers.IO) {
            val socket = udpSocket ?: return@launch
            val receiveBytes = ByteArray(FRAME_SIZE_SAMPLES + 64)
            val packet = DatagramPacket(receiveBytes, receiveBytes.size)
            val pcmOut = ShortArray(FRAME_SIZE_SAMPLES)

            while (isActive && _isVoiceActive.value) {
                try {
                    socket.receive(packet)
                    if (packet.length >= FRAME_SIZE_SAMPLES + 4 && packet.data[0] == MAGIC_HEADER) {
                        val samplesCount = minOf(packet.length - 4, FRAME_SIZE_SAMPLES)
                        for (i in 0 until samplesCount) {
                            pcmOut[i] = muLawToLinear(packet.data[4 + i])
                        }
                        audioTrack?.write(pcmOut, 0, samplesCount)
                    }
                } catch (_: Exception) {
                    // Timeout or socket closed is normal during polling
                }
            }
        }
    }

    /**
     * Standard ITU-T G.711 Mu-Law 16-bit to 8-bit log encoding.
     */
    fun linearToMuLaw(pcmVal: Short): Byte {
        val clip = 32635
        val bias = 0x84
        var pcm = pcmVal.toInt()
        val mask = if (pcm < 0) {
            pcm = -pcm
            0x7F
        } else {
            0xFF
        }
        if (pcm > clip) pcm = clip
        pcm += bias

        var seg = 7
        var test = 0x4000
        while (seg > 0 && (pcm and test) == 0) {
            seg--
            test = test shr 1
        }
        val mantissa = (pcm shr (seg + 3)) and 0x0F
        val mu = (seg shl 4) or mantissa
        return ((mu xor mask) xor 0xFF).toByte()
    }

    /**
     * Standard ITU-T G.711 Mu-Law 8-bit to 16-bit log decoding.
     */
    fun muLawToLinear(muLawVal: Byte): Short {
        var mu = muLawVal.toInt() xor 0xFF
        val sign = mu and 0x80
        val seg = (mu shr 4) and 0x07
        val mantissa = mu and 0x0F
        var pcm = ((mantissa shl 3) or 0x84) shl seg
        pcm -= 0x84
        return (if (sign != 0) -pcm else pcm).toShort()
    }
}
