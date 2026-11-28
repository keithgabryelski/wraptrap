package com.gabryelski.wraptrap

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.gabryelski.wraptrap.engine.SfxEvent
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Tiny synthesizer: every effect is generated once at start-up as a few hundred milliseconds of 16-bit PCM,
 * so the app ships no audio files. Each effect owns a static [AudioTrack] that is rewound and replayed on demand.
 */
class SoundFx {
    private enum class Wave { SINE, SQUARE, SAW, NOISE }
    private class Note(val f0: Double, val f1: Double, val ms: Int, val wave: Wave = Wave.SQUARE, val vol: Double = 0.5)

    private val tracks = HashMap<SfxEvent, AudioTrack>()

    init {
        fun arp(wave: Wave, ms: Int, vararg f: Double) = f.map { Note(it, it, ms, wave) }
        val defs: Map<SfxEvent, List<Note>> = mapOf(
            SfxEvent.GOOD to listOf(Note(660.0, 660.0, 70, Wave.SQUARE, 0.35), Note(990.0, 990.0, 110, Wave.SQUARE, 0.35)),
            SfxEvent.BAD to listOf(Note(330.0, 150.0, 240, Wave.SAW, 0.4)),
            SfxEvent.PORTAL to listOf(Note(350.0, 1300.0, 200, Wave.SINE, 0.5)),
            SfxEvent.HAZARD to listOf(Note(0.0, 0.0, 120, Wave.NOISE, 0.5), Note(160.0, 60.0, 160, Wave.SINE, 0.7)),
            SfxEvent.BLAST to listOf(Note(0.0, 0.0, 420, Wave.NOISE, 0.7), Note(110.0, 40.0, 420, Wave.SINE, 0.7)),
            SfxEvent.CRASH to listOf(Note(0.0, 0.0, 280, Wave.NOISE, 0.6), Note(240.0, 50.0, 300, Wave.SINE, 0.7)),
            SfxEvent.WIN to arp(Wave.SQUARE, 120, 523.0, 659.0, 784.0, 1047.0) + Note(1047.0, 1047.0, 380, Wave.SQUARE, 0.35),
            SfxEvent.LOSE to arp(Wave.SAW, 170, 392.0, 330.0, 262.0) + Note(196.0, 150.0, 420, Wave.SAW, 0.4),
            SfxEvent.DRAW to arp(Wave.SINE, 200, 392.0, 392.0) + Note(330.0, 330.0, 320, Wave.SINE, 0.5),
            SfxEvent.PAUSE to listOf(Note(520.0, 400.0, 70, Wave.SQUARE, 0.25)),
            SfxEvent.START to listOf(Note(440.0, 440.0, 80, Wave.SQUARE, 0.3), Note(880.0, 880.0, 160, Wave.SQUARE, 0.3)),
        )
        for ((event, notes) in defs) runCatching {
            val pcm = render(notes)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            tracks[event] = track
        }
    }

    private fun render(notes: List<Note>): ShortArray {
        val out = ArrayList<Short>()
        val rnd = Random(1)
        var phase = 0.0
        for (n in notes) {
            val count = RATE * n.ms / 1000
            for (i in 0 until count) {
                val t = i.toDouble() / count
                val f = n.f0 + (n.f1 - n.f0) * t
                phase += 2 * PI * f / RATE
                val raw = when (n.wave) {
                    Wave.SINE -> sin(phase)
                    Wave.SQUARE -> if (sin(phase) >= 0) 1.0 else -1.0
                    Wave.SAW -> ((phase / (2 * PI)) % 1.0) * 2 - 1
                    Wave.NOISE -> rnd.nextDouble() * 2 - 1
                }
                val attack = minOf(1.0, i / (RATE * 0.004))
                val env = attack * (1 - t) * (1 - t * 0.3)
                out.add((raw * env * n.vol * Short.MAX_VALUE).toInt().toShort())
            }
        }
        return out.toShortArray()
    }

    fun play(event: SfxEvent) {
        val t = tracks[event] ?: return
        runCatching {
            t.stop()
            t.reloadStaticData()
            t.play()
        }
    }

    fun release() {
        tracks.values.forEach { runCatching { it.release() } }
        tracks.clear()
    }

    private companion object {
        const val RATE = 22050
    }
}
