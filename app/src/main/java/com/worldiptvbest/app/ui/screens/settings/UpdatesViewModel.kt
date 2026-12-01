package com.worldiptvbest.app.ui.screens.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.worldiptvbest.app.core.net.ErrorMapper
import com.worldiptvbest.app.core.util.Load
import com.worldiptvbest.app.core.util.toLoad
import com.worldiptvbest.app.data.update.DownloadState
import com.worldiptvbest.app.data.update.GhRelease
import com.worldiptvbest.app.data.update.UpdateCheck
import com.worldiptvbest.app.di.AppContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.io.File

class UpdatesViewModel(private val c: AppContainer) : ViewModel() {
    val currentVersion = c.updates.currentVersion
    val repo = c.updates.repo
    val check = MutableStateFlow<Load<UpdateCheck>>(Load.Idle)
    val releases = MutableStateFlow<Load<List<GhRelease>>>(Load.Idle)
    val progress = MutableStateFlow<Float?>(null)
    val verified = MutableStateFlow<Pair<File, Boolean>?>(null)
    val error = MutableStateFlow<String?>(null)
    private var downloadJob: Job? = null

    fun check() {
        viewModelScope.launch {
            check.value = Load.Loading
            check.value = c.updates.check().toLoad()
        }
    }

    fun loadHistory() {
        viewModelScope.launch {
            releases.value = Load.Loading
            releases.value = c.updates.releases().toLoad()
        }
    }

    fun download(release: GhRelease) {
        downloadJob?.cancel()
        error.value = null
        verified.value = null
        downloadJob = viewModelScope.launch {
            progress.value = 0f
            c.updates.download(release)
                .catch { e -> error.value = ErrorMapper.message(e); progress.value = null }
                .collect { s ->
                    when (s) {
                        is DownloadState.Progress -> progress.value = s.fraction
                        is DownloadState.Verified -> {
                            progress.value = null
                            verified.value = s.file to s.checksumVerified
                        }
                    }
                }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel(); progress.value = null
    }

    /** Abre el instalador del sistema (requiere confirmación del usuario). */
    fun install(context: Context) {
        val file = verified.value?.first ?: return
        if (!c.updates.canInstallPackages()) {
            error.value = "Permite «Instalar apps desconocidas» para World IptvBest y vuelve a pulsar Instalar."
            context.startActivity(c.updates.unknownSourcesSettingsIntent())
            return
        }
        context.startActivity(c.updates.installIntent(file))
    }
}
