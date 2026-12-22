package com.padnotes.app.paint

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** Plays soft bell notes that always sound well together, as they come from a five-tone scale. */
class Music {
    private val notes = arrayOfNulls<AudioTrack>(NOTES)

    /** [height] from 0 for the lowest to 1 for the highest note. */
    fun play(height: Float) = playNote((height * NOTES).toInt().coerceIn(0, NOTES - 1))

    /** A short run upwards. [step] counts from 0; call it again after a moment for the next note. */
    fun fanfare(step: Int) = playNote(FANFARE[step])

    private fun playNote(index: Int) {
        try {
            val track = notes[index] ?: create(index).also { notes[index] = it }
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
            track.reloadStaticData()
            track.play()
        } catch (e: IllegalStateException) {
            Log.w("Music", "No sound", e) // Painting goes on without it.
        } catch (e: UnsupportedOperationException) {
            Log.w("Music", "No sound", e)
        }
    }

    private fun create(index: Int): AudioTrack {
        val sound = tone(index)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(sound.size * 2)
            .build()
            .also { it.write(sound, 0, sound.size) }
    }

    fun release() {
        for (i in notes.indices) {
            notes[i]?.release()
            notes[i] = null
        }
    }

    companion object {
        const val NOTES = 15
        val FANFARE = listOf(5, 7, 8, 10, 12, 14)
        private const val RATE = 22_050
        private val SCALE = listOf(0, 2, 4, 7, 9)

        /** One second of a bell that fades out. */
        fun tone(index: Int): ShortArray {
            val semitones = index / SCALE.size * 12 + SCALE[index % SCALE.size]
            val frequency = 261.63 * 2.0.pow(semitones / 12.0)
            return ShortArray(RATE) { i ->
                val t = i.toDouble() / RATE
                val wave = sin(2 * PI * frequency * t) * exp(-5 * t) + 0.35 * sin(4 * PI * frequency * t) * exp(-9 * t)
                val attack = minOf(1.0, t / 0.005)
                (wave * attack * 0.45 * Short.MAX_VALUE).toInt().coerceIn(-32_768, 32_767).toShort()
            }
        }
    }
}
