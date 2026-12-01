package com.worldiptvbest.app.ui.screens.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.worldiptvbest.app.core.net.ErrorMapper
import com.worldiptvbest.app.core.net.UrlValidator
import com.worldiptvbest.app.core.util.Format
import com.worldiptvbest.app.data.settings.AppSettings
import com.worldiptvbest.app.data.transfer.TransferClient
import com.worldiptvbest.app.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class SettingsViewModel(private val c: AppContainer) : ViewModel() {
    val settings: StateFlow<AppSettings> = c.settings.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val message = MutableStateFlow<String?>(null)
    val working = MutableStateFlow(false)
    val epgCount = c.epg.programCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    // ----- TMDB -----
    val tmdbConfigured = MutableStateFlow(c.tmdb.isConfigured)

    fun saveTmdbKey(key: String) {
        viewModelScope.launch {
            val k = key.trim()
            if (k.isEmpty()) {
                c.tmdb.saveKey(null); tmdbConfigured.value = false; message.value = "Clave de TMDB eliminada."
                return@launch
            }
            working.value = true
            c.tmdb.saveKey(k)
            c.tmdb.verifyKey()
                .onSuccess { ok ->
                    tmdbConfigured.value = ok
                    if (!ok) c.tmdb.saveKey(null)
                    message.value = if (ok) "Clave de TMDB verificada y guardada de forma segura." else "TMDB rechazó la clave."
                }
                .onFailure {
                    c.tmdb.saveKey(null); tmdbConfigured.value = false
                    message.value = ErrorMapper.message(it)
                }
            working.value = false
        }
    }

    fun verifyTmdb() {
        viewModelScope.launch {
            working.value = true
            message.value = c.tmdb.verifyKey().fold({ if (it) "La clave de TMDB funciona correctamente." else "Clave no válida." }, { ErrorMapper.message(it) })
            working.value = false
        }
    }

    // ----- Ajustes generales -----
    fun setTheme(v: String) = viewModelScope.launch { c.settings.setTheme(v) }
    fun setLanguage(v: String) = viewModelScope.launch { c.settings.setLanguage(v) }
    fun setResume(v: Boolean) = viewModelScope.launch { c.settings.setResumePlayback(v) }
    fun setAudioLang(v: String) = viewModelScope.launch { c.settings.setPreferredAudioLang(v) }
    fun setSubLang(v: String) = viewModelScope.launch { c.settings.setPreferredSubtitleLang(v) }
    fun setSubsEnabled(v: Boolean) = viewModelScope.launch { c.settings.setSubtitlesEnabled(v) }
    fun setSubScale(v: Float) = viewModelScope.launch { c.settings.setSubtitleScale(v) }
    fun setSubBg(v: Boolean) = viewModelScope.launch { c.settings.setSubtitleBackground(v) }
    fun setBuffer(v: Int) = viewModelScope.launch { c.settings.setMinBufferMs(v) }
    fun setKeepScreenOn(v: Boolean) = viewModelScope.launch { c.settings.setKeepScreenOn(v) }
    fun setHistoryEnabled(v: Boolean) = viewModelScope.launch { c.settings.setHistoryEnabled(v) }
    fun setAutoRefresh(v: Boolean) = viewModelScope.launch { c.settings.setAutoRefreshPlaylists(v) }
    fun setCheckUpdates(v: Boolean) = viewModelScope.launch { c.settings.setCheckUpdatesOnStart(v) }

    // ----- EPG -----
    fun saveEpgUrl(url: String) {
        viewModelScope.launch {
            if (url.isBlank()) {
                c.settings.setEpgUrl(""); message.value = "Guía global eliminada."; return@launch
            }
            UrlValidator.validate(url, "La URL EPG")
                .onSuccess { c.settings.setEpgUrl(it); message.value = "URL de la guía guardada." }
                .onFailure { message.value = it.message }
        }
    }

    fun setEpgAuto(v: Boolean) = viewModelScope.launch { c.settings.setEpgAutoRefresh(v) }

    fun refreshEpg() {
        viewModelScope.launch {
            working.value = true
            c.epg.refresh(settings.value.epgUrl)
                .onSuccess { r ->
                    c.settings.setLastEpgRefresh(System.currentTimeMillis())
                    message.value = "Guía actualizada: ${r.programs} programas de ${r.sources} fuente(s)." +
                        if (r.errors.isNotEmpty()) " Avisos: ${r.errors.size}." else ""
                }
                .onFailure { message.value = it.message }
            working.value = false
        }
    }

    fun clearEpg() = viewModelScope.launch { c.epg.clear(); message.value = "Guía borrada." }

    // ----- Historial -----
    fun clearHistory() = viewModelScope.launch { c.library.clearHistory(); message.value = "Historial borrado." }
    fun clearOldHistory() = viewModelScope.launch { c.library.deleteHistoryOlderThan(30); message.value = "Se borró el historial de más de 30 días." }

    // ----- Caché -----
    @OptIn(ExperimentalCoilApi::class)
    fun clearCache(context: Context) {
        viewModelScope.launch {
            working.value = true
            val freed = withContext(Dispatchers.IO) {
                val size = dirSize(context.cacheDir)
                context.imageLoader.memoryCache?.clear()
                context.imageLoader.diskCache?.clear()
                context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                size
            }
            message.value = "Caché limpiada (${Format.bytes(freed)})."
            working.value = false
        }
    }

    private fun dirSize(f: File): Long = if (f.isFile) f.length() else f.listFiles()?.sumOf { dirSize(it) } ?: 0L

    // ----- Transferencia por QR -----
    val transferTarget = MutableStateFlow<TransferClient.Target?>(null)

    fun onQrScanned(contents: String?) {
        if (contents == null) return
        c.transfer.parseQr(contents)
            .onSuccess { transferTarget.value = it }
            .onFailure { message.value = it.message }
    }

    fun sendConfig(includeSecrets: Boolean) {
        val target = transferTarget.value ?: return
        transferTarget.value = null
        viewModelScope.launch {
            working.value = true
            message.value = "Enviando a ${target.label}…"
            c.transfer.send(target, includeSecrets)
                .onSuccess { message.value = it }
                .onFailure { message.value = it.message }
            working.value = false
        }
    }

    // ----- Copias de seguridad -----
    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            working.value = true
            c.backup.export(uri)
                .onSuccess { message.value = "Copia creada con $it lista(s), favoritos y ajustes. Las claves API no se incluyen por seguridad." }
                .onFailure { message.value = ErrorMapper.message(it) }
            working.value = false
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            working.value = true
            c.backup.restore(uri)
                .onSuccess { r ->
                    message.value = "Restaurado: ${r.playlistsAdded} lista(s), ${r.favorites} favorito(s)." +
                        (if (r.playlistsSkipped > 0) " ${r.playlistsSkipped} ya existían." else "") +
                        (if (r.errors.isNotEmpty()) " ${r.errors.size} con errores al descargar." else "")
                }
                .onFailure { message.value = ErrorMapper.message(it) }
            working.value = false
        }
    }
}
