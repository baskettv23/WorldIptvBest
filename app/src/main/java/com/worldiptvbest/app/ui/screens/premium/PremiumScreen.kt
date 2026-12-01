@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.premium

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.worldiptvbest.app.R
import com.worldiptvbest.app.core.net.AuthExpiredException
import com.worldiptvbest.app.core.net.ErrorMapper
import com.worldiptvbest.app.core.util.Format
import com.worldiptvbest.app.core.util.Load
import com.worldiptvbest.app.core.util.toLoad
import com.worldiptvbest.app.data.db.ContentType
import com.worldiptvbest.app.data.iptv.Playable
import com.worldiptvbest.app.data.realdebrid.RdDownload
import com.worldiptvbest.app.data.realdebrid.RdTorrent
import com.worldiptvbest.app.data.realdebrid.RdUser
import com.worldiptvbest.app.data.realdebrid.RealDebridRepository
import com.worldiptvbest.app.data.realdebrid.rdStatusLabel
import com.worldiptvbest.app.data.torbox.TbTorrent
import com.worldiptvbest.app.data.torbox.TbUser
import com.worldiptvbest.app.data.torbox.tbStateLabel
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.player.PlayerLauncher
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class PremiumViewModel(private val c: AppContainer) : ViewModel() {
    // Real-Debrid
    val rdConnected = MutableStateFlow(c.realDebrid.isConnected)
    val rdUser = MutableStateFlow<Load<RdUser>>(Load.Idle)
    val rdTorrents = MutableStateFlow<Load<List<RdTorrent>>>(Load.Idle)
    val rdDownloads = MutableStateFlow<Load<List<RdDownload>>>(Load.Idle)
    val rdDevice = MutableStateFlow<RealDebridRepository.DeviceAuthState.WaitingUser?>(null)
    private var rdAuthJob: Job? = null

    // TorBox
    val tbConnected = MutableStateFlow(c.torBox.isConnected)
    val tbUser = MutableStateFlow<Load<TbUser>>(Load.Idle)
    val tbTorrents = MutableStateFlow<Load<List<TbTorrent>>>(Load.Idle)

    val message = MutableStateFlow<String?>(null)
    val playRequest = MutableStateFlow<Playable?>(null)
    val resolving = MutableStateFlow(false)

    init {
        if (rdConnected.value) loadRd()
        if (tbConnected.value) loadTb()
    }

    private fun handleAuth(e: Throwable?) {
        if (e is AuthExpiredException) message.value = e.message
    }

    // ---------- Real-Debrid ----------

    fun loadRd() {
        viewModelScope.launch {
            rdUser.value = Load.Loading
            val u = c.realDebrid.user()
            handleAuth(u.exceptionOrNull())
            rdUser.value = u.toLoad()
            rdTorrents.value = Load.Loading
            rdTorrents.value = c.realDebrid.torrents().toLoad()
            rdDownloads.value = Load.Loading
            rdDownloads.value = c.realDebrid.downloads().toLoad()
        }
    }

    fun startRdDeviceAuth() {
        rdAuthJob?.cancel()
        rdAuthJob = viewModelScope.launch {
            c.realDebrid.deviceAuthorization()
                .catch { e -> rdDevice.value = null; message.value = ErrorMapper.message(e) }
                .collect { state ->
                    when (state) {
                        is RealDebridRepository.DeviceAuthState.WaitingUser -> rdDevice.value = state
                        RealDebridRepository.DeviceAuthState.Authorized -> {
                            rdDevice.value = null
                            rdConnected.value = true
                            message.value = "Cuenta de Real-Debrid conectada."
                            loadRd()
                        }
                    }
                }
        }
    }

    fun cancelRdDeviceAuth() {
        rdAuthJob?.cancel(); rdDevice.value = null
    }

    fun connectRdToken(token: String) {
        viewModelScope.launch {
            c.realDebrid.connectWithApiToken(token)
                .onSuccess { rdConnected.value = true; message.value = "Conectado como ${it.username}."; loadRd() }
                .onFailure { message.value = ErrorMapper.message(it) }
        }
    }

    fun rdModeIsOauth() = c.realDebrid.mode == RealDebridRepository.MODE_OAUTH

    fun disconnectRd() {
        c.realDebrid.disconnect()
        rdConnected.value = false
        rdUser.value = Load.Idle; rdTorrents.value = Load.Idle; rdDownloads.value = Load.Idle
    }

    /** Convierte los enlaces de un torrent listo en enlaces directos y reproduce el primero de vídeo. */
    fun playRdTorrent(t: RdTorrent) {
        viewModelScope.launch {
            resolving.value = true
            val links = c.realDebrid.torrentInfo(t.id).getOrElse { message.value = ErrorMapper.message(it); resolving.value = false; return@launch }.links.orEmpty()
            if (links.isEmpty()) {
                message.value = "Este torrent aún no tiene enlaces disponibles."
            } else {
                var played = false
                for (link in links) {
                    val u = c.realDebrid.unrestrict(link).getOrElse { message.value = ErrorMapper.message(it); null } ?: continue
                    val url = u.download ?: continue
                    val isVideo = u.streamable == 1 || u.mimeType?.startsWith("video/") == true
                    if (isVideo) {
                        playRequest.value = Playable(url, u.filename ?: t.filename.orEmpty(), type = ContentType.MOVIE)
                        played = true; break
                    }
                }
                if (!played && message.value == null) message.value = "No se encontró ningún archivo de vídeo reproducible."
            }
            resolving.value = false
        }
    }

    fun deleteRdTorrent(t: RdTorrent) {
        viewModelScope.launch {
            c.realDebrid.delete(t.id).onSuccess { loadRd() }.onFailure { message.value = ErrorMapper.message(it) }
        }
    }

    // ---------- TorBox ----------

    fun loadTb() {
        viewModelScope.launch {
            tbUser.value = Load.Loading
            val u = c.torBox.user()
            handleAuth(u.exceptionOrNull())
            tbUser.value = u.toLoad()
            tbTorrents.value = Load.Loading
            tbTorrents.value = c.torBox.torrents().toLoad()
        }
    }

    fun connectTb(key: String) {
        viewModelScope.launch {
            c.torBox.connect(key)
                .onSuccess { tbConnected.value = true; message.value = "TorBox conectado (${it.email ?: "cuenta"})."; loadTb() }
                .onFailure { message.value = ErrorMapper.message(it) }
        }
    }

    fun disconnectTb() {
        c.torBox.disconnect()
        tbConnected.value = false
        tbUser.value = Load.Idle; tbTorrents.value = Load.Idle
    }

    fun playTbFile(t: TbTorrent, fileId: Long, name: String) {
        viewModelScope.launch {
            resolving.value = true
            c.torBox.downloadLink(t.id, fileId)
                .onSuccess { playRequest.value = Playable(it, name, type = ContentType.MOVIE) }
                .onFailure { message.value = ErrorMapper.message(it) }
            resolving.value = false
        }
    }

    fun deleteTb(t: TbTorrent) {
        viewModelScope.launch {
            c.torBox.delete(t.id).onSuccess { loadTb() }.onFailure { message.value = ErrorMapper.message(it) }
        }
    }
}

@Composable
fun PremiumScreen(vm: PremiumViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val message by vm.message.collectAsStateWithLifecycle()
    val play by vm.playRequest.collectAsStateWithLifecycle()
    val resolving by vm.resolving.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.message.value = null } }
    LaunchedEffect(play) { play?.let { PlayerLauncher.play(context, it); vm.playRequest.value = null } }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets(0, 0, 0, 0)) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Real-Debrid") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("TorBox") })
            }
            if (resolving) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (tab == 0) RealDebridTab(vm) else TorBoxTab(vm)
        }
    }
}

@Composable
private fun ConnectionHeader(connected: Boolean, title: String, onRefresh: () -> Unit, onDisconnect: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        StatusPill(
            stringResource(if (connected) R.string.premium_connected else R.string.premium_not_connected),
            if (connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
        if (connected) {
            IconButton(onClick = onRefresh) { Icon(Icons.Outlined.Sync, contentDescription = stringResource(R.string.action_refresh)) }
            IconButton(onClick = onDisconnect) { Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = stringResource(R.string.action_disconnect)) }
        }
    }
}

@Composable
private fun RealDebridTab(vm: PremiumViewModel) {
    val context = LocalContext.current
    val connected by vm.rdConnected.collectAsStateWithLifecycle()
    val user by vm.rdUser.collectAsStateWithLifecycle()
    val torrents by vm.rdTorrents.collectAsStateWithLifecycle()
    val downloads by vm.rdDownloads.collectAsStateWithLifecycle()
    val device by vm.rdDevice.collectAsStateWithLifecycle()
    var token by remember { mutableStateOf("") }

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item { ConnectionHeader(connected, "Real-Debrid", vm::loadRd, vm::disconnectRd) }
        if (!connected) {
            item {
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Autorización oficial (OAuth)", style = MaterialTheme.typography.titleMedium)
                        val d = device
                        if (d == null) {
                            Text("Recibirás un código para introducir en real-debrid.com/device. La app nunca ve tu contraseña.", style = MaterialTheme.typography.bodySmall)
                            Button(onClick = { vm.startRdDeviceAuth() }) { Text("Obtener código") }
                        } else {
                            Text("Introduce este código en ${d.verificationUrl}:", style = MaterialTheme.typography.bodyMedium)
                            Text(d.userCode, fontSize = 34.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Button(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(d.verificationUrl))) }) { Text("Abrir página") }
                                TextButton(onClick = { vm.cancelRdDeviceAuth() }) { Text(stringResource(R.string.action_cancel)) }
                                CircularProgressIndicator(Modifier.size(22.dp))
                            }
                            Text("Esperando autorización… caduca a las ${Format.time(d.expiresAt)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth().padding(16.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Alternativa: token privado", style = MaterialTheme.typography.titleMedium)
                        Text("Cópialo desde real-debrid.com/apitoken. Se guarda cifrado en el dispositivo.", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(token, { token = it }, label = { Text("Token API") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                        Button(onClick = { vm.connectRdToken(token); token = "" }, enabled = token.isNotBlank()) { Text(stringResource(R.string.action_connect)) }
                    }
                }
            }
        } else {
            item {
                when (val u = user) {
                    is Load.Success -> Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Column(Modifier.padding(16.dp)) {
                            Text(u.data.username.orEmpty(), style = MaterialTheme.typography.titleMedium)
                            Text(u.data.email.orEmpty(), style = MaterialTheme.typography.bodySmall)
                            val premium = u.data.type == "premium"
                            Text(
                                if (premium) "Premium · ${((u.data.premiumSeconds ?: 0) / 86400)} días restantes" else "Cuenta gratuita",
                                color = if (premium) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                            u.data.expiration?.let { Text("Caduca: ${it.take(10)}", style = MaterialTheme.typography.bodySmall) }
                            u.data.points?.let { Text("Puntos de fidelidad: $it", style = MaterialTheme.typography.bodySmall) }
                            Text("Modo: ${if (vm.rdModeIsOauth()) "OAuth (renovación automática)" else "Token privado"}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    is Load.Error -> ErrorBox(u.message, onRetry = vm::loadRd)
                    else -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
                }
            }
            item { SectionTitle("Torrents en tu cuenta") }
            loadList(torrents, vm::loadRd) { list ->
                items(list, key = { it.id }) { t ->
                    ListItem(
                        modifier = Modifier.focusHighlight().clickable(enabled = t.status == "downloaded") { vm.playRdTorrent(t) },
                        headlineContent = { Text(t.filename ?: t.id, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            Column {
                                Text("${rdStatusLabel(t.status)} · ${Format.bytes(t.bytes)} · ${t.progress.toInt()}%")
                                LinearProgressIndicator(progress = { (t.progress / 100).toFloat() }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                            }
                        },
                        trailingContent = {
                            Row {
                                if (t.status == "downloaded") IconButton(onClick = { vm.playRdTorrent(t) }) { Icon(Icons.Outlined.PlayArrow, contentDescription = stringResource(R.string.action_play)) }
                                IconButton(onClick = { vm.deleteRdTorrent(t) }) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.action_delete)) }
                            }
                        }
                    )
                }
            }
            item { SectionTitle("Enlaces generados recientemente") }
            loadList(downloads, vm::loadRd) { list ->
                items(list, key = { "dl-${it.id}" }) { d ->
                    ListItem(
                        modifier = Modifier.focusHighlight().clickable(enabled = d.download != null) {
                            d.download?.let { url -> vm.playRequest.value = Playable(url, d.filename.orEmpty(), type = ContentType.MOVIE) }
                        },
                        headlineContent = { Text(d.filename.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text("${Format.bytes(d.filesize)} · ${d.host.orEmpty()}") },
                        trailingContent = { Icon(Icons.Outlined.PlayArrow, contentDescription = null) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TorBoxTab(vm: PremiumViewModel) {
    val connected by vm.tbConnected.collectAsStateWithLifecycle()
    val user by vm.tbUser.collectAsStateWithLifecycle()
    val torrents by vm.tbTorrents.collectAsStateWithLifecycle()
    var key by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf<Long?>(null) }

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item { ConnectionHeader(connected, "TorBox", vm::loadTb, vm::disconnectTb) }
        if (!connected) {
            item {
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("API key de TorBox", style = MaterialTheme.typography.titleMedium)
                        Text("Encuéntrala en torbox.app → Settings → API. Se valida con TorBox y se guarda cifrada.", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(key, { key = it }, label = { Text("API key") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                        Button(onClick = { vm.connectTb(key); key = "" }, enabled = key.isNotBlank()) { Text(stringResource(R.string.action_connect)) }
                    }
                }
            }
        } else {
            item {
                when (val u = user) {
                    is Load.Success -> Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Column(Modifier.padding(16.dp)) {
                            Text(u.data.email.orEmpty(), style = MaterialTheme.typography.titleMedium)
                            Text("Plan: ${u.data.planName}", color = MaterialTheme.colorScheme.primary)
                            u.data.premiumExpiresAt?.let { Text("Caduca: ${it.take(10)}", style = MaterialTheme.typography.bodySmall) }
                            u.data.totalDownloaded?.let { Text("Descargado en total: ${Format.bytes(it)}", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                    is Load.Error -> ErrorBox(u.message, onRetry = vm::loadTb)
                    else -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
                }
            }
            item { SectionTitle("Torrents en tu cuenta") }
            loadList(torrents, vm::loadTb) { list ->
                items(list, key = { it.id }) { t ->
                    val ready = t.downloadFinished == true || t.downloadPresent == true
                    Column(Modifier.focusHighlight()) {
                        ListItem(
                            modifier = Modifier.clickable { expanded = if (expanded == t.id) null else t.id },
                            headlineContent = { Text(t.name ?: "#${t.id}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Column {
                                    Text("${tbStateLabel(t.downloadState)} · ${Format.bytes(t.size)} · ${(t.progress * 100).toInt()}%")
                                    LinearProgressIndicator(progress = { t.progress.toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                                }
                            },
                            trailingContent = {
                                IconButton(onClick = { vm.deleteTb(t) }) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.action_delete)) }
                            }
                        )
                        if (expanded == t.id) {
                            val files = t.files.orEmpty()
                            if (files.isEmpty()) Text("Sin archivos todavía.", modifier = Modifier.padding(start = 24.dp, bottom = 8.dp))
                            files.forEach { f ->
                                ListItem(
                                    modifier = Modifier.padding(start = 16.dp).clickable(enabled = ready && f.isVideo) {
                                        vm.playTbFile(t, f.id, f.shortName ?: f.name.orEmpty())
                                    },
                                    headlineContent = { Text(f.shortName ?: f.name.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = { Text(Format.bytes(f.size)) },
                                    leadingContent = {
                                        Icon(if (f.isVideo) Icons.Outlined.Movie else Icons.AutoMirrored.Outlined.InsertDriveFile, contentDescription = null)
                                    },
                                    trailingContent = {
                                        if (ready && f.isVideo) Icon(Icons.Outlined.PlayArrow, contentDescription = stringResource(R.string.action_play))
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun <T> LazyListScope.loadList(state: Load<List<T>>, onRetry: () -> Unit, content: LazyListScope.(List<T>) -> Unit) {
    when (state) {
        is Load.Success -> if (state.data.isEmpty()) item { EmptyBox("No hay elementos.") } else content(state.data)
        is Load.Error -> item { ErrorBox(state.message, onRetry = onRetry) }
        is Load.Loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
        Load.Idle -> Unit
    }
}
