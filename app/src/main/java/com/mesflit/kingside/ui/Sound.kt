package com.mesflit.kingside.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Tiny synthesized sound set – no audio assets needed. */
object Sound {
    enum class Kind { MOVE, CAPTURE, CHECK, CASTLE, END, LOW_TIME }

    private const val RATE = 22050
    private val cache = HashMap<Kind, ShortArray>()

    private fun synth(kind: Kind): ShortArray {
        val rnd = Random(42)
        fun tok(freq: Double, durMs: Int, noise: Double, decay: Double, vol: Double = 0.6): DoubleArray {
            val n = RATE * durMs / 1000
            return DoubleArray(n) { i ->
                val t = i.toDouble() / RATE
                val env = exp(-t * decay)
                (sin(2 * PI * freq * t) * (1 - noise) + (rnd.nextDouble() * 2 - 1) * noise) * env * vol
            }
        }
        fun concat(vararg parts: DoubleArray, gapMs: Int = 0): DoubleArray {
            val gap = DoubleArray(RATE * gapMs / 1000)
            return parts.flatMapIndexed { i, p -> if (i == 0) p.toList() else gap.toList() + p.toList() }.toDoubleArray()
        }
        val d = when (kind) {
            Kind.MOVE -> tok(420.0, 70, 0.45, 70.0)
            Kind.CAPTURE -> concat(tok(300.0, 50, 0.7, 60.0, 0.8), tok(520.0, 60, 0.4, 80.0), gapMs = 15)
            Kind.CASTLE -> concat(tok(420.0, 55, 0.45, 70.0), tok(440.0, 60, 0.45, 70.0), gapMs = 60)
            Kind.CHECK -> concat(tok(660.0, 90, 0.15, 30.0, 0.5), tok(880.0, 120, 0.1, 25.0, 0.5), gapMs = 10)
            Kind.END -> concat(tok(523.0, 140, 0.05, 12.0, 0.4), tok(659.0, 140, 0.05, 12.0, 0.4), tok(784.0, 260, 0.05, 8.0, 0.4), gapMs = 20)
            Kind.LOW_TIME -> tok(1000.0, 80, 0.0, 30.0, 0.35)
        }
        return ShortArray(d.size) { (d[it].coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort() }
    }

    fun play(kind: Kind) {
        Thread {
            try {
                val pcm = synchronized(cache) { cache.getOrPut(kind) { synth(kind) } }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(pcm.size * 1000L / RATE + 50)
                track.release()
            } catch (_: Exception) {}
        }.start()
    }
}
