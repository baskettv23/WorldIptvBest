@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.torrents

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.worldiptvbest.app.R
import com.worldiptvbest.app.core.util.Format
import com.worldiptvbest.app.core.util.Load
import com.worldiptvbest.app.core.util.toLoad
import com.worldiptvbest.app.data.realdebrid.rdStatusLabel
import com.worldiptvbest.app.data.torbox.tbStateLabel
import com.worldiptvbest.app.data.torrents.TorrentEngine
import com.worldiptvbest.app.data.torrents.LegalTorrent
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.*
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class TaskItem(
    val service: String,
    val id: String,
    val name: String,
    val size: Long,
    val status: String,
    val progress: Float,
    val ready: Boolean
)

class TorrentsViewModel(private val c: AppContainer) : ViewModel() {
    val query = MutableStateFlow("")
    val engine = MutableStateFlow(TorrentEngine.ARCHIVE)
    val category = MutableStateFlow(c.legalTorrents.defaultCategory(TorrentEngine.ARCHIVE))
    fun categories(e: TorrentEngine) = c.legalTorrents.categories(e)
    val results = MutableStateFlow<Load<List<LegalTorrent>>>(Load.Idle)
    val sending = MutableStateFlow<Set<String>>(emptySet())
    val message = MutableStateFlow<String?>(null)
    val tasks = MutableStateFlow<Load<List<TaskItem>>>(Load.Idle)
    val taskErrors = MutableStateFlow<List<String>>(emptyList())

    val rdConnected get() = c.realDebrid.isConnected
    val tbConnected get() = c.torBox.isConnected

    init { search() }

    fun search() {
        viewModelScope.launch {
            results.value = Load.Loading
            results.value = c.legalTorrents.search(engine.value, query.value, category.value).toLoad()
        }
    }

    fun setCategory(cat: String) {
        category.value = cat; search()
    }

    fun setEngine(e: TorrentEngine) {
        if (engine.value == e) return
        engine.value = e
        category.value = c.legalTorrents.defaultCategory(e)
        results.value = Load.Idle
        search()
    }

    fun sendToRealDebrid(t: LegalTorrent) = send(t, "Real-Debrid") { bytes -> c.realDebrid.addTorrentFile(bytes).map { } }
    fun sendToTorBox(t: LegalTorrent) = send(t, "TorBox") { bytes -> c.torBox.addTorrentFile("${t.id}.torrent", bytes).map { } }

    private fun send(t: LegalTorrent, service: String, upload: suspend (ByteArray) -> Result<Unit>) {
        viewModelScope.launch {
            sending.value = sending.value + t.id
            val r = c.legalTorrents.fetchTorrentFile(t).fold(onSuccess = { upload(it) }, onFailure = { Result.failure(it) })
            message.value = r.fold(
                onSuccess = { "«${t.title}» enviado a $service. Revisa la pestaña Tareas." },
                onFailure = { it.message ?: "Error al enviar a $service." }
            )
            sending.value = sending.value - t.id
            refreshTasks()
        }
    }

    fun addMagnet(magnet: String, service: String) {
        viewModelScope.launch {
            val r = if (service == "rd") c.realDebrid.addMagnet(magnet).map { } else c.torBox.addMagnet(magnet).map { }
            message.value = r.fold(onSuccess = { "Magnet añadido correctamente." }, onFailure = { it.message })
            refreshTasks()
        }
    }

    suspend fun refreshTasks() {
        if (!rdConnected && !tbConnected) {
            tasks.value = Load.Error("Conecta Real-Debrid o TorBox en Servicios Premium para ver tus tareas.", needsConfig = true)
            return
        }
        if (tasks.value !is Load.Success) tasks.value = Load.Loading
        val errors = mutableListOf<String>()
        val rd = viewModelScope.async {
            if (!rdConnected) emptyList() else c.realDebrid.torrents().onFailure { errors += it.message.orEmpty() }.getOrNull().orEmpty().map {
                TaskItem("Real-Debrid", it.id, it.filename ?: it.id, it.bytes, rdStatusLabel(it.status), (it.progress / 100.0).toFloat(), it.status == "downloaded")
            }
        }
        val tb = viewModelScope.async {
            if (!tbConnected) emptyList() else c.torBox.torrents().onFailure { errors += it.message.orEmpty() }.getOrNull().orEmpty().map {
                val ready = it.downloadFinished == true || it.downloadPresent == true
                TaskItem("TorBox", it.id.toString(), it.name ?: it.id.toString(), it.size, tbStateLabel(it.downloadState), it.progress.toFloat().coerceIn(0f, 1f), ready)
            }
        }
        val all = rd.await() + tb.await()
        taskErrors.value = errors
        tasks.value = if (all.isEmpty() && errors.isNotEmpty()) Load.Error(errors.joinToString("\n")) else Load.Success(all)
    }
}

@Composable
fun TorrentsScreen(vm: TorrentsViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showMagnet by remember { mutableStateOf(false) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.message.value = null } }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showMagnet = true },
                icon = { Icon(Icons.Outlined.Link, contentDescription = null) },
                text = { Text("Magnet propio") }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.torrents_tab_sources)) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.torrents_tab_tasks)) })
            }
            if (tab == 0) SourcesTab(vm) else TasksTab(vm)
        }
    }

    if (showMagnet) MagnetDialog(
        rdConnected = vm.rdConnected,
        tbConnected = vm.tbConnected,
        onDismiss = { showMagnet = false },
        onConfirm = { magnet, service -> vm.addMagnet(magnet, service); showMagnet = false }
    )
}

@Composable
private fun SourcesTab(vm: TorrentsViewModel) {
    val context = LocalContext.current
    val query by vm.query.collectAsStateWithLifecycle()
    val engine by vm.engine.collectAsStateWithLifecycle()
    val category by vm.category.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val sending by vm.sending.collectAsStateWithLifecycle()

    Column {
        OutlinedTextField(
            value = query,
            onValueChange = { vm.query.value = it },
            singleLine = true,
            label = { Text(stringResource(R.string.torrents_search_hint)) },
            trailingIcon = { IconButton(onClick = { vm.search() }) { Icon(Icons.Outlined.Search, contentDescription = null) } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.search() }),
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        )
        Text(
            "Motor de búsqueda",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(TorrentEngine.entries) { e ->
                FilterChip(selected = e == engine, onClick = { vm.setEngine(e) }, label = { Text(e.label) })
            }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(vm.categories(engine)) { (key, label) ->
                FilterChip(selected = key == category, onClick = { vm.setCategory(key) }, label = { Text(label) })
            }
        }
        Text(
            stringResource(R.string.torrents_legal),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(12.dp)
        )
        when (val r = results) {
            is Load.Loading, Load.Idle -> LoadingBox()
            is Load.Error -> ErrorBox(r.message, onRetry = { vm.search() })
            is Load.Success -> if (r.data.isEmpty()) EmptyBox("Sin resultados.") else LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                items(r.data, key = { it.id }) { t ->
                    Card(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).focusHighlight(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(Format.bytes(t.sizeBytes), t.year, t.downloads.takeIf { it >= 0 }?.let { "$it descargas" }, t.source).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(t.availability, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            t.license?.let {
                                Text((if (t.source == "Internet Archive") "Licencia: " else "Tipo: ") + it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (t.id in sending) {
                                    CircularProgressIndicator(Modifier.size(24.dp))
                                } else {
                                    TextButton(onClick = { vm.sendToRealDebrid(t) }, enabled = vm.rdConnected) { Text("Real-Debrid") }
                                    TextButton(onClick = { vm.sendToTorBox(t) }, enabled = vm.tbConnected) { Text("TorBox") }
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(t.pageUrl)))
                                }) { Icon(Icons.Outlined.OpenInBrowser, contentDescription = "Ver página original") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TasksTab(vm: TorrentsViewModel) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val errors by vm.taskErrors.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        while (isActive) {
            vm.refreshTasks()
            delay(10_000)
        }
    }
    when (val t = tasks) {
        is Load.Loading, Load.Idle -> LoadingBox()
        is Load.Error -> ErrorBox(t.message)
        is Load.Success -> LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            if (errors.isNotEmpty()) item { ErrorBox(errors.joinToString("\n")) }
            if (t.data.isEmpty()) item { EmptyBox("No hay tareas activas en tus servicios.") }
            items(t.data, key = { "${it.service}-${it.id}" }) { task ->
                ListItem(
                    overlineContent = { Text(task.service) },
                    headlineContent = { Text(task.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Column {
                            Text("${task.status} · ${Format.bytes(task.size)} · ${(task.progress * 100).toInt()}%")
                            LinearProgressIndicator(progress = { task.progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                        }
                    },
                    trailingContent = {
                        if (task.ready) Icon(Icons.Outlined.CheckCircle, contentDescription = "Listo", tint = MaterialTheme.colorScheme.primary)
                    }
                )
            }
        }
    }
}

@Composable
private fun MagnetDialog(
    rdConnected: Boolean,
    tbConnected: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var magnet by remember { mutableStateOf("") }
    var service by remember { mutableStateOf(if (rdConnected) "rd" else "tb") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Añadir magnet propio") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Usa solo enlaces de contenido propio, de dominio público o con licencia que te permita descargarlo.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(magnet, { magnet = it }, label = { Text("magnet:?xt=…") }, maxLines = 4)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = service == "rd", onClick = { service = "rd" }, enabled = rdConnected, label = { Text("Real-Debrid") })
                    FilterChip(selected = service == "tb", onClick = { service = "tb" }, enabled = tbConnected, label = { Text("TorBox") })
                }
                if (!rdConnected && !tbConnected) {
                    Text("Primero conecta un servicio en Servicios Premium.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(magnet, service) },
                enabled = magnet.startsWith("magnet:?", ignoreCase = true) && (rdConnected || tbConnected)
            ) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}
