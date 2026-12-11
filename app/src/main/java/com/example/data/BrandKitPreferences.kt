package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BrandKitConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore by preferencesDataStore(name = "bangla_motion_prefs")

class BrandKitPreferences(private val context: Context) {

    private object Keys {
        val DARK_UI = booleanPreferencesKey("dark_ui")
        val PRO_MODE = booleanPreferencesKey("pro_mode")
        val BRAND_NAME = stringPreferencesKey("brand_name")
        val BRAND_BG = stringPreferencesKey("brand_bg")
        val BRAND_BG2 = stringPreferencesKey("brand_bg2")
        val BRAND_INK = stringPreferencesKey("brand_ink")
        val BRAND_AC = stringPreferencesKey("brand_ac")
        val BRAND_AC2 = stringPreferencesKey("brand_ac2")
        val BRAND_FONT = stringPreferencesKey("brand_font")
        val BRAND_LOGO = stringPreferencesKey("brand_logo")
    }

    val isDarkUi: Flow<Boolean> = context.studioDataStore.data.map { it[Keys.DARK_UI] ?: true }
    val isProMode: Flow<Boolean> = context.studioDataStore.data.map { it[Keys.PRO_MODE] ?: false }

    val brandKit: Flow<BrandKitConfig> = context.studioDataStore.data.map { prefs ->
        BrandKitConfig(
            name = prefs[Keys.BRAND_NAME] ?: "",
            bgColor = prefs[Keys.BRAND_BG] ?: "#0B1020",
            bg2Color = prefs[Keys.BRAND_BG2] ?: "#1B2150",
            inkColor = prefs[Keys.BRAND_INK] ?: "#FFFFFF",
            accentColor = prefs[Keys.BRAND_AC] ?: "#FFD60A",
            accent2Color = prefs[Keys.BRAND_AC2] ?: "#4ADE80",
            font = prefs[Keys.BRAND_FONT] ?: "Hind Siliguri",
            logoUri = prefs[Keys.BRAND_LOGO]
        )
    }

    suspend fun setDarkUi(dark: Boolean) {
        context.studioDataStore.edit { it[Keys.DARK_UI] = dark }
    }

    suspend fun setProMode(pro: Boolean) {
        context.studioDataStore.edit { it[Keys.PRO_MODE] = pro }
    }

    suspend fun saveBrandKit(kit: BrandKitConfig) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.BRAND_NAME] = kit.name
            prefs[Keys.BRAND_BG] = kit.bgColor
            prefs[Keys.BRAND_BG2] = kit.bg2Color
            prefs[Keys.BRAND_INK] = kit.inkColor
            prefs[Keys.BRAND_AC] = kit.accentColor
            prefs[Keys.BRAND_AC2] = kit.accent2Color
            prefs[Keys.BRAND_FONT] = kit.font
            if (kit.logoUri != null) prefs[Keys.BRAND_LOGO] = kit.logoUri else prefs.remove(Keys.BRAND_LOGO)
        }
    }
}
