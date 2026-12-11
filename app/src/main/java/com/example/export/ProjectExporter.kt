package com.example.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.engine.MotionCanvasRenderer
import com.example.engine.StudioAssetCache
import com.example.model.MotionProject
import com.example.model.StageRatio
import com.example.parser.LooseJsonParser
import com.example.parser.SrtParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class ProjectExporter(
    private val context: Context,
    private val assets: StudioAssetCache
) {

    private fun exportsDir(): File = File(context.filesDir, "exports").apply { mkdirs() }

    private fun safeSlug(name: String): String =
        name.ifBlank { "bangla_motion" }
            .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
            .take(32)
            .ifBlank { "project" }

    suspend fun exportThumbnailPng(project: MotionProject, sceneIndex: Int = 0): File = withContext(Dispatchers.Default) {
        val ratio = StageRatio.fromCode(project.ratio)
        assets.preloadSync(project.logoUri)
        assets.preloadSync(project.globalBgUri)
        project.scenes.getOrNull(sceneIndex)?.let { sc ->
            assets.preloadSync(sc.mediaUri)
            sc.el?.forEach { assets.preloadSync(it.mediaUri) }
        }
        val renderer = MotionCanvasRenderer(assets)
        val bmp = Bitmap.createBitmap(ratio.canvasW, ratio.canvasH, Bitmap.Config.ARGB_8888)
        val tSec = renderer.sceneStartTime(project, sceneIndex) +
            (project.scenes.getOrNull(sceneIndex)?.dur ?: 2f) * 0.55f
        renderer.drawFrame(
            canvas = Canvas(bmp),
            width = ratio.canvasW,
            height = ratio.canvasH,
            project = project,
            timeSec = tSec,
            editMode = false,
            isExporting = true,
            isPlaying = false
        )
        val out = File(exportsDir(), "${safeSlug(project.title)}_thumb_${System.currentTimeMillis()}.png")
        FileOutputStream(out).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 96, fos)
        }
        bmp.recycle()
        out
    }

    suspend fun exportSrtFile(project: MotionProject): File = withContext(Dispatchers.IO) {
        val content = SrtParser.exportSrt(project)
        val out = File(exportsDir(), "${safeSlug(project.title)}_${System.currentTimeMillis()}.srt")
        out.writeText(content, Charsets.UTF_8)
        out
    }

    suspend fun exportJsonFile(project: MotionProject, pretty: Boolean = true): File = withContext(Dispatchers.IO) {
        val content = LooseJsonParser.toJsonString(project, if (pretty) 2 else 0)
        val out = File(exportsDir(), "${safeSlug(project.title)}_${System.currentTimeMillis()}.json")
        out.writeText(content, Charsets.UTF_8)
        out
    }

    suspend fun exportTextFile(fileName: String, content: String): File = withContext(Dispatchers.IO) {
        val out = File(exportsDir(), fileName)
        out.writeText(content, Charsets.UTF_8)
        out
    }

    fun listExportedFiles(): List<File> =
        exportsDir().listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun shareFile(file: File, mimeType: String, chooserTitle: String = "শেয়ার করুন") {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
