package com.example.engine

import android.content.Context
import android.graphics.*
import android.net.Uri
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.*
import com.example.parser.TextSplitting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.*

data class ElementBounds(val left: Float, val top: Float, val right: Float, val bottom: Float)

data class AnimTransform(
    val alpha: Float,
    val dx: Float,
    val dy: Float,
    val scale: Float,
    val rotRad: Float,
    val scaleX: Float,
    val progress: Float
)

data class StageLayoutInfo(val ox: Float = 0f, val oy: Float = 0f, val k: Float = 1f)

class StudioAssetCache(private val context: Context) {
    private val bitmaps = ConcurrentHashMap<String, Bitmap>()
    private val loading = ConcurrentHashMap.newKeySet<String>()
    private val typefaces = ConcurrentHashMap<String, Typeface>()
    private val http = OkHttpClient()
    private val scope = CoroutineScope(Dispatchers.IO)

    fun typefaceFor(fontName: String?): Typeface {
        val key = fontName ?: "Hind Siliguri"
        typefaces[key]?.let { return it }
        val resId = when (key) {
            "Anek Bangla" -> R.font.anek_bangla
            "Noto Sans Bengali" -> R.font.noto_sans_bengali
            "Noto Serif Bengali" -> R.font.noto_serif_bengali
            "Baloo Da 2" -> R.font.baloo_da_2
            "Galada" -> R.font.galada
            "Tiro Bangla" -> R.font.tiro_bangla
            "Mukta" -> R.font.mukta
            "Atma" -> R.font.atma
            "Mina" -> R.font.mina
            else -> R.font.hind_siliguri
        }
        val tf = runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: Typeface.DEFAULT
        typefaces[key] = tf
        return tf
    }

    fun getBitmap(uriStr: String?, onLoaded: (() -> Unit)? = null): Bitmap? {
        if (uriStr.isNullOrBlank()) return null
        bitmaps[uriStr]?.let { if (!it.isRecycled) return it }
        if (loading.add(uriStr)) {
            scope.launch {
                val bmp = decodeBitmap(uriStr)
                if (bmp != null) {
                    bitmaps[uriStr] = bmp
                    onLoaded?.invoke()
                }
                loading.remove(uriStr)
            }
        }
        return null
    }

    fun preloadSync(uriStr: String?): Bitmap? {
        if (uriStr.isNullOrBlank()) return null
        bitmaps[uriStr]?.let { if (!it.isRecycled) return it }
        val bmp = decodeBitmap(uriStr)
        if (bmp != null) bitmaps[uriStr] = bmp
        return bmp
    }

    private fun decodeBitmap(uriStr: String): Bitmap? = runCatching {
        val bytes: ByteArray? = if (uriStr.startsWith("http://") || uriStr.startsWith("https://")) {
            val req = Request.Builder().url(uriStr).header("User-Agent", "BanglaMotionStudio/2.0").build()
            http.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.bytes() else null
            }
        } else {
            context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { it.readBytes() }
        }
        if (bytes == null || bytes.isEmpty()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        while (opts.outWidth / sample > 1280 || opts.outHeight / sample > 1280) sample *= 2
        val decOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decOpts)
    }.getOrNull()
}

object MotionDrawPrimitives {

    fun easeOutCubic(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return 1f - (1f - t).pow(3)
    }

    fun easeSmooth(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun easeInOutCubic(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3) / 2f
    }

    fun easeOutBack(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        val c = 1.70158f
        return 1f + (c + 1f) * (t - 1f).pow(3) + c * (t - 1f).pow(2)
    }

    fun easeBounce(xIn: Float): Float {
        var x = xIn.coerceIn(0f, 1f)
        val n = 7.5625f
        val d = 2.75f
        return when {
            x < 1f / d -> n * x * x
            x < 2f / d -> {
                x -= 1.5f / d
                n * x * x + 0.75f
            }
            x < 2.5f / d -> {
                x -= 2.25f / d
                n * x * x + 0.9375f
            }
            else -> {
                x -= 2.625f / d
                n * x * x + 0.984375f
            }
        }
    }

    fun hashSin(n: Int): Float {
        val x = sin(n * 127.1) * 43758.5453
        return (x - floor(x)).toFloat()
    }

    fun parseColor(token: String?, project: MotionProject, fallback: Int = Color.BLACK): Int {
        val c = when (token) {
            "bg" -> project.colors.bg
            "bg2" -> project.colors.bg2
            "ink" -> project.colors.ink
            "accent" -> project.colors.accent
            "accent2" -> project.colors.accent2
            "muted" -> project.colors.muted
            "good" -> project.colors.good
            else -> token
        } ?: return fallback
        return try {
            Color.parseColor(c)
        } catch (_: Exception) {
            fallback
        }
    }

    fun elementStartTime(e: Spec4Element, idx: Int): Float =
        e.syncAt ?: e.at ?: (idx * 0.18f)

    fun computeElementAnim(e: Spec4Element, lt: Float, idx: Int): AnimTransform {
        val fx = e.animIn.fx.ifBlank { "up" }
        val dur = e.animIn.dur.coerceAtLeast(0.05f)
        val p = ((lt - elementStartTime(e, idx)) / dur).coerceIn(0f, 1f)
        val q = easeOutCubic(p)
        val b = easeOutBack(p)
        var a = if (p > 0f) min(1f, p * 2.2f) else 0f
        var x = 0f
        var y = 0f
        var s = 1f
        var r = 0f
        var sx = 1f
        when (fx) {
            "up" -> y = (1f - q) * 60f
            "down" -> y = -(1f - q) * 60f
            "left" -> x = -(1f - q) * 140f
            "right" -> x = (1f - q) * 140f
            "pop" -> s = 0.5f + 0.5f * b
            "stamp" -> {
                s = if (p < 1f) 2.4f - 1.4f * b else 1f
                r = -(1f - q) * 0.2f
            }
            "zoom" -> s = 1.5f - 0.5f * q
            "drop" -> y = -(1f - b) * 200f
            "spin" -> {
                r = -(1f - q) * 6.283f
                s = 0.4f + 0.6f * q
            }
            "flip" -> {
                sx = max(0.03f, q)
                a = min(1f, p * 3f)
            }
            "bounce" -> {
                y = -(1f - easeBounce(p)) * 260f
                a = min(1f, p * 6f)
            }
            "tilt" -> {
                r = -(1f - b) * 0.35f
                s = 0.6f + 0.4f * b
            }
        }
        val outAt = e.animOut?.at
        if (outAt != null && e.animOut.fx.isBlank() && lt < 90f && lt > outAt) {
            a *= max(0f, 1f - (lt - outAt) / 0.3f)
        }
        return AnimTransform(a, x, y, s, r, sx, p)
    }

    fun drawSpec4Element(
        canvas: Canvas,
        e: Spec4Element,
        project: MotionProject,
        lt: Float,
        idx: Int,
        ox: Float,
        oy: Float,
        editMode: Boolean,
        assets: StudioAssetCache,
        boundsOut: MutableMap<String, ElementBounds>? = null,
        onImageLoaded: (() -> Unit)? = null
    ) {
        val animT = if (editMode) 99f else lt
        val anim = computeElementAnim(e, animT, idx)
        if (anim.alpha <= 0f || (e.hidden && !editMode)) return

        val floatY = if (e.floatAmp != 0f && !editMode) sin(lt * 2.2f + idx * 1.7f) * e.floatAmp else 0f
        val floatRot = if (e.floatAmp != 0f && !editMode) sin(lt * 1.6f + idx) * 0.015f else 0f
        val x = e.x + ox + anim.dx
        val y = e.y + oy + anim.dy + floatY
        val sc = e.scale * anim.scale
        val baseAlpha = (e.opacity ?: 1f) * if (e.hidden) 0.3f else 1f

        fun drawPass(gx: Float, gy: Float, al: Float): Pair<Float, Float>? {
            canvas.save()
            canvas.translate(x + gx, y + gy)
            canvas.rotate(e.rot + Math.toDegrees((anim.rotRad + floatRot).toDouble()).toFloat())
            canvas.scale(sc * anim.scaleX, sc)
            val passAlpha = (al * baseAlpha * 255f).roundToInt().coerceIn(0, 255)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = passAlpha }
            val halfSize = renderElementBody(
                canvas, paint, e, project, animT, idx, passAlpha, assets, onImageLoaded
            )
            canvas.restore()
            return halfSize
        }

        if (project.mblur && e.type !in setOf("video", "image") && anim.progress > 0f && anim.progress < 0.9f &&
            abs(anim.dx) + abs(anim.dy) > 8f
        ) {
            listOf(0.8f to 0.12f, 1.6f to 0.07f).forEach { (g, ga) ->
                drawPass(anim.dx * g, anim.dy * g, ga)
            }
        }

        val bb = drawPass(0f, 0f, anim.alpha)
        if (bb != null && ox == 0f && oy == 0f && boundsOut != null) {
            val hw = bb.first * sc
            val hh = bb.second * sc
            boundsOut[e.uid] = ElementBounds(x - hw, y - hh, x + hw, y + hh)
        }

        if (e.type == "rect" && e.children.isNotEmpty()) {
            canvas.save()
            if (e.clip) {
                val cw = (e.w ?: 400f) * sc
                val ch = (e.h ?: 240f) * sc
                val cr = (e.r ?: 28f) * sc
                val clipPath = Path().apply {
                    addRoundRect(x - cw / 2f, y - ch / 2f, x + cw / 2f, y + ch / 2f, cr, cr, Path.Direction.CW)
                }
                canvas.clipPath(clipPath)
            }
            e.children.forEachIndexed { j, child ->
                drawSpec4Element(canvas, child, project, animT, j + 1, x, y, editMode, assets, boundsOut, onImageLoaded)
            }
            canvas.restore()
        }
    }

    private fun renderElementBody(
        canvas: Canvas,
        paint: Paint,
        e: Spec4Element,
        project: MotionProject,
        lt: Float,
        idx: Int,
        alphaInt: Int,
        assets: StudioAssetCache,
        onImageLoaded: (() -> Unit)?
    ): Pair<Float, Float>? {
        val tf = assets.typefaceFor(e.font ?: project.font)
        paint.typeface = Typeface.create(tf, if ((e.weight ?: 700) >= 600) Typeface.BOLD else Typeface.NORMAL)

        fun applyShadow(hasShadow: Boolean) {
            if (hasShadow && project.shd && e.shadow != false) {
                paint.setShadowLayer(20f, 0f, 8f, Color.argb((alphaInt * 0.22f).roundToInt(), 0, 0, 0))
            } else {
                paint.clearShadowLayer()
            }
        }

        return when (e.type) {
            "text" -> drawTextElement(canvas, paint, e, project, alphaInt)
            "pill" -> {
                applyShadow(true)
                drawPill(canvas, paint, e, project, alphaInt, e.label ?: e.text ?: "", e.bg ?: "ink", e.size ?: 34f)
            }
            "button" -> {
                applyShadow(true)
                val pulse = 1f + 0.03f * sin(lt * 5f)
                canvas.scale(pulse, pulse)
                drawPill(canvas, paint, e, project, alphaInt, "${e.label ?: e.text ?: ""}  ›", e.bg ?: "accent", e.size ?: 40f)
            }
            "seal" -> drawSeal(canvas, paint, e, project, lt, alphaInt)
            "burst" -> {
                val r = e.r ?: 700f
                val n = 24
                paint.alpha = (alphaInt * (e.opacity ?: 0.12f)).roundToInt().coerceIn(0, 255)
                paint.color = parseColor(e.color ?: "accent2", project)
                paint.alpha = (alphaInt * (e.opacity ?: 0.12f)).roundToInt().coerceIn(0, 255)
                canvas.save()
                canvas.rotate(Math.toDegrees((lt * 0.05f).toDouble()).toFloat())
                for (k in 0 until n step 2) {
                    val startDeg = k * 360f / n
                    val sweepDeg = 360f / n
                    canvas.drawArc(-r, -r, r, r, startDeg, sweepDeg, true, paint)
                }
                canvas.restore()
                null
            }
            "icon3d" -> {
                val s = e.size ?: 150f
                applyShadow(true)
                paint.shader = LinearGradient(
                    0f, -s / 2f, 0f, s / 2f,
                    Color.WHITE, parseColor(e.bg ?: "#E3E8F5", project), Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(-s / 2f, -s / 2f, s / 2f, s / 2f, s * 0.26f, s * 0.26f, paint)
                paint.shader = null
                paint.clearShadowLayer()
                val iconChar = StudioPresets.ICON_MAP[e.name] ?: e.name ?: "⭐"
                paint.textSize = s * 0.56f
                paint.textAlign = Paint.Align.CENTER
                paint.color = Color.BLACK
                paint.alpha = alphaInt
                val fm = paint.fontMetrics
                canvas.drawText(iconChar, 0f, -(fm.ascent + fm.descent) / 2f, paint)
                (s / 2f) to (s / 2f)
            }
            "emoji" -> {
                val z = e.size ?: 140f
                paint.textSize = z
                paint.textAlign = Paint.Align.CENTER
                paint.setShadowLayer(16f, 0f, 8f, Color.argb((alphaInt * 0.22f).roundToInt(), 0, 0, 0))
                val fm = paint.fontMetrics
                canvas.drawText(e.charEmoji ?: e.text ?: "✨", 0f, -(fm.ascent + fm.descent) / 2f, paint)
                (z * 0.6f) to (z * 0.6f)
            }
            "char" -> drawCharBadge(canvas, paint, e, project, lt, alphaInt)
            "person" -> drawPersonCharacter(canvas, paint, e, project, lt, alphaInt)
            "rect" -> {
                val w = e.w ?: 400f
                val h = e.h ?: 240f
                val r = e.r ?: 28f
                applyShadow(true)
                if (e.bg != "none") {
                    paint.style = Paint.Style.FILL
                    paint.color = parseColor(e.bg ?: "bg2", project)
                    paint.alpha = alphaInt
                    canvas.drawRoundRect(-w / 2f, -h / 2f, w / 2f, h / 2f, r, r, paint)
                }
                paint.clearShadowLayer()
                if (!e.stroke.isNullOrBlank()) {
                    paint.style = Paint.Style.STROKE
                    paint.color = parseColor(e.stroke, project)
                    paint.alpha = alphaInt
                    paint.strokeWidth = e.lw ?: 4f
                    canvas.drawRoundRect(-w / 2f, -h / 2f, w / 2f, h / 2f, r, r, paint)
                }
                (w / 2f) to (h / 2f)
            }
            "emitter" -> {
                drawEmitter(canvas, paint, e, project, lt, alphaInt)
                null
            }
            "pathfollow" -> {
                drawPathFollow(canvas, paint, e, project, lt, idx, alphaInt)
                null
            }
            "counter" -> {
                val dur = e.dur ?: 1.2f
                val p = easeOutCubic(((lt - elementStartTime(e, idx)) / dur).coerceIn(0f, 1f))
                val v = ((e.fromVal ?: 0f) + ((e.toVal ?: 0f) - (e.fromVal ?: 0f)) * p).roundToInt()
                var s = v.toString()
                if (e.bnDigits) s = TextSplitting.toBanglaDigits(s)
                drawTextElement(
                    canvas, paint,
                    e.copy(text = "${e.prefix ?: ""}$s${e.suffix ?: ""}", size = e.size ?: 160f, color = e.color ?: "accent"),
                    project, alphaInt
                )
            }
            "globe" -> drawGlobe(canvas, paint, e, project, lt, idx, alphaInt)
            "timeline" -> drawTimeline(canvas, paint, e, project, lt, idx, alphaInt)
            "bars" -> drawBars(canvas, paint, e, project, lt, idx, alphaInt)
            "ring" -> drawRing(canvas, paint, e, project, lt, idx, alphaInt)
            "mark" -> drawMark(canvas, paint, e, project, lt, idx, alphaInt)
            "arrow" -> {
                drawArrow(canvas, paint, e, project, lt, idx, alphaInt)
                null
            }
            "video", "image" -> drawMediaSlot(canvas, paint, e, project, lt, alphaInt, assets, onImageLoaded)
            else -> null
        }
    }

    private fun drawTextElement(
        canvas: Canvas,
        paint: Paint,
        e: Spec4Element,
        project: MotionProject,
        alphaInt: Int
    ): Pair<Float, Float> {
        val sz = e.size ?: 64f
        paint.textSize = sz
        paint.textAlign = Paint.Align.LEFT
        var lines = (e.text ?: "").split('\n')
        val maxW = e.w
        if (maxW != null && maxW > 0f) {
            val wrapped = mutableListOf<String>()
            lines.forEach { rawLine ->
                var cur = ""
                rawLine.split(' ').forEach { w ->
                    val candidate = if (cur.isEmpty()) w else "$cur $w"
                    val plain = candidate.replace("[", "").replace("]", "")
                    if (cur.isNotEmpty() && paint.measureText(plain) > maxW) {
                        wrapped += cur
                        cur = w
                    } else cur = candidate
                }
                wrapped += cur
            }
            lines = wrapped
        }
        val lh = sz * (e.lh ?: 1.3f)
        var mw = 0f
        val segRegex = Regex("(\\[[^\\]]*\\])")
        val fm = paint.fontMetrics
        val vCenterOffset = -(fm.ascent + fm.descent) / 2f

        lines.forEachIndexed { k, line ->
            val segs = mutableListOf<Pair<String, Boolean>>()
            var cursor = 0
            segRegex.findAll(line).forEach { m ->
                if (m.range.first > cursor) segs += line.substring(cursor, m.range.first) to false
                segs += m.value.substring(1, m.value.length - 1) to true
                cursor = m.range.last + 1
            }
            if (cursor < line.length) segs += line.substring(cursor) to false
            if (segs.isEmpty()) segs += "" to false

            val widths = segs.map { paint.measureText(it.first) }
            val totalW = widths.sum()
            mw = max(mw, totalW)
            var x = -totalW / 2f
            val y = (k - (lines.size - 1) / 2f) * lh + vCenterOffset
            segs.forEachIndexed { j, (txt, hi) ->
                paint.color = parseColor(if (hi) (e.hl ?: "accent") else (e.color ?: "ink"), project)
                paint.alpha = alphaInt
                canvas.drawText(txt, x, y, paint)
                x += widths[j]
            }
        }
        return (mw / 2f + 8f) to (lines.size * lh / 2f)
    }

    private fun drawPill(
        canvas: Canvas,
        paint: Paint,
        e: Spec4Element,
        project: MotionProject,
        alphaInt: Int,
        rawLabel: String,
        bgToken: String,
        sz: Float
    ): Pair<Float, Float> {
        paint.textSize = sz
        val ico = e.icon?.let { StudioPresets.ICON_MAP[it] }?.let { "$it " } ?: ""
        val txt = "$ico$rawLabel"
        val w = paint.measureText(txt) + sz * 1.6f
        val h = sz * 1.9f
        paint.style = Paint.Style.FILL
        paint.color = parseColor(bgToken, project)
        paint.alpha = alphaInt
        canvas.drawRoundRect(-w / 2f, -h / 2f, w / 2f, h / 2f, h / 2f, h / 2f, paint)
        paint.clearShadowLayer()
        paint.color = parseColor(e.color ?: "#FFFFFF", project, Color.WHITE)
        paint.alpha = alphaInt
        paint.textAlign = Paint.Align.CENTER
        val fm = paint.fontMetrics
        canvas.drawText(txt, 0f, -(fm.ascent + fm.descent) / 2f, paint)
        return (w / 2f) to (h / 2f)
    }

    private fun drawSeal(
        canvas: Canvas,
        paint: Paint,
        e: Spec4Element,
        project: MotionProject,
        lt: Float,
        alphaInt: Int
    ): Pair<Float, Float> {
        val r = e.r ?: 110f
        val n = 18
        val sp = e.spin ?: 0.4f
        canvas.save()
        canvas.rotate(Math.toDegrees((lt * sp).toDouble()).toFloat())
        val starPath = Path()
        for (k in 0 until n * 2) {
            val a = k * PI / n
            val q = if (k % 2 == 1) r * 0.86f else r
            val px = (cos(a) * q).toFloat()
            val py = (sin(a) * q).toFloat()
            if (k == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
        }
        starPath.close()
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            0f, -r * 0.3f, r,
            Color.parseColor("#FFD34D"),
            parseColor(e.bg ?: "accent2", project),
            Shader.TileMode.CLAMP
        )
        paint.alpha = alphaInt
        canvas.drawPath(starPath, paint)
        paint.shader = null
        canvas.restore()

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = Color.argb((alphaInt * 0.25f).roundToInt(), 0, 0, 0)
        canvas.drawCircle(0f, 0f, r * 0.68f, paint)

        paint.style = Paint.Style.FILL
        val lines = (e.label ?: "").split('\n')
        val fs = r * 0.26f
        paint.textSize = fs
        paint.textAlign = Paint.Align.CENTER
        paint.color = parseColor(e.color ?: "ink", project)
        paint.alpha = alphaInt
        val fm = paint.fontMetrics
        val vc = -(fm.ascent + fm.descent) / 2f
        lines.forEachIndexed { k, line ->
            canvas.drawText(line, 0f, (k - (lines.size - 1) / 2f) * fs * 1.25f + vc, paint)
        }
        return r to r
    }

    private fun drawCharBadge(
        canvas: Canvas,
        paint: Paint,
        e: Spec4Element,
        project: MotionProject,
        lt: Float,
        alphaInt: Int
    ): Pair<Float, Float> {
        val z = e.size ?: 260f
        val r = z / 2f
        val bob = sin(lt * 3f) * z * 0.025f
        paint.style = Paint.Style.FILL
        paint.color = parseColor(e.bg ?: "accent", project)
        paint.alpha = alphaInt
        paint.setShadowLayer(22f, 0f, 10f, Color.argb((alphaInt * 0.25f).roundToInt(), 0, 0, 0))
        canvas.drawCircle(0f, 0f, r, paint)
        paint.clearShadowLayer()
        paint.shader = RadialGradient(
            -r * 0.3f, -r * 0.35f, r,
            Color.argb(140, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, 0f, r, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.color = Color.WHITE
        paint.alpha = alphaInt
        paint.strokeWidth = z * 0.03f
        canvas.drawCircle(0f, 0f, r, paint)

        paint.style = Paint.Style.FILL
        paint.textSize = z * 0.6f
        paint.textAlign = Paint.Align.CENTER
        val fm = paint.fontMetrics
        canvas.drawText(e.charEmoji ?: "🧑‍💼", 0f, z * 0.03f + bob - (fm.ascent + fm.descent) / 2f, paint)

        if (!e.say.isNullOrBlank()) {
            drawSpeechBubble(canvas, paint, e.say, z * 0.14f, -r - z * 0.14f * 2.5f, project, alphaInt)
        }
        return r to r
    }

    private fun drawPersonCharacter(
        canvas: Canvas,
        paint: Paint,
        e: Spec4Element,
        project: MotionProject,
        lt: Float,
        alphaInt: Int
    ): Pair<Float, Float> {
        val z = e.size ?: 380f
        val u = z / 100f
        val fem = e.gender == "F"
        val role = e.role
        val mood = e.mood
        val act = e.act
        val sk = parseColor(e.skin, project, Color.parseColor("#F2C29B"))
        val hr = parseColor(e.hair, project, Color.parseColor("#2B1D16"))
        val coat = role == "doctor"
        val shc = if (coat) Color.WHITE else parseColor(e.shirt, project)

        canvas.save()
        if (e.flip) canvas.scale(-1f, 1f)
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND

        if (fem || e.hairStyle == "long") {
            paint.style = Paint.Style.FILL
            paint.color = hr
            paint.alpha = alphaInt
            canvas.drawOval(-23f * u, -46f * u, 23f * u, 10f * u, paint)
        }
        // Neck
        paint.style = Paint.Style.FILL
        paint.color = sk
        paint.alpha = alphaInt
        canvas.drawRect(-6f * u, -4f * u, 6f * u, 12f * u, paint)

        // Torso
        paint.color = shc
        paint.alpha = alphaInt
        val torsoPath = Path().apply {
            addRoundRect(-27f * u, 8f * u, 27f * u, 52f * u, floatArrayOf(20f * u, 20f * u, 20f * u, 20f * u, 0f, 0f, 0f, 0f), Path.Direction.CW)
        }
        canvas.drawPath(torsoPath, paint)

        // Collar
        paint.color = if (coat) Color.parseColor("#DBE4F3") else Color.WHITE
        paint.alpha = alphaInt
        val collar = Path().apply {
            moveTo(-8f * u, 8f * u)
            lineTo(8f * u, 8f * u)
            lineTo(0f, 22f * u)
            close()
        }
        canvas.drawPath(collar, paint)

        if (role == "business") {
            paint.color = Color.parseColor("#D63A3A")
            paint.alpha = alphaInt
            val tie = Path().apply {
                moveTo(-3f * u, 12f * u)
                lineTo(3f * u, 12f * u)
                lineTo(4f * u, 34f * u)
                lineTo(0f, 39f * u)
                lineTo(-4f * u, 34f * u)
                close()
            }
            canvas.drawPath(tie, paint)
        }
        if (coat) {
            paint.style = Paint.Style.STROKE
            paint.color = Color.parseColor("#333333")
            paint.alpha = alphaInt
            paint.strokeWidth = 2.4f * u
            canvas.drawArc(-10f * u, 14f * u, 10f * u, 34f * u, 0f, 180f, false, paint)
            paint.style = Paint.Style.FILL
        }

        // Arms
        fun drawArm(sx: Float, angleRad: Float, len: Float) {
            val ex = sx + cos(angleRad) * len * u
            val ey = 16f * u + sin(angleRad) * len * u
            paint.style = Paint.Style.STROKE
            paint.color = shc
            paint.alpha = alphaInt
            paint.strokeWidth = 11f * u
            canvas.drawLine(sx, 16f * u, ex, ey, paint)
            paint.style = Paint.Style.FILL
            paint.color = sk
            paint.alpha = alphaInt
            canvas.drawCircle(ex, ey, 6f * u, paint)
        }
        drawArm(-27f * u, (PI - 1.35).toFloat(), 34f)
        val rAngle = when (act) {
            "point" -> -0.3f
            "idle" -> 1.35f
            else -> -1.05f + sin(lt * 6f) * 0.3f
        }
        drawArm(27f * u, rAngle, if (act == "point") 44f else 34f)

        // Ears + Head
        paint.style = Paint.Style.FILL
        paint.color = sk
        paint.alpha = alphaInt
        canvas.drawCircle(-19f * u, -22f * u, 4f * u, paint)
        canvas.drawCircle(19f * u, -22f * u, 4f * u, paint)
        canvas.drawOval(-19f * u, -45f * u, 19f * u, -3f * u, paint)

        // Hair cap
        paint.color = hr
        paint.alpha = alphaInt
        canvas.drawArc(-20.5f * u, -46f * u, 20.5f * u, -8f * u, 180f, 180f, true, paint)
        if (fem && e.hairStyle != "long") {
            canvas.drawCircle(0f, -50f * u, 8f * u, paint)
        }
        if (role == "chef") {
            paint.color = Color.WHITE
            paint.alpha = alphaInt
            canvas.drawRoundRect(-15f * u, -50f * u, 15f * u, -34f * u, 4f * u, 4f * u, paint)
            canvas.drawCircle(-9f * u, -52f * u, 9f * u, paint)
            canvas.drawCircle(9f * u, -52f * u, 9f * u, paint)
            canvas.drawCircle(0f, -56f * u, 10f * u, paint)
        }
        if (role == "sports") {
            paint.style = Paint.Style.STROKE
            paint.color = Color.parseColor("#E0452B")
            paint.alpha = alphaInt
            paint.strokeWidth = 5f * u
            val hb = Path().apply {
                moveTo(-19f * u, -33f * u)
                quadTo(0f, -37f * u, 19f * u, -33f * u)
            }
            canvas.drawPath(hb, paint)
            paint.style = Paint.Style.FILL
        }
        if (role == "tech") {
            paint.style = Paint.Style.STROKE
            paint.color = Color.parseColor("#2B2F3A")
            paint.alpha = alphaInt
            paint.strokeWidth = 4f * u
            canvas.drawArc(-22f * u, -46f * u, 22f * u, -2f * u, 180f, 180f, false, paint)
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(-26f * u, -27f * u, -18f * u, -14f * u, 4f * u, 4f * u, paint)
            canvas.drawRoundRect(18f * u, -27f * u, 26f * u, -14f * u, 4f * u, 4f * u, paint)
        }

        // Eyes + Blink
        val blink = (lt % 3.2f) < 0.12f
        val ey = if (blink) 0.5f * u else 3.4f * u
        paint.color = Color.parseColor("#1F2430")
        paint.alpha = alphaInt
        canvas.drawOval(-9.7f * u, -22f * u - ey, -4.3f * u, -22f * u + ey, paint)
        canvas.drawOval(4.3f * u, -22f * u - ey, 9.7f * u, -22f * u + ey, paint)
        if (!blink) {
            paint.color = Color.WHITE
            paint.alpha = alphaInt
            canvas.drawCircle(-6f * u, -23.4f * u, 1f * u, paint)
            canvas.drawCircle(8f * u, -23.4f * u, 1f * u, paint)
        }

        // Eyebrows & Blush
        paint.style = Paint.Style.STROKE
        paint.color = hr
        paint.alpha = alphaInt
        paint.strokeWidth = 2f * u
        val bu = if (mood == "surprised") -4f * u else 0f
        canvas.drawLine(-11f * u, -29f * u + bu, -3.5f * u, -29.5f * u + bu, paint)
        canvas.drawLine(3.5f * u, (if (mood == "thinking") -32f else -29.5f) * u + bu, 11f * u, (if (mood == "thinking") -33f else -29f) * u + bu, paint)

        paint.style = Paint.Style.FILL
        paint.color = Color.argb((alphaInt * 0.35f).roundToInt(), 255, 120, 120)
        canvas.drawCircle(-12f * u, -15f * u, 4f * u, paint)
        canvas.drawCircle(12f * u, -15f * u, 4f * u, paint)

        if (role == "teacher" || e.glasses) {
            paint.style = Paint.Style.STROKE
            paint.color = Color.parseColor("#2B2F3A")
            paint.alpha = alphaInt
            paint.strokeWidth = 1.6f * u
            canvas.drawCircle(-7f * u, -22f * u, 6f * u, paint)
            canvas.drawCircle(7f * u, -22f * u, 6f * u, paint)
            canvas.drawLine(-1f * u, -22f * u, 1f * u, -22f * u, paint)
        }

        // Mouth
        val mo = abs(sin(lt * 11f))
        paint.color = Color.parseColor("#7A2430")
        paint.alpha = alphaInt
        when {
            mood == "surprised" -> {
                paint.style = Paint.Style.FILL
                canvas.drawOval(-3f * u, -15f * u, 3f * u, -7f * u, paint)
            }
            e.talk -> {
                paint.style = Paint.Style.FILL
                val my = (1f + mo * 3.4f) * u
                canvas.drawOval(-4.2f * u, -12f * u - my, 4.2f * u, -12f * u + my, paint)
            }
            mood == "thinking" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.8f * u
                canvas.drawLine(-3f * u, -11f * u, 4f * u, -12f * u, paint)
            }
            else -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.8f * u
                canvas.drawArc(-5f * u, -19f * u, 5f * u, -9f * u, 15f, 150f, false, paint)
            }
        }
        canvas.restore()

        if (!e.say.isNullOrBlank()) {
            val q = z * 0.11f
            drawSpeechBubble(canvas, paint, e.say, q, -60f * u - q * 2f, project, alphaInt)
        }
        return (30f * u) to (50f * u)
    }

    private fun drawSpeechBubble(
        canvas: Canvas,
        paint: Paint,
        text: String,
        fontSize: Float,
        by: Float,
        project: MotionProject,
        alphaInt: Int
    ) {
        paint.style = Paint.Style.FILL
        paint.textSize = fontSize
        paint.textAlign = Paint.Align.CENTER
        val bw = paint.measureText(text) + fontSize * 1.4f
        val bh = fontSize * 2f
        paint.color = Color.WHITE
        paint.alpha = alphaInt
        paint.setShadowLayer(14f, 0f, 4f, Color.argb((alphaInt * 0.2f).roundToInt(), 0, 0, 0))
        canvas.drawRoundRect(-bw / 2f, by, bw / 2f, by + bh, fontSize * 0.7f, fontSize * 0.7f, paint)
        val tail = Path().apply {
            moveTo(-fontSize * 0.4f, by + bh)
            lineTo(0f, by + bh + fontSize * 0.6f)
            lineTo(fontSize * 0.4f, by + bh)
            close()
        }
        canvas.drawPath(tail, paint)
        paint.clearShadowLayer()
        paint.color = parseColor("ink", project)
        paint.alpha = alphaInt
        val fm = paint.fontMetrics
        canvas.drawText(text, 0f, by + bh / 2f - (fm.ascent + fm.descent) / 2f, paint)
    }

    private fun drawEmitter(
        canvas: Canvas,
        paint: Paint,
        e: Spec4Element,
        project: MotionProject,
        lt: Float,
        alphaInt: Int
    ) {
        val n = e.n ?: 40
        val tt = lt - (e.at ?: 0f)
        val life = e.life ?: 2.2f
        if (tt < 0f || tt > life) return
        val cols = e.colors ?: listOf("accent", "accent2", "good")
        val dir = e.dir ?: -90f
        val spread = e.spread ?: 120f
        val speed = e.speed ?: 700f
        val gravity = e.gravity ?: 900f
        val fadeAlpha = (alphaInt * max(0f, 1f - tt / life)).roundToInt().coerceIn(0, 255)
        paint.style = Paint.Style.FILL
        for (k in 0 until n) {
            val h1 = hashSin(k * 7 + 1)
            val h2 = hashSin(k * 13 + 5)
            val h3 = hashSin(k * 3 + 9)
            val ang = (dir + (h1 - 0.5f) * spread) * PI / 180.0
            val sp = speed * (0.4f + 0.6f * h2)
            val px = (cos(ang) * sp * tt).toFloat()
            val py = (sin(ang) * sp * tt + 0.5f * gravity * tt * tt).toFloat()
            val rotDeg = Math.toDegrees((h3 * 6f + tt * (h1 - 0.5f) * 10f).toDouble()).toFloat()
            canvas.save()
            canvas.translate(px, py)
            canvas.rotate(rotDeg)
            paint.color = parseColor(cols[k % cols.size], project)
            paint.alpha = fadeAlpha
            if (e.shape == "circle") {
                canvas.drawCircle(0f, 0f, 7f, paint)
            } else {
                canvas.drawRect(-8f, -4f, 8f, 4f, paint)
            }
            canvas.restore()
        }
    }

    private fun drawPathFollow(
        canvas: Canvas,
        paint: Paint,
        e: Spec4Element,
        project: MotionProject,
        lt: Float,
        idx: Int,
        alphaInt: Int
    ) {
        val pts = e.pts ?: listOf(0f to 0f, 300f to 0f)
        if (pts.size < 2) return
        val segLens = mutableListOf<Float>()
        var tot = 0f
        for (k in 1 until pts.size) {
            val d = hypot(pts[k].first - pts[k - 1].first, pts[k].second - pts[k - 1].second)
            segLens += d
            tot += d
        }
        val p = ((lt - elementStartTime(e, idx)) / (e.dur ?: 3f)).coerceIn(0f, 1f)
        canvas.save()
        canvas.translate(-e.x, -e.y)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = e.lw ?: 6f
        paint.color = parseColor(e.color ?: "accent", project)
        paint.alpha = (alphaInt * 0.35f).roundToInt()
        paint.pathEffect = DashPathEffect(floatArrayOf(2f, 16f), 0f)
        val fullPath = Path().apply {
            moveTo(pts[0].first, pts[0].second)
            for (k in 1 until pts.size) lineTo(pts[k].first, pts[k].second)
        }
        canvas.drawPath(fullPath, paint)
        paint.pathEffect = null

        var rem = tot * p
        var px = pts[0].first
        var py = pts[0].second
        val progPath = Path().apply { moveTo(px, py) }
        for (k in 1 until pts.size) {
            val d = segLens[k - 1]
            if (rem >= d) {
                progPath.lineTo(pts[k].first, pts[k].second)
                rem -= d
                px = pts[k].first
                py = pts[k].second
            } else {
                val f = if (d > 0f) rem / d else 0f
                px += (pts[k].first - px) * f
                py += (pts[k].second - py) * f
                progPath.lineTo(px, py)
                break
            }
        }
        paint.alpha = alphaInt
        canvas.drawPath(progPath, paint)
        if (!e.icon.isNullOrBlank()) {
            paint.style = Paint.Style.FILL
            paint.textSize = e.size ?: 90f
            paint.textAlign = Paint.Align.CENTER
            val fm = paint.fontMetrics
            canvas.drawText(StudioPresets.ICON_MAP[e.icon] ?: e.icon, px, py - (fm.ascent + fm.descent) / 2f, paint)
        }
        canvas.restore()
    }

    private fun drawGlobe(
        canvas: Canvas,
        paint: Paint,
        e: Spec4Element,
        project: MotionProject,
        lt: Float,
        idx: Int,
        alphaInt: Int
    ): Pair<Float, Float> {
        val r = e.r ?: 150f
        val p = easeOutCubic(((lt - elementStartTime(e, idx)) / (e.dur ?: 2f)).coerceIn(0f, 1f))
        canvas.save()
        val clipCircle = Path().apply { addCircle(0f, 0f, r, Path.Direction.CW) }
        canvas.clipPath(clipCircle)
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            -r * 0.35f, -r * 0.4f, r * 1.1f,
            Color.parseColor("#7CC4FF"),
            Color.parseColor("#1D5FD0"),
            Shader.TileMode.CLAMP
        )
        paint.alpha = alphaInt
        canvas.drawRect(-r, -r, r, r, paint)
        paint.shader = null

        paint.color = parseColor(e.land ?: "#3FBF6B", project)
        paint.alpha = alphaInt
        val span = r * 2.4f
        val off = (lt * r * 0.12f) % span
        for (k in 0 until 7) {
            val bx = (((hashSin(k * 3 + 1) * span - off) % span) + span) % span - span / 2f
            val by = (hashSin(k * 5 + 2) - 0.5f) * r * 1.3f
            val bw = r * (0.25f + hashSin(k * 7 + 3) * 0.35f)
            canvas.save()
            canvas.translate(bx, by)
            canvas.rotate(Math.toDegrees((hashSin(k) * 3f).toDouble()).toFloat())
            canvas.drawOval(-bw, -bw * 0.6f, bw, bw * 0.6f, paint)
            canvas.restore()
        }
        paint.shader = RadialGradient(
            r * 0.3f, r * 0.3f, r * 1.02f,
            Color.TRANSPARENT,
            Color.argb((alphaInt * 0.38f).roundToInt(), 0, 20, 80),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(-r, -r, r, r, paint)
        paint.shader = null
        canvas.restore()

        paint.style = Paint.Style.STROKE
        paint.color = Color.argb((alphaInt * 0.55f).roundToInt(), 255, 255, 255)
        paint.strokeWidth = max(2f, r * 0.02f)
        canvas.drawCircle(0f, 0f, r, paint)

        if (e.route) {
            val ax = -r * 1.15f; val ay = r * 1.1f
            val bx = r * 0.18f; val by = -r * 0.12f
            val cx = -r * 0.55f; val cy = -r * 0.55f
            paint.color = parseColor(e.rc ?: "#E11D48", project)
            paint.alpha = alphaInt
            paint.strokeWidth = max(3f, r * 0.035f)
            paint.strokeCap = Paint.Cap.ROUND
            paint.pathEffect = DashPathEffect(floatArrayOf(2f, r * 0.09f), 0f)
            val routePath = Path()
            for (s in 0..40) {
                val u = s / 40f * p
                val x = (1 - u) * (1 - u) * ax + 2 * (1 - u) * u * cx + u * u * bx
                val y = (1 - u) * (1 - u) * ay + 2 * (1 - u) * u * cy + u * u * by
                if (s == 0) routePath.moveTo(x, y) else routePath.lineTo(x, y)
            }
            canvas.drawPath(routePath, paint)
            paint.pathEffect = null

            if (p > 0.85f) {
                val q = easeOutBack(((p - 0.85f) / 0.15f).coerceIn(0f, 1f))
                canvas.save()
                canvas.translate(bx, by)
                canvas.scale(q, q)
                paint.style = Paint.Style.FILL
                paint.color = parseColor(e.rc ?: "#E11D48", project)
                paint.alpha = alphaInt
                val pinR = r * 0.11f
                val pinPath = Path().apply {
                    addArc(-pinR, -r * 0.2f - pinR, pinR, -r * 0.2f + pinR, 153f, 234f)
                    lineTo(0f, 0f)
                    close()
                }
                canvas.drawPath(pinPath, paint)
                paint.color = Color.WHITE
                paint.alpha = alphaInt
                canvas.drawCircle(0f, -r * 0.2f, r * 0.045f, paint)
                canvas.restore()
            }
        }
        return r to r
    }

    private fun drawTimeline(
        canvas: Canvas,
        paint: Paint,
        e: Spec4Element,
        project: MotionProject,
        lt: Float,
        idx: Int,
        alphaInt: Int
    ): Pair<Float, Float> {
        val w = e.w ?: 900f
        val p = easeOutCubic(((lt - elementStartTime(e, idx)) / (e.dur ?: 2f)).coerceIn(0f, 1f))
        val fs = e.size ?: 34f
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 5f
        paint.color = Color.argb((alphaInt * 0.4f).roundToInt(), 120, 130, 160)
        canvas.drawLine(-w / 2f, 0f, w / 2f, 0f, paint)
        paint.color = parseColor(e.color ?: "accent", project)
        paint.alpha = alphaInt
        canvas.drawLine(-w / 2f, 0f, -w / 2f + w * p, 0f, paint)

        paint.style = Paint.Style.FILL
        (e.ticks ?: emptyList()).forEach { t ->
            val x = -w / 2f + w * t.p
            paint.color = parseColor("ink", project)
            paint.alpha = alphaInt
            canvas.drawCircle(x, 0f, 8f, paint)
            paint.color = parseColor("muted", project)
            paint.alpha = alphaInt
            paint.textSize = (fs * 0.8f).roundToInt().toFloat()
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(t.l, x, 24f + fs * 0.6f, paint)
        }
        val dx = -w / 2f + w * p
        paint.color = Color.WHITE
        paint.alpha = alphaInt
        canvas.drawCircle(dx, 0f, 17f, paint)
        paint.color = parseColor(e.color ?: "accent", project)
        paint.alpha = alphaInt
        canvas.drawCircle(dx, 0f, 11f, paint)
        if (!e.label.isNullOrBlank()) {
            paint.textSize = fs
            paint.color = parseColor("muted", project)
            paint.alpha = alphaInt
            paint.textAlign = Paint.Align.LEFT
            canvas.drawText(e.label, -w / 2f, 44f + fs + if (!e.ticks.isNullOrEmpty()) fs else 0f, paint)
        }
        return (w / 2f) to 60f
    }

    private fun drawBars(
        canvas: Canvas,
        paint: Paint,
        e: Spec4Element,
        project: MotionProject,
        lt: Float,
        idx: Int,
        alphaInt: Int
    ): Pair<Float, Float> {
        val w = e.w ?: 700f
        val h = e.h ?: 380f
        val data = e.barData ?: emptyList()
        val mx = e.maxVal ?: max(1f, data.maxOfOrNull { it.v } ?: 1f)
        val n = max(1, data.size)
        val gap = w / n * 0.28f
        val bw = w / n - gap
        val p0 = ((lt - elementStartTime(e, idx)) / (e.dur ?: 1.2f)).coerceIn(0f, 1f)
        val fs = min(40f, min(bw * 0.32f, h * 0.1f)).roundToInt().toFloat()

        paint.style = Paint.Style.STROKE
        paint.color = Color.argb((alphaInt * 0.35f).roundToInt(), 120, 130, 160)
        paint.strokeWidth = 3f
        canvas.drawLine(-w / 2f, h / 2f, w / 2f, h / 2f, paint)

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        val fm = paint.fontMetrics
        data.forEachIndexed { k, b ->
            val q = easeOutCubic((p0 * 1.4f - k * 0.14f).coerceIn(0f, 1f))
            val bh = max(2f, (h - fs * 2.6f) * b.v / mx * q)
            val x = -w / 2f + gap / 2f + k * (bw + gap)
            val rad = min(14f, bw / 3f)
            paint.color = parseColor(b.c ?: if (k % 2 == 1) "accent2" else "accent", project)
            paint.alpha = alphaInt
            canvas.drawRoundRect(x, h / 2f - bh, x + bw, h / 2f, rad, rad, paint)

            paint.color = parseColor(e.color ?: "ink", project)
            paint.alpha = alphaInt
            paint.textSize = fs
            var v = (b.v * q).roundToInt().toString()
            if (e.bnDigits) v = TextSplitting.toBanglaDigits(v)
            canvas.drawText(v + (e.suffix ?: ""), x + bw / 2f, h / 2f - bh - fs * 0.6f, paint)
            paint.textSize = fs * 0.85f
            canvas.drawText(b.l, x + bw / 2f, h / 2f + fs * 1.1f - (fm.ascent + fm.descent) * 0.2f, paint)
        }
        return (w / 2f) to (h / 2f + fs * 1.6f)
    }

    private fun drawRing(
        canvas: Canvas,
        paint: Paint,
        e: Spec4Element,
        project: MotionProject,
        lt: Float,
        idx: Int,
        alphaInt: Int
    ): Pair<Float, Float> {
        val r = e.r ?: 110f
        val p = easeOutCubic(((lt - elementStartTime(e, idx)) / (e.dur ?: 1.4f)).coerceIn(0f, 1f))
        val v = e.value ?: 0f
        val lw = e.lw ?: (r * 0.24f)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = lw
        paint.color = Color.argb((alphaInt * 0.25f).roundToInt(), 120, 130, 160)
        canvas.drawCircle(0f, 0f, r, paint)

        paint.color = parseColor(e.color ?: "accent", project)
        paint.alpha = alphaInt
        val sweep = 360f * min(1f, v / (e.maxVal ?: 100f)) * p
        canvas.drawArc(-r, -r, r, r, -90f, sweep, false, paint)

        paint.style = Paint.Style.FILL
        var s = (v * p).roundToInt().toString()
        if (e.bnDigits) s = TextSplitting.toBanglaDigits(s)
        paint.color = parseColor(e.tc ?: "ink", project)
        paint.alpha = alphaInt
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = (r * 0.62f).roundToInt().toFloat()
        val fm = paint.fontMetrics
        canvas.drawText(s + (e.suffix ?: ""), 0f, -(fm.ascent + fm.descent) / 2f, paint)
        if (!e.label.isNullOrBlank()) {
            paint.textSize = (r * 0.26f).roundToInt().toFloat()
            paint.color = parseColor("muted", project)
            paint.alpha = alphaInt
            canvas.drawText(e.label, 0f, r + lw + r * 0.25f, paint)
        }
        return (r + lw) to (r + lw + if (!e.label.isNullOrBlank()) r * 0.4f else 0f)
    }

    private fun drawMark(
        canvas: Canvas,
        paint: Paint,
        e: Spec4Element,
        project: MotionProject,
        lt: Float,
        idx: Int,
        alphaInt: Int
    ): Pair<Float, Float> {
        val sz = e.size ?: 72f
        val txt = (e.text ?: "").replace("[", "").replace("]", "")
        paint.textSize = sz
        val hw = paint.measureText(txt) / 2f + 10f
        val delay = e.delay ?: 0.5f
        val p = easeOutCubic(((lt - elementStartTime(e, idx) - delay) / (e.dur ?: 0.6f)).coerceIn(0f, 1f))
        val m = e.mode ?: "strike"
        val lc = parseColor(e.lc ?: if (m == "marker") "accent2" else "accent", project)

        if (m == "marker") {
            paint.style = Paint.Style.FILL
            paint.color = lc
            paint.alpha = (alphaInt * 0.6f).roundToInt()
            canvas.drawRect(-hw, -sz * 0.22f, -hw + 2f * hw * p, sz * 0.30f, paint)
        }
        drawTextElement(canvas, paint, e, project, alphaInt)
        paint.style = Paint.Style.STROKE
        paint.color = lc
        paint.alpha = alphaInt
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = max(5f, sz * 0.07f)
        if (m == "strike") {
            canvas.drawLine(-hw, sz * 0.05f, -hw + 2f * hw * p, sz * 0.05f - p * sz * 0.04f, paint)
        } else if (m == "underline") {
            canvas.drawLine(-hw, sz * 0.54f, -hw + 2f * hw * p, sz * 0.54f, paint)
        }
        return hw to (sz * 0.7f)
    }

    private fun drawArrow(
        canvas: Canvas,
        paint: Paint,
        e: Spec4Element,
        project: MotionProject,
        lt: Float,
        idx: Int,
        alphaInt: Int
    ) {
        val to = e.toPt ?: (300f to 0f)
        val p = easeOutCubic(((lt - elementStartTime(e, idx)) / (e.dur ?: 0.7f)).coerceIn(0f, 1f))
        val tx = to.first * p
        val ty = to.second * p
        val angDeg = Math.toDegrees(atan2(to.second.toDouble(), to.first.toDouble())).toFloat()
        val hd = e.head ?: 26f
        val col = parseColor(e.lc ?: e.color ?: "accent", project)
        paint.style = Paint.Style.STROKE
        paint.color = col
        paint.alpha = alphaInt
        paint.strokeWidth = e.lw ?: 9f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(0f, 0f, tx, ty, paint)
        if (p > 0.05f) {
            canvas.save()
            canvas.translate(tx, ty)
            canvas.rotate(angDeg)
            paint.style = Paint.Style.FILL
            val headPath = Path().apply {
                moveTo(hd, 0f)
                lineTo(-hd * 0.5f, -hd * 0.7f)
                lineTo(-hd * 0.5f, hd * 0.7f)
                close()
            }
            canvas.drawPath(headPath, paint)
            canvas.restore()
        }
    }

    private fun drawMediaSlot(
        canvas: Canvas,
        paint: Paint,
        e: Spec4Element,
        project: MotionProject,
        lt: Float,
        alphaInt: Int,
        assets: StudioAssetCache,
        onImageLoaded: (() -> Unit)?
    ): Pair<Float, Float> {
        val circ = e.shape == "circle"
        val w = e.w ?: 640f
        val h = e.h ?: 360f
        val fw = if (circ) min(w, h) else w
        val fh = if (circ) fw else h
        val rad = if (circ) fw / 2f else (e.r ?: 28f)
        val fr = if (circ) "none" else (e.frame ?: "none")

        var cx = -fw / 2f
        var cy = -fh / 2f
        var cw = fw
        var ch = fh
        var cr = rad

        paint.style = Paint.Style.FILL
        paint.color = when (fr) {
            "phone" -> Color.parseColor("#10131F")
            "none" -> Color.parseColor("#0B0D1A")
            else -> Color.WHITE
        }
        paint.alpha = alphaInt
        paint.setShadowLayer(20f, 0f, 8f, Color.argb((alphaInt * 0.22f).roundToInt(), 0, 0, 0))
        canvas.drawRoundRect(cx, cy, cx + fw, cy + fh, rad, rad, paint)
        paint.clearShadowLayer()

        canvas.save()
        val outerPath = Path().apply { addRoundRect(cx, cy, cx + fw, cy + fh, rad, rad, Path.Direction.CW) }
        canvas.clipPath(outerPath)

        when (fr) {
            "card" -> {
                val p = (min(fw, fh) * 0.03f + 6f).roundToInt().toFloat()
                cx += p; cy += p; cw -= 2 * p; ch -= 2 * p; cr = max(4f, rad - p)
            }
            "polaroid" -> {
                val p = (min(fw, fh) * 0.05f).roundToInt().toFloat()
                cx += p; cy += p; cw -= 2 * p; ch -= p * 2 + (fh * 0.14f).roundToInt(); cr = 4f
            }
            "phone" -> {
                val p = (fw * 0.035f + 4f).roundToInt().toFloat()
                cx += p; cy += p; cw -= 2 * p; ch -= 2 * p; cr = max(6f, rad - p)
            }
            "browser" -> {
                val tb = max(40f, (fh * 0.1f).roundToInt().toFloat())
                paint.color = Color.parseColor("#EEF0F6")
                paint.alpha = alphaInt
                canvas.drawRect(cx, cy, cx + cw, cy + tb, paint)
                listOf("#FF5F57", "#FEBC2E", "#28C840").forEachIndexed { k, hex ->
                    paint.color = Color.parseColor(hex)
                    paint.alpha = alphaInt
                    canvas.drawCircle(cx + tb * 0.55f + k * tb * 0.42f, cy + tb / 2f, tb * 0.14f, paint)
                }
                paint.color = Color.WHITE
                paint.alpha = alphaInt
                canvas.drawRoundRect(cx + tb * 2f, cy + tb * 0.2f, cx + cw - tb * 0.4f, cy + tb * 0.8f, tb * 0.3f, tb * 0.3f, paint)
                cy += tb; ch -= tb; cr = 0f
            }
        }

        canvas.save()
        val innerPath = Path().apply { addRoundRect(cx, cy, cx + cw, cy + ch, cr, cr, Path.Direction.CW) }
        canvas.clipPath(innerPath)
        paint.color = Color.parseColor("#161A33")
        paint.alpha = alphaInt
        canvas.drawRect(cx, cy, cx + cw, cy + ch, paint)

        val bmp = assets.getBitmap(e.mediaUri, onImageLoaded)
        if (bmp != null) {
            val sw = bmp.width.toFloat()
            val sh = bmp.height.toFloat()
            val zk = 1f + e.kb * min(1f, lt / 6f)
            val k = (if (e.fit == "contain") min(cw / sw, ch / sh) else max(cw / sw, ch / sh)) * zk
            val dw = sw * k
            val dh = sh * k
            canvas.save()
            canvas.translate(cx + cw / 2f, cy + ch / 2f)
            if (e.mirror) canvas.scale(-1f, 1f)
            canvas.drawBitmap(bmp, null, RectF(-dw / 2f, -dh / 2f, dw / 2f, dh / 2f), paint)
            canvas.restore()
        } else {
            paint.color = Color.parseColor("#9AA3C7")
            paint.alpha = alphaInt
            paint.textAlign = Paint.Align.CENTER
            val fs = max(18f, (min(cw, ch) * 0.085f).roundToInt().toFloat())
            paint.textSize = fs
            canvas.drawText(if (e.type == "image") "🖼 ছবি দিন" else "🎞 মিডিয়া দিন", cx + cw / 2f, cy + ch / 2f, paint)
        }

        if (!e.label.isNullOrBlank() && fr != "polaroid") {
            val fs = max(20f, (min(cw, ch) * 0.07f).roundToInt().toFloat())
            paint.textSize = fs
            val tw = paint.measureText(e.label)
            val bw = tw + fs * 1.2f
            val bh = fs * 1.8f
            paint.color = Color.argb((alphaInt * 0.62f).roundToInt(), 0, 0, 0)
            canvas.drawRoundRect(cx + fs * 0.6f, cy + ch - bh - fs * 0.6f, cx + fs * 0.6f + bw, cy + ch - fs * 0.6f, bh / 2f, bh / 2f, paint)
            paint.color = Color.WHITE
            paint.alpha = alphaInt
            paint.textAlign = Paint.Align.LEFT
            val fm = paint.fontMetrics
            canvas.drawText(e.label, cx + fs * 1.2f, cy + ch - bh / 2f - fs * 0.6f - (fm.ascent + fm.descent) / 2f, paint)
        }
        canvas.restore()

        if (fr == "polaroid" && !e.label.isNullOrBlank()) {
            val fs = (fh * 0.07f).roundToInt().toFloat()
            paint.color = Color.parseColor("#1B1B2F")
            paint.alpha = alphaInt
            paint.textSize = fs
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(e.label, 0f, fh / 2f - (fh * 0.075f).roundToInt(), paint)
        }
        if (fr == "phone") {
            paint.color = Color.parseColor("#10131F")
            paint.alpha = alphaInt
            canvas.drawRoundRect(-fw * 0.14f, -fh / 2f + fw * 0.035f, fw * 0.14f, -fh / 2f + fw * 0.08f, fw * 0.025f, fw * 0.025f, paint)
        }
        canvas.restore()

        val bw0 = e.bw ?: if (circ) 8f else 0f
        if (bw0 > 0f) {
            paint.style = Paint.Style.STROKE
            paint.color = parseColor(e.bc ?: "#FFFFFF", project, Color.WHITE)
            paint.alpha = alphaInt
            paint.strokeWidth = bw0
            canvas.drawRoundRect(-fw / 2f, -fh / 2f, fw / 2f, fh / 2f, rad, rad, paint)
        }
        return (fw / 2f) to (fh / 2f)
    }
}
