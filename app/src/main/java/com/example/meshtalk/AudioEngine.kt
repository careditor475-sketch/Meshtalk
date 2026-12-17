package com.example.meshtalk

import android.annotation.SuppressLint
import android.media.*

/**
 * 8 kHz mono voice, 20 ms frames, G.711 mu-law (~64 kbps, tiny and low-latency, no native libs).
 * Swap in Opus later (about 8 kbps) if you want more hops over weak Bluetooth links.
 */
class AudioEngine(private val onFrame: (ByteArray) -> Unit) {
    private val rate = 8000
    private val frameSamples = 160 // 20 ms
    @Volatile private var recording = false

    private val track = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).build())
        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setBufferSizeInBytes(AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT) * 4)
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build().also { it.play() }

    @SuppressLint("MissingPermission")
    fun startTalking() {
        if (recording) return
        recording = true
        Thread {
            val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val rec = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, frameSamples * 8))
            val pcm = ShortArray(frameSamples)
            rec.startRecording()
            while (recording) {
                var n = 0
                while (n < frameSamples && recording) {
                    val r = rec.read(pcm, n, frameSamples - n)
                    if (r <= 0) break
                    n += r
                }
                if (n == frameSamples) onFrame(ByteArray(frameSamples) { linearToMulaw(pcm[it]) })
            }
            rec.stop(); rec.release()
        }.start()
    }

    fun stopTalking() { recording = false }

    fun play(frame: ByteArray) {
        val pcm = ShortArray(frame.size) { mulawToLinear(frame[it]) }
        track.write(pcm, 0, pcm.size)
    }

    fun release() { recording = false; track.release() }

    // --- G.711 mu-law ---
    private fun linearToMulaw(sample: Short): Byte {
        val bias = 0x84; val clip = 32635
        var s = sample.toInt()
        val sign = if (s < 0) { s = -s; 0x80 } else 0
        if (s > clip) s = clip
        s += bias
        var exp = 7
        var mask = 0x4000
        while (exp > 0 && (s and mask) == 0) { exp--; mask = mask shr 1 }
        val mant = (s shr (exp + 3)) and 0x0F
        return (sign or (exp shl 4) or mant).inv().toByte()
    }

    private fun mulawToLinear(b: Byte): Short {
        val u = b.toInt().inv() and 0xFF
        val sign = u and 0x80
        val exp = (u shr 4) and 0x07
        val mant = u and 0x0F
        val s = (((mant shl 3) + 0x84) shl exp) - 0x84
        return (if (sign != 0) -s else s).toShort()
    }
}
