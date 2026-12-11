package com.example.model

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object StudioPresets {

    val FONT_NAMES = listOf(
        "Hind Siliguri",
        "Anek Bangla",
        "Noto Sans Bengali",
        "Mukta",
        "Baloo Da 2",
        "Atma",
        "Galada",
        "Mina",
        "Tiro Bangla",
        "Noto Serif Bengali"
    )

    val ANIMS = listOf("up", "pop", "words", "slide", "fade", "zoom", "drop", "rot", "blur")

    val PRO_FX = listOf(
        "fade" to "ফেড",
        "up" to "নিচ থেকে",
        "down" to "ওপর থেকে",
        "left" to "বাঁ থেকে",
        "right" to "ডান থেকে",
        "pop" to "পপ",
        "stamp" to "স্ট্যাম্প",
        "zoom" to "জুম",
        "drop" to "ঝরা",
        "spin" to "ঘূর্ণি",
        "flip" to "ফ্লিপ",
        "bounce" to "লাফ",
        "tilt" to "টিল্ট"
    )

    val SCENE_TYPES = listOf("title", "question", "stat", "list", "quote", "compare", "cta")
    val SCENE_TYPE_LABELS = mapOf(
        "title" to "টাইটেল",
        "question" to "প্রশ্ন",
        "stat" to "সংখ্যা",
        "list" to "লিস্ট",
        "quote" to "উক্তি",
        "compare" to "তুলনা",
        "cta" to "CTA"
    )

    val ICON_MAP = mapOf(
        "cart" to "🛒", "bag" to "🛍️", "package" to "📦", "box" to "📦",
        "money" to "💵", "truck" to "🚚", "shield" to "🛡️", "clock" to "⏰",
        "headset" to "🎧", "star" to "⭐", "check" to "✅", "phone" to "📞",
        "heart" to "❤️", "bolt" to "⚡", "gift" to "🎁", "pin" to "📍",
        "bell" to "🔔", "mail" to "✉️", "rocket" to "🚀", "bulb" to "💡",
        "chart" to "📈", "lock" to "🔒", "globe" to "🌐", "tag" to "🏷️",
        "card" to "💳", "user" to "👤", "home" to "🏠", "fire" to "🔥"
    )

    val KEYWORD_EMOJI = mapOf(
        "খেলা" to "🎮", "গেম" to "🎮", "টাকা" to "💰", "আয়" to "💰",
        "স্বাস্থ্য" to "🩺", "ডাক্তার" to "🩺", "পড়া" to "📚", "শিক্ষা" to "📚",
        "খাবার" to "🍲", "রান্না" to "🍲", "ঘুরতে" to "✈️", "ভ্রমণ" to "✈️",
        "এআই" to "🤖", "মোবাইল" to "📱", "সময়" to "⏰", "সতর্ক" to "⚠️",
        "ভালোবাসা" to "❤️", "ধন্যবাদ" to "🙏"
    )

    val BN_EN_KW = mapOf(
        "খেলা" to "game", "গেম" to "game", "টাকা" to "money", "আয়" to "income",
        "স্বাস্থ্য" to "health", "ডাক্তার" to "doctor", "পড়া" to "study", "শিক্ষা" to "education",
        "খাবার" to "food", "রান্না" to "cooking", "ঘুম" to "sleep", "পানি" to "water",
        "হাঁট" to "walking", "ভ্রমণ" to "travel", "মোবাইল" to "smartphone", "সময়" to "clock",
        "ব্যবসা" to "business", "গাছ" to "tree", "নদী" to "river", "শহর" to "city",
        "গ্রাম" to "village", "বাংলাদেশ" to "Bangladesh", "ক্রিকেট" to "cricket",
        "ফুটবল" to "football", "মুরগি" to "chicken", "ডিম" to "egg", "হাড়" to "bones",
        "হৃদ" to "heart", "ক্যারম" to "carrom board"
    )

    val BASE_THEMES: Map<String, MotionTheme> = linkedMapOf(
        "warm" to MotionTheme("warm", "ওয়ার্ম", "#F6EAD6", "#2A2118", "#D62828", "#7A6A55"),
        "dark" to MotionTheme("dark", "ডার্ক", "#0F1226", "#FFFFFF", "#FFB703", "#9AA3C7"),
        "ocean" to MotionTheme("ocean", "ওশান", "#0B3D91", "#FFFFFF", "#FFD166", "#BCD0FF"),
        "green" to MotionTheme("green", "সবুজ", "#0D2B1F", "#EAFFF4", "#4ADE80", "#8FC9AA"),
        "sunset" to MotionTheme("sunset", "সানসেট", "#2B0F3A", "#FFF4E6", "#FF7A45", "#D9B3FF"),
        "neon" to MotionTheme("neon", "নিয়ন", "#05060F", "#E9FBFF", "#00F0FF", "#7A8CFF"),
        "pastel" to MotionTheme("pastel", "প্যাস্টেল", "#FDE8EF", "#3B2A4A", "#E0457B", "#8A6F9E"),
        "royal" to MotionTheme("royal", "রয়্যাল", "#14213D", "#FFFFFF", "#FCA311", "#9FB3D9"),
        "rose" to MotionTheme("rose", "রোজ", "#FFF1F2", "#1F1F2E", "#E11D48", "#6B7280"),
        "gold" to MotionTheme("gold", "গোল্ড", "#1A1405", "#FFF8E1", "#FFC107", "#D9C27A"),
        "crimson" to MotionTheme("crimson", "ক্রিমসন", "#2A0A0F", "#FFF1F2", "#FF3B5C", "#E6A0AB"),
        "mint" to MotionTheme("mint", "মিন্ট", "#E9FBF3", "#0C3B2E", "#10B981", "#4D8C78"),
        "sky" to MotionTheme("sky", "স্কাই", "#E8F4FF", "#0B2A4A", "#0EA5E9", "#5B86A8"),
        "violet" to MotionTheme("violet", "ভায়োলেট", "#1B1035", "#F3EAFF", "#A855F7", "#B9A0E0"),
        "coffee" to MotionTheme("coffee", "কফি", "#2B1D14", "#FDF3E7", "#D9A066", "#C2A58A"),
        "peach" to MotionTheme("peach", "পিচ", "#FFF0E6", "#4A2418", "#FF7F50", "#A8705C"),
        "slate" to MotionTheme("slate", "স্লেট", "#1E293B", "#F1F5F9", "#38BDF8", "#94A3B8"),
        "lime" to MotionTheme("lime", "লাইম", "#101A07", "#F4FFE0", "#A3E635", "#9BBD6A"),
        "ink" to MotionTheme("ink", "ইঙ্ক", "#FFFFFF", "#111111", "#E11D48", "#6B7280")
    )

    data class MoodRule(val regex: Regex, val accentHex: String, val themeId: String, val musicStyle: String)
    val MOOD_RULES = listOf(
        MoodRule(Regex("টাকা|আয়|ব্যবসা|লাভ|সোনা|ধন|বিনিয়োগ|দাম|ইনকাম"), "#F5B301", "royal", "tech"),
        MoodRule(Regex("বিপদ|ভয়|সাবধান|ক্ষতি|রাগ|আগুন|ভুল|সতর্ক|মৃত্যু|সমস্যা"), "#EF4444", "sunset", "cine"),
        MoodRule(Regex("ভালোবাসা|পরিবার|হৃদ|বন্ধু|প্রেম|মা-বাবা|কৃতজ্ঞ"), "#EC4899", "rose", "calm"),
        MoodRule(Regex("স্বাস্থ্য|গাছ|প্রকৃতি|সবুজ|পরিবেশ|খাবার|সুস্থ|ফল"), "#22C55E", "green", "calm"),
        MoodRule(Regex("পানি|নদী|সাগর|বৃষ্টি|সমুদ্র|মেঘ"), "#0EA5E9", "ocean", "lofi"),
        MoodRule(Regex("শিক্ষা|বিজ্ঞান|প্রযুক্তি|AI|ইন্টারনেট|মোবাইল|কম্পিউটার|জ্ঞান|পড়া"), "#3B82F6", "neon", "tech"),
        MoodRule(Regex("জয়|সাফল্য|বিজয়|স্বপ্ন|লক্ষ্য|চ্যাম্পিয়ন|খেলা|গোল|শেয়ার"), "#F97316", "sunset", "pop"),
        MoodRule(Regex("রাত|ঘুম|শান্ত|ধ্যান|চাঁদ|তারা|মন\\b"), "#8B5CF6", "dark", "lofi")
    )

    private fun hslToHex(hIn: Int, sIn: Int, lIn: Int): String {
        val h = ((hIn % 360) + 360) % 360
        val s = sIn / 100.0
        val l = lIn / 100.0
        val a = s * min(l, 1.0 - l)
        fun f(n: Int): String {
            val k = (n + h / 30.0) % 12.0
            val c = l - a * max(-1.0, min(min(k - 3.0, 9.0 - k), 1.0))
            return (255.0 * c).roundToInt().coerceIn(0, 255).toString(16).padStart(2, '0')
        }
        return "#${f(0)}${f(8)}${f(4)}".uppercase()
    }

    private data class CGDef(
        val n: String, val e: String, val l: Int, val h0: Int, val hs: Int,
        val bs: Int, val bl: Int, val `as`: Int, val al: Int, val ao: Int,
        val f: List<String>, val an: List<String>, val fx: List<String>, val sp: Float,
        val d: List<String>, val nm: String
    )

    val MT_GROUPS = listOf(
        "💼 কর্পোরেট", "🎬 সিনেমাটিক", "🤖 নিয়ন/টেক", "📱 সোশ্যাল রিলস", "⬜ মিনিমাল",
        "🪔 ঐতিহ্য/উৎসব", "🍭 প্যাস্টেল", "📰 নিউজ/ইনফো", "💎 লাক্সারি", "🌿 নেচার/ফ্রেশ"
    )

    val MOTION_TEMPLATES_100: List<MotionTemplate100> by lazy {
        val cg = listOf(
            CGDef("কর্পোরেট", "💼", 0, 210, 12, 55, 13, 85, 58, 170, listOf("Hind Siliguri", "Anek Bangla"), listOf("slide", "up", "fade"), listOf("none", "shadow"), 1f, listOf("topbar", "sidebar", "lower", "frame", "grid", "corners", "topbar", "dframe", "sidebar", "lower"), "ব্লু চিপ|ফিনান্স প্রো|স্টার্টআপ পিচ|এক্সিকিউটিভ|ট্রাস্ট লাইন|গ্লোবাল বিজ|ক্লিন অফিস|ডেটা ড্যাশ|ব্র্যান্ড লঞ্চ|কনসাল্ট"),
            CGDef("সিনেমাটিক", "🎬", 0, 20, 9, 30, 7, 80, 55, 25, listOf("Noto Serif Bengali", "Tiro Bangla"), listOf("zoom", "blur", "fade"), listOf("glow", "shadow"), 0.85f, listOf("letter", "vig", "letter", "vig", "letter", "vig", "letter", "vig", "corners", "letter"), "ফিল্ম নোয়ার|ব্লকবাস্টার|ট্রেলার|ডকুমেন্টারি|মিডনাইট|এপিক|থ্রিলার|ড্রামা|গোল্ডেন আওয়ার|ক্লাসিক রিল"),
            CGDef("নিয়ন/টেক", "🤖", 0, 260, 14, 80, 6, 100, 60, 140, listOf("Anek Bangla", "Hind Siliguri"), listOf("slide", "words", "drop"), listOf("glow", "outline"), 1.1f, listOf("scan", "grid", "scan", "corners", "grid", "scan", "ring", "grid", "scan", "corners"), "সাইবার|ম্যাট্রিক্স|হলোগ্রাম|গ্লিচ|কোডার|নিয়ন সিটি|এআই ল্যাব|সার্কিট|স্পেস টেক|ফিউচার"),
            CGDef("সোশ্যাল রিলস", "📱", 0, 330, 23, 85, 36, 95, 62, 60, listOf("Baloo Da 2", "Atma"), listOf("pop", "rot", "drop"), listOf("outline", "shadow"), 1.2f, listOf("dots", "ring", "diag", "dots", "wave", "ring", "diag", "dots", "wave", "ring"), "ভাইরাল|ট্রেন্ডি|পপ বাউন্স|ফানি|শর্টস স্টার|স্টোরি গ্লো|হাইপ|ইনফ্লুয়েন্সার|বিট ড্রপ|কুইক ক্লিপ"),
            CGDef("মিনিমাল", "⬜", 1, 0, 36, 8, 96, 75, 48, 0, listOf("Noto Sans Bengali", "Mukta"), listOf("fade", "up", "blur"), listOf("none"), 0.95f, listOf("none", "frame", "none", "sidebar", "none", "topbar", "none", "corners", "none", "frame"), "হোয়াইট স্পেস|ব্ল্যাক লাইন|সফট গ্রে|টাইপো|ক্লিন ফেড|জেন|পেপার|মনো|স্কেচ|এসেনশিয়াল"),
            CGDef("ঐতিহ্য/উৎসব", "🪔", 0, 15, 8, 75, 14, 85, 58, 35, listOf("Galada", "Atma"), listOf("up", "zoom", "fade"), listOf("shadow", "none"), 1f, listOf("dframe", "corners", "wave", "dframe", "dots", "corners", "dframe", "diag", "wave", "dframe"), "স্বর্ণালী|পূজা|ঈদের চাঁদ|নববর্ষ|শাড়ি|আলপনা|রাজকীয়|মেলা|পিঠা উৎসব|বর্ষা"),
            CGDef("প্যাস্টেল", "🍭", 1, 300, 30, 75, 92, 70, 55, 0, listOf("Baloo Da 2", "Mina"), listOf("pop", "up", "rot"), listOf("none", "shadow"), 1.05f, listOf("dots", "wave", "ring", "dots", "diag", "ring", "wave", "dots", "ring", "diag"), "ক্যান্ডি|ড্রিম|কিউট|রংধনু|বাবল|ফুলেল|স্ক্র্যাপবুক|মিল্কশেক|সামার|ম্যাজিক"),
            CGDef("নিউজ/ইনফো", "📰", 0, 0, 6, 70, 12, 85, 55, 0, listOf("Noto Serif Bengali", "Hind Siliguri"), listOf("slide", "up", "drop"), listOf("none", "shadow"), 1f, listOf("lower", "topbar", "lower", "sidebar", "lower", "topbar", "grid", "lower", "sidebar", "lower"), "ব্রেকিং|হেডলাইন|ফ্যাক্ট চেক|রিপোর্ট|লাইভ|ইনফোগ্রাফিক|আপডেট|বিশ্লেষণ|ক্রনিকল|ওয়ার্ল্ড"),
            CGDef("লাক্সারি", "💎", 0, 40, 5, 12, 6, 70, 60, 0, listOf("Tiro Bangla", "Noto Serif Bengali"), listOf("fade", "zoom", "up"), listOf("shadow", "glow"), 0.88f, listOf("dframe", "corners", "dframe", "frame", "corners", "dframe", "frame", "corners", "dframe", "corners"), "গোল্ড ব্ল্যাক|ডায়মন্ড|রয়্যাল ভেলভেট|প্রিমিয়াম|এলিট|জুয়েল|মার্বেল|আর্ট ডেকো|ক্রাউন|পারফিউম"),
            CGDef("নেচার/ফ্রেশ", "🌿", 1, 110, 11, 45, 93, 60, 40, 0, listOf("Mukta", "Mina"), listOf("up", "blur", "fade"), listOf("none", "shadow"), 1f, listOf("wave", "ring", "wave", "dots", "wave", "ring", "wave", "dots", "wave", "ring"), "বন|সাগর ঢেউ|সকাল|ঝর্ণা|ফার্ম ফ্রেশ|মেঘ|সূর্যাস্ত|পাহাড়|হারবাল|বসন্ত")
        )
        val tr = listOf("fade", "slide", "zoom", "slide")
        val out = mutableListOf<MotionTemplate100>()
        cg.forEachIndexed { ci, c ->
            c.nm.split("|").forEachIndexed { j, nm ->
                val light = if (c.l != 0) (j % 4 != 3) else (j % 5 == 4 && ci == 4)
                val h = c.h0 + j * c.hs
                val bg = when {
                    ci == 3 -> hslToHex(h, c.bs, c.bl - (j % 3) * 4)
                    light -> hslToHex(h, c.bs, c.bl - (j % 3) * 2)
                    else -> hslToHex(h, c.bs, c.bl + (j % 3) * 2)
                }
                val fg = if (light) hslToHex(h, 25, 12) else "#FFFFFF"
                val ac = hslToHex(h + c.ao + if (ci == 1) j * 7 else 0, c.`as`, if (light) c.al - 6 else c.al + (if (j % 2 != 0) 4 else 0))
                val sub = hslToHex(h, 15, if (light) 38 else 72)
                val an = MutableList(3) { k -> c.an[(k + j) % 3] }
                if (j >= 5) an[2] = ANIMS[(ci + j) % ANIMS.size]
                val id = out.size + 1
                out += MotionTemplate100(
                    id = id,
                    catIndex = ci,
                    name = "${c.n} · $nm",
                    emoji = c.e,
                    theme = MotionTheme("mt$id", "${c.n} · $nm", bg, fg, ac, sub),
                    deco = c.d[j],
                    pat = (ci + j) % 4,
                    trans = tr[(ci + j) % 4],
                    tfx = c.fx[j % c.fx.size],
                    font = c.f[j % 2],
                    anims = an,
                    speed = ((c.sp + ((j % 3) - 1) * 0.05f) * 100).roundToInt() / 100f
                )
            }
        }
        out
    }

    val ALL_THEMES: Map<String, MotionTheme> by lazy {
        val m = linkedMapOf<String, MotionTheme>()
        m.putAll(BASE_THEMES)
        MOTION_TEMPLATES_100.forEach { m[it.theme.id] = it.theme }
        m
    }

    private data class DSDef(val n: String, val e: String, val th: List<String>, val f: List<String>, val keywords: Regex)
    val DESIGN_PRESETS_100: List<DesignPreset100> by lazy {
        val st = listOf("ক্লাসিক", "বোল্ড", "নরম", "ঝলমলে", "সিনেমাটিক", "মিনিমাল", "ডায়নামিক", "রেট্রো", "ফ্রেশ", "প্রিমিয়াম")
        val fx = listOf("none", "shadow", "glow", "outline")
        val tr = listOf("fade", "slide", "zoom")
        val ct = listOf(
            DSDef("ব্যবসা", "💼", listOf("royal", "gold", "slate"), listOf("Hind Siliguri", "Anek Bangla"), Regex("টাকা|ব্যবসা|লাভ|বিনিয়োগ|দাম|অফার|সেল|পণ্য|অর্ডার|ডেলিভারি|কোম্পানি|ইনকাম")),
            DSDef("শিক্ষা", "📚", listOf("ocean", "sky", "mint"), listOf("Noto Sans Bengali", "Mukta"), Regex("শিক্ষা|পড়া|ক্লাস|পরীক্ষা|শিখ|স্কুল|বিজ্ঞান|গণিত|ছাত্র|জ্ঞান")),
            DSDef("মোটিভেশন", "🔥", listOf("sunset", "crimson", "dark"), listOf("Anek Bangla", "Baloo Da 2"), Regex("সফল|স্বপ্ন|চেষ্টা|ধৈর্য|পরিশ্রম|লক্ষ্য|হাল|সাহস|জীবন|এগিয়ে")),
            DSDef("উৎসব", "🎉", listOf("green", "gold", "pastel"), listOf("Galada", "Atma"), Regex("ঈদ|পূজা|জন্মদিন|শুভেচ্ছা|বিয়ে|উৎসব|নববর্ষ|মোবারক|অভিনন্দন|পহেলা")),
            DSDef("প্রকৃতি", "🌿", listOf("green", "mint", "lime"), listOf("Mukta", "Tiro Bangla"), Regex("প্রকৃতি|গাছ|নদী|পাহাড়|সাগর|পরিবেশ|বন|আকাশ|ফুল|বৃষ্টি|পাখি")),
            DSDef("প্রযুক্তি", "🤖", listOf("neon", "violet", "slate"), listOf("Anek Bangla", "Hind Siliguri"), Regex("এআই|AI|মোবাইল|অ্যাপ|ইন্টারনেট|প্রযুক্তি|ফোন|সফটওয়্যার|কম্পিউটার|ওয়েবসাইট|ডেটা")),
            DSDef("ভালোবাসা", "❤️", listOf("rose", "pastel", "peach"), listOf("Galada", "Mina"), Regex("ভালোবাসা|প্রেম|হৃদয়|মা|বাবা|পরিবার|বন্ধু|সম্পর্ক|মনে পড়ে|ভালোবাসি")),
            DSDef("খবর/তথ্য", "📰", listOf("ocean", "dark", "ink"), listOf("Noto Serif Bengali", "Hind Siliguri"), Regex("খবর|আপডেট|তথ্য|ঘটনা|সরকার|রিপোর্ট|জানা|ব্রেকিং|সংবাদ|আজ")),
            DSDef("খাবার/লাইফস্টাইল", "🍲", listOf("coffee", "peach", "sunset"), listOf("Baloo Da 2", "Mukta"), Regex("খাবার|রান্না|রেসিপি|স্বাস্থ্য|ফিটনেস|ঘুরতে|ভ্রমণ|ফ্যাশন|সুস্থ|চা|কফি")),
            DSDef("বিনোদন", "🎬", listOf("neon", "violet", "crimson"), listOf("Atma", "Baloo Da 2"), Regex("গান|সিনেমা|নাটক|হাসি|মজা|খেলা|গেম|কমেডি|মিউজিক|ভিডিও|ট্রেন্ড"))
        )
        val list = mutableListOf<DesignPreset100>()
        ct.forEachIndexed { ci, c ->
            st.forEachIndexed { j, s ->
                val a = List(3) { k -> ANIMS[(ci + j * 2 + k * 3) % ANIMS.size] }
                list += DesignPreset100(
                    id = list.size + 1,
                    cat = c.n,
                    catIndex = ci,
                    name = "${c.n} · $s",
                    emoji = c.e,
                    themeId = c.th[j % c.th.size],
                    tfx = fx[(j + ci) % 4],
                    font = c.f[j % c.f.size],
                    trans = tr[(j + ci) % 3],
                    pat = (j + ci) % 4,
                    anims = a
                )
            }
        }
        list
    }

    val BASE_LOOKS = listOf(
        LookPreset("neon", "নিয়ন ডার্ক", "ডার্ক", "dark", Spec4Colors("#0B1020", "#1B2150", "#FFFFFF", "#FFD60A", "#4ADE80")),
        LookPreset("navy", "গাঢ় নীল প্রিমিয়াম", "ডার্ক", "dark", Spec4Colors("#0A1A3F", "#0B2A6B", "#FFFFFF", "#FFB703", "#7DD3FC")),
        LookPreset("gold", "কালো-সোনালি", "ডার্ক", "dark", Spec4Colors("#0A0A0A", "#1C1608", "#FFFFFF", "#F5C451", "#FFD98A")),
        LookPreset("clean", "ক্লিন লাইট", "লাইট", "pill", Spec4Colors("#F6F7FB", "#FFFFFF", "#1B1B2F", "#5B6AF0", "#FFB703")),
        LookPreset("cream", "উষ্ণ ক্রিম", "লাইট", "pill", Spec4Colors("#FFF4E0", "#FFE8C2", "#3B2412", "#E4572E", "#F3A712")),
        LookPreset("green", "সবুজ হেলথ", "লাইট", "pill", Spec4Colors("#F0FBF4", "#FFFFFF", "#0F3D2A", "#16A34A", "#F59E0B")),
        LookPreset("red", "রেড পোস্টার", "Product", "dark", Spec4Colors("#E63B1A", "#B8260C", "#FFFFFF", "#FFD60A", "#FFFFFF")),
        LookPreset("tech", "টেক ব্লু", "Product", "dark", Spec4Colors("#0B3D91", "#06235A", "#FFFFFF", "#FFD166", "#7DD3FC")),
        LookPreset("sunset", "সানসেট", "Brand", "dark", Spec4Colors("#2B0F3A", "#0F0A2A", "#FFFFFF", "#FF7A45", "#FFD166")),
        LookPreset("ocean", "ওশান টিল", "Brand", "dark", Spec4Colors("#06303A", "#0B5563", "#FFFFFF", "#FDE047", "#5EEAD4")),
        LookPreset("paper", "কাগজ", "গল্প", "pill", Spec4Colors("#F3E9D2", "#E8D9B5", "#2B2118", "#B45309", "#7C2D12")),
        LookPreset("night", "রাত্রি", "গল্প", "dark", Spec4Colors("#0D1B2A", "#1B263B", "#E0E1DD", "#FFB703", "#90E0EF"))
    )

    private fun s(text: String, sub: String = "", dur: Float = 4f, anim: String = "up", type: String = "title", emoji: String = "", who: String = "") =
        MotionScene(text = text, sub = sub, dur = dur, anim = anim, type = type, emoji = emoji, who = who)

    val BUILTIN_TEMPLATES: List<BuiltInTemplate> = listOf(
        BuiltInTemplate("b1", "ই-কমার্স", "সেল শুরু!", "🛍️", "sunset", "9:16", "এখনই অর্ডার করুন", "zoom", listOf(
            s("**সেল** শুরু!", "সীমিত সময়ের অফার", 3.5f, "pop", "title", "🔥"),
            s("সব পণ্যে **৫০% ছাড়**", "আজই অর্ডার করুন", 4f, "zoom", "stat", "🏷️"),
            s("ফ্রি ডেলিভারি | ক্যাশ অন ডেলিভারি | ৭ দিনে রিটার্ন", "", 5f, "up", "list", "🚚"),
            s("আজই **অর্ডার** করুন", "www.yourshop.com", 4f, "up", "cta", "🛒")
        )),
        BuiltInTemplate("b2", "ই-কমার্স", "প্রোডাক্ট শোকেস", "📦", "warm", "1:1", "মেসেজ দিন", "slide", listOf(
            s("নতুন **কালেকশন**", "এখন আপনার হাতের নাগালে", 3.5f, "slide", "title", "✨"),
            s("সেরা মান | সেরা দাম", "", 4f, "up", "list", "💎"),
            s("আগে বনাম পরে", "পুরনো বনাম নতুন", 4.5f, "words", "compare", "🔁"),
            s("অর্ডার করতে **মেসেজ** দিন", "ধন্যবাদ", 3.5f, "pop", "cta", "💬")
        )),
        BuiltInTemplate("b3", "YouTube", "চ্যানেল ইন্ট্রো", "▶️", "dark", "16:9", "সাবস্ক্রাইব করুন", "zoom", listOf(
            s("স্বাগতম **আমার চ্যানেলে**", "প্রতি সপ্তাহে নতুন ভিডিও", 3.5f, "zoom", "title", "👋"),
            s("এখানে পাবেন **টিপস**, ট্রিক্স আর টিউটোরিয়াল", "", 4.5f, "words", "title", "💡"),
            s("ভিডিও ভালো লাগলে **লাইক** দিন", "", 3.5f, "pop", "title", "👍"),
            s("চ্যানেল **সাবস্ক্রাইব** করুন", "বেল আইকন চাপুন", 4f, "up", "cta", "🔔")
        )),
        BuiltInTemplate("b4", "YouTube", "টপ ৩ লিস্ট", "🏆", "ocean", "16:9", "ফলো করুন", "slide", listOf(
            s("বিশ্বের **সেরা ৩** অবাক করা তথ্য", "", 3.5f, "pop", "title", "🌍"),
            s("১ নম্বর | ২ নম্বর | ৩ নম্বর", "দেখতেই থাকুন", 5f, "up", "list", "🥇"),
            s("আপনি কি জানতেন?", "কমেন্টে জানান", 3.5f, "zoom", "question", "🤔"),
            s("ফলো করুন আরও জানতে", "ধন্যবাদ", 3.5f, "up", "cta", "🙏")
        )),
        BuiltInTemplate("b5", "সোশ্যাল", "মোটিভেশনাল কোট", "💬", "dark", "9:16", "শেয়ার করুন", "fade", listOf(
            s("“সফলতা আসে **ধৈর্যের** হাত ধরে।”", "", 5f, "words", "quote", "🌟"),
            s("প্রতিদিন **১%** এগিয়ে যান", "ছোট পদক্ষেপই বড় পরিবর্তন", 4.5f, "up", "stat", "📈"),
            s("আজই **শুরু** করুন", "দেরি নয়", 3.5f, "pop", "title", "🚀"),
            s("ফলো করুন আরও জন্য", "শেয়ার করুন বন্ধুদের", 3.5f, "up", "cta", "❤️")
        )),
        BuiltInTemplate("b6", "সোশ্যাল", "ফেসবুক পোস্ট অফার", "📣", "warm", "4:5", "কল করুন", "slide", listOf(
            s("বিশেষ **অফার**", "শুধু এই সপ্তাহে", 3.5f, "drop", "title", "🎁"),
            s("মাত্র **৯৯৯** টাকায়", "সীমিত স্টক", 4f, "zoom", "stat", "💰"),
            s("কল করুন: ০১XXXXXXXXX", "ঠিকানা: আপনার শহর", 4f, "up", "title", "📞")
        )),
        BuiltInTemplate("b7", "শিক্ষা", "ধাপে ধাপে টিউটোরিয়াল", "📚", "green", "16:9", "শেয়ার করুন", "slide", listOf(
            s("আজ শিখব **কীভাবে** করতে হয়", "মাত্র ৩ ধাপে", 3.5f, "up", "title", "🎓"),
            s("ধাপ ১ | ধাপ ২ | ধাপ ৩", "", 5f, "slide", "list", "📝"),
            s("বুঝতে অসুবিধা হলে?", "কমেন্টে প্রশ্ন করুন", 3.5f, "zoom", "question", "❓"),
            s("ভিডিও **শেয়ার** করুন", "ধন্যবাদ", 3.5f, "up", "cta", "🙏")
        )),
        BuiltInTemplate("b8", "শিক্ষা", "কুইজ / প্রশ্নোত্তর", "🧠", "ocean", "9:16", "সঠিক হলে লাইক দিন", "zoom", listOf(
            s("বাংলাদেশের **রাজধানী** কোথায়?", "ভেবে বলুন!", 4f, "pop", "question", "🤔"),
            s("ঢাকা | চট্টগ্রাম | খুলনা", "সঠিক উত্তর?", 4.5f, "up", "list", "📋"),
            s("উত্তর: **ঢাকা**", "সঠিক হলে লাইক দিন", 3.5f, "zoom", "title", "✅")
        )),
        BuiltInTemplate("b9", "উৎসব", "ঈদ মোবারক", "🌙", "green", "1:1", "ঈদ মোবারক", "fade", listOf(
            s("**ঈদ** মোবারক", "আপনাকে ও পরিবারকে", 4f, "zoom", "title", "🌙"),
            s("খুশিতে ভরে উঠুক **জীবন**", "", 4f, "words", "title", "🎉"),
            s("শুভেচ্ছান্তে", "আপনার নাম", 3.5f, "up", "cta", "🤝")
        )),
        BuiltInTemplate("b10", "উৎসব", "জন্মদিনের শুভেচ্ছা", "🎂", "sunset", "9:16", "শুভ জন্মদিন", "pop", listOf(
            s("শুভ **জন্মদিন**!", "প্রিয় বন্ধু", 3.5f, "pop", "title", "🎂"),
            s("সুখে থাকো, **হাসিখুশি** থাকো", "", 4f, "words", "title", "🎈"),
            s("অনেক অনেক ভালোবাসা", "", 3.5f, "up", "cta", "❤️")
        )),
        BuiltInTemplate("b11", "ই-কমার্স", "ব্র্যান্ড স্টোরি", "🏪", "dark", "16:9", "ফলো করুন", "slide", listOf(
            s("আমাদের **গল্প**", "শুরু হয়েছিল একটি স্বপ্ন থেকে", 4f, "slide", "title", "🌱"),
            s("১০০০+ সন্তুষ্ট গ্রাহক", "৪.৯ রেটিং", 4f, "zoom", "stat", "⭐"),
            s("আমাদের সাথে **থাকুন**", "ফলো করুন", 3.5f, "up", "cta", "🤝")
        )),
        BuiltInTemplate("b12", "সোশ্যাল", "নিউজ / আপডেট", "📰", "ocean", "9:16", "কমেন্টে জানান", "slide", listOf(
            s("**ব্রেকিং** আপডেট", "আজকের বড় খবর", 3.5f, "drop", "title", "📰"),
            s("মূল তথ্য | সময় | স্থান", "", 5f, "up", "list", "📌"),
            s("আপনার মত কী?", "কমেন্টে জানান", 3.5f, "zoom", "question", "💭")
        )),
        // 6 Classic dialogue/story quick templates
        BuiltInTemplate("c1", "গল্প ও কথোপকথন", "রহিম ও সুমির কথোপকথন", "💬", "green", "9:16", "ফলো করুন", "fade", listOf(
            s("রহিম আর সুমির **মজার কথা**", "", 3.5f, "up", "title", "😄", "F"),
            s("জানো, আজ আমি একটা মজার জিনিস দেখেছি!", "", 4f, "slide", "title", "👀", "M"),
            s("কী দেখলে বলো তো?", "", 3.5f, "zoom", "question", "😮", "F"),
            s("একটা মুরগি ডিম থেকে বের হচ্ছে!", "", 4f, "pop", "title", "🐣", "M"),
            s("ধন্যবাদ, ভালো লাগলে ফলো করুন", "", 3.5f, "blur", "cta", "❤️", "F")
        )),
        BuiltInTemplate("c2", "শিক্ষা", "ঘুম ও স্বাস্থ্য তথ্য", "😴", "ocean", "9:16", "ফলো করুন", "slide", listOf(
            s("ঘুম কম হলে শরীরের কী হয়?", "", 4f, "zoom", "question", "😴", "F"),
            s("প্রতিদিন ৮ ঘণ্টা ঘুম দরকার", "", 4f, "drop", "stat", "⏰", "M"),
            s("মনোযোগ কমে|মেজাজ খিটখিটে হয়|রোগ প্রতিরোধ কমে", "", 5f, "up", "list", "🧠", "F"),
            s("কম ঘুম বনাম পর্যাপ্ত ঘুম", "", 4f, "pop", "compare", "⚖️", "M"),
            s("আরও টিপসের জন্য ফলো করুন", "", 3.5f, "blur", "cta", "🙏", "F")
        ))
    )

    val CATEGORY_GROUPS: List<CategoryGroup> = listOf(
        CategoryGroup("⭐ মূল", listOf(
            CategoryItem("মোটিভেশনাল", "জোরালো, আত্মবিশ্বাসী ও অনুপ্রেরণামূলক টোন; ছোট পাঞ্চলাইন; শেষে কাজে নামার ডাক।", "dark", "যেমন: সফল হতে হলে যা ছাড়তে হবে"),
            CategoryItem("শিক্ষামূলক", "স্পষ্ট, ধাপে ধাপে ব্যাখ্যা; উদাহরণ ও বাস্তব টিপস।", "ocean", "যেমন: ভালো পড়াশোনার ৫ কৌশল"),
            CategoryItem("গল্প/কথোপকথন", "স্বাভাবিক কথোপকথন বা গল্পের ধারাবাহিকতা।", "green", "যেমন: দুই বন্ধুর মজার গল্প"),
            CategoryItem("টিপস/ফ্যাক্টস", "দ্রুত, তথ্যবহুল এবং সহজ মনে রাখার মতো বুলেট পয়েন্ট।", "neon", "যেমন: দৈনন্দিন ৫টি স্মার্ট অভ্যাস")
        )),
        CategoryGroup("🔥 মোটিভেশন ও জীবন", listOf(
            CategoryItem("সফলতার গল্প", "শূন্য থেকে শুরুর ছোট কাহিনি: সংগ্রাম → টার্নিং পয়েন্ট → সাফল্য।", "royal", "যেমন: রিকশাচালকের ছেলে থেকে ডাক্তার"),
            CategoryItem("আত্মবিশ্বাস", "নিজের ওপর বিশ্বাস গড়ার সহজ ধাপ, \"তুমি পারবে\" টোন।", "sunset", "যেমন: ভয় জয় করার ৫ উপায়"),
            CategoryItem("ধৈর্য ও পরিশ্রম", "ধীরে ধীরে এগোনোর শক্তি; উদাহরণসহ গভীর কিন্তু সহজ কথা।", "green", "যেমন: ধৈর্যের ফল মিষ্টি"),
            CategoryItem("ইতিবাচক চিন্তা", "নেতিবাচকতা থেকে বেরোনোর হালকা, উষ্ণ ও আশাবাদী বার্তা।", "pastel", "যেমন: প্রতিদিন সকালে যা ভাববেন"),
            CategoryItem("ছাত্রজীবন মোটিভেশন", "পড়াশোনা, রেজাল্ট ও ক্যারিয়ার নিয়ে শিক্ষার্থীর উদ্দেশে বন্ধুসুলভ উৎসাহ।", "ocean", "যেমন: পরীক্ষার আগের রাতে করণীয়"),
            CategoryItem("ব্যর্থতা থেকে শিক্ষা", "হার মানা থেকে ঘুরে দাঁড়ানোর গল্প; সহানুভূতি + সমাধান।", "dark", "যেমন: ব্যর্থতাই সফলতার প্রথম ধাপ"),
            CategoryItem("জীবনের শিক্ষা", "অভিজ্ঞতা-ভিত্তিক গভীর সত্য; দার্শনিক কিন্তু সহজ ভাষা।", "royal", "যেমন: জীবন আমাদের যা শেখায়"),
            CategoryItem("সময়ের গুরুত্ব", "সময় নষ্টের ক্ষতি ও সময় ব্যবস্থাপনার কার্যকর কৌশল।", "neon", "যেমন: সময় কারো জন্য থেমে থাকে না")
        )),
        CategoryGroup("❤️ আবেগ ও সম্পর্ক", listOf(
            CategoryItem("ভালোবাসা", "কোমল, রোমান্টিক ও কাব্যিক টোন; অনুভূতিপ্রধান ছোট বাক্য।", "rose", "যেমন: ভালোবাসা মানে কী?"),
            CategoryItem("কষ্ট/বিরহ", "বিষণ্ণ, ধীর ও গভীর আবেগ; নাটকীয়তা ছাড়া সৎ অনুভূতি; শেষে সান্ত্বনার ইঙ্গিত।", "dark", "যেমন: যে মানুষটা আর নেই"),
            CategoryItem("একাকীত্ব", "নিঃসঙ্গতার অনুভূতি ও তা সামলানোর মানবিক পরামর্শ।", "dark", "যেমন: ভিড়ের মাঝেও একা লাগলে"),
            CategoryItem("বন্ধুত্ব", "আন্তরিক, স্মৃতিমাখা; সত্যিকারের বন্ধুর গুণ বা বন্ধুত্ব উদযাপন।", "sunset", "যেমন: প্রকৃত বন্ধু চেনার উপায়"),
            CategoryItem("মা", "মায়ের ত্যাগ ও ভালোবাসা; আবেগঘন ও শ্রদ্ধাপূর্ণ।", "rose", "যেমন: মায়ের মতো কেউ নেই"),
            CategoryItem("বাবা", "নীরব ত্যাগ ও দায়িত্ব; গম্ভীর অথচ স্নেহময় টোন।", "royal", "যেমন: বাবা একটা বটগাছ"),
            CategoryItem("পরিবার", "একসাথে থাকার সুখ, পারিবারিক বন্ধনের গুরুত্ব।", "pastel", "যেমন: পরিবারই আসল সম্পদ"),
            CategoryItem("দাম্পত্য/সম্পর্ক", "স্বামী-স্ত্রী বা প্রেমের সম্পর্ক টেকানোর বাস্তব পরামর্শ।", "rose", "যেমন: সুখী সম্পর্কের ৫ সূত্র"),
            CategoryItem("স্মৃতি/নস্টালজিয়া", "ফেলে আসা শৈশব ও দিনের স্মৃতিচারণ; মিষ্টি বিষাদ।", "warm", "যেমন: ফিরে পেতে চাই সেই শৈশব"),
            CategoryItem("বিশ্বাসঘাতকতা", "ধোঁকা পাওয়ার ব্যথা ও নিজেকে সামলানোর শিক্ষা।", "dark", "যেমন: যারা আপন ভাবতাম"),
            CategoryItem("ক্ষমা ও মেনে নেওয়া", "ক্ষমার শক্তি, মন হালকা করার পথ।", "green", "যেমন: ক্ষমা করলে মন শান্ত হয়"),
            CategoryItem("অপেক্ষা", "অপেক্ষার আকুতি ও আশা; কাব্যিক ধীর ছন্দ।", "ocean", "যেমন: তোমার অপেক্ষায়")
        )),
        CategoryGroup("🕌 ধর্ম, উৎসব ও শুভেচ্ছা", listOf(
            CategoryItem("ইসলামিক উপদেশ", "শ্রদ্ধাশীল, নম্র টোন; সহজ উপদেশ; ভুল তথ্য এড়িয়ে সাধারণ সর্বজনস্বীকৃত কথা।", "green", "যেমন: সবরের ফজিলত"),
            CategoryItem("দোয়া/জিকির", "শান্ত ও আধ্যাত্মিক ভাব; ছোট দোয়ার অর্থসহ বাংলা অনুবাদ।", "green", "যেমন: ঘুমানোর আগের দোয়া"),
            CategoryItem("জুমার বার্তা", "জুমার দিনের মর্যাদা ও শুভেচ্ছা; সংক্ষিপ্ত নসিহত।", "green", "যেমন: জুমা মোবারক"),
            CategoryItem("রমজান", "রোজা, সংযম ও রহমতের বার্তা; উষ্ণ ও শান্ত।", "royal", "যেমন: রমজানের প্রস্তুতি"),
            CategoryItem("ঈদ শুভেচ্ছা", "আনন্দময়, উৎসবমুখর; পরিবার ও বন্ধুদের শুভেচ্ছা।", "green", "যেমন: ঈদ মোবারক"),
            CategoryItem("পূজা/উৎসব", "রঙিন, উৎসবের আমেজ; সবার জন্য শুভকামনা।", "sunset", "যেমন: শুভ বিজয়া"),
            CategoryItem("পহেলা বৈশাখ", "বাঙালি ঐতিহ্য, নববর্ষের আনন্দ ও শুভকামনা।", "warm", "যেমন: শুভ নববর্ষ"),
            CategoryItem("জন্মদিনের শুভেচ্ছা", "হাসিখুশি ও উষ্ণ; ব্যক্তিগত ছোঁয়া; শেষে শুভকামনা।", "pastel", "যেমন: প্রিয় বন্ধুর জন্মদিন"),
            CategoryItem("বিবাহবার্ষিকী", "ভালোবাসাময় অভিনন্দন ও দীর্ঘ জীবনের কামনা।", "rose", "যেমন: শুভ বিবাহবার্ষিকী"),
            CategoryItem("দেশপ্রেম/জাতীয় দিবস", "গর্ব ও শ্রদ্ধা; ইতিহাসের সংক্ষিপ্ত স্মরণ; ২১ ফেব্রুয়ারি, ২৬ মার্চ, ১৬ ডিসেম্বর ইত্যাদি।", "green", "যেমন: ভাষা শহীদদের স্মরণে")
        )),
        CategoryGroup("📚 জ্ঞান ও শিক্ষা", listOf(
            CategoryItem("ইতিহাস", "ঘটনাক্রম অনুযায়ী গল্পের ভঙ্গি; তারিখ/সংখ্যা stat-এ।", "warm", "যেমন: বাংলার ইতিহাসের ৫ মোড়"),
            CategoryItem("বিজ্ঞান তথ্য", "কৌতূহলজনক, সহজ ব্যাখ্যা; \"আপনি কি জানেন?\" হুক।", "ocean", "যেমন: কালো গর্ত কী?"),
            CategoryItem("সাধারণ জ্ঞান/কুইজ", "প্রশ্ন → ভাবার সময় → উত্তর; প্রতি সিনে একটি প্রশ্ন।", "royal", "যেমন: বাংলাদেশ সম্পর্কে ১০টি প্রশ্ন"),
            CategoryItem("ইংরেজি শেখা", "বাংলা + ইংরেজি বাক্য; উচ্চারণ ও ব্যবহার; compare টাইপ ভালো।", "ocean", "যেমন: দৈনন্দিন ৫টি ইংরেজি বাক্য"),
            CategoryItem("ক্যারিয়ার গাইড", "ধাপে ধাপে পরামর্শ, বাস্তব দক্ষতা ও সুযোগ।", "royal", "যেমন: ২০২৬-এ চাহিদাসম্পন্ন ৫ স্কিল"),
            CategoryItem("অবাক করা তথ্য", "চমকপ্রদ, কম জানা তথ্য; stat/সংখ্যা বেশি।", "neon", "যেমন: মহাকাশ নিয়ে অজানা তথ্য"),
            CategoryItem("রহস্য", "কৌতূহল জাগানো, ধাপে ধাপে রহস্য খোলা।", "dark", "যেমন: বারমুডা ট্রায়াঙ্গলের রহস্য")
        )),
        CategoryGroup("💼 ব্যবসা ও আয়", listOf(
            CategoryItem("ব্যবসার টিপস", "ছোট ব্যবসা শুরু ও বাড়ানোর বাস্তব কৌশল।", "royal", "যেমন: কম পুঁজিতে ব্যবসার ৫ আইডিয়া"),
            CategoryItem("অনলাইন ইনকাম", "বাস্তবসম্মত পথ; অতিরঞ্জিত প্রতিশ্রুতি নয়, ঝুঁকিও বলো।", "neon", "যেমন: ঘরে বসে আয়ের ৫ উপায়"),
            CategoryItem("ফ্রিল্যান্সিং", "স্কিল, প্ল্যাটফর্ম ও প্রথম কাজ পাওয়ার ধাপ।", "ocean", "যেমন: ফ্রিল্যান্সিং শুরুর গাইড"),
            CategoryItem("ডিজিটাল মার্কেটিং", "SEO, সোশ্যাল মিডিয়া, অ্যাড — সহজ উদাহরণ সহ।", "neon", "যেমন: ফেসবুক পেজ গ্রো করার উপায়"),
            CategoryItem("প্রোডাক্ট রিভিউ", "সুবিধা-অসুবিধা, দাম, কার জন্য ভালো — নিরপেক্ষ টোন।", "warm", "যেমন: নতুন স্মার্টফোন রিভিউ"),
            CategoryItem("সঞ্চয় ও বিনিয়োগ", "অর্থ ব্যবস্থাপনার মৌলিক ধারণা; ঝুঁকি সম্পর্কে সতর্কতা।", "royal", "যেমন: মাসে টাকা জমানোর কৌশল")
        )),
        CategoryGroup("🌿 লাইফস্টাইল ও স্বাস্থ্য", listOf(
            CategoryItem("স্বাস্থ্য টিপস", "সহজ, নিরাপদ সাধারণ পরামর্শ; শেষে ডাক্তারের পরামর্শের কথা।", "green", "যেমন: সুস্থ থাকার দৈনন্দিন অভ্যাস"),
            CategoryItem("ফিটনেস", "ব্যায়ামের ধাপ ও অনুপ্রেরণা; নতুনদের উপযোগী।", "sunset", "যেমন: ঘরে বসে ৫ মিনিটের ব্যায়াম"),
            CategoryItem("মানসিক স্বাস্থ্য", "সহানুভূতিশীল, কোমল টোন; স্ট্রেস কমানোর উপায়; প্রয়োজনে বিশেষজ্ঞের কাছে যেতে বলো।", "pastel", "যেমন: দুশ্চিন্তা কমানোর ৫ উপায়"),
            CategoryItem("রান্না/রেসিপি", "উপকরণ → ধাপ → পরিবেশন; list টাইপ বেশি।", "warm", "যেমন: ১৫ মিনিটে খিচুড়ি"),
            CategoryItem("ভ্রমণ", "জায়গার আকর্ষণ, যাওয়ার উপায়, খরচের ধারণা।", "ocean", "যেমন: কক্সবাজার ভ্রমণ গাইড"),
            CategoryItem("ফ্যাশন/বিউটি", "ট্রেন্ড, স্টাইলিং ও যত্নের টিপস।", "rose", "যেমন: শীতের ত্বকের যত্ন"),
            CategoryItem("প্রকৃতি", "শান্ত, কাব্যিক বর্ণনা; ঋতু, নদী, গ্রাম।", "green", "যেমন: বর্ষার বাংলাদেশ"),
            CategoryItem("পোষা প্রাণী", "মজার ও যত্নের তথ্য; আদরমাখা টোন।", "pastel", "যেমন: বিড়ালের যত্নের ৫ টিপস")
        )),
        CategoryGroup("🎭 বিনোদন ও সাহিত্য", listOf(
            CategoryItem("হাসির/ফানি", "হালকা মজার টোন, অপ্রত্যাশিত পাঞ্চলাইন; কাউকে আঘাত না করে।", "pastel", "যেমন: বিয়ের আগে ও পরে"),
            CategoryItem("ভুতুড়ে/হরর গল্প", "ধীরে বাড়া উত্তেজনা, সাসপেন্স; রক্তারক্তি এড়িয়ে পরিবেশনির্ভর।", "dark", "যেমন: পুরোনো বাড়ির রাত"),
            CategoryItem("রূপকথা/ছোটগল্প", "শুরু-মাঝ-শেষ কাঠামো, গল্প বলার ভঙ্গি, নৈতিক শিক্ষা।", "sunset", "যেমন: সোনার হরিণ"),
            CategoryItem("কবিতা/ছড়া", "ছন্দময় নিজস্ব লেখা; ছোট স্তবক।", "rose", "যেমন: বৃষ্টির দিনে"),
            CategoryItem("উক্তি/কোট", "ছোট, ধারালো উক্তি; quote টাইপ।", "royal", "যেমন: জীবনের সেরা ৫টি উক্তি"),
            CategoryItem("খেলাধুলা", "উত্তেজনাপূর্ণ, দ্রুত গতি; পরিসংখ্যান ও রেকর্ড।", "neon", "যেমন: ক্রিকেটের ৫ রেকর্ড")
        )),
        CategoryGroup("🤖 প্রযুক্তি ও খবর", listOf(
            CategoryItem("এআই টিপস", "AI টুল ব্যবহারের ধাপ ও উদাহরণ; সহজ ভাষায়।", "neon", "যেমন: ChatGPT দিয়ে সময় বাঁচানোর উপায়"),
            CategoryItem("মোবাইল/অ্যাপ টিপস", "ফোনের লুকানো ফিচার, নিরাপত্তা ও দরকারি অ্যাপ।", "neon", "যেমন: ফোনের ব্যাটারি বাঁচানোর টিপস"),
            CategoryItem("সাইবার নিরাপত্তা", "প্রতারণা থেকে সতর্কতা, পাসওয়ার্ড ও সুরক্ষা।", "dark", "যেমন: অনলাইন স্ক্যাম চেনার উপায়"),
            CategoryItem("আবহাওয়া/সতর্কতা", "স্পষ্ট ও দায়িত্বশীল সতর্কবার্তা, নিরাপত্তা-পরামর্শ।", "sunset", "যেমন: ঘূর্ণিঝড়ে করণীয়")
        ))
    )

    val CATEGORY_HINT_MAP: Map<String, CategoryItem> by lazy {
        CATEGORY_GROUPS.flatMap { it.items }.associateBy { it.name }
    }

    val TRANSITION_LIB = listOf(
        TransitionInfo("fadein", "🌅", "Fade In", "ফেড ইন", 0.7f),
        TransitionInfo("fadeout", "🌇", "Fade Out", "ফেড আউট", 0.8f),
        TransitionInfo("dissolve", "💧", "Cross Dissolve", "ক্রস ডিজলভ", 0.7f),
        TransitionInfo("zoom", "🔍", "Zoom Transition", "জুম", 0.6f),
        TransitionInfo("swl", "⬅️", "Swipe Left", "সোয়াইপ বামে", 0.55f),
        TransitionInfo("swr", "➡️", "Swipe Right", "সোয়াইপ ডানে", 0.55f),
        TransitionInfo("slu", "⬆️", "Slide Up", "স্লাইড আপ", 0.55f),
        TransitionInfo("sld", "⬇️", "Slide Down", "স্লাইড ডাউন", 0.55f),
        TransitionInfo("flash", "⚡", "Flash Transition", "ফ্ল্যাশ", 0.45f),
        TransitionInfo("blur", "🌫️", "Blur Transition", "ব্লার", 0.65f),
        TransitionInfo("spin", "🌀", "Spin Transition", "স্পিন", 0.7f),
        TransitionInfo("glitch", "📺", "Glitch Transition", "গ্লিচ", 0.5f),
        TransitionInfo("whip", "💨", "Whip Pan", "হুইপ প্যান", 0.45f),
        TransitionInfo("match", "🎯", "Match Cut", "ম্যাচ কাট", 0.5f),
        TransitionInfo("cine", "🎬", "Cinematic Cut", "সিনেমাটিক কাট", 0.7f),
        TransitionInfo("light", "✨", "Light Transition", "লাইট", 0.8f),
        TransitionInfo("morph", "🫧", "Morph Transition", "মর্ফ", 0.8f)
    )

    val TRANSITION_REGEX_RULES: List<Pair<String, Regex>> = listOf(
        "whip" to Regex("দৌড়|ছুটে|ছুটল|ধাওয়া|গাড়ি|ট্রেন|বিমান|রেস|দ্রুত|হঠাৎ|লাফ|\\b(run|chase|race|fast|speed|rush)\\b", RegexOption.IGNORE_CASE),
        "glitch" to Regex("রোবট|কম্পিউটার|হ্যাক|ডিজিটাল|প্রযুক্তি|ইন্টারনেট|এআই|সাইবার|ভাইরাস|সিগন্যাল|\\b(robot|hack|cyber|digital|tech|virus|AI)\\b", RegexOption.IGNORE_CASE),
        "flash" to Regex("বিস্ফোরণ|বজ্র|বিদ্যুৎ|ঝলক|চমকে|আগুন|গুলি|হামলা|যুদ্ধ|\\b(explos\\w*|lightning|thunder|flash|crash|fire|war|attack)\\b", RegexOption.IGNORE_CASE),
        "blur" to Regex("স্মৃতি|মনে পড়|অতীত|ছোটবেলা|একসময়|স্বপ্ন|ঘুম|কুয়াশা|ধোঁয়া|\\b(flashback|memory|dream|remember|past|fog|haze)\\b", RegexOption.IGNORE_CASE),
        "light" to Regex("জাদু|পরী|আলো|ভোর|সূর্য|সকাল|আশা|স্বর্গ|দোয়া|প্রার্থনা|\\b(magic|light|sun|dawn|hope|miracle|heaven|pray)\\b", RegexOption.IGNORE_CASE),
        "morph" to Regex("বদলে|রূপান্তর|পরিবর্তন|বিবর্তন|হয়ে উঠ|জন্ম|বড় হ|\\b(transform\\w*|change|become|evolve|grow|birth)\\b", RegexOption.IGNORE_CASE),
        "dissolve" to Regex("কান্না|কাঁদ|দুঃখ|মৃত্যু|হারিয়ে|বিদায়|একা|বিষণ্ণ|ভালোবাস|প্রেম|\\b(sad|cry|death|lost|alone|love|goodbye)\\b", RegexOption.IGNORE_CASE),
        "zoom" to Regex("অবশেষে|আবিষ্কার|জানা গেল|রহস্য|আসল|সত্য|উন্মোচন|\\b(reveal|discover\\w*|finally|secret|truth|mystery)\\b", RegexOption.IGNORE_CASE),
        "cine" to Regex("রাত|অন্ধকার|ভয়|ভূত|গোয়েন্দা|থ্রিলার|নাটক|\\b(night|dark|horror|ghost|detective|thriller|drama)\\b", RegexOption.IGNORE_CASE),
        "swl" to Regex("পরদিন|এরপর|তারপর|পরের|সপ্তাহ|মাস|বছর|পরে|\\b(later|next|then|after|week|month|year)\\b", RegexOption.IGNORE_CASE),
        "slu" to Regex("উন্নতি|সফল|জিত|উড়|আকাশ|ওপরে|\\b(rise|success|win|sky)\\b", RegexOption.IGNORE_CASE),
        "sld" to Regex("নামল|নিচে|বৃষ্টি|ঝরে|পতন|ব্যর্থ|হেরে|\\b(fall|rain|drop|fail|lose)\\b", RegexOption.IGNORE_CASE),
        "swr" to Regex("ফিরে|আগের|ফেরা|শুরুতে|\\b(back|return|before)\\b", RegexOption.IGNORE_CASE),
        "spin" to Regex("ঘুর|চক্কর|নাচ|আনন্দ|উৎসব|\\b(spin|dance|party|festival)\\b", RegexOption.IGNORE_CASE),
        "match" to Regex("একই|তুলনা|পাশাপাশি|বনাম|\\b(same|similar|compare|versus|vs)\\b", RegexOption.IGNORE_CASE)
    )

    val SUBTITLE_STYLES = listOf(
        "dark" to "⬛ ডার্ক বক্স",
        "pill" to "⚪ সাদা পিল",
        "reel" to "🔥 রিলস",
        "box" to "🟨 বক্স হাইলাইট",
        "karaoke" to "🎤 ক্যারাওকে",
        "pop" to "💥 পপ (এক শব্দ)"
    )

    val PARTICLE_TYPES = listOf(
        "confetti" to "🎉 কনফেটি",
        "snow" to "❄️ তুষার",
        "sparkle" to "✨ স্পার্কল",
        "hearts" to "❤️ হার্ট",
        "bubbles" to "🫧 বুদবুদ",
        "embers" to "🔥 আগুনের কণা",
        "rain" to "🌧️ বৃষ্টি",
        "petals" to "🌸 পাপড়ি"
    )

    val MUSIC_STYLES = listOf(
        "auto" to "🪄 অটো (মুড অনুযায়ী)",
        "lofi" to "🎧 Lo-Fi (নরম)",
        "calm" to "🌿 Calm (শান্ত)",
        "pop" to "🔥 Upbeat Pop",
        "cine" to "🎬 Cinematic",
        "tech" to "🤖 Tech / Modern",
        "happy" to "☀️ Happy / Vlog"
    )

    val SFX_NAMES = linkedMapOf(
        "whoosh" to "🌬 Whoosh",
        "pop" to "💥 Pop",
        "ding" to "🔔 Ding",
        "click" to "🖱 Click",
        "riser" to "📈 Riser",
        "boom" to "🥁 Boom",
        "success" to "✅ Success",
        "typing" to "⌨ Typing",
        "heartbeat" to "❤ Heartbeat"
    )

    val DEVELOPER_PROFILE = DevProfile(
        name = "ABU RAIHAN",
        role = "Founder · App Developer · UI/UX Designer",
        photoUrl = "https://i.ibb.co.com/5gY3LMsF/file-00000000426482079ff93b4ac87e47cc.png",
        coverUrl = "https://i.ibb.co.com/GfNkkTtW/file-00000000f6a48211bccc86c94bff53e2.png",
        bio = "স্বাগতম আমার ডেভেলপার প্রোফাইলে! আমি আবু রায়হান। প্রযুক্তি, অ্যাপ ডেভেলপমেন্ট, আধুনিক UI/UX ডিজাইন এবং সৃজনশীল ডিজিটাল সমাধান নিয়ে কাজ করতে ভালোবাসি। বাংলা ভাষাভাষী মানুষের জন্য ভিডিও তৈরি আরও সহজ, আধুনিক ও আনন্দদায়ক করার লক্ষ্য নিয়ে তৈরি করেছি Bangla Motion Studio। আপনার মতামত, পরামর্শ ও সহযোগিতা আমার পথচলার অনুপ্রেরণা।",
        skills = listOf(
            "App Development",
            "Web Application",
            "UI/UX Design",
            "Motion Graphics",
            "Creative Design",
            "Digital Innovation"
        ),
        contacts = listOf(
            DevContact("wa", "WhatsApp", "01787720693", "https://wa.me/8801787720693", "#25D366", "+8801787720693"),
            DevContact("fb", "Facebook", "আমার Facebook Profile", "https://www.facebook.com/profile.php?id=61580851827219", "#1877F2"),
            DevContact("tg", "Telegram", "@Leader10x", "https://t.me/Leader10x", "#229ED9"),
            DevContact("ml", "Email", "aburaihantalukder2022@gmail.com", "mailto:aburaihantalukder2022@gmail.com", "#EF4444", "aburaihantalukder2022@gmail.com"),
            DevContact("pt", "PipraTube", "আমার PipraTube Profile", "https://pipratube.com/register?ref=PTD7XH9L", "#E11D48"),
            DevContact("apps", "More Apps", "আমার অন্যান্য অ্যাপ দেখুন", "https://t.me/+V1mw0y65LXIxMmFl", "#8B5CF6"),
            DevContact("tg", "Telegram Channel", "VIP Signals App", "https://t.me/+Gm-nPLSaYElkNzFl", "#FFA500")
        )
    )
}
