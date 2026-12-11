package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.engine.MotionCanvasRenderer
import com.example.model.MotionProject
import com.example.model.StageRatio

@Composable
fun MotionPreviewSurface(
    renderer: MotionCanvasRenderer,
    project: MotionProject,
    timeSec: Float,
    editMode: Boolean,
    selectedUids: Set<String>,
    isPlaying: Boolean,
    renderVersion: Int,
    onImageLoaded: () -> Unit,
    onTapStage: (Float, Float, Int, Int) -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Float, Float, Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val ratio = remember(project.ratio) { StageRatio.fromCode(project.ratio) }
    val previewW = remember(ratio) { (ratio.canvasW * 0.6f).toInt().coerceIn(360, 720) }
    val previewH = remember(ratio) { (ratio.canvasH * 0.6f).toInt().coerceIn(360, 960) }

    val bitmap = remember(previewW, previewH) {
        Bitmap.createBitmap(previewW, previewH, Bitmap.Config.ARGB_8888)
    }

    // Re-draw offscreen Android Canvas whenever time, project, editMode, or async image cache updates
    val imageBitmap = remember(bitmap, project, timeSec, editMode, selectedUids, isPlaying, renderVersion) {
        val canvas = Canvas(bitmap)
        renderer.drawFrame(
            canvas = canvas,
            width = previewW,
            height = previewH,
            project = project,
            timeSec = timeSec,
            editMode = editMode,
            selectedUids = selectedUids,
            isExporting = false,
            isPlaying = isPlaying,
            onImageLoaded = onImageLoaded
        )
        bitmap.asImageBitmap()
    }

    var boxSize by remember { mutableStateOf(IntSize(previewW, previewH)) }
    val aspect = ratio.canvasW.toFloat() / ratio.canvasH.toFloat()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = if (aspect < 0.8f) 300.dp else 520.dp)
                .fillMaxWidth()
                .aspectRatio(aspect)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
                .border(
                    width = if (editMode) 2.dp else 1.dp,
                    color = if (editMode) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(16.dp)
                )
                .onSizeChanged { boxSize = it }
                .pointerInput(editMode, previewW, previewH) {
                    if (editMode) {
                        detectTapGestures { offset ->
                            val sx = if (boxSize.width > 0) offset.x * previewW / boxSize.width else offset.x
                            val sy = if (boxSize.height > 0) offset.y * previewH / boxSize.height else offset.y
                            onTapStage(sx, sy, previewW, previewH)
                        }
                    }
                }
                .pointerInput(editMode, previewW, previewH) {
                    if (editMode) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                onDragStart()
                                val sx = if (boxSize.width > 0) offset.x * previewW / boxSize.width else offset.x
                                val sy = if (boxSize.height > 0) offset.y * previewH / boxSize.height else offset.y
                                onTapStage(sx, sy, previewW, previewH)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val dx = if (boxSize.width > 0) dragAmount.x * previewW / boxSize.width else dragAmount.x
                                val dy = if (boxSize.height > 0) dragAmount.y * previewH / boxSize.height else dragAmount.y
                                onDragDelta(dx, dy, previewW, previewH)
                            }
                        )
                    }
                }
                .testTag("motion_preview_canvas")
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = "ভিডিও প্রিভিউ ক্যানভাস",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun SceneThumbnailCardCanvas(
    renderer: MotionCanvasRenderer,
    project: MotionProject,
    sceneIndex: Int,
    renderVersion: Int,
    modifier: Modifier = Modifier
) {
    val ratio = remember(project.ratio) { StageRatio.fromCode(project.ratio) }
    val w = if (ratio.canvasW >= ratio.canvasH) 240 else 160
    val h = if (ratio.canvasW >= ratio.canvasH) 135 else 240
    val bmp = remember(w, h) { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }
    val img = remember(bmp, project, sceneIndex, renderVersion) {
        val t = renderer.sceneStartTime(project, sceneIndex) +
            (project.scenes.getOrNull(sceneIndex)?.dur ?: 2f) * 0.55f
        renderer.drawFrame(
            canvas = Canvas(bmp),
            width = w,
            height = h,
            project = project,
            timeSec = t,
            editMode = false,
            isExporting = true,
            isPlaying = false
        )
        bmp.asImageBitmap()
    }
    Image(
        bitmap = img,
        contentDescription = "সিন থাম্বনেইল ${sceneIndex + 1}",
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(10.dp))
    )
}
