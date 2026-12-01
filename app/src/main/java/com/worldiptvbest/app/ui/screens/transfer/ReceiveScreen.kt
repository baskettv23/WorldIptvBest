package com.worldiptvbest.app.ui.screens.transfer

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.worldiptvbest.app.core.util.Format
import com.worldiptvbest.app.data.transfer.LocalTransferServer
import com.worldiptvbest.app.data.transfer.QrCode
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.ui.AppViewModelProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

data class TransferLog(val time: Long, val ok: Boolean, val text: String)

class ReceiveViewModel(private val c: AppContainer) : ViewModel() {
    private val server = LocalTransferServer(c.backup)
    val session = MutableStateFlow<LocalTransferServer.Session?>(null)
    val qr = MutableStateFlow<Bitmap?>(null)
    val error = MutableStateFlow<String?>(null)
    val log = MutableStateFlow<List<TransferLog>>(emptyList())

    init { start() }

    fun start() {
        error.value = null
        try {
            val s = server.start(viewModelScope) { e -> onEvent(e) }
            session.value = s
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) { qr.value = QrCode.bitmap(s.url) }
        } catch (e: Exception) {
            error.value = e.message ?: "No se pudo iniciar la recepción."
        }
    }

    private fun onEvent(e: LocalTransferServer.Event) {
        val entry = when (e) {
            is LocalTransferServer.Event.Received -> {
                val r = e.report
                // Las listas recibidas se descargan en segundo plano, aunque se salga de esta pantalla.
                c.appScope.launch { r.pendingRefresh.forEach { c.playlists.refresh(it) } }
                TransferLog(
                    System.currentTimeMillis(), true,
                    "Recibido desde ${e.from}: ${r.playlistsAdded} lista(s), ${r.favorites} favorito(s)" +
                        (if (r.secretsImported > 0) ", ${r.secretsImported} clave(s)" else "") +
                        (if (r.settingsImported) ", ajustes" else "") +
                        (if (r.playlistsSkipped > 0) ". ${r.playlistsSkipped} lista(s) ya existían" else "") +
                        (if (r.pendingRefresh.isNotEmpty()) ". Descargando listas…" else ".")
                )
            }
            is LocalTransferServer.Event.Failed -> TransferLog(System.currentTimeMillis(), false, "Error desde ${e.from}: ${e.message}")
        }
        log.value = listOf(entry) + log.value
    }

    override fun onCleared() {
        server.stop()
        super.onCleared()
    }
}

@Composable
fun ReceiveScreen(vm: ReceiveViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val session by vm.session.collectAsStateWithLifecycle()
    val qr by vm.qr.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val log by vm.log.collectAsStateWithLifecycle()
    val wide = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp

    val qrBlock: @Composable () -> Unit = {
        Box(
            Modifier.size(if (wide) 300.dp else 260.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).padding(10.dp),
            contentAlignment = Alignment.Center
        ) {
            val b = qr
            if (b != null) Image(b.asImageBitmap(), contentDescription = "Código QR", modifier = Modifier.fillMaxSize())
            else if (error == null) CircularProgressIndicator()
        }
    }

    val infoBlock: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Recibir configuración", style = MaterialTheme.typography.headlineSmall)
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
                Button(onClick = { vm.start() }) { Text("Reintentar") }
            }
            Text("1. En el móvil abre World IptvBest → Ajustes → «Enviar configuración a la TV (QR)».", style = MaterialTheme.typography.bodyMedium)
            Text("2. Escanea este código. Se pasan tus listas, favoritos, ajustes y, si lo eliges, tus claves de TMDB, Real-Debrid y TorBox.", style = MaterialTheme.typography.bodyMedium)
            Text("¿No tienes la app en el móvil? Escanéalo con la cámara y rellena el formulario que se abre.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            session?.let { s ->
                Text("Dirección: ${s.ip}:${s.port}", style = MaterialTheme.typography.bodySmall)
                Text("Código: ${s.token}", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            Text(
                "Ambos dispositivos deben estar en la misma red Wi-Fi. La recepción se detiene al salir de esta pantalla.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            log.forEach { l ->
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        if (l.ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, contentDescription = null,
                        tint = if (l.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("${Format.time(l.time)} · ${l.text}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                qrBlock()
                Box(Modifier.weight(1f)) { infoBlock() }
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                qrBlock()
                infoBlock()
            }
        }
    }
}
