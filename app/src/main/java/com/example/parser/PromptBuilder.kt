package com.example.parser

import com.example.model.*

object PromptBuilder {

    fun buildPrompt(config: ScriptPromptConfig, currentProject: MotionProject? = null): String {
        val topic = config.topic.ifBlank { "আমার টপিক" }
        val ratio = StageRatio.fromCode(config.ratio)
        val count = config.sceneCount.coerceIn(5, 150)
        val catItem = StudioPresets.CATEGORY_HINT_MAP[config.category]
        val catHint = if (catItem != null) {
            "\nভিডিওর ক্যাটাগরি: ${config.category} — ${catItem.hint} থিম পছন্দ: ${catItem.preferredTheme}।"
        } else {
            "\nভিডিওর ক্যাটাগরি: ${config.category} — সেই ধরনের টোন ও কাঠামো রাখো।"
        }

        val sourceLine = when (config.sourceMode) {
            "text" -> "\nনিজের লেখা থেকে ভিডিও বানাও:\n\"\"\"\n${config.sourceText.take(2500)}\n\"\"\""
            "article" -> "\nনিচের নোট/আর্টিকেল থেকে মূল তথ্যগুলো নিয়ে ভিডিও বানাও:\n\"\"\"\n${config.sourceText.take(3000)}\n\"\"\""
            "project" -> currentProject?.let {
                "\nবর্তমান প্রজেক্টের উন্নত সংস্করণ বানাও:\n${LooseJsonParser.toJsonString(it, 0).take(3000)}"
            } ?: ""
            else -> ""
        }

        val chunkLine = if (count > 25) {
            "\nবড় ভিডিও: মোট ${count}টি সিন, কিন্তু একবারে সর্বোচ্চ ২৫টি করে ভাগে দাও। এখন শুধু অংশ ১ (সিন ১–২৫) দাও। আমি \"পরের অংশ\" লিখলে পরের ২৫টি দেবে। প্রতি অংশ আলাদা সম্পূর্ণ valid JSON (একই title/ratio/theme/colors), সিনগুলো ক্রমিক। Hook শুধু প্রথম অংশে, CTA শুধু শেষ অংশে।"
        } else ""

        if (config.aiMode == "pro") {
            val w = ratio.stageW
            val h = ratio.stageH
            val safeY = (h * 0.86f).toInt()
            val cntDesc = if (count <= 25) {
                "ঠিক ${count}টি scene"
            } else {
                "মোট ${count}টি scene (একবারে সর্বোচ্চ ২৫টি করে ভাগে দাও — আগে অংশ ১: scene ১–২৫; Hook শুধু প্রথম অংশে, CTA শুধু শেষ অংশে)"
            }
            return listOf(
                "তুমি BanglaMotion-এর মোশন-ভিডিও ডিরেক্টর। টপিক: \"$topic\"",
                "ভাষা: ${config.language} · টোন: ${config.tone} · প্ল্যাটফর্ম: ${config.platform} · দর্শক: ${config.audience} · Voice: ${config.voiceMode} · শেষ CTA: ${config.ctaText}",
                sourceLine.trim(),
                "শুধু একটি কোড-ব্লকে raw valid JSON দেবে, অন্য কোনো ব্যাখ্যা লিখবে না।",
                "JSON (spec 4): {\"spec\":4,\"title\":\"\",\"ratio\":\"${ratio.code}\",\"motion\":\"pro\",\"mblur\":true,\"voice\":\"${config.voiceMode}\",\"fonts\":{\"head\":\"Anek Bangla\"},\"colors\":{\"bg\":\"#F6F7FB\",\"bg2\":\"#FFFFFF\",\"ink\":\"#1b1b2f\",\"accent\":\"#FF5A1F\",\"accent2\":\"#FFB703\"},\"background\":{\"color\":\"bg\",\"to\":\"bg2\"},\"sub\":true,\"substyle\":\"pill\",\"ptrans\":\"wipe\",\"scenes\":[{\"id\":\"s1\",\"name\":\"Hook\",\"dur\":5,\"voiceText\":\"মুখে বলার সহজ বাক্য\",\"el\":[ ... ]}]}",
                "el-এর প্রতিটি উপাদান: type, x, y (ক্যানভাস ${w}×${h}, x,y = কেন্দ্র), in:{\"fx\":\"fade|up|down|left|right|pop|stamp|zoom|drop|spin|flip|bounce|tilt\"}, at (সেকেন্ড, ঐচ্ছিক), say (voiceText-এর যে শব্দে উপাদান আসবে, ঐচ্ছিক)।",
                "type ও ফিল্ড: text{text (হাইলাইট শব্দ [এভাবে]), size, color, w}; pill{label, bg, color, size}; button{label, size}; seal{label (\\\\n দিয়ে ২ লাইন), r}; burst{r, color}; icon3d{name: cart|bag|package|money|truck|shield|clock|headset|star|check|phone|heart|bolt|gift|pin|bell|mail|rocket|bulb|chart|lock|globe|tag|card, size}; emoji{char, size}; char{char, size, bg, say}; person{role:\"teacher|doctor|business|tech|chef|sports|generic\", gender:\"M|F\", mood:\"happy|surprised|thinking\", act:\"wave|point|idle\", say, size, skin, hair, shirt, flip}; rect{w,h,r,bg,stroke,clip,children}; emitter{n, colors, dir, spread, at}; pathfollow{pts:[[x,y],...], icon, dur, at}; counter{to, suffix:\"%\", size}; globe{r, at, dur}; timeline{w, label, dur, ticks:[{p,l}]}; bars{w, h, data:[{l,v,c}], suffix}; ring{r, value, suffix, label}; mark{text, size, mode:\"strike|underline|marker\"}; arrow{to:[dx,dy]}।",
                "নিয়ম: $cntDesc, প্রতিটি ৪–৬ সেকেন্ড; নিচের ১৪% (y>$safeY) ফাঁকা রাখো (subtitle-এর জন্য); লেখা ও পেছনের রঙের কনট্রাস্ট উচ্চ রাখো; প্রতি scene-এ ২–৫টি উপাদান; প্রথম scene Hook, শেষ scene CTA (button + url pill)। voiceText হবে সাধারণ কথ্য বাংলা — কোনো ট্যাগ বা ইমোজি নয়। JSON-এ ব্যাকস্ল্যাশ ও লেখার ভেতরে ডবল কোট দেবে না।",
                catHint.trim(),
                chunkLine.trim()
            ).filter { it.isNotBlank() }.joinToString("\n\n")
        }

        // Classic JSON Prompt
        return """
তুমি একজন প্রফেশনাল বাংলা মোশন-ভিডিও স্ক্রিপ্ট রাইটার। টপিক: "$topic"
ভাষা: ${config.language} · টোন: ${config.tone} · প্ল্যাটফর্ম: ${config.platform} · শেষ CTA: ${config.ctaText}
$sourceLine
নিচের নিয়মে ঠিক ${count}টি সিন বানাও। শুধু valid JSON দাও, অন্য কিছু লিখবে না।$chunkLine
নিয়ম:$catHint
- প্রথম সিন Hook (প্রশ্ন বা চমক), শেষ সিন CTA।
- প্রতি সিনে text সর্বোচ্চ ১২ শব্দ, সহজ কথ্য ভাষা।
- গুরুত্বপূর্ণ ১-২টি শব্দ **এভাবে** চিহ্নিত করো।
- sub = ছোট ওপরের লাইন (ঐচ্ছিক), dur = সেকেন্ড (৩-৬), anim = up|pop|words|slide|fade|zoom|drop|rot|blur, emoji = সিনের সাথে মানানসই ১টি ইমোজি, who = বক্তা: M (ছেলে) বা F (মেয়ে), type = title|question|stat|list|quote|compare|cta (list/compare-এ অংশগুলো | দিয়ে আলাদা), q = ছবির জন্য ১-২টি ইংরেজি সার্চ কীওয়ার্ড।
- আউটপুট শুধু একটি কোড-ব্লকে raw JSON; ব্যাকস্ল্যাশ একদম দেবে না, শেষ আইটেমের পর কমা নয়।
- theme = warm|dark|ocean|green|sunset|neon|pastel|royal|rose, ratio = ${ratio.code}
ফরম্যাট:
{"title":"","brand":"","theme":"warm","ratio":"${ratio.code}","scenes":[{"text":"","sub":"","emoji":"","type":"title","q":"","who":"M","dur":4,"anim":"up"}],"names":{"M":"","F":""},"cta":"${config.ctaText}"}
        """.trimIndent()
    }

    fun buildImprovePrompt(project: MotionProject): String {
        return "নিচের BanglaMotion JSON উন্নত করো: Hook জোরালো, বাক্য ছোট ও কথ্য, প্রতি সিনে মানানসই emoji, type/anim বৈচিত্র্যময়, q-তে ইংরেজি কীওয়ার্ড। একই ফরম্যাটে শুধু valid JSON দাও।\n" +
            LooseJsonParser.toJsonString(project, 0)
    }
}
