package com.example.engine

import android.graphics.*
import com.example.engine.MotionDrawPrimitives.computeElementAnim
import com.example.engine.MotionDrawPrimitives.drawSpec4Element
import com.example.engine.MotionDrawPrimitives.easeInOutCubic
import com.example.engine.MotionDrawPrimitives.easeOutBack
import com.example.engine.MotionDrawPrimitives.easeOutCubic
import com.example.engine.MotionDrawPrimitives.easeSmooth
import com.example.engine.MotionDrawPrimitives.hashSin
import com.example.engine.MotionDrawPrimitives.parseColor
import com.example.model.*
import com.example.parser.TextSplitting
import kotlin.math.*

data class SceneSlice(val index: Int, val scene: MotionScene, val startSec: Float, val localTime: Float, val dur: Float)

class MotionCanvasRenderer(private val assets: StudioAssetCache) {

    private var bufA: Bitmap? = null
    private var bufB: Bitmap? = null
    private var blurTemp: Bitmap? = null

    val lastStageLayout = mutableMapOf<String, StageLayoutInfo>()
    val lastBounds = mutableMapOf<String, ElementBounds>()

    fun sceneAt(project: MotionProject, tSec: Float): SceneSlice {
        val scenes = project.scenes
        if (scenes.isEmpty()) {
            return SceneSlice(0, MotionScene(text = "নতুন সিন"), 0f, 0f, 3f)
        }
        var acc = 0f
        for (i in scenes.indices) {
            val d = scenes[i].dur.coerceAtLeast(0.5f)
            if (tSec < acc + d || i == scenes.lastIndex) {
                return SceneSlice(i, scenes[i], acc, max(0f, tSec - acc), d)
            }
            acc += d
        }
        val last = scenes.last()
        return SceneSlice(scenes.lastIndex, last, acc, 0f, last.dur.coerceAtLeast(0.5f))
    }

    fun sceneStartTime(project: MotionProject, sceneIndex: Int): Float =
        project.scenes.take(sceneIndex).sumOf { it.dur.coerceAtLeast(0.5f).toDouble() }.toFloat()

    fun drawFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        project: MotionProject,
        timeSec: Float,
        editMode: Boolean = false,
        selectedUids: Set<String> = emptySet(),
        isExporting: Boolean = false,
        isPlaying: Boolean = false,
        onImageLoaded: (() -> Unit)? = null
    ) {
        val t = timeSec.coerceAtLeast(0f)
        val slice = sceneAt(project, t)

        // Apply multi-scene video transitions when playing/exporting (and not in edit mode)
        val vtr = project.vtr
        if (vtr.on && !editMode && (isPlaying || isExporting) && project.scenes.size > 1) {
            val autoMap = if (vtr.mode == "auto") TextSplitting.computeAutoTransitions(project.scenes) else emptyMap()
            val transKind: String? = when {
                slice.index == 0 -> if (vtr.mode == "fixed" && vtr.kind == "fadein") "fadein" else null
                vtr.perScene[slice.index] == "none" -> null
                !vtr.perScene[slice.index].isNullOrBlank() -> vtr.perScene[slice.index]
                vtr.mode == "fixed" -> vtr.kind
                else -> autoMap[slice.index] ?: "dissolve"
            }

            if (transKind != null) {
                val info = StudioPresets.TRANSITION_LIB.firstOrNull { it.id == transKind }
                val baseDur = info?.defaultDur ?: 0.7f
                val prevDur = if (slice.index > 0) project.scenes[slice.index - 1].dur.coerceAtLeast(0.5f) else slice.dur
                val trDur = max(0.25f, minOf(1.6f, baseDur * vtr.speed, slice.dur * 0.5f, (if (transKind == "fadeout") prevDur else slice.dur) * 0.5f))
                if (slice.localTime < trDur && slice.index > 0) {
                    val bmpA = ensureBitmap(bufA, width, height).also { bufA = it }
                    val bmpB = ensureBitmap(bufB, width, height).also { bufB = it }
                    val prevStart = sceneStartTime(project, slice.index - 1)
                    val prevEndTime = max(0f, prevStart + prevDur - 0.03f)
                    drawSingleScene(Canvas(bmpA), width, height, project, prevEndTime, false, emptySet(), isExporting, onImageLoaded)
                    drawSingleScene(Canvas(bmpB), width, height, project, t, false, emptySet(), isExporting, onImageLoaded)
                    val p = (slice.localTime / trDur).coerceIn(0f, 1f)
                    renderTransition(canvas, bmpA, bmpB, width, height, transKind, p, (t * 60f).toInt())
                    drawPostOverlays(canvas, width, height, project, t, slice, editMode, isExporting)
                    return
                }
            }
        }

        drawSingleScene(canvas, width, height, project, t, editMode, selectedUids, isExporting, onImageLoaded)
        drawPostOverlays(canvas, width, height, project, t, slice, editMode, isExporting)
    }

    private fun ensureBitmap(existing: Bitmap?, w: Int, h: Int): Bitmap {
        if (existing != null && !existing.isRecycled && existing.width == w && existing.height == h) return existing
        return Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    }

    private fun drawSingleScene(
        canvas: Canvas,
        width: Int,
        height: Int,
        project: MotionProject,
        t: Float,
        editMode: Boolean,
        selectedUids: Set<String>,
        isExporting: Boolean,
        onImageLoaded: (() -> Unit)?
    ) {
        val slice = sceneAt(project, t)
        val sc = slice.scene
        if (project.isPro && sc.el != null) {
            drawProScene(canvas, width, height, project, t, slice, editMode, selectedUids, onImageLoaded)
        } else {
            drawClassicScene(canvas, width, height, project, t, slice, isExporting, onImageLoaded)
        }
    }

    private fun drawPostOverlays(
        canvas: Canvas,
        width: Int,
        height: Int,
        project: MotionProject,
        t: Float,
        slice: SceneSlice,
        editMode: Boolean,
        isExporting: Boolean
    ) {
        val w = width.toFloat()
        val h = height.toFloat()

        // Subtitles
        if (project.sub && !editMode) {
            drawSubtitles(canvas, w, h, project, slice)
        }

        // Particles (deterministic by time t)
        if (project.ptc.on && !editMode) {
            drawParticles(canvas, w, h, project, slice, t)
        }

        // Classic Deco overlay
        if (project.deco != "none" && project.deco.isNotBlank()) {
            val th = StudioPresets.ALL_THEMES[project.theme] ?: StudioPresets.BASE_THEMES.getValue("warm")
            val ac = if (project.isPro) parseColor("accent", project) else Color.parseColor(th.ac)
            drawDeco(canvas, w, h, ac, t, project.deco)
        }

        // Progress Bar
        if (project.prog && !editMode) {
            val acColor = if (project.isPro) parseColor("accent", project) else {
                val th = StudioPresets.ALL_THEMES[project.theme] ?: StudioPresets.BASE_THEMES.getValue("warm")
                Color.parseColor(th.ac)
            }
            val barH = if (project.isPro) 8f else 10f
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = acColor; style = Paint.Style.FILL }
            canvas.drawRect(0f, h - barH, w * (t / project.totalDurationSec).coerceIn(0f, 1f), h, p)
        }

        // Brand watermark & Logo
        val tf = assets.typefaceFor(project.font)
        if (project.brand.isNotBlank()) {
            val subCol = if (project.isPro) parseColor("muted", project) else {
                val th = StudioPresets.ALL_THEMES[project.theme] ?: StudioPresets.BASE_THEMES.getValue("warm")
                Color.parseColor(th.sub)
            }
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(tf, Typeface.BOLD)
                textSize = w * 0.032f
                color = subCol
                alpha = (255 * 0.7f).roundToInt()
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(project.brand, w / 2f, h * 0.04f + 18f, p)
        }
        val logoBmp = assets.getBitmap(project.logoUri)
        if (logoBmp != null && logoBmp.width > 0) {
            val lw = w * (if (project.isPro) 0.12f else 0.14f)
            val lh = lw * logoBmp.height.toFloat() / logoBmp.width.toFloat()
            val lx = w * (if (project.isPro) 0.03f else 0.04f)
            val ly = h * (if (project.isPro) 0.02f else 0.025f)
            canvas.drawBitmap(logoBmp, null, RectF(lx, ly, lx + lw, ly + lh), Paint(Paint.FILTER_BITMAP_FLAG))
        }

        // Safe zone guide
        if (project.safe && !isExporting && !editMode) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FF3B30")
                style = Paint.Style.STROKE
                strokeWidth = 3f
                pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
            }
            val top = if (project.ratio == "9:16") h * 0.12f else h * 0.05f
            val bot = if (project.ratio == "9:16") h * 0.20f else h * 0.05f
            canvas.drawRect(w * 0.05f, top, w * 0.95f, h - bot, p)
        }
    }

    private fun drawProScene(
        canvas: Canvas,
        width: Int,
        height: Int,
        project: MotionProject,
        t: Float,
        slice: SceneSlice,
        editMode: Boolean,
        selectedUids: Set<String>,
        onImageLoaded: (() -> Unit)?
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val sc = slice.scene
        val bgSpec = sc.bg ?: project.background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                parseColor(bgSpec.color, project),
                parseColor(bgSpec.to, project),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val stageRatio = StageRatio.fromCode(project.stage.ifBlank { project.ratio })
        val sw = stageRatio.stageW.toFloat()
        val sh = stageRatio.stageH.toFloat()
        val k = min(w / sw, h / sh)
        val ox = (w - sw * k) / 2f
        val oy = (h - sh * k) / 2f
        lastStageLayout["cur"] = StageLayoutInfo(ox, oy, k)
        lastBounds.clear()

        canvas.save()
        canvas.translate(ox, oy)
        canvas.scale(k, k)
        canvas.clipRect(0f, 0f, sw, sh)
        val lt = slice.localTime
        val sceneAlpha = if (editMode) 1f else min(1f, (lt + 0.03f) / 0.2f)
        if (sceneAlpha < 0.99f) {
            canvas.saveLayerAlpha(0f, 0f, sw, sh, (sceneAlpha * 255).roundToInt())
        }
        sc.el?.forEachIndexed { j, el ->
            drawSpec4Element(canvas, el, project, lt, j, 0f, 0f, editMode, assets, lastBounds, onImageLoaded)
        }
        if (sceneAlpha < 0.99f) canvas.restore()

        if (editMode) {
            val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FFB703")
                style = Paint.Style.STROKE
                strokeWidth = 4f / k
                pathEffect = DashPathEffect(floatArrayOf(14f / k, 10f / k), 0f)
            }
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FFB703")
                style = Paint.Style.FILL
            }
            selectedUids.forEach { uid ->
                val b = lastBounds[uid] ?: return@forEach
                canvas.drawRect(b.left, b.top, b.right, b.bottom, selPaint)
                canvas.drawCircle(b.right, b.top, 12f / k, dotPaint)
            }
        }
        canvas.restore()

        // Pro built-in transition (wipe / iris / dip)
        val ptrans = project.ptrans
        if (!editMode && !project.vtr.on && ptrans != "none" && slice.index > 0 && lt < 0.5f) {
            val p = easeOutCubic(lt / 0.5f)
            val trPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            when (ptrans) {
                "wipe" -> {
                    trPaint.color = parseColor("accent", project)
                    canvas.drawRect(w * p, 0f, w, h, trPaint)
                    trPaint.color = parseColor("accent2", project)
                    canvas.drawRect(w * p - w * 0.025f, 0f, w * p, h, trPaint)
                }
                "iris" -> {
                    val path = Path().apply {
                        fillType = Path.FillType.EVEN_ODD
                        addRect(0f, 0f, w, h, Path.Direction.CW)
                        addCircle(w / 2f, h / 2f, hypot(w, h) / 2f * p, Path.Direction.CW)
                    }
                    trPaint.color = parseColor("ink", project)
                    canvas.drawPath(path, trPaint)
                }
                "dip" -> {
                    trPaint.color = Color.BLACK
                    trPaint.alpha = ((1f - p) * 255).roundToInt()
                    canvas.drawRect(0f, 0f, w, h, trPaint)
                }
            }
        }
    }

    private fun drawClassicScene(
        canvas: Canvas,
        width: Int,
        height: Int,
        project: MotionProject,
        t: Float,
        slice: SceneSlice,
        isExporting: Boolean,
        onImageLoaded: (() -> Unit)?
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val sc = slice.scene
        val th0 = StudioPresets.ALL_THEMES[project.theme] ?: StudioPresets.BASE_THEMES.getValue("warm")
        val autoAc = if (sc.ac.isNotBlank()) sc.ac else if (project.autoc) TextSplitting.autoAccentColor(sc, th0) else null
        val th = if (autoAc != null) th0.copy(ac = autoAc) else th0

        val bgInt = Color.parseColor(th.bg)
        val fgInt = Color.parseColor(th.fg)
        val acInt = Color.parseColor(th.ac)
        val subInt = Color.parseColor(th.sub)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = bgInt
        paint.style = Paint.Style.FILL
        canvas.drawRect(0f, 0f, w, h, paint)

        // Subtle corner orbs
        paint.color = acInt
        paint.alpha = (255 * 0.08f).roundToInt()
        canvas.drawCircle(w * 0.9f, h * 0.1f, w * 0.35f, paint)
        canvas.drawCircle(w * 0.05f, h * 0.95f, w * 0.30f, paint)

        // Pattern overlay
        drawClassicPattern(canvas, project.pat ?: slice.index, w, h, acInt, t)

        // Background image if present
        val bgUri = sc.mediaUri ?: project.globalBgUri
        val bmp = assets.getBitmap(bgUri, onImageLoaded)
        if (bmp != null && bmp.width > 0) {
            val bw = bmp.width.toFloat()
            val bh = bmp.height.toFloat()
            val r = max(w / bw, h / bh) * (1f + 0.05f * (t / project.totalDurationSec))
            val iw = bw * r
            val ih = bh * r
            canvas.drawBitmap(bmp, null, RectF((w - iw) / 2f, (h - ih) / 2f, (w + iw) / 2f, (h + ih) / 2f), Paint(Paint.FILTER_BITMAP_FLAG))
            paint.color = Color.argb(128, 0, 0, 0)
            canvas.drawRect(0f, 0f, w, h, paint)
        }

        val d = slice.dur
        val lt = slice.localTime
        val inn = min(1f, lt / (0.55f / project.aspd.coerceAtLeast(0.2f)))
        val out = min(1f, (d - lt) / 0.3f)
        val e = easeOutCubic(inn)
        var al = min(1f, if (out < 1f) out else 1f)
        var dx = 0f
        var dy = 0f
        var scl = 1f
        var reveal = 1f
        var rotDeg = 0f

        when (sc.anim) {
            "up" -> { dy = (1f - e) * 60f; al *= e }
            "pop" -> { scl = 0.6f + 0.4f * easeOutBack(inn); al *= min(1f, inn * 2f) }
            "slide" -> { dx = (1f - e) * -120f; al *= e }
            "fade" -> al *= e
            "zoom" -> { scl = 1.6f - 0.6f * e; al *= e }
            "drop" -> { dy = -(1f - easeOutBack(inn)) * 120f; al *= min(1f, inn * 3f) }
            "rot" -> { rotDeg = Math.toDegrees(((1f - e) * -0.25f).toDouble()).toFloat(); al *= e }
            "blur" -> al *= min(1f, inn * 2f)
            "words" -> reveal = min(1f, lt / (d * 0.6f))
        }

        if (!project.vtr.on) {
            val tr = easeOutCubic(min(1f, lt / 0.4f))
            if (project.trans == "slide") {
                dx += (1f - tr) * w * 0.35f
                al *= min(1f, tr * 1.5f)
            } else if (project.trans == "zoom") {
                scl *= 1.3f - 0.3f * tr
                al *= min(1f, tr * 1.5f)
            }
        }

        val lay = TextSplitting.autoLayout(sc, slice.index, project.scenes.size)
        val fs = (w * (if (project.ratio == "16:9") 0.06f else 0.085f)).roundToInt().toFloat()
        val tf = assets.typefaceFor(project.font)
        paint.typeface = Typeface.create(tf, Typeface.BOLD)
        paint.textSize = fs

        val styledWords = TextSplitting.parseHighlightedWords(sc.text)
        val sp = paint.measureText(" ")
        val maxW = w * 0.84f
        val lines = mutableListOf<Pair<List<Triple<String, Boolean, Float>>, Float>>()
        var curLine = mutableListOf<Triple<String, Boolean, Float>>()
        var cw = 0f
        styledWords.forEach { sw ->
            val mw = paint.measureText(sw.word)
            if (cw + mw > maxW && curLine.isNotEmpty()) {
                lines += curLine.toList() to (cw - sp)
                curLine = mutableListOf()
                cw = 0f
            }
            curLine += Triple(sw.word, sw.highlighted, mw)
            cw += mw + sp
        }
        if (curLine.isNotEmpty()) lines += curLine.toList() to (cw - sp)

        val lh = fs * 1.45f
        val y0 = h / 2f - (lines.size - 1) * lh / 2f
        val textFillColor = if (bmp != null) Color.WHITE else fgInt
        val alphaInt = (al.coerceIn(0f, 1f) * 255f).roundToInt()

        canvas.save()
        canvas.translate(w / 2f + dx, h / 2f + dy)
        canvas.scale(scl, scl)
        canvas.rotate(rotDeg)
        canvas.translate(-w / 2f, -h / 2f)

        val fm = paint.fontMetrics
        val vOff = -(fm.ascent + fm.descent) / 2f

        if (sc.emoji.isNotBlank() && lay == "title") {
            paint.textSize = fs * 1.7f
            paint.textAlign = Paint.Align.CENTER
            paint.alpha = alphaInt
            canvas.drawText(sc.emoji, w / 2f, y0 - lines.size * lh / 2f - fs * 0.7f, paint)
            paint.textSize = fs
            paint.textAlign = Paint.Align.LEFT
        }
        if (sc.sub.isNotBlank()) {
            paint.color = if (bmp != null) Color.LTGRAY else subInt
            paint.alpha = (alphaInt * 0.9f).roundToInt()
            paint.textSize = fs * 0.42f
            paint.textAlign = Paint.Align.CENTER
            val subY = y0 - lines.size * lh / 2f - fs * (if (sc.emoji.isNotBlank()) 2.3f else 0.6f)
            canvas.drawText(sc.sub, w / 2f, subY, paint)
            paint.textSize = fs
            paint.textAlign = Paint.Align.LEFT
        }

        if (lay != "title") {
            drawClassicTemplateLayout(canvas, paint, lay, sc, w, h, fs, alphaInt, bgInt, textFillColor, acInt, lt)
        } else {
            var wordIdx = 0
            val totalWords = max(1, styledWords.size)
            lines.forEachIndexed { li, (lineWords, lineWidth) ->
                var x = (w - lineWidth) / 2f
                val y = y0 + li * lh + vOff
                lineWords.forEach { (word, hi, mw) ->
                    var wa = alphaInt
                    if (sc.anim == "words") {
                        val q = (reveal * totalWords - wordIdx).coerceIn(0f, 1f)
                        wa = (alphaInt * q).roundToInt()
                    }
                    paint.color = if (hi) acInt else textFillColor
                    paint.alpha = wa
                    drawClassicTextWithFx(canvas, paint, word, x, y, fs, bgInt, project.tfx)
                    x += mw + sp
                    wordIdx++
                }
            }
        }

        // Speaker badge
        val spName = when (sc.who) {
            "M" -> project.names.m.trim()
            "F" -> project.names.f.trim()
            else -> ""
        }
        if (spName.isNotEmpty()) {
            val isM = sc.who == "M"
            val cf = (w * 0.04f).roundToInt().toFloat()
            paint.textSize = cf
            val lb = (if (isM) "👦 " else "👧 ") + spName
            val bw = paint.measureText(lb) + cf * 1.6f
            val cy = h * (if (project.ratio == "9:16") 0.70f else 0.86f)
            paint.color = Color.parseColor(if (isM) "#2F7DE1" else "#E0457B")
            paint.alpha = alphaInt
            canvas.drawRoundRect((w - bw) / 2f, cy - cf * 0.9f, (w + bw) / 2f, cy + cf * 0.9f, cf, cf, paint)
            paint.color = Color.WHITE
            paint.alpha = alphaInt
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(lb, w / 2f, cy - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f, paint)
        }
        canvas.restore()

        // Final CTA pill
        if (project.cta.isNotBlank() && slice.index == project.scenes.lastIndex) {
            val ctaAlpha = (min(1f, max(0f, (lt - 0.4f) * 2f)) * 255).roundToInt()
            val cf = (w * 0.048f).roundToInt().toFloat()
            paint.textSize = cf
            val cw2 = paint.measureText(project.cta) + cf * 2f
            val cy = h * (if (project.ratio == "16:9") 0.80f else 0.76f)
            paint.color = acInt
            paint.alpha = ctaAlpha
            canvas.drawRoundRect((w - cw2) / 2f, cy - cf, (w + cw2) / 2f, cy + cf, cf, cf, paint)
            paint.color = bgInt
            paint.alpha = ctaAlpha
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(project.cta, w / 2f, cy - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f, paint)
        }
    }

    private fun drawClassicTextWithFx(
        canvas: Canvas,
        paint: Paint,
        word: String,
        x: Float,
        y: Float,
        fs: Float,
        bgColor: Int,
        tfx: String
    ) {
        when (tfx) {
            "shadow" -> paint.setShadowLayer(fs * 0.15f, 0f, fs * 0.06f, Color.argb(140, 0, 0, 0))
            "glow" -> paint.setShadowLayer(fs * 0.45f, 0f, 0f, paint.color)
            "outline" -> {
                val origColor = paint.color
                val origAlpha = paint.alpha
                paint.style = Paint.Style.STROKE
                paint.strokeJoin = Paint.Join.ROUND
                paint.strokeWidth = fs * 0.12f
                paint.color = bgColor
                paint.alpha = origAlpha
                canvas.drawText(word, x, y, paint)
                paint.style = Paint.Style.FILL
                paint.color = origColor
                paint.alpha = origAlpha
            }
            else -> paint.clearShadowLayer()
        }
        canvas.drawText(word, x, y, paint)
        paint.clearShadowLayer()
    }

    private fun drawClassicPattern(canvas: Canvas, patIdx: Int, w: Float, h: Float, acColor: Int, t: Float) {
        val k = ((patIdx % 4) + 4) % 4
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = acColor
            alpha = 26
        }
        when (k) {
            0 -> {
                p.style = Paint.Style.FILL
                for (n in 0 until 5) {
                    val cx = w * ((n * 0.27f + t * 0.02f) % 1.2f)
                    val cy = h * (0.2f + n * 0.17f)
                    canvas.drawCircle(cx, cy, w * 0.06f + n * 8f, p)
                }
            }
            1 -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 40f
                val off = (t * 30f) % (w * 0.2f)
                for (n in -3 until 9) {
                    canvas.drawLine(n * w * 0.2f + off, 0f, n * w * 0.2f - w * 0.5f + off, h, p)
                }
            }
            2 -> {
                p.style = Paint.Style.FILL
                var x = 0f
                while (x < w) {
                    var y = 0f
                    while (y < h) {
                        val r = 4f + 2f * sin(t + x + y)
                        canvas.drawCircle(x + (t * 10f) % 60f, y, r, p)
                        y += 60f
                    }
                    x += 60f
                }
            }
            else -> {
                p.shader = LinearGradient(0f, 0f, 0f, h, acColor, Color.TRANSPARENT, Shader.TileMode.CLAMP)
                p.alpha = 40
                canvas.drawRect(0f, 0f, w, h * (0.5f + 0.1f * sin(t)), p)
            }
        }
    }

    private fun drawClassicTemplateLayout(
        canvas: Canvas,
        paint: Paint,
        lay: String,
        sc: MotionScene,
        w: Float,
        h: Float,
        fs: Float,
        alphaInt: Int,
        bgInt: Int,
        fgInt: Int,
        acInt: Int,
        lt: Float
    ) {
        val tx = TextSplitting.clean(sc.text)
        val e = easeOutCubic(min(1f, lt / 0.6f))
        paint.textAlign = Paint.Align.CENTER

        fun fitText(str: String, mx: Float, startSz: Float) {
            var sz = startSz
            paint.textSize = sz
            while (paint.measureText(str) > mx && sz > 20f) {
                sz -= 4f
                paint.textSize = sz
            }
        }

        fun drawWrapped(str: String, mx: Float, sz: Float, yStart: Float, col: Int) {
            paint.textSize = sz
            paint.color = col
            paint.alpha = alphaInt
            val words = str.split(Regex("\\s+"))
            var ln = ""
            val ls = mutableListOf<String>()
            words.forEach { word ->
                val cand = if (ln.isEmpty()) word else "$ln $word"
                if (ln.isNotEmpty() && paint.measureText(cand) > mx) {
                    ls += ln
                    ln = word
                } else ln = cand
            }
            if (ln.isNotEmpty()) ls += ln
            ls.forEachIndexed { k, line ->
                canvas.drawText(line, w / 2f, yStart + k * sz * 1.4f, paint)
            }
        }

        when (lay) {
            "question" -> {
                paint.color = acInt
                paint.alpha = (alphaInt * 0.18f).roundToInt()
                paint.textSize = w * 0.9f * (1f + 0.03f * sin(lt * 3f))
                canvas.drawText("?", w / 2f, h * 0.55f, paint)
                drawWrapped(tx.replace("?", "").replace("？", "") + "?", w * 0.8f, fs, h * 0.44f, fgInt)
            }
            "stat" -> {
                val m = Regex("[০-৯0-9][০-৯0-9,]*").find(tx)
                val isBn = m != null && Regex("[০-৯]").containsMatchIn(m.value)
                val rawNum = m?.value?.replace(",", "")?.let { TextSplitting.fromBanglaDigits(it).toDoubleOrNull() } ?: 0.0
                var v = (rawNum * e).roundToInt().toString()
                if (isBn) v = TextSplitting.toBanglaDigits(v)
                paint.textSize = fs * 2.8f
                paint.color = acInt
                paint.alpha = alphaInt
                canvas.drawText(v, w / 2f, h * 0.42f, paint)
                val rem = if (m != null) tx.replace(m.value, "").trim() else tx
                drawWrapped(rem, w * 0.8f, fs * 0.9f, h * 0.42f + fs * 1.6f, fgInt)
            }
            "list" -> {
                val items = tx.split("|").map { it.trim() }.filter { it.isNotEmpty() }
                val sz = (fs * 0.8f).roundToInt().toFloat()
                val gap = sz * 2.1f
                val y0 = h * 0.5f - (items.size - 1) * gap / 2f
                items.forEachIndexed { k, item ->
                    val a = ((lt - 0.35f * k) / 0.4f).coerceIn(0f, 1f)
                    val x = w * 0.12f + (1f - a) * 60f
                    val y = y0 + k * gap
                    val itemAlpha = (alphaInt * a).roundToInt()
                    paint.color = acInt
                    paint.alpha = itemAlpha
                    canvas.drawCircle(x, y, sz * 0.55f, paint)
                    paint.color = bgInt
                    paint.alpha = itemAlpha
                    paint.textSize = sz * 0.7f
                    paint.textAlign = Paint.Align.CENTER
                    val fm = paint.fontMetrics
                    canvas.drawText(TextSplitting.toBanglaDigits((k + 1).toString()), x, y - (fm.ascent + fm.descent) / 2f, paint)
                    paint.textAlign = Paint.Align.LEFT
                    paint.color = fgInt
                    paint.alpha = itemAlpha
                    fitText(item, w * 0.70f, sz)
                    canvas.drawText(item, x + sz * 0.9f, y - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f, paint)
                }
            }
            "quote" -> {
                paint.color = acInt
                paint.alpha = (alphaInt * e).roundToInt()
                paint.textSize = fs * 4f
                canvas.drawText("“", w / 2f, h * 0.34f, paint)
                drawWrapped(tx.replace("\"", "").replace("“", "").replace("”", ""), w * 0.78f, fs * 0.9f, h * 0.45f, fgInt)
                paint.color = acInt
                paint.alpha = alphaInt
                canvas.drawRect(w * 0.4f, h * 0.38f, w * 0.4f + w * 0.2f * e, h * 0.38f + 5f, paint)
            }
            "compare" -> {
                val parts = tx.split(Regex("\\||vs|বনাম", RegexOption.IGNORE_CASE)).map { it.trim() }.filter { it.isNotEmpty() }
                val tall = h > w
                listOf(0, 1).forEach { k ->
                    val a = ((lt - 0.4f * k) / 0.5f).coerceIn(0f, 1f)
                    val cw = if (tall) w * 0.84f else w * 0.40f
                    val ch = if (tall) h * 0.20f else h * 0.50f
                    val cx = if (tall) w * 0.08f else w * (0.07f + k * 0.46f)
                    val cy = if (tall) h * 0.30f + k * h * 0.26f else h * 0.25f
                    paint.color = if (k == 1) acInt else fgInt
                    paint.alpha = (alphaInt * a * 0.20f).roundToInt()
                    canvas.drawRoundRect(cx, cy, cx + cw, cy + ch, 20f, 20f, paint)
                    paint.alpha = (alphaInt * a).roundToInt()
                    fitText(parts.getOrNull(k) ?: "", cw * 0.9f, fs)
                    canvas.drawText(parts.getOrNull(k) ?: "", cx + cw / 2f, cy + ch / 2f, paint)
                }
                paint.color = acInt
                paint.alpha = alphaInt
                paint.textSize = fs * 0.7f
                canvas.drawText("VS", w / 2f, if (tall) h * 0.53f else h * 0.5f, paint)
            }
            "cta" -> {
                paint.color = acInt
                paint.alpha = (alphaInt * 0.20f).roundToInt()
                canvas.drawCircle(w / 2f, h * 0.45f, w * (0.3f + 0.04f * sin(lt * 4f)), paint)
                drawWrapped(tx, w * 0.8f, fs * 1.05f, h * 0.42f, fgInt)
            }
        }
    }

    private fun drawSubtitles(canvas: Canvas, w: Float, h: Float, project: MotionProject, slice: SceneSlice) {
        val sc = slice.scene
        val rawTx = TextSplitting.clean(sc.vt.ifBlank { if (project.autoSub) sc.text else "" })
        if (rawTx.isBlank()) return
        val ws = rawTx.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (ws.isEmpty()) return

        val wt = computeWordTimings(sc, ws)
        val ai = wt.count { it <= slice.localTime } - 1
        val st = project.substyle
        if (st == "pop" && ai < 0) return

        val szMul = project.subSize.coerceIn(60, 150) / 100f
        val tf = Typeface.create(assets.typefaceFor(project.font), Typeface.BOLD)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf }

        if (st in setOf("reel", "box", "karaoke", "pop")) {
            val baseFs = (min(w, h) * 0.088f * szMul).roundToInt().toFloat()
            val fs = if (st == "pop") baseFs * 1.45f else baseFs
            paint.textSize = fs
            val cs = if (st == "pop") 1 else 4
            val ci = max(0, ai) / cs
            val indices = (ci * cs until min(ws.size, ci * cs + cs)).toList()
            val sp = paint.measureText(" ")
            val mx = w * 0.86f
            val lines = mutableListOf<Pair<List<Pair<Int, Float>>, Float>>()
            var cl = mutableListOf<Pair<Int, Float>>()
            var cw = 0f
            indices.forEach { j ->
                val mw = paint.measureText(ws[j])
                if (cw + mw > mx && cl.isNotEmpty()) {
                    lines += cl.toList() to (cw - sp)
                    cl = mutableListOf()
                    cw = 0f
                }
                cl += j to mw
                cw += mw + sp
            }
            if (cl.isNotEmpty()) lines += cl.toList() to (cw - sp)

            val lh = fs * 1.3f
            val cy = h * (if (project.subPos == "mid") 0.56f else if (h > w) 0.76f else 0.82f)
            val y0 = cy - (lines.size - 1) * lh / 2f
            val yellow = Color.parseColor("#FFD60A")
            val palette = listOf("#FFD60A", "#00E5FF", "#FF4D8D", "#7CFF6B").map { Color.parseColor(it) }
            val fm = paint.fontMetrics
            val vOff = -(fm.ascent + fm.descent) / 2f

            lines.forEachIndexed { li, (lineWords, lineW) ->
                var x = (w - lineW) / 2f
                val y = y0 + li * lh
                lineWords.forEach { (j, mw) ->
                    val act = j == ai
                    val done = j < ai
                    val tw = slice.localTime - (wt.getOrNull(j) ?: 0f)
                    val nx = (wt.getOrNull(j + 1) ?: (slice.dur - 0.2f)) - (wt.getOrNull(j) ?: 0f)

                    canvas.save()
                    if (act && (st == "reel" || st == "pop") && tw in 0f..0.16f) {
                        val k = 1f + 0.22f * sin((tw / 0.16f).coerceIn(0f, 1f) * PI.toFloat())
                        canvas.scale(k, k, x + mw / 2f, y)
                    }
                    paint.textAlign = Paint.Align.LEFT
                    if (st == "box" && act) {
                        paint.style = Paint.Style.FILL
                        paint.color = yellow
                        canvas.drawRoundRect(x - fs * 0.22f, y - fs * 0.62f, x + mw + fs * 0.22f, y + fs * 0.62f, fs * 0.3f, fs * 0.3f, paint)
                        paint.color = Color.parseColor("#111111")
                        canvas.drawText(ws[j], x, y + vOff, paint)
                    } else if (st == "karaoke") {
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = fs * 0.2f
                        paint.strokeJoin = Paint.Join.ROUND
                        paint.color = Color.argb(230, 0, 0, 0)
                        canvas.drawText(ws[j], x, y + vOff, paint)
                        paint.style = Paint.Style.FILL
                        paint.color = Color.argb(204, 255, 255, 255)
                        canvas.drawText(ws[j], x, y + vOff, paint)
                        val fr = when {
                            done -> 1f
                            act -> (tw / max(0.15f, nx)).coerceIn(0f, 1f)
                            else -> 0f
                        }
                        if (fr > 0f) {
                            canvas.save()
                            canvas.clipRect(x - 2f, y - fs, x + (mw + 4f) * fr, y + fs)
                            paint.color = yellow
                            canvas.drawText(ws[j], x, y + vOff, paint)
                            canvas.restore()
                        }
                    } else {
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = fs * 0.2f
                        paint.strokeJoin = Paint.Join.ROUND
                        paint.color = Color.argb(230, 0, 0, 0)
                        canvas.drawText(ws[j], x, y + vOff, paint)
                        paint.style = Paint.Style.FILL
                        paint.color = if (st == "pop") palette[max(0, ai) % palette.size] else if (act) yellow else Color.WHITE
                        canvas.drawText(ws[j], x, y + vOff, paint)
                    }
                    canvas.restore()
                    x += mw + sp
                }
            }
        } else {
            val fs = (min(w, h) * 0.048f * szMul).roundToInt().toFloat()
            paint.textSize = fs
            val pl = st == "pill"
            val sp = paint.measureText(" ")
            val mx = w * 0.86f
            val lines = mutableListOf<Pair<List<Triple<String, Int, Float>>, Float>>()
            var cl = mutableListOf<Triple<String, Int, Float>>()
            var cw = 0f
            ws.forEachIndexed { j, word ->
                val mw = paint.measureText(word)
                if (cw + mw > mx && cl.isNotEmpty()) {
                    lines += cl.toList() to (cw - sp)
                    cl = mutableListOf()
                    cw = 0f
                }
                cl += Triple(word, j, mw)
                cw += mw + sp
            }
            if (cl.isNotEmpty()) lines += cl.toList() to (cw - sp)

            val lh = fs * 1.4f
            val bw = (lines.maxOfOrNull { it.second } ?: 0f) + fs
            val bh = lines.size * lh + fs * 0.4f
            val by = h * (if (project.subPos == "mid") 0.56f else 0.80f) - bh / 2f
            val rad = if (pl) min(bh / 2f, fs * 1.2f) else fs * 0.4f
            paint.style = Paint.Style.FILL
            paint.color = if (pl) Color.argb(247, 255, 255, 255) else Color.argb(200, 0, 0, 0)
            canvas.drawRoundRect((w - bw) / 2f, by, (w + bw) / 2f, by + bh, rad, rad, paint)

            paint.textAlign = Paint.Align.LEFT
            val fm = paint.fontMetrics
            val vOff = -(fm.ascent + fm.descent) / 2f
            lines.forEachIndexed { li, (lineWords, lw) ->
                var x = (w - lw) / 2f
                val y = by + fs * 0.2f + lh * (li + 0.5f) + vOff
                lineWords.forEach { (word, j, mw) ->
                    paint.color = when {
                        j == ai -> Color.parseColor(if (pl) "#C2410C" else "#FFD60A")
                        pl -> Color.parseColor("#111827")
                        else -> Color.WHITE
                    }
                    canvas.drawText(word, x, y, paint)
                    x += mw + sp
                }
            }
        }
    }

    private fun computeWordTimings(sc: MotionScene, words: List<String>): List<Float> {
        sc.wt?.let { if (it.size == words.size) return it }
        val d = sc.dur.coerceAtLeast(1f)
        val s0 = 0.1f
        val s1 = max(0.6f, d - 0.3f)
        val weights = words.map { it.length + 1.5f }
        val tot = weights.sum().coerceAtLeast(1f)
        var acc = 0f
        return words.mapIndexed { i, _ ->
            val t = s0 + (s1 - s0) * acc / tot
            acc += weights[i]
            t
        }
    }

    private fun drawParticles(canvas: Canvas, w: Float, h: Float, project: MotionProject, slice: SceneSlice, t: Float) {
        val o = project.ptc
        val u = min(w, h) / 1080f
        val sz = o.size / 100f * u
        val sp = o.speed / 100f
        val env = if (o.whenMode == "scene") {
            val lt = slice.localTime
            (lt / 0.15f).coerceIn(0f, 1f) * (1f - (lt - 1.4f) / 0.7f).coerceIn(0f, 1f)
        } else 1f
        if (env <= 0f) return

        val confCols = listOf("#FFD60A", "#FF4D8D", "#00E5FF", "#7CFF6B", "#A78BFA", "#FF8A3D").map { Color.parseColor(it) }
        val petCols = listOf("#FFC1D6", "#FF9FC0", "#FFE3EC", "#FFB3CF").map { Color.parseColor(it) }
        val hrtCols = listOf("#FF4D6D", "#FF758F", "#FF9AB0", "#E11D48").map { Color.parseColor(it) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun R(i: Int, k: Int): Float {
            val x = sin(i * 127.1 + k * 311.7) * 43758.5453
            return (x - floor(x)).toFloat()
        }

        for (i in 0 until o.n.coerceIn(5, 160)) {
            val x0 = R(i, 2) * w
            val life = when (o.type) {
                "confetti" -> 4f + R(i, 3) * 3f
                "petals" -> 6f + R(i, 3) * 4f
                "snow" -> 7f + R(i, 3) * 6f
                "sparkle" -> 1.6f + R(i, 3) * 1.8f
                "hearts" -> 5f + R(i, 3) * 4f
                "bubbles" -> 6f + R(i, 3) * 5f
                "embers" -> 3f + R(i, 3) * 3f
                "rain" -> 0.7f + R(i, 3) * 0.5f
                else -> 5f
            }
            val ph = (((t * sp / life + R(i, 1)) % 1f) + 1f) % 1f

            canvas.save()
            when (o.type) {
                "confetti" -> {
                    val x = x0 + sin(ph * 12.57f + i) * 40f * u
                    val y = -40f + ph * (h + 80f)
                    val pw = (14f + R(i, 4) * 14f) * sz
                    var al = env * (ph * 8f).coerceIn(0f, 1f) * ((1f - ph) * 8f).coerceIn(0f, 1f)
                    if (project.sub && y > h * 0.7f) al *= 0.35f
                    canvas.translate(x, y)
                    canvas.rotate(Math.toDegrees((ph * 20f + i).toDouble()).toFloat())
                    canvas.scale(1f, cos(ph * 30f + i))
                    paint.style = Paint.Style.FILL
                    paint.color = confCols[i % confCols.size]
                    paint.alpha = (al * 255f).roundToInt().coerceIn(0, 255)
                    canvas.drawRect(-pw / 2f, -pw / 4f, pw / 2f, pw / 4f, paint)
                }
                "petals" -> {
                    val x = x0 + sin(ph * 9.4f + i) * 70f * u
                    val y = -40f + ph * (h + 80f)
                    val pw = (12f + R(i, 4) * 12f) * sz
                    var al = env * 0.9f * ((1f - ph) * 8f).coerceIn(0f, 1f)
                    if (project.sub && y > h * 0.7f) al *= 0.35f
                    canvas.translate(x, y)
                    canvas.rotate(Math.toDegrees((sin(ph * 8f + i) * 1.2f + ph * 4f).toDouble()).toFloat())
                    paint.style = Paint.Style.FILL
                    paint.color = petCols[i % petCols.size]
                    paint.alpha = (al * 255f).roundToInt().coerceIn(0, 255)
                    canvas.drawOval(-pw, -pw * 0.55f, pw, pw * 0.55f, paint)
                }
                "snow" -> {
                    val x = x0 + sin(ph * 18.8f + i) * 30f * u
                    val y = -20f + ph * (h + 40f)
                    var al = env * (0.45f + 0.5f * R(i, 5)) * ((1f - ph) * 8f).coerceIn(0f, 1f)
                    if (project.sub && y > h * 0.7f) al *= 0.35f
                    paint.style = Paint.Style.FILL
                    paint.color = Color.WHITE
                    paint.alpha = (al * 255f).roundToInt().coerceIn(0, 255)
                    canvas.drawCircle(x, y, (3f + R(i, 4) * 7f) * sz, paint)
                }
                "sparkle" -> {
                    val x = x0
                    val y = R(i, 5) * h
                    val tw = sin(ph * PI.toFloat())
                    val s = (10f + R(i, 4) * 26f) * sz * tw
                    var al = env * tw
                    if (project.sub && y > h * 0.7f) al *= 0.35f
                    canvas.translate(x, y)
                    canvas.rotate(Math.toDegrees((ph * 1.5f).toDouble()).toFloat())
                    paint.style = Paint.Style.FILL
                    paint.color = if (i % 3 != 0) Color.parseColor("#FFE680") else Color.WHITE
                    paint.alpha = (al * 255f).roundToInt().coerceIn(0, 255)
                    val spPath = Path().apply {
                        moveTo(0f, -s); quadTo(0f, 0f, s, 0f)
                        quadTo(0f, 0f, 0f, s); quadTo(0f, 0f, -s, 0f); quadTo(0f, 0f, 0f, -s); close()
                    }
                    canvas.drawPath(spPath, paint)
                }
                "hearts" -> {
                    val x = x0 + sin(ph * 9.4f + i) * 35f * u
                    val y = h + 40f - ph * (h + 80f)
                    val s = (14f + R(i, 4) * 22f) * sz
                    var al = env * sin(ph * PI.toFloat()) * 0.9f
                    if (project.sub && y > h * 0.7f) al *= 0.35f
                    canvas.translate(x, y)
                    canvas.rotate(Math.toDegrees((sin(ph * 6f + i) * 0.3f).toDouble()).toFloat())
                    paint.style = Paint.Style.FILL
                    paint.color = hrtCols[i % hrtCols.size]
                    paint.alpha = (al * 255f).roundToInt().coerceIn(0, 255)
                    val hp = Path().apply {
                        moveTo(0f, s * 0.35f)
                        cubicTo(-s * 1.1f, -s * 0.35f, -s * 0.45f, -s * 1.05f, 0f, -s * 0.5f)
                        cubicTo(s * 0.45f, -s * 1.05f, s * 1.1f, -s * 0.35f, 0f, s * 0.35f)
                        close()
                    }
                    canvas.drawPath(hp, paint)
                }
                "bubbles" -> {
                    val x = x0 + sin(ph * 12f + i) * 25f * u
                    val y = h + 40f - ph * (h + 80f)
                    val r = (8f + R(i, 4) * 26f) * sz
                    var al = env * sin(ph * PI.toFloat()) * 0.85f
                    if (project.sub && y > h * 0.7f) al *= 0.35f
                    paint.style = Paint.Style.FILL
                    paint.color = Color.argb((al * 25f).roundToInt(), 255, 255, 255)
                    canvas.drawCircle(x, y, r, paint)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = max(1f, 2f * sz)
                    paint.color = Color.argb((al * 190f).roundToInt(), 255, 255, 255)
                    canvas.drawCircle(x, y, r, paint)
                }
                "embers" -> {
                    val x = x0 + sin(ph * 14f + i) * 28f * u
                    val y = h + 20f - ph * (h * 0.9f)
                    val r = (2f + R(i, 4) * 5f) * sz * (1f - ph * 0.7f)
                    var al = env * (1f - ph) * (ph * 10f).coerceIn(0f, 1f)
                    if (project.sub && y > h * 0.7f) al *= 0.35f
                    paint.style = Paint.Style.FILL
                    paint.color = Color.parseColor(if (ph < 0.4f) "#FFD23F" else if (ph < 0.7f) "#FF8A1F" else "#FF4D1F")
                    paint.alpha = (al * 64f).roundToInt().coerceIn(0, 255)
                    canvas.drawCircle(x, y, r * 2.2f, paint)
                    paint.alpha = (al * 255f).roundToInt().coerceIn(0, 255)
                    canvas.drawCircle(x, y, r, paint)
                }
                "rain" -> {
                    val x = x0 + ph * h * 0.22f - h * 0.08f
                    val y = -60f + ph * (h + 120f)
                    val len = (34f + R(i, 4) * 30f) * sz
                    var al = env * 0.55f
                    if (project.sub && y > h * 0.7f) al *= 0.35f
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = max(1f, 2f * sz)
                    paint.color = Color.argb((al * 255f).roundToInt(), 190, 215, 255)
                    canvas.drawLine(x, y, x - len * 0.22f, y + len, paint)
                }
            }
            canvas.restore()
        }
    }

    private fun drawDeco(canvas: Canvas, w: Float, h: Float, col: Int, t: Float, deco: String) {
        val u = min(w, h)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = col
            strokeCap = Paint.Cap.ROUND
        }
        when (deco) {
            "frame" -> {
                p.style = Paint.Style.STROKE; p.alpha = 190; p.strokeWidth = max(2f, u * 0.006f)
                canvas.drawRect(u * 0.04f, u * 0.04f, w - u * 0.04f, h - u * 0.04f, p)
            }
            "dframe" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = max(2f, u * 0.005f)
                p.alpha = 180; canvas.drawRect(u * 0.035f, u * 0.035f, w - u * 0.035f, h - u * 0.035f, p)
                p.alpha = 90; canvas.drawRect(u * 0.055f, u * 0.055f, w - u * 0.055f, h - u * 0.055f, p)
            }
            "corners" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = max(3f, u * 0.01f); p.alpha = 230
                val a = u * 0.05f; val l = u * 0.13f
                listOf(listOf(a, a, 1f, 1f), listOf(w - a, a, -1f, 1f), listOf(a, h - a, 1f, -1f), listOf(w - a, h - a, -1f, -1f)).forEach { (x, y, sx, sy) ->
                    val path = Path().apply { moveTo(x + l * sx, y); lineTo(x, y); lineTo(x, y + l * sy) }
                    canvas.drawPath(path, p)
                }
            }
            "topbar" -> {
                p.style = Paint.Style.FILL; p.alpha = 240; canvas.drawRect(0f, 0f, w, h * 0.012f, p)
                p.alpha = 200; canvas.drawRect(0f, h - h * 0.007f, w * ((t * 0.12f) % 1f), h, p)
            }
            "sidebar" -> {
                p.style = Paint.Style.FILL
                p.alpha = 230; canvas.drawRect(0f, 0f, w * 0.025f, h, p)
                p.alpha = 102; canvas.drawRect(w * 0.04f, h * 0.06f, w * 0.046f, h * 0.94f, p)
            }
            "vig" -> {
                p.style = Paint.Style.FILL
                p.shader = RadialGradient(w / 2f, h / 2f, max(w, h) * 0.75f, Color.TRANSPARENT, Color.argb(153, 0, 0, 0), Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, w, h, p)
            }
            "letter" -> {
                p.style = Paint.Style.FILL; p.color = Color.BLACK; p.alpha = 255
                canvas.drawRect(0f, 0f, w, h * 0.085f, p)
                canvas.drawRect(0f, h * 0.915f, w, h, p)
            }
            "scan" -> {
                p.style = Paint.Style.FILL; p.alpha = 18
                var y = 0f; while (y < h) { canvas.drawRect(0f, y, w, y + 1.5f, p); y += 6f }
                p.alpha = 22; val sy = (t * 140f) % h; canvas.drawRect(0f, sy, w, sy + h * 0.035f, p)
            }
            "grid" -> {
                p.style = Paint.Style.STROKE; p.alpha = 22; p.strokeWidth = 1.5f
                val n = w / 10f
                var x = 0f; while (x < w) { canvas.drawLine(x, 0f, x, h, p); x += n }
                var y = (t * 10f) % n; while (y < h) { canvas.drawLine(0f, y, w, y, p); y += n }
            }
            "diag" -> {
                p.style = Paint.Style.FILL; p.alpha = 235
                val p1 = Path().apply { moveTo(w, 0f); lineTo(w - u * 0.24f, 0f); lineTo(w, u * 0.24f); close() }
                canvas.drawPath(p1, p)
                p.alpha = 128
                val p2 = Path().apply { moveTo(0f, h); lineTo(u * 0.14f, h); lineTo(0f, h - u * 0.14f); close() }
                canvas.drawPath(p2, p)
            }
            "dots" -> {
                p.style = Paint.Style.FILL
                for (i in 0 until 7) {
                    p.alpha = ((0.55f + 0.4f * sin(t * 3f + i)) * 255).roundToInt().coerceIn(0, 255)
                    canvas.drawCircle(w / 2f + (i - 3) * u * 0.05f, h * 0.955f, u * 0.012f + u * 0.004f * sin(t * 3f + i), p)
                }
            }
            "wave" -> {
                p.style = Paint.Style.FILL
                for ((alpha, mul) in listOf(56 to 1f, 30 to -0.8f)) {
                    p.alpha = alpha
                    val path = Path().apply {
                        moveTo(0f, h)
                        var x = 0f
                        while (x <= w) {
                            lineTo(x, h * 0.94f + sin(x / w * 6f + t * 2f * mul) * h * 0.012f)
                            x += 12f
                        }
                        lineTo(w, h); close()
                    }
                    canvas.drawPath(path, p)
                }
            }
            "ring" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = max(2f, u * 0.006f)
                val pulse = sin(t * 2f) * u * 0.01f
                p.alpha = 153; canvas.drawCircle(w * 0.88f, h * 0.09f, u * 0.06f + pulse, p)
                p.alpha = 77; canvas.drawCircle(w * 0.88f, h * 0.09f, u * 0.095f - pulse, p)
                p.alpha = 128; canvas.drawCircle(w * 0.10f, h * 0.93f, u * 0.04f + pulse, p)
            }
            "lower" -> {
                p.style = Paint.Style.FILL
                val prog = min(1f, (t % 6f) / 0.8f)
                p.alpha = 242; canvas.drawRect(w * 0.06f, h * 0.905f, w * 0.06f + w * 0.5f * prog, h * 0.913f, p)
                p.alpha = 153; canvas.drawRect(w * 0.06f, h * 0.92f, w * 0.06f + w * 0.14f * prog, h * 0.925f, p)
            }
        }
    }

    private fun renderTransition(
        canvas: Canvas,
        a: Bitmap,
        b: Bitmap,
        width: Int,
        height: Int,
        kind: String,
        p: Float,
        seed: Int
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val m = min(w, h) / 720f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        fun drawCentered(bmp: Bitmap, sc: Float, rotDeg: Float, alpha: Float) {
            canvas.save()
            canvas.translate(w / 2f, h / 2f)
            if (rotDeg != 0f) canvas.rotate(rotDeg)
            canvas.scale(sc, sc)
            paint.alpha = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
            canvas.drawBitmap(bmp, -w / 2f, -h / 2f, paint)
            canvas.restore()
            paint.alpha = 255
        }

        fun drawBlurred(bmp: Bitmap, px: Float, alpha: Float) {
            if (px < 1f) {
                paint.alpha = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
                canvas.drawBitmap(bmp, 0f, 0f, paint)
                paint.alpha = 255
                return
            }
            val s = max(0.04f, 1f / (1f + px * 0.45f))
            val bw = max(8, (w * s).roundToInt())
            val bh = max(8, (h * s).roundToInt())
            val tmp = ensureBitmap(blurTemp, bw, bh).also { blurTemp = it }
            Canvas(tmp).drawBitmap(bmp, null, RectF(0f, 0f, bw.toFloat(), bh.toFloat()), paint)
            paint.alpha = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
            canvas.drawBitmap(tmp, null, RectF(0f, 0f, w, h), paint)
            paint.alpha = 255
        }

        when (kind) {
            "fadein", "fadeout" -> {
                canvas.drawBitmap(b, 0f, 0f, paint)
                paint.color = Color.BLACK
                paint.alpha = ((1f - easeSmooth(p)) * 255).roundToInt()
                canvas.drawRect(0f, 0f, w, h, paint)
            }
            "dissolve" -> {
                canvas.drawBitmap(a, 0f, 0f, paint)
                paint.alpha = (easeSmooth(p) * 255).roundToInt()
                canvas.drawBitmap(b, 0f, 0f, paint)
            }
            "zoom" -> {
                val e = easeSmooth(p)
                drawCentered(a, 1f + 0.55f * e, 0f, 1f)
                drawCentered(b, 1.4f - 0.4f * e, 0f, e)
            }
            "swl" -> {
                val e = easeInOutCubic(p)
                canvas.drawBitmap(a, -w * e, 0f, paint)
                canvas.drawBitmap(b, w * (1f - e), 0f, paint)
            }
            "swr" -> {
                val e = easeInOutCubic(p)
                canvas.drawBitmap(a, w * e, 0f, paint)
                canvas.drawBitmap(b, -w * (1f - e), 0f, paint)
            }
            "slu" -> {
                val e = easeInOutCubic(p)
                canvas.drawBitmap(a, 0f, -h * 0.28f * e, paint)
                paint.color = Color.argb((0.45f * e * 255).roundToInt(), 0, 0, 0)
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.alpha = 255
                canvas.drawBitmap(b, 0f, h * (1f - e), paint)
            }
            "sld" -> {
                val e = easeInOutCubic(p)
                canvas.drawBitmap(a, 0f, h * 0.28f * e, paint)
                paint.color = Color.argb((0.45f * e * 255).roundToInt(), 0, 0, 0)
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.alpha = 255
                canvas.drawBitmap(b, 0f, -h * (1f - e), paint)
            }
            "flash" -> {
                val up = p < 0.5f
                canvas.drawBitmap(if (up) a else b, 0f, 0f, paint)
                val al = if (up) easeSmooth(p * 2f) else 1f - easeSmooth((p - 0.5f) * 2f)
                paint.color = Color.WHITE
                paint.alpha = (min(1f, al * 1.05f) * 255).roundToInt()
                canvas.drawRect(0f, 0f, w, h, paint)
            }
            "blur" -> {
                val e = easeSmooth(p)
                val px = 46f * m
                drawBlurred(a, px * e, 1f)
                drawBlurred(b, px * (1f - e), e)
            }
            "spin" -> {
                val e = easeSmooth(p)
                canvas.drawColor(Color.BLACK)
                drawCentered(a, 1f + 1.1f * e, e * 108f, 1f)
                drawCentered(b, 1f + 1.1f * (1f - e), -(1f - e) * 108f, e)
            }
            "glitch" -> {
                val e = easeSmooth(p)
                val g = sin(PI.toFloat() * p)
                canvas.drawBitmap(if (p < 0.5f) a else b, 0f, 0f, paint)
                for (j in 0 until 12) {
                    val y = hashSin(seed * 7 + j) * h
                    val hh = (0.02f + hashSin(seed * 11 + j + 3) * 0.1f) * h
                    val dx = (hashSin(seed * 13 + j + 5) - 0.5f) * w * 0.35f * g
                    val srcBmp = if (hashSin(seed * 17 + j + 9) < e) b else a
                    canvas.drawBitmap(srcBmp, Rect(0, y.toInt(), width, (y + hh).toInt().coerceAtMost(height)), RectF(dx, y, dx + w, y + hh), paint)
                }
                for (s in 0 until 4) {
                    paint.color = if (s % 2 == 0) Color.argb(102, 255, 45, 149) else Color.argb(102, 0, 229, 255)
                    val sy = hashSin(seed * 19 + s) * h
                    val sh = (2f + hashSin(seed * 23 + s) * 6f) * m * g + 1f
                    canvas.drawRect(0f, sy, w, sy + sh, paint)
                }
            }
            "whip" -> {
                val e = easeInOutCubic(p)
                val o = e * w
                val span = w * 0.22f * sin(PI.toFloat() * p) + 1f
                canvas.drawBitmap(a, -o, 0f, paint)
                canvas.drawBitmap(b, w - o, 0f, paint)
                for (j in 0 until 6) {
                    val sh = (j / 5f - 0.5f) * span
                    paint.alpha = (255 * 0.4f / (j + 1)).roundToInt()
                    canvas.drawBitmap(a, -o + sh, 0f, paint)
                    canvas.drawBitmap(b, w - o + sh, 0f, paint)
                }
            }
            "match" -> {
                val up = p < 0.5f
                val q = if (up) easeSmooth(p / 0.5f) else 1f - easeSmooth((p - 0.5f) / 0.5f)
                val s = 1f + 0.32f * q
                val img = if (up) a else b
                drawCentered(img, s, 0f, 1f)
                val fl = max(0f, 1f - abs(p - 0.5f) / 0.07f)
                if (fl > 0f) {
                    paint.color = Color.WHITE
                    paint.alpha = (fl * 0.22f * 255).roundToInt()
                    canvas.drawRect(0f, 0f, w, h, paint)
                }
            }
            "cine" -> {
                val bar = min(h * 0.14f, max(h * 0.075f, (h - w / 2.39f) / 2f))
                val k = when {
                    p < 0.4f -> easeSmooth(p / 0.4f)
                    p < 0.62f -> 1f
                    else -> 1f - easeSmooth((p - 0.62f) / 0.38f)
                }
                val up = p < 0.5f
                val sc = if (up) 1f + 0.05f * easeSmooth(p / 0.5f) else 1.05f - 0.05f * easeSmooth((p - 0.5f) / 0.5f)
                drawCentered(if (up) a else b, sc, 0f, 1f)
                paint.color = Color.BLACK
                canvas.drawRect(0f, 0f, w, bar * k, paint)
                canvas.drawRect(0f, h - bar * k, w, h, paint)
            }
            "light" -> {
                val e = easeSmooth(p)
                val g = sin(PI.toFloat() * p).pow(1.4f)
                canvas.drawBitmap(a, 0f, 0f, paint)
                paint.alpha = (e * 255).roundToInt()
                canvas.drawBitmap(b, 0f, 0f, paint)
                paint.alpha = 255
                paint.shader = RadialGradient(
                    w * (0.15f + 0.7f * p), h * 0.4f, max(w, h) * 0.8f,
                    intArrayOf(
                        Color.argb((128 * g).roundToInt(), 255, 205, 140),
                        Color.argb((52 * g).roundToInt(), 255, 150, 70),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, paint)
            }
            "morph" -> {
                val e = easeSmooth(p)
                val g = sin(PI.toFloat() * p)
                val px = 18f * m * g
                canvas.drawColor(Color.BLACK)
                drawBlurred(a, px, 1f)
                drawBlurred(b, px, e)
            }
            else -> {
                canvas.drawBitmap(a, 0f, 0f, paint)
                paint.alpha = (easeSmooth(p) * 255).roundToInt()
                canvas.drawBitmap(b, 0f, 0f, paint)
            }
        }
    }

    fun hitTestElement(
        project: MotionProject,
        sceneIndex: Int,
        canvasX: Float,
        canvasY: Float,
        canvasW: Int,
        canvasH: Int
    ): Spec4Element? {
        val sc = project.scenes.getOrNull(sceneIndex) ?: return null
        val els = sc.el ?: return null
        val stageRatio = StageRatio.fromCode(project.stage.ifBlank { project.ratio })
        val k = min(canvasW.toFloat() / stageRatio.stageW, canvasH.toFloat() / stageRatio.stageH)
        val ox = (canvasW - stageRatio.stageW * k) / 2f
        val oy = (canvasH - stageRatio.stageH * k) / 2f
        val sx = (canvasX - ox) / k
        val sy = (canvasY - oy) / k
        for (j in els.indices.reversed()) {
            val el = els[j]
            val b = lastBounds[el.uid] ?: continue
            if (sx in b.left..b.right && sy in b.top..b.bottom) return el
        }
        return null
    }
}
