package com.example

import com.example.audio.SynthAudioEngine
import com.example.model.MotionProject
import com.example.model.MotionScene
import com.example.model.StudioPresets
import com.example.parser.LooseJsonParser
import com.example.parser.PromptBuilder
import com.example.parser.SrtParser
import com.example.parser.TextSplitting
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BanglaMotionUnitTest {

    @Test
    fun looseJsonParserHandlesCodeFencesSmartQuotesAndTrailingCommas() {
        val raw = """
            ```json
            {
              “title”: "স্বপ্নের যাত্রা",
              "theme": "dark",
              "ratio": "9:16",
              "scenes": [
                {"text": "প্রথম **সিন**", "dur": 3.5,},
                {"text": "দ্বিতীয় সিন", "dur": 4.0,},
              ],
            }
            ```
        """.trimIndent()
        val proj = LooseJsonParser.parseLooseProject(raw)
        assertEquals("স্বপ্নের যাত্রা", proj.title)
        assertEquals(2, proj.scenes.size)
        assertEquals(3.5f, proj.scenes[0].dur, 0.01f)
    }

    @Test
    fun looseJsonParserRoundTripsSpec4Elements() {
        val base = MotionProject(
            title = "টেস্ট",
            scenes = listOf(MotionScene(id = "s1", text = "**বাংলা** মোশন", sub = "সাব", dur = 4f))
        )
        val spec4 = TextSplitting.enrichSpec4Project(TextSplitting.convertToSpec4(base))
        assertTrue(spec4.isPro)
        val json = LooseJsonParser.toJsonString(spec4, 2)
        val parsed = LooseJsonParser.parseLooseProject(json)
        assertTrue(parsed.isPro)
        assertEquals(spec4.scenes.first().el?.size, parsed.scenes.first().el?.size)
    }

    @Test
    fun srtParserRoundTripsCorrectly() {
        val proj = MotionProject(
            scenes = listOf(
                MotionScene(text = "প্রথম লাইন", dur = 3.0f),
                MotionScene(text = "দ্বিতীয় লাইন", dur = 4.0f)
            )
        )
        val srt = SrtParser.exportSrt(proj)
        assertTrue(srt.contains("-->"))
        val parsedScenes = SrtParser.parseSrtToScenes(srt)
        assertEquals(2, parsedScenes.size)
        assertEquals(3.0f, parsedScenes[0].dur, 0.05f)
        assertEquals(4.0f, parsedScenes[1].dur, 0.05f)
    }

    @Test
    fun promptBuilderGeneratesChunksAbove25Scenes() {
        val cfg = com.example.model.ScriptPromptConfig(
            topic = "সকালের অভ্যাস",
            category = "স্বাস্থ্য টিপস",
            ratio = "9:16",
            sceneCount = 60,
            aiMode = "pro",
            language = "বাংলা",
            voiceMode = "cartesia",
            tone = "উৎসাহী",
            platform = "Reels",
            audience = "যুবসমাজ",
            ctaText = "ফলো করুন",
            sourceMode = "topic"
        )
        val prompt = PromptBuilder.buildPrompt(cfg)
        assertTrue(prompt.contains("অংশ ১"))
        assertTrue(prompt.contains("সকালের অভ্যাস"))
    }

    @Test
    fun textSplittingAutoLayoutAndWcagContrastWork() {
        assertEquals("question", TextSplitting.autoLayout(MotionScene(text = "কেন এমন হয়?"), 0, 3))
        assertEquals("stat", TextSplitting.autoLayout(MotionScene(text = "৯০% মানুষ জানেন না"), 0, 3))
        assertEquals("compare", TextSplitting.autoLayout(MotionScene(text = "আগে বনাম | পরে"), 1, 3))
        assertEquals("list", TextSplitting.autoLayout(MotionScene(text = "এক | দুই"), 1, 3))

        val darkTheme = StudioPresets.BASE_THEMES.getValue("dark")
        val accent = TextSplitting.autoAccentColor(MotionScene(text = "টাকা ও ব্যবসার সহজ পথ"), darkTheme)
        assertNotNull(accent)
        assertTrue(TextSplitting.contrastRatio(accent!!, darkTheme.bg) >= 3.0)

        val split = TextSplitting.splitTextIntoScenes("প্রথম বাক্য। দ্বিতীয় বাক্য। তৃতীয় বাক্য।", 5)
        assertEquals(3, split.size)
    }

    @Test
    fun synthAudioEngineBuildsValid44ByteWavHeader() {
        val hdr = SynthAudioEngine.buildWavHeader(pcmDataSizeBytes = 2000, sampleRate = 22050)
        assertEquals(44, hdr.size)
        assertEquals("RIFF", String(hdr, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(hdr, 8, 4, Charsets.US_ASCII))
        assertEquals("data", String(hdr, 36, 4, Charsets.US_ASCII))
    }
}
