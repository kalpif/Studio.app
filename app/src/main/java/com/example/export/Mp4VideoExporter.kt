package com.example.export

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.view.Surface
import com.example.audio.SynthAudioEngine
import com.example.engine.MotionCanvasRenderer
import com.example.engine.StudioAssetCache
import com.example.model.MotionProject
import com.example.model.StageRatio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.roundToInt

data class Mp4ExportProgress(
    val fraction: Float,
    val currentFrame: Int,
    val totalFrames: Int,
    val statusText: String
)

class Mp4VideoExporter(
    private val context: Context,
    private val assets: StudioAssetCache
) {

    suspend fun exportMp4(
        project: MotionProject,
        highQuality1080p: Boolean = false,
        fps: Int = 24,
        includeSynthMusicStyle: String? = null,
        onProgress: (Mp4ExportProgress) -> Unit = {}
    ): File = withContext(Dispatchers.Default) {
        val ratio = StageRatio.fromCode(project.ratio)
        val rawW = if (highQuality1080p) ratio.stageW else ratio.canvasW
        val rawH = if (highQuality1080p) ratio.stageH else ratio.canvasH
        // Ensure dimensions are even for H.264 encoders
        val width = (rawW / 2) * 2
        val height = (rawH / 2) * 2

        onProgress(Mp4ExportProgress(0.02f, 0, 1, "ছবি ও ফন্ট প্রস্তুত হচ্ছে..."))
        preloadProjectAssets(project)

        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeTitle = project.title.ifBlank { "bangla_motion" }
            .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
            .take(30)
            .ifBlank { "video" }
        val outFile = File(exportsDir, "${safeTitle}_${ratio.code.replace(':', 'x')}_${System.currentTimeMillis()}.mp4")

        val totalSec = project.totalDurationSec.coerceAtLeast(1f)
        val totalFrames = (totalSec * fps).roundToInt().coerceAtLeast(12)

        val renderer = MotionCanvasRenderer(assets)
        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, if (highQuality1080p) 6_000_000 else 3_200_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface: Surface = encoder.createInputSurface()
        encoder.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var videoTrackIndex = -1
        var muxerStarted = false

        // Optional audio track (only if direct AAC/MP4/M4A voice track can be copied cleanly without transcode errors)
        var audioExtractor: MediaExtractor? = null
        var audioTrackIndex = -1
        var audioSourceIndex = -1
        val voiceUri = project.voiceAudioUri
        if (!voiceUri.isNullOrBlank()) {
            runCatching {
                val ext = MediaExtractor()
                if (voiceUri.startsWith("/")) ext.setDataSource(voiceUri) else ext.setDataSource(context, Uri.parse(voiceUri), null)
                for (i in 0 until ext.trackCount) {
                    val fmt = ext.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime == MediaFormat.MIMETYPE_AUDIO_AAC || mime == "audio/mp4a-latm") {
                        audioSourceIndex = i
                        audioTrackIndex = muxer.addTrack(fmt)
                        ext.selectTrack(i)
                        audioExtractor = ext
                        break
                    }
                }
                if (audioTrackIndex < 0) ext.release()
            }
        }
        // Keep synth music ready if user requests audio preview alongside video
        if (audioExtractor == null && !includeSynthMusicStyle.isNullOrBlank() && includeSynthMusicStyle != "none") {
            runCatching { SynthAudioEngine(context).ensureSynthMusicFile(includeSynthMusicStyle, project) }
        }

        val bufferInfo = MediaCodec.BufferInfo()
        val frameDurationUs = 1_000_000L / fps

        try {
            for (frameIdx in 0 until totalFrames) {
                currentCoroutineContext().ensureActive()
                val tSec = frameIdx.toFloat() / fps.toFloat()

                val canvas = inputSurface.lockCanvas(null)
                try {
                    renderer.drawFrame(
                        canvas = canvas,
                        width = width,
                        height = height,
                        project = project,
                        timeSec = tSec,
                        editMode = false,
                        selectedUids = emptySet(),
                        isExporting = true,
                        isPlaying = true
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                drainEncoder(encoder, muxer, bufferInfo, endOfStream = false) { fmt ->
                    if (videoTrackIndex < 0) {
                        videoTrackIndex = muxer.addTrack(fmt)
                        muxer.start()
                        muxerStarted = true
                    }
                    videoTrackIndex
                }

                val pct = 0.05f + 0.90f * (frameIdx + 1).toFloat() / totalFrames.toFloat()
                if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
                    onProgress(
                        Mp4ExportProgress(
                            fraction = pct.coerceIn(0f, 0.98f),
                            currentFrame = frameIdx + 1,
                            totalFrames = totalFrames,
                            statusText = "রেন্ডারিং ${frameIdx + 1} / $totalFrames ফ্রেম..."
                        )
                    )
                }
            }

            encoder.signalEndOfInputStream()
            drainEncoder(encoder, muxer, bufferInfo, endOfStream = true) { fmt ->
                if (videoTrackIndex < 0) {
                    videoTrackIndex = muxer.addTrack(fmt)
                    muxer.start()
                    muxerStarted = true
                }
                videoTrackIndex
            }

            // Copy optional AAC voice samples up to video duration
            if (muxerStarted && audioTrackIndex >= 0 && audioExtractor != null) {
                val ext = audioExtractor
                val maxDurUs = (totalSec * 1_000_000f).toLong() + frameDurationUs
                val audioBuf = ByteBuffer.allocate(256 * 1024)
                val audioInfo = MediaCodec.BufferInfo()
                while (true) {
                    val sampleSize = ext.readSampleData(audioBuf, 0)
                    if (sampleSize < 0) break
                    val pts = ext.sampleTime
                    if (pts > maxDurUs) break
                    audioInfo.offset = 0
                    audioInfo.size = sampleSize
                    audioInfo.presentationTimeUs = pts
                    audioInfo.flags = ext.sampleFlags
                    muxer.writeSampleData(audioTrackIndex, audioBuf, audioInfo)
                    ext.advance()
                }
            }
        } finally {
            runCatching { audioExtractor?.release() }
            runCatching {
                encoder.stop()
                encoder.release()
            }
            runCatching { inputSurface.release() }
            runCatching {
                if (muxerStarted) muxer.stop()
                muxer.release()
            }
        }

        onProgress(Mp4ExportProgress(1f, totalFrames, totalFrames, "MP4 তৈরি সম্পন্ন!"))
        outFile
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        onFormatChanged: (MediaFormat) -> Int
    ) {
        var trackIdx = -1
        val timeoutUs = if (endOfStream) 10_000L else 0L
        while (true) {
            val outIdx = encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
            when {
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    trackIdx = onFormatChanged(encoder.outputFormat)
                }
                outIdx >= 0 -> {
                    val encodedData = encoder.getOutputBuffer(outIdx)
                    if (encodedData != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0) {
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        val resolvedTrack = if (trackIdx >= 0) trackIdx else onFormatChanged(encoder.outputFormat)
                        if (resolvedTrack >= 0) {
                            muxer.writeSampleData(resolvedTrack, encodedData, bufferInfo)
                        }
                    }
                    encoder.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
    }

    private fun preloadProjectAssets(project: MotionProject) {
        assets.preloadSync(project.logoUri)
        assets.preloadSync(project.globalBgUri)
        project.scenes.forEach { sc ->
            assets.preloadSync(sc.mediaUri)
            sc.el?.forEach { el ->
                assets.preloadSync(el.mediaUri)
                el.children.forEach { child -> assets.preloadSync(child.mediaUri) }
            }
        }
    }
}
