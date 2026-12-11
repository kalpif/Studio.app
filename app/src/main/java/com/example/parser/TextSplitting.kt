package com.example.parser

import com.example.model.*
import java.util.UUID
import kotlin.math.*

data class StyledWord(val word: String, val highlighted: Boolean)

object TextSplitting {

    private const val BN_DIGITS = "০১২৩৪৫৬৭৮৯"
    private val EMOJI_STRIP_RE = Regex("""[\p{So}\p{Cn}]|[#*`~_]""")

    fun clean(text: String?): String =
        (text ?: "").replace("**", "").replace("[", "").replace("]", "").replace(Regex("\\s+"), " ").trim()

    fun toBanglaDigits(s: String): String =
        s.map { ch -> if (ch in '0'..'9') BN_DIGITS[ch - '0'] else ch }.joinToString("")

    fun fromBanglaDigits(s: String): String =
        s.map { ch ->
            val idx = BN_DIGITS.indexOf(ch)
            if (idx >= 0) ('0' + idx) else ch
        }.joinToString("")

    fun estDuration(text: String?): Float {
        val wc = clean(text).split(Regex("\\s+")).filter { it.isNotEmpty() }.size
        return max(2.5f, ((wc * 0.45f + 0.8f) * 10f).roundToInt() / 10f)
    }

    fun parseHighlightedWords(text: String): List<StyledWord> {
        val out = mutableListOf<StyledWord>()
        var highlighted = false
        val parts = text.split("**")
        for (idx in parts.indices) {
            val part = parts[idx]
            if (part.isNotEmpty()) {
                part.split(Regex("\\s+")).filter { it.isNotEmpty() }.forEach { w ->
                    out += StyledWord(w, highlighted)
                }
            }
            highlighted = !highlighted
        }
        return out
    }

    fun autoLayout(scene: MotionScene, index: Int, totalCount: Int): String {
        if (scene.type in StudioPresets.SCENE_TYPES) return scene.type
        val t = clean(scene.text)
        if (index == totalCount - 1 && totalCount > 2 &&
            Regex("ফলো|সাবস্ক্রাইব|ধন্যবাদ|শেয়ার|কমেন্ট").containsMatchIn(t)
        ) return "cta"
        if (t.contains("|")) return if (Regex("vs|বনাম", RegexOption.IGNORE_CASE).containsMatchIn(t)) "compare" else "list"
        if (t.startsWith("\"") || t.startsWith("“")) return "quote"
        if (t.contains('?') || t.contains('？')) return "question"
        if (Regex("[০-৯0-9]").containsMatchIn(t) && t.split(Regex("\\s+")).size <= 9) return "stat"
        return "title"
    }

    fun autoDirectScenes(scenes: List<MotionScene>): List<MotionScene> =
        scenes.mapIndexed { k, s ->
            val emoji = s.emoji.ifBlank {
                StudioPresets.KEYWORD_EMOJI.entries.firstOrNull { s.text.contains(it.key) }?.value ?: ""
            }
            s.copy(
                type = "",
                anim = StudioPresets.ANIMS[(k * 2) % StudioPresets.ANIMS.size],
                emoji = emoji,
                dur = if (s.dur > 0f) s.dur else estDuration(s.text)
            )
        }

    fun luminance(hex: String): Double {
        val cleanHex = hex.removePrefix("#").padStart(6, '0').take(6)
        val n = cleanHex.toLongOrNull(16) ?: 0L
        fun channel(shift: Int): Double {
            val v = ((n shr shift) and 0xFF) / 255.0
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    fun contrastRatio(hexA: String, hexB: String): Double {
        val x = luminance(hexA)
        val y = luminance(hexB)
        return (max(x, y) + 0.05) / (min(x, y) + 0.05)
    }

    fun shadeHex(hex: String, k: Double): String {
        val cleanHex = hex.removePrefix("#").padStart(6, '0').take(6)
        val n = cleanHex.toLongOrNull(16) ?: 0L
        val comps = listOf(16, 8, 0).map { shift ->
            val v = ((n shr shift) and 0xFF).toInt()
            val next = if (k > 0) v + (255 - v) * k else v * (1 + k)
            next.roundToInt().coerceIn(0, 255).toString(16).padStart(2, '0')
        }
        return "#${comps.joinToString("")}".uppercase()
    }

    fun autoAccentColor(scene: MotionScene, theme: MotionTheme): String? {
        val combined = "${scene.text.replace("**", "")} ${scene.sub}"
        val rule = StudioPresets.MOOD_RULES.firstOrNull { it.regex.containsMatchIn(combined) } ?: return null
        var c = rule.accentHex
        var tries = 0
        while (contrastRatio(c, theme.bg) < 3.0 && tries++ < 8) {
            c = shadeHex(c, if (luminance(theme.bg) > 0.4) -0.18 else 0.18)
        }
        return c
    }

    fun topMood(scenes: List<MotionScene>): Int {
        val counts = IntArray(StudioPresets.MOOD_RULES.size)
        scenes.forEach { s ->
            val txt = "${s.text} ${s.sub} ${s.vt}"
            StudioPresets.MOOD_RULES.forEachIndexed { idx, rule ->
                if (rule.regex.containsMatchIn(txt)) counts[idx]++
            }
        }
        val mx = counts.maxOrNull() ?: 0
        return if (mx > 0) counts.indexOfFirst { it == mx } else -1
    }

    fun sceneAllText(s: MotionScene): String {
        val parts = mutableListOf(s.vt, s.voice, s.text, s.sub, s.name, s.q)
        fun walk(el: List<Spec4Element>?) {
            el?.forEach { e ->
                e.text?.let { parts += it }
                e.label?.let { parts += it }
                e.say?.let { parts += it }
                walk(e.children)
            }
        }
        walk(s.el)
        return parts.filter { it.isNotBlank() }.joinToString(" ")
    }

    fun computeAutoTransitions(scenes: List<MotionScene>): Map<Int, String> {
        val out = mutableMapOf<Int, String>()
        var prev: String? = null
        val fallbackSeq = listOf("dissolve", "swl", "zoom", "light", "slu", "swr")
        for (i in 1 until scenes.size) {
            val txtCur = sceneAllText(scenes[i])
            val txtPrev = sceneAllText(scenes[i - 1])
            val scores = mutableMapOf<String, Int>()
            StudioPresets.TRANSITION_REGEX_RULES.forEach { (id, re) ->
                val c1 = re.findAll(txtCur).count()
                val c2 = re.findAll(txtPrev).count()
                if (c1 > 0 || c2 > 0) scores[id] = c1 * 2 + c2
            }
            var best: String? = null
            var bestScore = 0
            StudioPresets.TRANSITION_REGEX_RULES.forEach { (id, _) ->
                val sc = scores[id] ?: 0
                if (sc > bestScore && id != prev) {
                    bestScore = sc
                    best = id
                }
            }
            if (best == null) {
                var candidate = fallbackSeq[(i - 1) % fallbackSeq.size]
                if (candidate == prev) candidate = fallbackSeq[i % fallbackSeq.size]
                best = candidate
            }
            if (i == scenes.lastIndex && best in setOf("glitch", "spin", "whip", "flash")) {
                best = "dissolve"
            }
            out[i] = best!!
            prev = best
        }
        return out
    }

    fun englishKeywordFor(scene: MotionScene): String {
        if (scene.q.isNotBlank()) return scene.q
        val t = clean(scene.text)
        val found = StudioPresets.BN_EN_KW.entries.firstOrNull { t.contains(it.key) }
        return found?.value ?: t.split(Regex("\\s+")).take(2).joinToString(" ").ifBlank { "bangladesh nature" }
    }

    fun convertToSpec4(project: MotionProject): MotionProject {
        if (project.isPro) return project
        val ratio = StageRatio.fromCode(project.ratio)
        val th = StudioPresets.ALL_THEMES[project.theme] ?: StudioPresets.BASE_THEMES.getValue("warm")
        val sw = ratio.stageW.toFloat()
        val sh = ratio.stageH.toFloat()
        val fontSize = (sh * (if (sh > sw) 0.05f else 0.09f)).roundToInt().toFloat()
        val newScenes = project.scenes.map { s ->
            if (s.el != null) s
            else {
                val list = mutableListOf<Spec4Element>()
                val formatted = s.text.replace(Regex("\\*\\*([^*]+)\\*\\*"), "[$1]")
                list += Spec4Element(
                    uid = UUID.randomUUID().toString().take(8),
                    type = "text",
                    x = sw / 2f,
                    y = sh / 2f,
                    w = sw * 0.82f,
                    size = fontSize,
                    text = formatted,
                    color = "ink",
                    hl = "accent",
                    animIn = ElementAnimIn(fx = if (s.anim in listOf("up", "pop", "zoom", "drop")) s.anim else "up")
                )
                if (s.sub.isNotBlank()) {
                    list += Spec4Element(
                        uid = UUID.randomUUID().toString().take(8),
                        type = "text",
                        x = sw / 2f,
                        y = sh * 0.30f,
                        w = sw * 0.8f,
                        size = (sh * 0.034f).roundToInt().toFloat(),
                        text = s.sub,
                        color = "muted",
                        animIn = ElementAnimIn(fx = "fade")
                    )
                }
                s.copy(vt = s.vt.ifBlank { clean(s.text) }, el = list)
            }
        }
        return project.copy(
            spec = 4,
            stage = ratio.code,
            colors = Spec4Colors(bg = th.bg, bg2 = th.bg, ink = th.fg, accent = th.ac, accent2 = th.ac),
            background = Spec4Background("bg", "bg2"),
            scenes = newScenes
        )
    }

    private data class AutoVisualRule(val regex: Regex, val emoji: String, val role: String)
    private val AUTO_VISUAL_RULES = listOf(
        AutoVisualRule(Regex("টাকা|দাম|আয়|ইনকাম|লাভ|ব্যবসা|সেল|offer|price|money|profit", RegexOption.IGNORE_CASE), "💰", "business"),
        AutoVisualRule(Regex("শিক্ষা|পড়া|স্কুল|শেখ|কোর্স|learn|study|class", RegexOption.IGNORE_CASE), "📚", "teacher"),
        AutoVisualRule(Regex("স্বাস্থ্য|ডাক্তার|রোগ|চিকিৎসা|health|doctor", RegexOption.IGNORE_CASE), "🏥", "doctor"),
        AutoVisualRule(Regex("খাবার|রান্না|খাও|ডিম|মুরগি|food|cook", RegexOption.IGNORE_CASE), "🍳", "chef"),
        AutoVisualRule(Regex("খেলা|ক্রিকেট|ফুটবল|ক্যারম|game|sport", RegexOption.IGNORE_CASE), "⚽", "sports"),
        AutoVisualRule(Regex("কম্পিউটার|অ্যাপ|ওয়েব|এআই|AI|software|code|টেক|মোবাইল", RegexOption.IGNORE_CASE), "💻", "tech"),
        AutoVisualRule(Regex("ভ্রমণ|ঘুর|travel|trip|দেশ", RegexOption.IGNORE_CASE), "✈️", "generic"),
        AutoVisualRule(Regex("নিরাপ|সুরক্ষা|secure|safe", RegexOption.IGNORE_CASE), "🛡️", "business"),
        AutoVisualRule(Regex("ডেলিভারি|পণ্য|অর্ডার|delivery|order", RegexOption.IGNORE_CASE), "📦", "business"),
        AutoVisualRule(Regex("প্রশ্ন|কেন|কীভাবে|জানেন|\\?"), "🤔", "teacher"),
        AutoVisualRule(Regex("ফলো|সাবস্ক্রাইব|যোগাযোগ|কল|follow|subscribe|contact", RegexOption.IGNORE_CASE), "👉", "business"),
        AutoVisualRule(Regex("সময়|দ্রুত|ঘণ্টা|মিনিট|time|fast", RegexOption.IGNORE_CASE), "⏰", "business"),
        AutoVisualRule(Regex("ভালো|সফল|জয়|সেরা|success|best", RegexOption.IGNORE_CASE), "🏆", "generic"),
        AutoVisualRule(Regex("সমস্যা|ভুল|ক্ষতি|problem|risk", RegexOption.IGNORE_CASE), "⚠️", "generic")
    )

    fun enrichSpec4Project(project: MotionProject): MotionProject {
        if (project.spec < 4) return project
        val sr = StageRatio.fromCode(project.stage.ifBlank { project.ratio })
        val sw = sr.stageW.toFloat()
        val sh = sr.stageH.toFloat()
        val minDim = min(sw, sh)
        val skins = listOf("#F2C29B", "#E0A678", "#C68A5C", "#8D5A3B")
        val hairs = listOf("#2B1D16", "#4A2C17", "#111111", "#6B3F1D")
        val shirts = listOf("accent", "#2F7DE1", "#16A34A", "accent2")
        val genEmojis = listOf("💡", "🎯", "✨", "📌", "🚀")
        val defRoles = listOf("business", "teacher", "tech", "business")
        val n = project.scenes.size

        val enriched = project.scenes.mapIndexed { i, sc ->
            val curEl = sc.el ?: return@mapIndexed sc
            if (curEl.any { it.type in setOf("emoji", "char", "icon3d", "person") }) return@mapIndexed sc
            val tx = (sc.vt.ifBlank { sc.text }) + " " + curEl.joinToString(" ") { it.text ?: it.label ?: "" }
            val match = AUTO_VISUAL_RULES.firstOrNull { it.regex.containsMatchIn(tx) }
            val em = match?.emoji ?: when (i) {
                0 -> "🔥"
                n - 1 -> "👉"
                else -> genEmojis[i % genEmojis.size]
            }
            val role = match?.role ?: defRoles[i % defRoles.size]
            val mood = when {
                Regex("\\?|প্রশ্ন|কেন|কীভাবে").containsMatchIn(tx) -> "thinking"
                Regex("সমস্যা|ভুল|ক্ষতি|problem|risk", RegexOption.IGNORE_CASE).containsMatchIn(tx) -> "surprised"
                else -> "happy"
            }
            val extras = listOf(
                Spec4Element(
                    uid = UUID.randomUUID().toString().take(8),
                    type = "emoji",
                    charEmoji = em,
                    x = (sw * 0.1f).roundToInt().toFloat(),
                    y = (sh * 0.14f).roundToInt().toFloat(),
                    size = (minDim * 0.12f).roundToInt().toFloat(),
                    animIn = ElementAnimIn("pop"),
                    at = 0.2f,
                    floatAmp = 8f,
                    autoGenerated = true
                ),
                Spec4Element(
                    uid = UUID.randomUUID().toString().take(8),
                    type = "person",
                    role = role,
                    gender = if (i % 2 == 1) "F" else "M",
                    mood = mood,
                    act = if (i == n - 1) "point" else "wave",
                    skin = skins[i % 4],
                    hair = hairs[i % 4],
                    shirt = shirts[i % 4],
                    x = (sw * 0.85f).roundToInt().toFloat(),
                    y = (sh * (if (sh > sw) 0.66f else 0.62f)).roundToInt().toFloat(),
                    size = (minDim * 0.42f).roundToInt().toFloat(),
                    animIn = ElementAnimIn("pop"),
                    at = 0.5f,
                    floatAmp = 6f,
                    autoGenerated = true
                )
            )
            sc.copy(el = curEl + extras)
        }
        return project.copy(
            ptrans = if (project.ptrans == "none") "wipe" else project.ptrans,
            mblur = true,
            scenes = enriched
        )
    }

    fun reflowProjectRatio(project: MotionProject, newRatioCode: String): MotionProject {
        val newRatio = StageRatio.fromCode(newRatioCode)
        if (!project.isPro || project.stage == newRatio.code) {
            return project.copy(ratio = newRatio.code)
        }
        val oldRatio = StageRatio.fromCode(project.stage)
        val kx = newRatio.stageW.toFloat() / oldRatio.stageW.toFloat()
        val ky = newRatio.stageH.toFloat() / oldRatio.stageH.toFloat()
        val s = sqrt(kx * ky)

        fun scaleEl(e: Spec4Element): Spec4Element = e.copy(
            x = e.x * kx,
            y = e.y * ky,
            w = e.w?.let { it * kx },
            h = e.h?.let { it * ky },
            size = e.size?.let { it * s },
            r = e.r?.let { it * s },
            lw = e.lw?.let { it * s },
            pts = e.pts?.map { (px, py) -> (px * kx) to (py * ky) },
            toPt = e.toPt?.let { (tx, ty) -> (tx * kx) to (ty * ky) },
            children = e.children.map { scaleEl(it) }
        )

        val scaledScenes = project.scenes.map { sc ->
            sc.copy(el = sc.el?.map { scaleEl(it) })
        }
        return project.copy(
            ratio = newRatio.code,
            stage = newRatio.code,
            scenes = scaledScenes
        )
    }

    fun extractVoiceText(project: MotionProject, fmt: String, stripEmoji: Boolean): String {
        val lines = project.scenes.mapNotNull { sc ->
            var t = sc.voice.ifBlank { sc.vt.ifBlank { sc.text } }
                .replace("**", "")
                .replace("|", "। ")
            if (stripEmoji) {
                t = EMOJI_STRIP_RE.replace(t, "")
            }
            t = t.replace(Regex("\\s+"), " ").trim()
            if (t.isEmpty()) return@mapNotNull null
            if (fmt == "who") {
                val speaker = when (sc.who.uppercase().firstOrNull()) {
                    'M' -> project.names.m.ifBlank { "ছেলে" }
                    'F' -> project.names.f.ifBlank { "মেয়ে" }
                    else -> ""
                }
                if (speaker.isNotEmpty()) "$speaker: $t" else t
            } else t
        }
        return if (fmt == "para") lines.joinToString(" ") else lines.joinToString("\n")
    }

    fun splitTextIntoScenes(rawText: String, targetScenes: Int = 8): List<MotionScene> {
        val cleaned = rawText.replace("\r", "").trim()
        if (cleaned.isEmpty()) return emptyList()
        val rawUnits = cleaned
            .split(Regex("""(?<=[।.!?])\s+|\n+"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val merged = mutableListOf<String>()
        if (rawUnits.size <= targetScenes) {
            merged.addAll(rawUnits)
        } else {
            val perBucket = max(1, ceil(rawUnits.size.toDouble() / targetScenes).toInt())
            var i = 0
            while (i < rawUnits.size) {
                merged += rawUnits.subList(i, min(rawUnits.size, i + perBucket)).joinToString(" ")
                i += perBucket
            }
        }
        return merged.mapIndexed { idx, line ->
            MotionScene(
                id = "s${idx + 1}",
                text = line,
                dur = estDuration(line),
                anim = StudioPresets.ANIMS[(idx * 2) % StudioPresets.ANIMS.size],
                emoji = StudioPresets.KEYWORD_EMOJI.entries.firstOrNull { line.contains(it.key) }?.value ?: ""
            )
        }
    }
}
