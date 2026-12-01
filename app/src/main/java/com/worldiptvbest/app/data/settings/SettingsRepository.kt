package com.worldiptvbest.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

object ThemeMode {
    const val SYSTEM = "system"
    const val DARK = "dark"
    const val LIGHT = "light"
}

/** Ajustes no sensibles. Las claves y tokens van en SecureStore, nunca aquí. */
data class AppSettings(
    val themeMode: String = ThemeMode.DARK,
    val language: String = "system",
    val epgUrl: String = "",
    val epgAutoRefresh: Boolean = true,
    val lastEpgRefresh: Long = 0,
    val resumePlayback: Boolean = true,
    val preferredAudioLang: String = "es",
    val preferredSubtitleLang: String = "es",
    val subtitlesEnabled: Boolean = false,
    val subtitleScale: Float = 1.0f,
    val subtitleBackground: Boolean = true,
    val minBufferMs: Int = 15_000,
    val historyEnabled: Boolean = true,
    val autoRefreshPlaylists: Boolean = false,
    val checkUpdatesOnStart: Boolean = true,
    val keepScreenOn: Boolean = true
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val EPG_URL = stringPreferencesKey("epg_url")
        val EPG_AUTO = booleanPreferencesKey("epg_auto")
        val EPG_LAST = longPreferencesKey("epg_last")
        val RESUME = booleanPreferencesKey("resume_playback")
        val AUDIO_LANG = stringPreferencesKey("audio_lang")
        val SUB_LANG = stringPreferencesKey("sub_lang")
        val SUB_ENABLED = booleanPreferencesKey("sub_enabled")
        val SUB_SCALE = floatPreferencesKey("sub_scale")
        val SUB_BG = booleanPreferencesKey("sub_bg")
        val MIN_BUFFER = intPreferencesKey("min_buffer")
        val HISTORY = booleanPreferencesKey("history_enabled")
        val AUTO_REFRESH = booleanPreferencesKey("auto_refresh_playlists")
        val CHECK_UPDATES = booleanPreferencesKey("check_updates")
        val KEEP_SCREEN = booleanPreferencesKey("keep_screen_on")
        val ACTIVE_PROFILE = longPreferencesKey("active_profile")
    }

    /** Perfil activo (no forma parte de las copias de seguridad). */
    val activeProfileId: Flow<Long> = context.dataStore.data.map { it[Keys.ACTIVE_PROFILE] ?: 1L }

    suspend fun setActiveProfile(id: Long) = context.dataStore.edit { it[Keys.ACTIVE_PROFILE] = id }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        val d = AppSettings()
        AppSettings(
            themeMode = p[Keys.THEME] ?: d.themeMode,
            language = p[Keys.LANGUAGE] ?: d.language,
            epgUrl = p[Keys.EPG_URL] ?: d.epgUrl,
            epgAutoRefresh = p[Keys.EPG_AUTO] ?: d.epgAutoRefresh,
            lastEpgRefresh = p[Keys.EPG_LAST] ?: d.lastEpgRefresh,
            resumePlayback = p[Keys.RESUME] ?: d.resumePlayback,
            preferredAudioLang = p[Keys.AUDIO_LANG] ?: d.preferredAudioLang,
            preferredSubtitleLang = p[Keys.SUB_LANG] ?: d.preferredSubtitleLang,
            subtitlesEnabled = p[Keys.SUB_ENABLED] ?: d.subtitlesEnabled,
            subtitleScale = p[Keys.SUB_SCALE] ?: d.subtitleScale,
            subtitleBackground = p[Keys.SUB_BG] ?: d.subtitleBackground,
            minBufferMs = p[Keys.MIN_BUFFER] ?: d.minBufferMs,
            historyEnabled = p[Keys.HISTORY] ?: d.historyEnabled,
            autoRefreshPlaylists = p[Keys.AUTO_REFRESH] ?: d.autoRefreshPlaylists,
            checkUpdatesOnStart = p[Keys.CHECK_UPDATES] ?: d.checkUpdatesOnStart,
            keepScreenOn = p[Keys.KEEP_SCREEN] ?: d.keepScreenOn
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setTheme(v: String) = context.dataStore.edit { it[Keys.THEME] = v }
    suspend fun setLanguage(v: String) = context.dataStore.edit { it[Keys.LANGUAGE] = v }
    suspend fun setEpgUrl(v: String) = context.dataStore.edit { it[Keys.EPG_URL] = v.trim() }
    suspend fun setEpgAutoRefresh(v: Boolean) = context.dataStore.edit { it[Keys.EPG_AUTO] = v }
    suspend fun setLastEpgRefresh(v: Long) = context.dataStore.edit { it[Keys.EPG_LAST] = v }
    suspend fun setResumePlayback(v: Boolean) = context.dataStore.edit { it[Keys.RESUME] = v }
    suspend fun setPreferredAudioLang(v: String) = context.dataStore.edit { it[Keys.AUDIO_LANG] = v }
    suspend fun setPreferredSubtitleLang(v: String) = context.dataStore.edit { it[Keys.SUB_LANG] = v }
    suspend fun setSubtitlesEnabled(v: Boolean) = context.dataStore.edit { it[Keys.SUB_ENABLED] = v }
    suspend fun setSubtitleScale(v: Float) = context.dataStore.edit { it[Keys.SUB_SCALE] = v }
    suspend fun setSubtitleBackground(v: Boolean) = context.dataStore.edit { it[Keys.SUB_BG] = v }
    suspend fun setMinBufferMs(v: Int) = context.dataStore.edit { it[Keys.MIN_BUFFER] = v }
    suspend fun setHistoryEnabled(v: Boolean) = context.dataStore.edit { it[Keys.HISTORY] = v }
    suspend fun setAutoRefreshPlaylists(v: Boolean) = context.dataStore.edit { it[Keys.AUTO_REFRESH] = v }
    suspend fun setCheckUpdatesOnStart(v: Boolean) = context.dataStore.edit { it[Keys.CHECK_UPDATES] = v }
    suspend fun setKeepScreenOn(v: Boolean) = context.dataStore.edit { it[Keys.KEEP_SCREEN] = v }

    /** Restaura todos los ajustes no sensibles desde una copia de seguridad. */
    suspend fun restore(s: AppSettings) {
        context.dataStore.edit {
            it[Keys.THEME] = s.themeMode
            it[Keys.LANGUAGE] = s.language
            it[Keys.EPG_URL] = s.epgUrl
            it[Keys.EPG_AUTO] = s.epgAutoRefresh
            it[Keys.RESUME] = s.resumePlayback
            it[Keys.AUDIO_LANG] = s.preferredAudioLang
            it[Keys.SUB_LANG] = s.preferredSubtitleLang
            it[Keys.SUB_ENABLED] = s.subtitlesEnabled
            it[Keys.SUB_SCALE] = s.subtitleScale
            it[Keys.SUB_BG] = s.subtitleBackground
            it[Keys.MIN_BUFFER] = s.minBufferMs
            it[Keys.HISTORY] = s.historyEnabled
            it[Keys.AUTO_REFRESH] = s.autoRefreshPlaylists
            it[Keys.CHECK_UPDATES] = s.checkUpdatesOnStart
            it[Keys.KEEP_SCREEN] = s.keepScreenOn
        }
    }
}
