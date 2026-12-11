package com.example.data

import com.example.model.StageRatio
import com.example.model.StockMediaCandidate
import com.example.model.StudioPresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class StockMediaClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val translationCache = mutableMapOf<String, String>()

    private fun getString(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "BanglaMotionStudio/2.0 (Android)")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            return resp.body?.string() ?: ""
        }
    }

    suspend fun translateBanglaToEnglish(query: String): String = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isBlank()) return@withContext "nature landscape"
        if (!Regex("[\\u0980-\\u09FF]").containsMatchIn(q)) return@withContext q
        translationCache[q]?.let { return@withContext it }

        runCatching {
            val enc = URLEncoder.encode(q, "UTF-8")
            val raw = getString("https://translate.googleapis.com/translate_a/single?client=gtx&sl=bn&tl=en&dt=t&q=$enc")
            val arr = JSONArray(raw).optJSONArray(0)
            val sb = StringBuilder()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    sb.append(arr.optJSONArray(i)?.optString(0).orEmpty())
                }
            }
            val res = sb.toString().trim()
            if (res.isNotEmpty()) {
                translationCache[q] = res
                return@withContext res
            }
        }
        val fallback = StudioPresets.BN_EN_KW.entries.firstOrNull { q.contains(it.key) }?.value
        fallback ?: "bangladesh cityscape"
    }

    suspend fun searchImages(rawQuery: String, source: String, ratioCode: String): List<StockMediaCandidate> =
        withContext(Dispatchers.IO) {
            val q = translateBanglaToEnglish(rawQuery)
            val ratio = StageRatio.fromCode(ratioCode)
            val w = (ratio.canvasW / 1.5f).roundToInt()
            val h = (ratio.canvasH / 1.5f).roundToInt()

            when (source) {
                "wiki" -> searchWikimedia(q).ifEmpty { searchOpenverse(q) }.ifEmpty { picsumFallback(q, w, h) }
                "ov" -> searchOpenverse(q).ifEmpty { searchWikimedia(q) }.ifEmpty { picsumFallback(q, w, h) }
                "nasa" -> searchNasaImages(q).ifEmpty { picsumFallback(q, w, h) }
                "pic" -> picsumFallback(q, w, h)
                else -> {
                    val wiki = runCatching { searchWikimedia(q) }.getOrDefault(emptyList())
                    val ov = runCatching { searchOpenverse(q) }.getOrDefault(emptyList())
                    val nasa = runCatching { searchNasaImages(q) }.getOrDefault(emptyList())
                    val combined = roundRobin(listOf(wiki.take(3), ov.take(3), nasa.take(2)))
                    combined.ifEmpty { picsumFallback(q, w, h) }
                }
            }
        }

    private fun searchWikimedia(q: String): List<StockMediaCandidate> {
        val enc = URLEncoder.encode("filetype:bitmap $q", "UTF-8")
        val json = JSONObject(
            getString("https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch=$enc&gsrnamespace=6&gsrlimit=8&prop=imageinfo&iiprop=url|extmetadata&iiurlwidth=1000&format=json&origin=*")
        )
        val pages = json.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val list = mutableListOf<Pair<Int, StockMediaCandidate>>()
        pages.keys().forEach { key ->
            val p = pages.optJSONObject(key) ?: return@forEach
            val info = p.optJSONArray("imageinfo")?.optJSONObject(0) ?: return@forEach
            val thumb = info.optString("thumburl", info.optString("url", ""))
            if (thumb.isNotBlank()) {
                val lic = info.optJSONObject("extmetadata")?.optJSONObject("LicenseShortName")?.optString("value", "?") ?: "?"
                val idx = p.optInt("index", 999)
                list += idx to StockMediaCandidate(
                    thumbUrl = thumb,
                    url = thumb,
                    isVideo = false,
                    credit = "${p.optString("title")} | $lic"
                )
            }
        }
        return list.sortedBy { it.first }.map { it.second }
    }

    private fun searchOpenverse(q: String): List<StockMediaCandidate> {
        val enc = URLEncoder.encode(q, "UTF-8")
        val json = JSONObject(getString("https://api.openverse.org/v1/images/?q=$enc&page_size=8&mature=false"))
        val results = json.optJSONArray("results") ?: return emptyList()
        val out = mutableListOf<StockMediaCandidate>()
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val thumb = item.optString("thumbnail", item.optString("url", ""))
            val url = item.optString("url", thumb)
            if (thumb.isNotBlank()) {
                val title = item.optString("title", "ছবি")
                val lic = item.optString("license", "?").uppercase()
                val creator = item.optString("creator", "")
                out += StockMediaCandidate(
                    thumbUrl = thumb,
                    url = url,
                    isVideo = false,
                    credit = "$title | $lic | $creator"
                )
            }
        }
        return out
    }

    private fun searchNasaImages(q: String): List<StockMediaCandidate> {
        val enc = URLEncoder.encode(q, "UTF-8")
        val json = JSONObject(getString("https://images-api.nasa.gov/search?media_type=image&q=$enc"))
        val items = json.optJSONObject("collection")?.optJSONArray("items") ?: return emptyList()
        val out = mutableListOf<StockMediaCandidate>()
        for (i in 0 until minOf(7, items.length())) {
            val it = items.optJSONObject(i) ?: continue
            val href = it.optJSONArray("links")?.optJSONObject(0)?.optString("href", "") ?: continue
            val httpsHref = href.replace("http://", "https://")
            if (httpsHref.isNotBlank()) {
                out += StockMediaCandidate(
                    thumbUrl = httpsHref,
                    url = httpsHref.replace("~thumb", "~medium"),
                    isVideo = false,
                    credit = "NASA | Public domain"
                )
            }
        }
        return out
    }

    private fun picsumFallback(q: String, w: Int, h: Int): List<StockMediaCandidate> {
        val enc = URLEncoder.encode(q, "UTF-8")
        return (1..4).map { n ->
            val u = "https://picsum.photos/seed/$enc$n/$w/$h"
            StockMediaCandidate(thumbUrl = u, url = u, isVideo = false, credit = "Picsum / Unsplash")
        }
    }

    private fun <T> roundRobin(lists: List<List<T>>): List<T> {
        val out = mutableListOf<T>()
        val maxLen = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            lists.forEach { list -> if (i < list.size) out += list[i] }
        }
        return out
    }
}
