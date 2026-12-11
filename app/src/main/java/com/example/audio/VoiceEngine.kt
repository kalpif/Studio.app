package com.example.audio

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.model.MotionProject
import com.example.model.MotionScene
import com.example.parser.TextSplitting
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.*

class VoiceEngine(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordStartMs: Long = 0L

    fun initTts(onReady: (Boolean) -> Unit = {}) {
        if (tts != null) {
            onReady(ttsReady)
            return
        }
        tts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
            if (ttsReady) {
                val bnBd = Locale("bn", "BD")
                val bnIn = Locale("bn", "IN")
                val res = tts?.setLanguage(bnBd)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(bnIn)
                }
            }
            onReady(ttsReady)
        }
    }

    fun speakScene(scene: MotionScene, speedRate: Float = 1.0f, onDone: (() -> Unit)? = null) {
        val text = TextSplitting.clean(scene.voice.ifBlank { scene.vt.ifBlank { scene.text } })
        if (text.isBlank()) {
            onDone?.invoke()
            return
        }
        initTts { ready ->
            if (!ready) {
                onDone?.invoke()
                return@initTts
            }
            val isFemale = scene.who.equals("F", ignoreCase = true)
            tts?.setPitch(if (isFemale) 1.15f else 0.94f)
            tts?.setSpeechRate(speedRate.coerceIn(0.6f, 1.8f))
            val uid = "sc_${System.currentTimeMillis()}"
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    if (utteranceId == uid) onDone?.invoke()
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == uid) onDone?.invoke()
                }
            })
            val params = Bundle().apply { putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, uid) }
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, uid)
        }
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
    }

    suspend fun synthesizeProjectTtsToFile(
        project: MotionProject,
        speedRate: Float = 1.0f
    ): Pair<File, List<MotionScene>>? = withContext(Dispatchers.IO) {
        val readyDeferred = CompletableDeferred<Boolean>()
        initTts { readyDeferred.complete(it) }
        val ok = readyDeferred.await()
        if (!ok) return@withContext null

        val dir = File(context.cacheDir, "tts_build").apply { mkdirs() }
        val sceneWavFiles = mutableListOf<Pair<Int, File>>()
        val updatedScenes = project.scenes.toMutableList()

        for (i in project.scenes.indices) {
            val sc = project.scenes[i]
            val text = TextSplitting.clean(sc.voice.ifBlank { sc.vt.ifBlank { sc.text } })
            if (text.isBlank()) continue
            val isFemale = sc.who.equals("F", ignoreCase = true)
            tts?.setPitch(if (isFemale) 1.15f else 0.94f)
            tts?.setSpeechRate(speedRate.coerceIn(0.6f, 1.8f))

            val outFile = File(dir, "part_${i}_${System.currentTimeMillis()}.wav")
            val done = CompletableDeferred<Boolean>()
            val uid = "synth_${i}_${System.currentTimeMillis()}"
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    if (utteranceId == uid) done.complete(true)
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == uid) done.complete(false)
                }
            })
            val res = tts?.synthesizeToFile(text, Bundle(), outFile, uid) ?: TextToSpeech.ERROR
            if (res == TextToSpeech.SUCCESS && done.await() && outFile.exists() && outFile.length() > 44L) {
                sceneWavFiles += i to outFile
                val durSec = readWavDurationSec(outFile)
                if (durSec > 0.4f) {
                    val syncedDur = ((durSec + 0.35f) * 10f).roundToInt() / 10f
                    updatedScenes[i] = sc.copy(
                        dur = syncedDur,
                        wt = computeUniformWordTimings(sc, durSec)
                    )
                }
            }
        }

        if (sceneWavFiles.isEmpty()) return@withContext null

        // Combine synthesized parts into a single 22050 Hz mono WAV aligned with scene durations
        val targetRate = 22050
        val totalSamples = (updatedScenes.sumOf { it.dur.toDouble() } * targetRate).roundToInt().coerceAtLeast(targetRate)
        val combined = ShortArray(totalSamples)
        var cursorSec = 0f
        for (i in updatedScenes.indices) {
            val part = sceneWavFiles.firstOrNull { it.first == i }?.second
            if (part != null) {
                val (sr, pcm) = readWavPcm(part)
                if (pcm.isNotEmpty() && sr > 0) {
                    val startSample = (cursorSec * targetRate).roundToInt()
                    val step = sr.toFloat() / targetRate.toFloat()
                    var srcPos = 0f
                    var dstIdx = startSample
                    while (srcPos.toInt() < pcm.size && dstIdx < combined.size) {
                        combined[dstIdx] = pcm[srcPos.toInt()]
                        srcPos += step
                        dstIdx++
                    }
                }
            }
            cursorSec += updatedScenes[i].dur
        }

        val finalFile = File(context.cacheDir, "tts_voice_${System.currentTimeMillis()}.wav")
        SynthAudioEngine.writeWavFile(combined, targetRate, finalFile)
        finalFile to updatedScenes
    }

    fun startRecording(): File? {
        stopRecording()
        val file = File(context.cacheDir, "voice_rec_${System.currentTimeMillis()}.m4a")
        return runCatching {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96000)
                setAudioSamplingRate(44100)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            recordingFile = file
            recordStartMs = System.currentTimeMillis()
            file
        }.getOrNull()
    }

    fun stopRecording(): Pair<File, Float>? {
        val file = recordingFile ?: return null
        val elapsedSec = ((System.currentTimeMillis() - recordStartMs) / 1000f).coerceAtLeast(0.5f)
        runCatching {
            recorder?.stop()
            recorder?.release()
        }
        recorder = null
        recordingFile = null
        return if (file.exists() && file.length() > 256L) file to elapsedSec else null
    }

    suspend fun syncVoiceToScenes(
        audioUri: String,
        scenes: List<MotionScene>
    ): Pair<List<MotionScene>, Float> = withContext(Dispatchers.IO) {
        if (scenes.isEmpty()) return@withContext scenes to 0f

        val totalSec = probeAudioDurationSec(audioUri)
        if (totalSec <= 0.4f) return@withContext scenes to 0f

        // Detect speech segments from WAV if available, or fall back to proportional character-weight allocation
        val path = resolveLocalPath(audioUri)
        val segments: List<Pair<Float, Float>> = if (path != null && path.endsWith(".wav", ignoreCase = true)) {
            detectWavSpeechSegments(File(path))
        } else emptyList()

        val synced = if (segments.size == scenes.size) {
            scenes.mapIndexed { idx, sc ->
                val (st, en) = segments[idx]
                val nextStart = segments.getOrNull(idx + 1)?.first ?: totalSec
                val dur = max(1.2f, (((nextStart - st) * 10f).roundToInt() / 10f))
                sc.copy(dur = dur, wt = computeUniformWordTimings(sc, max(0.8f, en - st)))
            }
        } else {
            val weights = scenes.map { max(4, TextSplitting.clean(it.vt.ifBlank { it.text }).length).toFloat() }
            val sumW = weights.sum().coerceAtLeast(1f)
            scenes.mapIndexed { idx, sc ->
                val rawDur = totalSec * (weights[idx] / sumW)
                val dur = max(1.2f, (rawDur * 10f).roundToInt() / 10f)
                sc.copy(dur = dur, wt = computeUniformWordTimings(sc, dur * 0.88f))
            }
        }
        synced to totalSec
    }

    fun probeAudioDurationSec(uriStr: String): Float {
        val path = resolveLocalPath(uriStr)
        if (path != null && path.endsWith(".wav", ignoreCase = true)) {
            val d = readWavDurationSec(File(path))
            if (d > 0f) return d
        }
        return runCatching {
            val ext = MediaExtractor()
            if (path != null) ext.setDataSource(path) else ext.setDataSource(context, Uri.parse(uriStr), null)
            var durUs = 0L
            for (i in 0 until ext.trackCount) {
                val fmt = ext.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/") && fmt.containsKey(MediaFormat.KEY_DURATION)) {
                    durUs = fmt.getLong(MediaFormat.KEY_DURATION)
                    break
                }
            }
            ext.release()
            durUs / 1_000_000f
        }.getOrDefault(0f)
    }

    private fun resolveLocalPath(uriStr: String): String? {
        if (uriStr.startsWith("/")) return uriStr
        val u = Uri.parse(uriStr)
        return if (u.scheme == "file") u.path else null
    }

    fun release() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ttsReady = false
        stopRecording()
    }

    companion object {

        fun computeUniformWordTimings(sc: MotionScene, speechDurSec: Float): List<Float> {
            val txt = TextSplitting.clean(sc.vt.ifBlank { sc.text })
            val words = txt.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) return emptyList()
            val s0 = 0.08f
            val s1 = max(0.5f, speechDurSec - 0.15f)
            val weights = words.map { it.length + 1.5f }
            val tot = weights.sum().coerceAtLeast(1f)
            var acc = 0f
            return words.mapIndexed { idx, _ ->
                val t = s0 + (s1 - s0) * acc / tot
                acc += weights[idx]
                (t * 100f).roundToInt() / 100f
            }
        }

        fun readWavDurationSec(file: File): Float {
            if (!file.exists() || file.length() < 44L) return 0f
            return runCatching {
                FileInputStream(file).use { fis ->
                    val hdr = ByteArray(44)
                    if (fis.read(hdr) < 44) return 0f
                    val bb = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN)
                    val byteRate = bb.getInt(28)
                    val dataSize = file.length() - 44L
                    if (byteRate <= 0) 0f else dataSize.toFloat() / byteRate.toFloat()
                }
            }.getOrDefault(0f)
        }

        fun readWavPcm(file: File): Pair<Int, ShortArray> {
            if (!file.exists() || file.length() <= 44L) return 0 to ShortArray(0)
            return runCatching {
                val bytes = file.readBytes()
                val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                val sampleRate = bb.getInt(24)
                val pcmCount = (bytes.size - 44) / 2
                val out = ShortArray(pcmCount)
                for (i in 0 until pcmCount) {
                    out[i] = bb.getShort(44 + i * 2)
                }
                sampleRate to out
            }.getOrDefault(0 to ShortArray(0))
        }

        fun detectWavSpeechSegments(file: File): List<Pair<Float, Float>> {
            val (sr, pcm) = readWavPcm(file)
            if (sr <= 0 || pcm.isEmpty()) return emptyList()
            val winSamples = (sr * 0.04f).roundToInt().coerceAtLeast(1)
            val rmsList = mutableListOf<Float>()
            var pos = 0
            while (pos < pcm.size) {
                val end = min(pcm.size, pos + winSamples)
                var sumSq = 0.0
                for (k in pos until end) {
                    val v = pcm[k] / 32768.0
                    sumSq += v * v
                }
                rmsList += sqrt(sumSq / max(1, end - pos)).toFloat()
                pos = end
            }
            val threshold = 0.025f
            val minSilenceWindows = 7 // ~280ms
            val segments = mutableListOf<Pair<Float, Float>>()
            var inSpeech = false
            var segStart = 0
            var silCount = 0
            rmsList.forEachIndexed { idx, r ->
                if (r > threshold) {
                    if (!inSpeech) {
                        inSpeech = true
                        segStart = idx
                    }
                    silCount = 0
                } else if (inSpeech) {
                    silCount++
                    if (silCount >= minSilenceWindows) {
                        val sSec = segStart * 0.04f
                        val eSec = (idx - silCount) * 0.04f
                        if (eSec - sSec >= 0.25f) segments += sSec to eSec
                        inSpeech = false
                        silCount = 0
                    }
                }
            }
            if (inSpeech) {
                val sSec = segStart * 0.04f
                val eSec = rmsList.size * 0.04f
                if (eSec - sSec >= 0.25f) segments += sSec to eSec
            }
            return segments
        }
    }
}
