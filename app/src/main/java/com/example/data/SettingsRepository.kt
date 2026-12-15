package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.smartMediaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "smart_media_control_prefs"
)

data class SmartMediaSettings(
    val autoPauseOnCall: Boolean = true,
    val geminiVolumeDucking: Boolean = true,
    val geminiDuckVolumePercent: Int = 15,
    val autoLoopVideo: Boolean = false,
    val autoStartOnBoot: Boolean = true,
    val lastUrl: String = DEFAULT_YOUTUBE_URL,
) {
    companion object {
        const val DEFAULT_YOUTUBE_URL = "https://m.youtube.com"
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val AUTO_PAUSE_ON_CALL = booleanPreferencesKey("auto_pause_on_call")
        val GEMINI_VOLUME_DUCKING = booleanPreferencesKey("gemini_volume_ducking")
        val GEMINI_DUCK_VOLUME_PERCENT = intPreferencesKey("gemini_duck_volume_percent")
        val AUTO_LOOP_VIDEO = booleanPreferencesKey("auto_loop_video")
        val AUTO_START_ON_BOOT = booleanPreferencesKey("auto_start_on_boot")
        val LAST_URL = stringPreferencesKey("last_url")
    }

    val settingsFlow: Flow<SmartMediaSettings> = context.smartMediaDataStore.data.map { prefs ->
        SmartMediaSettings(
            autoPauseOnCall = prefs[Keys.AUTO_PAUSE_ON_CALL] ?: true,
            geminiVolumeDucking = prefs[Keys.GEMINI_VOLUME_DUCKING] ?: true,
            geminiDuckVolumePercent = (prefs[Keys.GEMINI_DUCK_VOLUME_PERCENT] ?: 15).coerceIn(0, 50),
            autoLoopVideo = prefs[Keys.AUTO_LOOP_VIDEO] ?: false,
            autoStartOnBoot = prefs[Keys.AUTO_START_ON_BOOT] ?: true,
            lastUrl = prefs[Keys.LAST_URL] ?: SmartMediaSettings.DEFAULT_YOUTUBE_URL,
        )
    }

    suspend fun getCurrentSettings(): SmartMediaSettings = settingsFlow.first()

    suspend fun setAutoPauseOnCall(enabled: Boolean) {
        context.smartMediaDataStore.edit { it[Keys.AUTO_PAUSE_ON_CALL] = enabled }
    }

    suspend fun setGeminiVolumeDucking(enabled: Boolean) {
        context.smartMediaDataStore.edit { it[Keys.GEMINI_VOLUME_DUCKING] = enabled }
    }

    suspend fun setGeminiDuckVolumePercent(percent: Int) {
        context.smartMediaDataStore.edit {
            it[Keys.GEMINI_DUCK_VOLUME_PERCENT] = percent.coerceIn(0, 50)
        }
    }

    suspend fun setAutoLoopVideo(enabled: Boolean) {
        context.smartMediaDataStore.edit { it[Keys.AUTO_LOOP_VIDEO] = enabled }
    }

    suspend fun setAutoStartOnBoot(enabled: Boolean) {
        context.smartMediaDataStore.edit { it[Keys.AUTO_START_ON_BOOT] = enabled }
    }

    suspend fun setLastUrl(url: String) {
        if (url.isNotBlank()) {
            context.smartMediaDataStore.edit { it[Keys.LAST_URL] = url }
        }
    }
}
