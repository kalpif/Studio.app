package com.example.parser

import com.example.model.MotionProject
import com.example.model.MotionScene
import com.example.model.StudioPresets
import kotlin.math.max
import kotlin.math.roundToInt

object SrtParser {

    private val TIME_RE = Regex("""(\d+):(\d+):(\d+)[,.](\d+)""")

    fun parseTimestampSec(s: String): Float {
        val m = TIME_RE.find(s.trim()) ?: return 0f
        val h = m.groupValues[1].toIntOrNull() ?: 0
        val min = m.groupValues[2].toIntOrNull() ?: 0
        val sec = m.groupValues[3].toIntOrNull() ?: 0
        val msStr = m.groupValues[4].padEnd(3, '0').take(3)
        val ms = msStr.toIntOrNull() ?: 0
        return h * 3600f + min * 60f + sec + ms / 1000f
    }

    fun parseSrtToScenes(srtText: String): List<MotionScene> {
        val blocks = srtText.replace("\r", "").trim().split(Regex("""\n\s*\n"""))
        val out = mutableListOf<MotionScene>()
        for (block in blocks) {
            val lines = block.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            val arrowIdx = lines.indexOfFirst { it.contains("-->") }
            if (arrowIdx < 0) continue
            val parts = lines[arrowIdx].split("-->")
            if (parts.size < 2) continue
            val start = parseTimestampSec(parts[0])
            val end = parseTimestampSec(parts[1])
            val dur = max(1.5f, ((end - start) * 100f).roundToInt() / 100f)
            val caption = lines.drop(arrowIdx + 1).joinToString(" ").trim()
            if (caption.isNotEmpty()) {
                val idx = out.size
                out += MotionScene(
                    id = "s${idx + 1}",
                    text = caption,
                    dur = dur,
                    anim = StudioPresets.ANIMS[idx % 3]
                )
            }
        }
        return out
    }

    fun extractSrtCues(srtText: String): List<Float> {
        val blocks = srtText.replace("\r", "").trim().split(Regex("""\n\s*\n"""))
        return blocks.mapNotNull { block ->
            val lines = block.split('\n')
            val arrowLine = lines.firstOrNull { it.contains("-->") } ?: return@mapNotNull null
            parseTimestampSec(arrowLine.substringBefore("-->"))
        }
    }

    fun exportSrt(project: MotionProject): String {
        val sb = StringBuilder()
        var t = 0f
        project.scenes.forEachIndexed { i, sc ->
            val dur = sc.dur.coerceAtLeast(0.5f)
            sb.append(i + 1).append('\n')
            sb.append(formatSrtTime(t)).append(" --> ").append(formatSrtTime(t + dur)).append('\n')
            sb.append(TextSplitting.clean(sc.vt.ifBlank { sc.text })).append("\n\n")
            t += dur
        }
        return sb.toString()
    }

    private fun formatSrtTime(sec: Float): String {
        val totalSec = sec.toInt().coerceAtLeast(0)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        val ms = ((sec % 1f) * 1000f).roundToInt().coerceIn(0, 999)
        return "%02d:%02d:%02d,%03d".format(h, m, s, ms)
    }
}
