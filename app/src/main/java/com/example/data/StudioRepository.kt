package com.example.data

import android.content.Context
import com.example.model.*
import com.example.parser.LooseJsonParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class StudioRepository(context: Context) {

    private val db = AppDatabase.getInstance(context)
    private val dao = db.studioDao()
    val prefs = BrandKitPreferences(context)

    val savedSlots: Flow<List<ProjectEntity>> = dao.observeSavedSlots()

    val customLooks: Flow<List<LookPreset>> = dao.observeCustomLooks().map { list ->
        list.map {
            LookPreset(
                id = it.id,
                name = it.name,
                cat = "নিজের",
                subStyle = it.subStyle,
                colors = Spec4Colors(it.bg, it.bg2, it.ink, it.accent, it.accent2),
                isCustom = true
            )
        }
    }

    val customTemplates: Flow<List<BuiltInTemplate>> = dao.observeCustomTemplates().map { list ->
        list.mapNotNull { entity ->
            runCatching {
                val p = LooseJsonParser.parseLooseProject(entity.jsonContent)
                BuiltInTemplate(
                    id = "custom_${entity.id}",
                    cat = entity.category.ifBlank { "আমার টেমপ্লেট" },
                    name = entity.name,
                    emoji = entity.emoji.ifBlank { "🎬" },
                    theme = entity.theme,
                    ratio = entity.ratio,
                    cta = p.cta,
                    trans = p.trans,
                    scenes = p.scenes,
                    isCustom = true
                )
            }.getOrNull()
        }
    }

    val seriesList: Flow<List<SeriesEntity>> = dao.observeSeries()

    suspend fun loadCurrentProject(): MotionProject? {
        val current = dao.getCurrentProject() ?: return null
        return runCatching { LooseJsonParser.parseLooseProject(current.jsonContent) }.getOrNull()
    }

    suspend fun saveCurrentProject(project: MotionProject) {
        val existing = dao.getCurrentProject()
        val json = LooseJsonParser.toJsonString(project, 0)
        dao.upsertProject(
            ProjectEntity(
                id = existing?.id ?: 0L,
                name = project.title.ifBlank { "নতুন ভিডিও" },
                ratio = project.ratio,
                sceneCount = project.scenes.size,
                isCurrent = true,
                jsonContent = json,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun saveProjectSlot(name: String, project: MotionProject) {
        val json = LooseJsonParser.toJsonString(project, 0)
        dao.upsertProject(
            ProjectEntity(
                name = name.ifBlank { project.title.ifBlank { "প্রজেক্ট" } },
                ratio = project.ratio,
                sceneCount = project.scenes.size,
                isCurrent = false,
                jsonContent = json,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteProjectSlot(id: Long) = dao.deleteProject(id)

    suspend fun saveCustomLook(look: LookPreset) {
        dao.insertCustomLook(
            CustomLookEntity(
                id = look.id,
                name = look.name,
                subStyle = look.subStyle,
                bg = look.colors.bg,
                bg2 = look.colors.bg2,
                ink = look.colors.ink,
                accent = look.colors.accent,
                accent2 = look.colors.accent2
            )
        )
    }

    suspend fun deleteCustomLook(id: String) = dao.deleteCustomLook(id)

    suspend fun saveCustomTemplate(name: String, category: String, emoji: String, project: MotionProject) {
        dao.insertCustomTemplate(
            CustomTemplateEntity(
                name = name.ifBlank { project.title },
                category = category.ifBlank { "নিজের" },
                emoji = emoji.ifBlank { "🎬" },
                theme = project.theme,
                ratio = project.ratio,
                jsonContent = LooseJsonParser.toJsonString(project, 0)
            )
        )
    }

    suspend fun deleteCustomTemplate(customId: String) {
        val id = customId.removePrefix("custom_").toLongOrNull() ?: return
        dao.deleteCustomTemplate(id)
    }

    suspend fun saveSeries(series: SeriesEntity): Long = dao.upsertSeries(series)
    suspend fun deleteSeries(id: Long) = dao.deleteSeries(id)

    suspend fun createFullBackupJson(currentProject: MotionProject): String {
        val brand = prefs.brandKit.first()
        val slots = dao.getSavedSlotsOnce()
        val looks = dao.getCustomLooksOnce()
        val templates = dao.getCustomTemplatesOnce()
        val series = dao.getSeriesOnce()

        val root = JSONObject()
        root.put("app", "BanglaMotionStudio")
        root.put("version", "2.0")
        root.put("exportedAt", System.currentTimeMillis())
        root.put("currentProject", JSONObject(LooseJsonParser.toJsonString(currentProject, 0)))
        root.put("brandKit", JSONObject().apply {
            put("name", brand.name)
            put("bgColor", brand.bgColor)
            put("bg2Color", brand.bg2Color)
            put("inkColor", brand.inkColor)
            put("accentColor", brand.accentColor)
            put("accent2Color", brand.accent2Color)
            put("font", brand.font)
        })
        root.put("slots", JSONArray().apply {
            slots.forEach {
                put(JSONObject().apply {
                    put("name", it.name)
                    put("ratio", it.ratio)
                    put("sceneCount", it.sceneCount)
                    put("jsonContent", it.jsonContent)
                })
            }
        })
        root.put("looks", JSONArray().apply {
            looks.forEach {
                put(JSONObject().apply {
                    put("id", it.id)
                    put("name", it.name)
                    put("subStyle", it.subStyle)
                    put("bg", it.bg)
                    put("bg2", it.bg2)
                    put("ink", it.ink)
                    put("accent", it.accent)
                    put("accent2", it.accent2)
                })
            }
        })
        root.put("templates", JSONArray().apply {
            templates.forEach {
                put(JSONObject().apply {
                    put("name", it.name)
                    put("category", it.category)
                    put("emoji", it.emoji)
                    put("theme", it.theme)
                    put("ratio", it.ratio)
                    put("jsonContent", it.jsonContent)
                })
            }
        })
        root.put("series", JSONArray().apply {
            series.forEach {
                put(JSONObject().apply {
                    put("channelName", it.channelName)
                    put("handle", it.handle)
                    put("theme", it.theme)
                    put("font", it.font)
                    put("ratio", it.ratio)
                    put("episodeCount", it.episodeCount)
                })
            }
        })
        return root.toString(2)
    }

    suspend fun restoreFullBackupJson(rawJson: String): MotionProject? {
        val root = JSONObject(rawJson)
        if (!root.has("app") && root.has("scenes")) {
            val single = LooseJsonParser.parseLooseProject(rawJson)
            saveCurrentProject(single)
            return single
        }
        root.optJSONObject("brandKit")?.let { bk ->
            prefs.saveBrandKit(
                BrandKitConfig(
                    name = bk.optString("name", ""),
                    bgColor = bk.optString("bgColor", "#0B1020"),
                    bg2Color = bk.optString("bg2Color", "#1B2150"),
                    inkColor = bk.optString("inkColor", "#FFFFFF"),
                    accentColor = bk.optString("accentColor", "#FFD60A"),
                    accent2Color = bk.optString("accent2Color", "#4ADE80"),
                    font = bk.optString("font", "Hind Siliguri")
                )
            )
        }
        root.optJSONArray("looks")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                dao.insertCustomLook(
                    CustomLookEntity(
                        id = o.optString("id", "look_$i"),
                        name = o.optString("name", "Look"),
                        subStyle = o.optString("subStyle", "dark"),
                        bg = o.optString("bg", "#0B1020"),
                        bg2 = o.optString("bg2", "#1B2150"),
                        ink = o.optString("ink", "#FFFFFF"),
                        accent = o.optString("accent", "#FFD60A"),
                        accent2 = o.optString("accent2", "#4ADE80")
                    )
                )
            }
        }
        root.optJSONArray("templates")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                dao.insertCustomTemplate(
                    CustomTemplateEntity(
                        name = o.optString("name", "Template"),
                        category = o.optString("category", "নিজের"),
                        emoji = o.optString("emoji", "🎬"),
                        theme = o.optString("theme", "dark"),
                        ratio = o.optString("ratio", "9:16"),
                        jsonContent = o.optString("jsonContent", "{}")
                    )
                )
            }
        }
        root.optJSONArray("slots")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                dao.upsertProject(
                    ProjectEntity(
                        name = o.optString("name", "Slot"),
                        ratio = o.optString("ratio", "9:16"),
                        sceneCount = o.optInt("sceneCount", 1),
                        isCurrent = false,
                        jsonContent = o.optString("jsonContent", "{}")
                    )
                )
            }
        }
        root.optJSONArray("series")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                dao.upsertSeries(
                    SeriesEntity(
                        channelName = o.optString("channelName", "My Channel"),
                        handle = o.optString("handle", ""),
                        theme = o.optString("theme", "dark"),
                        font = o.optString("font", "Hind Siliguri"),
                        ratio = o.optString("ratio", "9:16"),
                        episodeCount = o.optInt("episodeCount", 1)
                    )
                )
            }
        }
        val curObj = root.optJSONObject("currentProject") ?: return null
        val restored = LooseJsonParser.fromJsonObject(curObj)
        saveCurrentProject(restored)
        return restored
    }
}
