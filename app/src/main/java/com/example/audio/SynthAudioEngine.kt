package com.example.audio

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import com.example.model.AudioMixConfig
import com.example.model.MotionProject
import com.example.parser.TextSplitting
import com.example.model.StudioPresets
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import kotlin.random.Random

class SynthAudioEngine(private val context: Context) {

    private var voicePlayer: MediaPlayer? = null
    private var musicPlayer: MediaPlayer? = null
    private var activeSfxPlayer: MediaPlayer? = null

    fun ensureSynthMusicFile(style: String, project: MotionProject? = null): File {
        val resolved = resolveMusicStyle(style, project)
        val dir = File(context.cacheDir, "synth_audio").apply { mkdirs() }
        val file = File(dir, "music_${resolved}.wav")
        if (file.exists() && file.length() > 1000L) return file

        val sampleRate = 22050
        val durSec = 10f
        val samples = synthesizeMusicPcm(resolved, sampleRate, durSec)
        writeWavFile(samples, sampleRate, file)
        return file
    }

    fun ensureSfxFile(name: String): File {
        val clean = name.lowercase().replace(Regex("[^a-z0-9_-]"), "")
        val dir = File(context.cacheDir, "synth_audio").apply { mkdirs() }
        val file = File(dir, "sfx_${clean}.wav")
        if (file.exists() && file.length() > 200L) return file

        val sampleRate = 22050
        val samples = synthesizeSfxPcm(clean, sampleRate)
        writeWavFile(samples, sampleRate, file)
        return file
    }

    fun playSfx(name: String, volume: Float = 0.7f) {
        val file = ensureSfxFile(name)
        runCatching {
            activeSfxPlayer?.release()
            activeSfxPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setVolume(volume.coerceIn(0f, 1f), volume.coerceIn(0f, 1f))
                setOnCompletionListener { mp ->
                    mp.release()
                    if (activeSfxPlayer == mp) activeSfxPlayer = null
                }
                prepare()
                start()
            }
        }
    }

    fun startPlayback(
        voiceUri: String?,
        musicUri: String?,
        startTimeSec: Float,
        mix: AudioMixConfig
    ) {
        stopPlayback()
        if (!voiceUri.isNullOrBlank()) {
            runCatching {
                voicePlayer = MediaPlayer().apply {
                    setDataSourceUriOrPath(voiceUri)
                    prepare()
                    val ms = (startTimeSec * 1000f).roundToInt().coerceIn(0, duration.coerceAtLeast(1))
                    seekTo(ms)
                    val v = (mix.voiceVol / 100f).coerceIn(0f, 1f)
                    setVolume(v, v)
                    start()
                }
            }
        }
        if (!musicUri.isNullOrBlank()) {
            runCatching {
                musicPlayer = MediaPlayer().apply {
                    setDataSourceUriOrPath(musicUri)
                    isLooping = true
                    prepare()
                    val ms = ((startTimeSec * 1000f).roundToInt()) % duration.coerceAtLeast(1)
                    seekTo(ms)
                    val m = computeMusicGain(mix, !voiceUri.isNullOrBlank(), startTimeSec, 60f)
                    setVolume(m, m)
                    start()
                }
            }
        }
    }

    fun updateMix(mix: AudioMixConfig, isVoiceActive: Boolean, currentTimeSec: Float, totalDurationSec: Float) {
        val vv = (mix.voiceVol / 100f).coerceIn(0f, 1f)
        runCatching { voicePlayer?.setVolume(vv, vv) }
        val mv = computeMusicGain(mix, isVoiceActive && (voicePlayer?.isPlaying == true), currentTimeSec, totalDurationSec)
        runCatching { musicPlayer?.setVolume(mv, mv) }
    }

    fun seekTo(timeSec: Float) {
        val ms = (timeSec * 1000f).roundToInt().coerceAtLeast(0)
        runCatching {
            voicePlayer?.let {
                if (ms < it.duration) it.seekTo(ms)
            }
        }
        runCatching {
            musicPlayer?.let {
                val d = it.duration.coerceAtLeast(1)
                it.seekTo(ms % d)
            }
        }
    }

    fun pausePlayback() {
        runCatching { if (voicePlayer?.isPlaying == true) voicePlayer?.pause() }
        runCatching { if (musicPlayer?.isPlaying == true) musicPlayer?.pause() }
    }

    fun stopPlayback() {
        runCatching {
            voicePlayer?.stop()
            voicePlayer?.release()
        }
        voicePlayer = null
        runCatching {
            musicPlayer?.stop()
            musicPlayer?.release()
        }
        musicPlayer = null
    }

    fun release() {
        stopPlayback()
        runCatching {
            activeSfxPlayer?.stop()
            activeSfxPlayer?.release()
        }
        activeSfxPlayer = null
    }

    private fun MediaPlayer.setDataSourceUriOrPath(uriOrPath: String) {
        if (uriOrPath.startsWith("/")) {
            setDataSource(uriOrPath)
        } else {
            val u = Uri.parse(uriOrPath)
            if (u.scheme == "file" && u.path != null) {
                setDataSource(u.path!!)
            } else {
                setDataSource(context, u)
            }
        }
    }

    companion object {

        fun resolveMusicStyle(style: String, project: MotionProject?): String {
            if (style != "auto") return style
            val scenes = project?.scenes ?: return "lofi"
            val moodIdx = TextSplitting.topMood(scenes)
            return if (moodIdx in StudioPresets.MOOD_RULES.indices) {
                StudioPresets.MOOD_RULES[moodIdx].musicStyle
            } else "lofi"
        }

        fun computeMusicGain(
            mix: AudioMixConfig,
            voicePlaying: Boolean,
            tSec: Float,
            totalDurationSec: Float
        ): Float {
            var vol = (mix.musicVol / 100f).coerceIn(0f, 1f)
            if (mix.duck && voicePlaying) {
                vol *= (mix.level / 100f).coerceIn(0.05f, 1f)
            }
            if (mix.fade && totalDurationSec > 2f) {
                val fadeIn = (tSec / 1.5f).coerceIn(0f, 1f)
                val fadeOut = ((totalDurationSec - tSec) / 1.5f).coerceIn(0f, 1f)
                vol *= min(fadeIn, fadeOut)
            }
            return vol.coerceIn(0f, 1f)
        }

        fun buildWavHeader(pcmDataSizeBytes: Int, sampleRate: Int, channels: Int = 1, bitsPerSample: Int = 16): ByteArray {
            val byteRate = sampleRate * channels * bitsPerSample / 8
            val blockAlign = channels * bitsPerSample / 8
            val chunkSize = 36 + pcmDataSizeBytes
            val buf = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            buf.put("RIFF".toByteArray(Charsets.US_ASCII))
            buf.putInt(chunkSize)
            buf.put("WAVE".toByteArray(Charsets.US_ASCII))
            buf.put("fmt ".toByteArray(Charsets.US_ASCII))
            buf.putInt(16) // PCM subchunk size
            buf.putShort(1.toShort()) // AudioFormat = 1 (PCM)
            buf.putShort(channels.toShort())
            buf.putInt(sampleRate)
            buf.putInt(byteRate)
            buf.putShort(blockAlign.toShort())
            buf.putShort(bitsPerSample.toShort())
            buf.put("data".toByteArray(Charsets.US_ASCII))
            buf.putInt(pcmDataSizeBytes)
            return buf.array()
        }

        fun writeWavFile(samples: ShortArray, sampleRate: Int, outFile: File) {
            outFile.parentFile?.mkdirs()
            val header = buildWavHeader(samples.size * 2, sampleRate, 1, 16)
            val dataBytes = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) dataBytes.putShort(s)
            FileOutputStream(outFile).use { fos ->
                fos.write(header)
                fos.write(dataBytes.array())
            }
        }

        fun synthesizeMusicPcm(style: String, sampleRate: Int, durationSec: Float): ShortArray {
            val totalSamples = (sampleRate * durationSec).roundToInt().coerceAtLeast(sampleRate)
            val out = FloatArray(totalSamples)

            val bpm = when (style) {
                "pop" -> 118f
                "happy" -> 112f
                "tech" -> 124f
                "cine" -> 76f
                "calm" -> 72f
                else -> 84f // lofi
            }
            val beatSec = 60f / bpm
            val chords: List<FloatArray> = when (style) {
                "cine" -> listOf(
                    floatArrayOf(130.81f, 155.56f, 196.00f), // Cm
                    floatArrayOf(103.83f, 130.81f, 155.56f), // Ab
                    floatArrayOf(116.54f, 146.83f, 174.61f), // Bb
                    floatArrayOf(98.00f, 116.54f, 146.83f)   // Gm
                )
                "pop", "happy" -> listOf(
                    floatArrayOf(261.63f, 329.63f, 392.00f), // C
                    floatArrayOf(196.00f, 246.94f, 293.66f), // G
                    floatArrayOf(220.00f, 261.63f, 329.63f), // Am
                    floatArrayOf(174.61f, 220.00f, 261.63f)  // F
                )
                "tech" -> listOf(
                    floatArrayOf(110.00f, 164.81f, 220.00f), // A5
                    floatArrayOf(130.81f, 196.00f, 261.63f), // C5
                    floatArrayOf(146.83f, 220.00f, 293.66f), // D5
                    floatArrayOf(98.00f, 146.83f, 196.00f)   // G5
                )
                else -> listOf( // lofi / calm
                    floatArrayOf(220.00f, 261.63f, 329.63f, 392.00f), // Am7
                    floatArrayOf(174.61f, 220.00f, 261.63f, 329.63f), // Fmaj7
                    floatArrayOf(261.63f, 329.63f, 392.00f, 493.88f), // Cmaj7
                    floatArrayOf(196.00f, 246.94f, 293.66f, 349.23f)  // G7
                )
            }

            val rng = Random(style.hashCode())
            val barSec = beatSec * 4f
            for (i in 0 until totalSamples) {
                val t = i.toFloat() / sampleRate
                val chordIdx = ((t / barSec).toInt()) % chords.size
                val chord = chords[chordIdx]
                val beatPos = (t % beatSec) / beatSec
                val barPos = (t % barSec) / barSec

                var sig = 0f
                // Warm chord pad / Rhodes
                val padEnv = sin(barPos * PI.toFloat()).pow(0.45f)
                for (f in chord) {
                    val wave = sin(2.0 * PI * f * t).toFloat()
                    val harmonic = if (style == "tech") 0.25f * sin(4.0 * PI * f * t).toFloat() else 0.1f * sin(4.0 * PI * f * t).toFloat()
                    sig += (wave + harmonic) * 0.14f * (0.65f + 0.35f * padEnv)
                }

                // Bass pulse
                val bassFreq = chord[0] * 0.5f
                val bassEnv = exp(-beatPos * (if (style == "tech" || style == "pop") 4.5f else 2.2f))
                sig += sin(2.0 * PI * bassFreq * t).toFloat() * 0.25f * bassEnv

                // Arpeggio / Melody
                val eighth = ((t / (beatSec * 0.5f)).toInt()) % chord.size
                val eighthPos = ((t % (beatSec * 0.5f)) / (beatSec * 0.5f))
                val melFreq = chord[eighth] * (if (style == "happy" || style == "pop") 2f else 1.5f)
                val melEnv = exp(-eighthPos * 5f)
                val melAmp = if (style == "calm") 0.08f else 0.14f
                sig += sin(2.0 * PI * melFreq * t).toFloat() * melAmp * melEnv

                // Soft percussion
                if (style != "calm") {
                    val kickEnv = exp(-beatPos * 14f)
                    val kickFreq = 55f + 85f * exp(-beatPos * 35f)
                    sig += sin(2.0 * PI * kickFreq * t).toFloat() * 0.24f * kickEnv
                    val step = (t / (beatSec * 0.5f)).toInt()
                    if (step % 2 == 1) {
                        val hatEnv = exp(-eighthPos * 26f)
                        sig += (rng.nextFloat() * 2f - 1f) * 0.06f * hatEnv
                    }
                }

                // Loop edge cross-smooth (0.04s)
                val loopFade = min(1f, min(t / 0.04f, (durationSec - t) / 0.04f)).coerceAtLeast(0f)
                out[i] = (sig * loopFade).coerceIn(-0.92f, 0.92f)
            }

            return ShortArray(totalSamples) { idx ->
                (out[idx] * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        fun synthesizeSfxPcm(name: String, sampleRate: Int): ShortArray {
            val dur = when (name) {
                "riser", "heartbeat" -> 0.9f
                "boom", "success" -> 0.7f
                "ding" -> 0.65f
                "whoosh" -> 0.45f
                else -> 0.28f
            }
            val n = (sampleRate * dur).roundToInt().coerceAtLeast(1024)
            val rng = Random(name.hashCode())
            return ShortArray(n) { i ->
                val t = i.toFloat() / sampleRate
                val p = t / dur
                val v = when (name) {
                    "whoosh" -> {
                        val env = sin(p * PI.toFloat()).pow(1.2f)
                        val noise = rng.nextFloat() * 2f - 1f
                        val sweep = sin(2.0 * PI * (180 + 480 * p) * t).toFloat() * 0.25f
                        (noise * 0.5f + sweep) * env
                    }
                    "pop" -> {
                        val env = exp(-t * 28f)
                        val f = 520f * exp(-t * 14f) + 120f
                        sin(2.0 * PI * f * t).toFloat() * env * 0.85f
                    }
                    "ding" -> {
                        val env = exp(-t * 5.5f)
                        (sin(2.0 * PI * 987.77 * t).toFloat() * 0.6f +
                            sin(2.0 * PI * 1975.53 * t).toFloat() * 0.3f) * env
                    }
                    "click" -> {
                        val env = exp(-t * 75f)
                        (sin(2.0 * PI * 1400.0 * t).toFloat() * 0.5f + (rng.nextFloat() * 2f - 1f) * 0.4f) * env
                    }
                    "riser" -> {
                        val env = p.pow(1.3f) * (1f - p * 0.1f)
                        val f = 140f + 980f * p * p
                        sin(2.0 * PI * f * t).toFloat() * env * 0.65f
                    }
                    "boom" -> {
                        val env = exp(-t * 4.2f)
                        val f = 95f * exp(-t * 6f) + 38f
                        (sin(2.0 * PI * f * t).toFloat() * 0.85f + (rng.nextFloat() * 2f - 1f) * 0.2f * exp(-t * 14f)) * env
                    }
                    "success" -> {
                        val notes = listOf(523.25f, 659.25f, 783.99f, 1046.50f)
                        val idx = (p * 4).toInt().coerceIn(0, 3)
                        val localP = (p * 4) - idx
                        val env = exp(-localP * 4f) * (1f - p * 0.25f)
                        sin(2.0 * PI * notes[idx] * t).toFloat() * env * 0.7f
                    }
                    "typing" -> {
                        val env = exp(-((t % 0.08f) * 55f))
                        val f = 900f + (((t / 0.08f).toInt() % 3) * 180f)
                        (sin(2.0 * PI * f * t).toFloat() * 0.4f + (rng.nextFloat() * 2f - 1f) * 0.35f) * env
                    }
                    "heartbeat" -> {
                        val b1 = exp(-((t - 0.12f).pow(2)) / 0.002f)
                        val b2 = exp(-((t - 0.34f).pow(2)) / 0.0025f) * 0.75f
                        sin(2.0 * PI * 62.0 * t).toFloat() * (b1 + b2) * 0.9f
                    }
                    else -> sin(2.0 * PI * 660.0 * t).toFloat() * exp(-t * 10f) * 0.6f
                }
                (v * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }
}
