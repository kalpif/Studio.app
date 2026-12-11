package com.example.parser

import com.example.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object LooseJsonParser {

    private val FENCE_RE = Regex("```[a-zA-Z]*")
    private val BAD_ESCAPE_RE = Regex("""\\(["\\/bfnrtu])|\\""")
    private val TRAILING_COMMA_RE = Regex(""",\s*([}\]])""")
    private val HEX_COLOR_RE = Regex("^#[0-9a-fA-F]{6}$")

    fun parseLooseProject(rawInput: String): MotionProject {
        val stripped = rawInput.replace(FENCE_RE, "").trim()
        val braceIdx = stripped.indexOf('{')
        if (braceIdx < 0) {
            throw IllegalArgumentException("JSON-এর শুরু ({) পাওয়া যায়নি")
        }
        val t = stripped.substring(braceIdx)

        fun stripBadEscapes(x: String): String =
            BAD_ESCAPE_RE.replace(x) { m ->
                if (m.groupValues[1].isNotEmpty()) m.value else ""
            }

        fun stripTrailingCommas(x: String): String = TRAILING_COMMA_RE.replace(x, "$1")
        fun normalizeQuotes(x: String): String =
            x.replace('“', '"').replace('”', '"').replace('‘', '\'').replace('’', '\'')

        fun tryParse(x: String): JSONObject? = try {
            JSONObject(x)
        } catch (_: Exception) {
            null
        }

        fun salvage(x: String): JSONObject? {
            var e = x.length
            repeat(8) {
                e = x.lastIndexOf('}', e - 1)
                if (e < 0) return null
                for (suffix in listOf("", "]}", "}", "]}}")) {
                    val candidate = tryParse(x.substring(0, e + 1) + suffix)
                    if (candidate != null && candidate.has("scenes")) return candidate
                }
            }
            return null
        }

        val lastBrace = t.lastIndexOf('}')
        val mainSlice = if (lastBrace >= 0) t.substring(0, lastBrace + 1) else t

        var firstError: String? = null
        try {
            JSONObject(mainSlice)
        } catch (e: Exception) {
            firstError = e.message
        }

        val transforms: List<(String) -> String> = listOf(
            { it },
            { stripTrailingCommas(stripBadEscapes(normalizeQuotes(it))) }
        )

        var parsed: JSONObject? = null
        for (fn in transforms) {
            val cleanedMain = fn(mainSlice)
            val candidate = tryParse(cleanedMain) ?: salvage(fn(t))
            if (candidate != null && candidate.has("scenes")) {
                parsed = candidate
                break
            }
        }

        val root = parsed ?: throw IllegalArgumentException(
            "${firstError ?: "গঠন ভুল"} — শুধু raw JSON কোড-ব্লকে দিন"
        )
        val scenesArr = root.optJSONArray("scenes")
        if (scenesArr == null || scenesArr.length() == 0) {
            throw IllegalArgumentException("scenes পাওয়া যায়নি")
        }
        return fromJsonObject(root)
    }

    fun fromJsonObject(root: JSONObject): MotionProject {
        val spec = root.optInt("spec", 0)
        val ratioRaw = root.optString("ratio", "9:16").ifBlank { "9:16" }
        val stageRaw = root.optString("stage", "").ifBlank {
            if (StageRatio.entries.any { it.code == ratioRaw }) ratioRaw else if (spec >= 4) "16:9" else "9:16"
        }
        val namesObj = root.optJSONObject("names")
        val names = SpeakerNames(
            m = namesObj?.optString("M", "") ?: "",
            f = namesObj?.optString("F", "") ?: ""
        )

        val colorsObj = root.optJSONObject("colors")
        val colors = if (colorsObj != null) {
            Spec4Colors(
                bg = colorsObj.optString("bg", "#F6F7FB"),
                bg2 = colorsObj.optString("bg2", "#FFFFFF"),
                ink = colorsObj.optString("ink", "#1B1B2F"),
                accent = colorsObj.optString("accent", "#FF5A1F"),
                accent2 = colorsObj.optString("accent2", "#FFB703"),
                muted = colorsObj.optString("muted", "#6B7280"),
                good = colorsObj.optString("good", "#16A34A")
            )
        } else Spec4Colors()

        val bgObj = root.optJSONObject("background")
        val background = if (bgObj != null) {
            Spec4Background(
                color = bgObj.optString("color", "bg"),
                to = bgObj.optString("to", "bg2")
            )
        } else Spec4Background()

        val fontsObj = root.optJSONObject("fonts")
        val font = fontsObj?.optString("head", "")?.ifBlank { null }
            ?: root.optString("font", "Hind Siliguri").ifBlank { "Hind Siliguri" }

        val voiceVal = root.opt("voice")
        val vmode = when (voiceVal) {
            is JSONObject -> voiceVal.optString("mode", "")
            is String -> voiceVal
            else -> root.optString("vmode", "")
        }

        val scenesArr = root.optJSONArray("scenes") ?: JSONArray()
        val scenes = mutableListOf<MotionScene>()
        for (i in 0 until scenesArr.length()) {
            val sObj = scenesArr.optJSONObject(i) ?: continue
            scenes += parseScene(sObj, i)
        }

        val ptcObj = root.optJSONObject("ptc")
        val ptc = if (ptcObj != null) {
            ParticleConfig(
                on = ptcObj.optBoolean("on", false),
                type = ptcObj.optString("type", "confetti"),
                n = ptcObj.optInt("n", 40),
                speed = ptcObj.optInt("speed", 100),
                size = ptcObj.optInt("size", 100),
                whenMode = ptcObj.optString("whenMode", ptcObj.optString("when", "all"))
            )
        } else ParticleConfig()

        val mixObj = root.optJSONObject("mix")
        val mix = if (mixObj != null) {
            AudioMixConfig(
                duck = mixObj.optBoolean("duck", false),
                level = mixObj.optInt("level", 30),
                smooth = mixObj.optInt("smooth", 50),
                fade = mixObj.optBoolean("fade", false),
                voiceVol = mixObj.optInt("voiceVol", mixObj.optInt("vvol", 100)),
                musicVol = mixObj.optInt("musicVol", 25)
            )
        } else AudioMixConfig()

        val vtrObj = root.optJSONObject("vtr")
        val vtr = if (vtrObj != null) {
            val perObj = vtrObj.optJSONObject("perScene") ?: vtrObj.optJSONObject("per")
            val perMap = mutableMapOf<Int, String>()
            perObj?.keys()?.forEach { key ->
                key.toIntOrNull()?.let { idx -> perMap[idx] = perObj.optString(key) }
            }
            VideoTransitionConfig(
                on = vtrObj.optBoolean("on", true),
                mode = vtrObj.optString("mode", "auto"),
                kind = vtrObj.optString("kind", "dissolve"),
                speed = vtrObj.optDouble("speed", vtrObj.optDouble("sp", 1.0)).toFloat(),
                perScene = perMap
            )
        } else VideoTransitionConfig()

        return MotionProject(
            spec = if (spec >= 4) 4 else 0,
            title = root.optString("title", "নতুন ভিডিও").ifBlank { "নতুন ভিডিও" },
            brand = root.optString("brand", "BanglaMotion"),
            theme = root.optString("theme", "warm").ifBlank { "warm" },
            ratio = if (StageRatio.entries.any { it.code == ratioRaw }) ratioRaw else stageRaw,
            stage = stageRaw,
            cta = root.optString("cta", ""),
            safe = root.optBoolean("safe", false),
            prog = if (root.has("prog")) root.optBoolean("prog", true) else true,
            trans = root.optString("trans", "fade").ifBlank { "fade" },
            ptrans = root.optString("ptrans", "none").ifBlank { "none" },
            font = font,
            tfx = root.optString("tfx", "none").ifBlank { "none" },
            pat = if (root.has("pat") && !root.isNull("pat")) root.optInt("pat") else null,
            deco = root.optString("deco", "none").ifBlank { "none" },
            mt = root.optInt("mt", 0),
            aspd = root.optDouble("aspd", 1.0).toFloat(),
            autoc = if (root.has("autoc")) root.optBoolean("autoc", true) else true,
            sub = root.optBoolean("sub", spec >= 4),
            autoSub = if (root.has("autoSub")) root.optBoolean("autoSub", true) else true,
            substyle = root.optString("substyle", "dark").ifBlank { "dark" },
            subSize = root.optInt("subSize", 100),
            subPos = root.optString("subPos", "bot").ifBlank { "bot" },
            shd = if (root.has("shd")) root.optBoolean("shd", true) else true,
            mblur = root.optBoolean("mblur", spec >= 4),
            vmode = vmode,
            names = names,
            colors = colors,
            background = background,
            scenes = scenes,
            ptc = ptc,
            mix = mix,
            vtr = vtr,
            globalBgUri = root.optString("globalBgUri", "").ifBlank { null },
            logoUri = root.optString("logoUri", "").ifBlank { null },
            voiceAudioUri = root.optString("voiceAudioUri", "").ifBlank { null },
            musicAudioUri = root.optString("musicAudioUri", "").ifBlank { null }
        )
    }

    private fun parseScene(obj: JSONObject, index: Int): MotionScene {
        val rawText = obj.optString("text", "")
        val rawSub = obj.optString("sub", "")
        val rawVt = obj.optString("voiceText", obj.optString("vt", ""))
        val rawVoice = obj.optString("voice", obj.optString("say", ""))
        val rawName = obj.optString("name", obj.optString("nm", ""))
        val elArr = obj.optJSONArray("el")
        val elements = if (elArr != null) {
            (0 until elArr.length()).mapNotNull { j ->
                elArr.optJSONObject(j)?.let { parseElement(it) }
            }
        } else null

        val derivedText = if (rawText.isNotBlank()) {
            rawText
        } else {
            val firstTextEl = elements?.firstOrNull { it.type == "text" && !it.text.isNullOrBlank() }
            firstTextEl?.text?.replace("[", "")?.replace("]", "") ?: rawName
        }

        val acRaw = obj.optString("ac", "")
        val whoRaw = obj.optString("who", "").lowercase()
        val who = when {
            Regex("^(m|male|boy|ছেলে)").containsMatchIn(whoRaw) -> "M"
            Regex("^(f|female|girl|মেয়ে)").containsMatchIn(whoRaw) -> "F"
            else -> ""
        }
        val animRaw = obj.optString("anim", "")
        val anim = if (animRaw in StudioPresets.ANIMS) animRaw else StudioPresets.ANIMS[(index * 2) % StudioPresets.ANIMS.size]
        val durRaw = obj.optDouble("dur", Double.NaN)
        val dur = if (!durRaw.isNaN() && durRaw > 0) durRaw.toFloat() else TextSplitting.estDuration(derivedText.ifBlank { rawVt })

        val bgObj = obj.optJSONObject("bg")
        val bg = bgObj?.let {
            Spec4Background(
                color = it.optString("color", "bg"),
                to = it.optString("to", "bg2")
            )
        }

        val wtArr = obj.optJSONArray("wt")
        val wt = wtArr?.let { arr ->
            (0 until arr.length()).map { arr.optDouble(it, 0.0).toFloat() }
        }

        return MotionScene(
            id = obj.optString("id", "s${index + 1}"),
            name = rawName,
            text = derivedText,
            sub = rawSub,
            emoji = obj.optString("emoji", ""),
            who = who,
            type = obj.optString("type", ""),
            q = obj.optString("q", ""),
            voice = rawVoice,
            vt = rawVt,
            dur = dur,
            anim = anim,
            ac = if (HEX_COLOR_RE.matches(acRaw)) acRaw else "",
            mediaUri = obj.optString("mediaUri", "").ifBlank { null },
            bg = bg,
            wt = wt,
            el = elements
        )
    }

    fun parseElement(obj: JSONObject): Spec4Element {
        val inObj = obj.optJSONObject("in")
        val animIn = ElementAnimIn(
            fx = inObj?.optString("fx", obj.optString("fx", "up"))?.ifBlank { "up" } ?: "up",
            dur = inObj?.optDouble("dur", 0.55)?.toFloat() ?: 0.55f
        )
        val outObj = obj.optJSONObject("out")
        val animOut = outObj?.let {
            ElementAnimOut(
                fx = it.optString("fx", ""),
                at = if (it.has("at") && !it.isNull("at")) it.optDouble("at").toFloat() else null
            )
        }

        val childArr = obj.optJSONArray("children")
        val children = if (childArr != null) {
            (0 until childArr.length()).mapNotNull { i ->
                childArr.optJSONObject(i)?.let { parseElement(it) }
            }
        } else emptyList()

        val ptsArr = obj.optJSONArray("pts")
        val pts = ptsArr?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONArray(i)?.let { pair ->
                    if (pair.length() >= 2) pair.optDouble(0, 0.0).toFloat() to pair.optDouble(1, 0.0).toFloat() else null
                }
            }
        }

        val toArr = obj.optJSONArray("to")
        val toPt = if (toArr != null && toArr.length() >= 2) {
            toArr.optDouble(0, 300.0).toFloat() to toArr.optDouble(1, 0.0).toFloat()
        } else null

        val ticksArr = obj.optJSONArray("ticks")
        val ticks = ticksArr?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { t ->
                    TimelineTick(t.optDouble("p", 0.0).toFloat(), t.optString("l", ""))
                }
            }
        }

        val dataArr = obj.optJSONArray("data")
        val barData = dataArr?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { d ->
                    BarDataItem(
                        l = d.optString("l", ""),
                        v = d.optDouble("v", 0.0).toFloat(),
                        c = d.optString("c", "").ifBlank { null }
                    )
                }
            }
        }

        val colorsArr = obj.optJSONArray("colors")
        val colors = colorsArr?.let { arr ->
            (0 until arr.length()).map { arr.optString(it, "accent") }
        }

        fun optFloatOrNull(key: String): Float? =
            if (obj.has(key) && !obj.isNull(key)) obj.optDouble(key).toFloat() else null

        fun optIntOrNull(key: String): Int? =
            if (obj.has(key) && !obj.isNull(key)) obj.optInt(key) else null

        fun optStrOrNull(key: String): String? =
            if (obj.has(key) && !obj.isNull(key)) obj.optString(key) else null

        val type = obj.optString("type", "text").ifBlank { "text" }

        return Spec4Element(
            uid = obj.optString("uid", "").ifBlank { UUID.randomUUID().toString().take(8) },
            type = type,
            x = obj.optDouble("x", 0.0).toFloat(),
            y = obj.optDouble("y", 0.0).toFloat(),
            w = optFloatOrNull("w"),
            h = optFloatOrNull("h"),
            r = optFloatOrNull("r"),
            size = optFloatOrNull("size"),
            weight = optIntOrNull("weight"),
            lh = optFloatOrNull("lh"),
            scale = obj.optDouble("scale", 1.0).toFloat(),
            rot = obj.optDouble("rot", 0.0).toFloat(),
            opacity = optFloatOrNull("opacity"),
            floatAmp = obj.optDouble("float", obj.optDouble("floatAmp", 0.0)).toFloat(),
            text = optStrOrNull("text"),
            label = optStrOrNull("label"),
            icon = optStrOrNull("icon"),
            name = optStrOrNull("name"),
            charEmoji = optStrOrNull("char") ?: optStrOrNull("charEmoji"),
            color = optStrOrNull("color"),
            hl = optStrOrNull("hl"),
            bg = optStrOrNull("bg"),
            stroke = optStrOrNull("stroke"),
            lw = optFloatOrNull("lw"),
            tc = optStrOrNull("tc"),
            lc = optStrOrNull("lc"),
            rc = optStrOrNull("rc"),
            land = optStrOrNull("land"),
            bc = optStrOrNull("bc"),
            bw = optFloatOrNull("bw"),
            font = optStrOrNull("font"),
            at = optFloatOrNull("at"),
            syncAt = optFloatOrNull("_at") ?: optFloatOrNull("syncAt"),
            dur = optFloatOrNull("dur"),
            delay = optFloatOrNull("delay"),
            say = optStrOrNull("say"),
            spin = optFloatOrNull("spin"),
            shadow = if (obj.has("shadow") && !obj.isNull("shadow")) obj.optBoolean("shadow") else null,
            clip = obj.optBoolean("clip", false),
            locked = obj.optBoolean("locked", false),
            hidden = obj.optBoolean("hidden", false),
            autoGenerated = obj.optInt("auto", 0) == 1 || obj.optBoolean("autoGenerated", false),
            animIn = animIn,
            animOut = animOut,
            children = children,
            role = obj.optString("role", "generic"),
            gender = obj.optString("gender", "M"),
            mood = obj.optString("mood", "happy"),
            act = obj.optString("act", "wave"),
            skin = obj.optString("skin", "#F2C29B"),
            hair = obj.optString("hair", "#2B1D16"),
            hairStyle = obj.optString("hairStyle", ""),
            shirt = obj.optString("shirt", "accent"),
            glasses = obj.optBoolean("glasses", false),
            talk = if (obj.has("talk")) obj.optBoolean("talk", true) else true,
            flip = obj.optBoolean("flip", false),
            n = optIntOrNull("n"),
            colors = colors,
            dir = optFloatOrNull("dir"),
            spread = optFloatOrNull("spread"),
            speed = optFloatOrNull("speed"),
            gravity = optFloatOrNull("gravity"),
            life = optFloatOrNull("life"),
            shape = optStrOrNull("shape"),
            pts = pts,
            toPt = toPt,
            head = optFloatOrNull("head"),
            fromVal = optFloatOrNull("from"),
            toVal = optFloatOrNull("to"),
            value = optFloatOrNull("value"),
            maxVal = optFloatOrNull("max"),
            prefix = optStrOrNull("prefix"),
            suffix = optStrOrNull("suffix"),
            bnDigits = if (obj.has("bn")) obj.optBoolean("bn", true) else obj.optBoolean("bnDigits", true),
            ticks = ticks,
            barData = barData,
            mode = optStrOrNull("mode"),
            route = if (obj.has("route")) obj.optBoolean("route", true) else true,
            mediaId = optStrOrNull("mid") ?: optStrOrNull("mediaId"),
            mediaUri = optStrOrNull("mediaUri"),
            frame = optStrOrNull("frame"),
            fit = obj.optString("fit", "cover"),
            mirror = obj.optBoolean("mirror", false),
            kb = obj.optDouble("kb", 0.0).toFloat(),
            startSec = obj.optDouble("start", 0.0).toFloat(),
            endSec = obj.optDouble("end", 0.0).toFloat(),
            vol = obj.optDouble("vol", 1.0).toFloat(),
            mute = obj.optBoolean("mute", false),
            loop = if (obj.has("loop")) obj.optBoolean("loop", true) else true
        )
    }

    fun toJsonString(project: MotionProject, indent: Int = 2): String {
        val root = JSONObject()
        root.put("spec", project.spec)
        root.put("title", project.title)
        root.put("brand", project.brand)
        root.put("theme", project.theme)
        root.put("ratio", project.ratio)
        root.put("stage", project.stage)
        root.put("cta", project.cta)
        root.put("safe", project.safe)
        root.put("prog", project.prog)
        root.put("trans", project.trans)
        root.put("ptrans", project.ptrans)
        root.put("font", project.font)
        root.put("tfx", project.tfx)
        if (project.pat != null) root.put("pat", project.pat)
        root.put("deco", project.deco)
        root.put("mt", project.mt)
        root.put("aspd", project.aspd.toDouble())
        root.put("autoc", project.autoc)
        root.put("sub", project.sub)
        root.put("autoSub", project.autoSub)
        root.put("substyle", project.substyle)
        root.put("subSize", project.subSize)
        root.put("subPos", project.subPos)
        root.put("shd", project.shd)
        root.put("mblur", project.mblur)
        root.put("vmode", project.vmode)
        if (project.globalBgUri != null) root.put("globalBgUri", project.globalBgUri)
        if (project.logoUri != null) root.put("logoUri", project.logoUri)
        if (project.voiceAudioUri != null) root.put("voiceAudioUri", project.voiceAudioUri)
        if (project.musicAudioUri != null) root.put("musicAudioUri", project.musicAudioUri)

        root.put("names", JSONObject().apply {
            put("M", project.names.m)
            put("F", project.names.f)
        })
        root.put("colors", JSONObject().apply {
            put("bg", project.colors.bg)
            put("bg2", project.colors.bg2)
            put("ink", project.colors.ink)
            put("accent", project.colors.accent)
            put("accent2", project.colors.accent2)
            put("muted", project.colors.muted)
            put("good", project.colors.good)
        })
        root.put("background", JSONObject().apply {
            put("color", project.background.color)
            put("to", project.background.to)
        })
        root.put("ptc", JSONObject().apply {
            put("on", project.ptc.on)
            put("type", project.ptc.type)
            put("n", project.ptc.n)
            put("speed", project.ptc.speed)
            put("size", project.ptc.size)
            put("whenMode", project.ptc.whenMode)
        })
        root.put("mix", JSONObject().apply {
            put("duck", project.mix.duck)
            put("level", project.mix.level)
            put("smooth", project.mix.smooth)
            put("fade", project.mix.fade)
            put("voiceVol", project.mix.voiceVol)
            put("musicVol", project.mix.musicVol)
        })
        root.put("vtr", JSONObject().apply {
            put("on", project.vtr.on)
            put("mode", project.vtr.mode)
            put("kind", project.vtr.kind)
            put("speed", project.vtr.speed.toDouble())
            val per = JSONObject()
            project.vtr.perScene.forEach { (k, v) -> per.put(k.toString(), v) }
            put("perScene", per)
        })
        val scenesArr = JSONArray()
        project.scenes.forEach { s -> scenesArr.put(sceneToJson(s)) }
        root.put("scenes", scenesArr)
        return if (indent > 0) root.toString(indent) else root.toString()
    }

    private fun sceneToJson(s: MotionScene): JSONObject = JSONObject().apply {
        put("id", s.id)
        if (s.name.isNotBlank()) put("name", s.name)
        put("text", s.text)
        if (s.sub.isNotBlank()) put("sub", s.sub)
        if (s.emoji.isNotBlank()) put("emoji", s.emoji)
        if (s.who.isNotBlank()) put("who", s.who)
        if (s.type.isNotBlank()) put("type", s.type)
        if (s.q.isNotBlank()) put("q", s.q)
        if (s.voice.isNotBlank()) put("voice", s.voice)
        if (s.vt.isNotBlank()) put("voiceText", s.vt)
        put("dur", s.dur.toDouble())
        put("anim", s.anim)
        if (s.ac.isNotBlank()) put("ac", s.ac)
        if (s.mediaUri != null) put("mediaUri", s.mediaUri)
        if (s.bg != null) {
            put("bg", JSONObject().apply {
                put("color", s.bg.color)
                put("to", s.bg.to)
            })
        }
        if (s.wt != null) {
            put("wt", JSONArray().apply { s.wt.forEach { put(it.toDouble()) } })
        }
        if (s.el != null) {
            put("el", JSONArray().apply { s.el.forEach { put(elementToJson(it)) } })
        }
    }

    fun elementToJson(e: Spec4Element): JSONObject = JSONObject().apply {
        put("uid", e.uid)
        put("type", e.type)
        put("x", e.x.toDouble())
        put("y", e.y.toDouble())
        e.w?.let { put("w", it.toDouble()) }
        e.h?.let { put("h", it.toDouble()) }
        e.r?.let { put("r", it.toDouble()) }
        e.size?.let { put("size", it.toDouble()) }
        e.weight?.let { put("weight", it) }
        e.lh?.let { put("lh", it.toDouble()) }
        if (e.scale != 1f) put("scale", e.scale.toDouble())
        if (e.rot != 0f) put("rot", e.rot.toDouble())
        e.opacity?.let { put("opacity", it.toDouble()) }
        if (e.floatAmp != 0f) put("float", e.floatAmp.toDouble())
        e.text?.let { put("text", it) }
        e.label?.let { put("label", it) }
        e.icon?.let { put("icon", it) }
        e.name?.let { put("name", it) }
        e.charEmoji?.let { put("char", it) }
        e.color?.let { put("color", it) }
        e.hl?.let { put("hl", it) }
        e.bg?.let { put("bg", it) }
        e.stroke?.let { put("stroke", it) }
        e.lw?.let { put("lw", it.toDouble()) }
        e.tc?.let { put("tc", it) }
        e.lc?.let { put("lc", it) }
        e.rc?.let { put("rc", it) }
        e.land?.let { put("land", it) }
        e.bc?.let { put("bc", it) }
        e.bw?.let { put("bw", it.toDouble()) }
        e.font?.let { put("font", it) }
        e.at?.let { put("at", it.toDouble()) }
        e.syncAt?.let { put("_at", it.toDouble()) }
        e.dur?.let { put("dur", it.toDouble()) }
        e.delay?.let { put("delay", it.toDouble()) }
        e.say?.let { put("say", it) }
        e.spin?.let { put("spin", it.toDouble()) }
        e.shadow?.let { put("shadow", it) }
        if (e.clip) put("clip", true)
        if (e.locked) put("locked", true)
        if (e.hidden) put("hidden", true)
        if (e.autoGenerated) put("auto", 1)
        put("in", JSONObject().apply {
            put("fx", e.animIn.fx)
            put("dur", e.animIn.dur.toDouble())
        })
        e.animOut?.let { ao ->
            put("out", JSONObject().apply {
                put("fx", ao.fx)
                ao.at?.let { put("at", it.toDouble()) }
            })
        }
        if (e.children.isNotEmpty()) {
            put("children", JSONArray().apply { e.children.forEach { put(elementToJson(it)) } })
        }
        if (e.type == "person") {
            put("role", e.role)
            put("gender", e.gender)
            put("mood", e.mood)
            put("act", e.act)
            put("skin", e.skin)
            put("hair", e.hair)
            if (e.hairStyle.isNotBlank()) put("hairStyle", e.hairStyle)
            put("shirt", e.shirt)
            if (e.glasses) put("glasses", true)
            put("talk", e.talk)
            if (e.flip) put("flip", true)
        }
        if (e.type == "emitter") {
            e.n?.let { put("n", it) }
            e.colors?.let { cs -> put("colors", JSONArray().apply { cs.forEach { put(it) } }) }
            e.dir?.let { put("dir", it.toDouble()) }
            e.spread?.let { put("spread", it.toDouble()) }
            e.speed?.let { put("speed", it.toDouble()) }
            e.gravity?.let { put("gravity", it.toDouble()) }
            e.life?.let { put("life", it.toDouble()) }
            e.shape?.let { put("shape", it) }
        }
        e.pts?.let { pts ->
            put("pts", JSONArray().apply {
                pts.forEach { (px, py) ->
                    put(JSONArray().apply {
                        put(px.toDouble())
                        put(py.toDouble())
                    })
                }
            })
        }
        e.toPt?.let { (tx, ty) ->
            put("to", JSONArray().apply {
                put(tx.toDouble())
                put(ty.toDouble())
            })
        }
        e.head?.let { put("head", it.toDouble()) }
        e.fromVal?.let { put("from", it.toDouble()) }
        e.toVal?.let { put("to", it.toDouble()) }
        e.value?.let { put("value", it.toDouble()) }
        e.maxVal?.let { put("max", it.toDouble()) }
        e.prefix?.let { put("prefix", it) }
        e.suffix?.let { put("suffix", it) }
        if (!e.bnDigits) put("bn", false)
        e.ticks?.let { ts ->
            put("ticks", JSONArray().apply {
                ts.forEach { t -> put(JSONObject().apply { put("p", t.p.toDouble()); put("l", t.l) }) }
            })
        }
        e.barData?.let { ds ->
            put("data", JSONArray().apply {
                ds.forEach { b ->
                    put(JSONObject().apply {
                        put("l", b.l)
                        put("v", b.v.toDouble())
                        b.c?.let { put("c", it) }
                    })
                }
            })
        }
        e.mode?.let { put("mode", it) }
        if (!e.route) put("route", false)
        e.mediaId?.let { put("mid", it) }
        e.mediaUri?.let { put("mediaUri", it) }
        e.frame?.let { put("frame", it) }
        if (e.fit != "cover") put("fit", e.fit)
        if (e.mirror) put("mirror", true)
        if (e.kb != 0f) put("kb", e.kb.toDouble())
        if (e.startSec != 0f) put("start", e.startSec.toDouble())
        if (e.endSec != 0f) put("end", e.endSec.toDouble())
        if (e.vol != 1f) put("vol", e.vol.toDouble())
        if (e.mute) put("mute", true)
        if (!e.loop) put("loop", false)
    }

    fun parseElementsSnapshot(jsonArrayStr: String): List<Spec4Element> {
        val arr = JSONArray(jsonArrayStr)
        return (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let { parseElement(it) }
        }
    }

    fun elementsToSnapshot(elements: List<Spec4Element>): String {
        val arr = JSONArray()
        elements.forEach { arr.put(elementToJson(it)) }
        return arr.toString()
    }
}
