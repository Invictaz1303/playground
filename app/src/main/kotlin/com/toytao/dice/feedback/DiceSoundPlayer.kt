package com.toytao.dice.feedback

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/**
 * Plays the synthesized dice clatter through a static [AudioTrack]. The track is created on
 * first use and must be freed with [release].
 */
class DiceSoundPlayer {
    private val lock = Any()
    private var track: AudioTrack? = null
    private var released = false

    fun play() {
        synchronized(lock) {
            if (released) return
            try {
                val current = track ?: createTrack().also { track = it } ?: return
                if (current.playState == AudioTrack.PLAYSTATE_PLAYING) current.stop()
                current.reloadStaticData()
                current.play()
            } catch (e: IllegalStateException) {
                discardTrack()
            } catch (e: IllegalArgumentException) {
                discardTrack()
            } catch (e: UnsupportedOperationException) {
                discardTrack()
            }
        }
    }

    fun release() {
        synchronized(lock) {
            released = true
            discardTrack()
        }
    }

    private fun discardTrack() {
        try {
            track?.release()
        } catch (e: IllegalStateException) {
            // Already gone.
        }
        track = null
    }

    private fun createTrack(): AudioTrack? {
        val samples = DiceSoundSynth.clatter()
        val created = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(DiceSoundSynth.SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * BYTES_PER_SAMPLE)
            .build()
        val written = created.write(samples, 0, samples.size)
        if (written <= 0 || created.state != AudioTrack.STATE_INITIALIZED) {
            created.release()
            return null
        }
        return created
    }

    private companion object {
        const val BYTES_PER_SAMPLE = 2
    }
}
