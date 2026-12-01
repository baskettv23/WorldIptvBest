@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.playlists

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.worldiptvbest.app.R
import com.worldiptvbest.app.core.util.Format
import com.worldiptvbest.app.data.db.PlaylistEntity
import com.worldiptvbest.app.data.db.SourceType
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.*
import com.worldiptvbest.app.ui.theme.WibColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PlaylistsViewModel(private val c: AppContainer) : ViewModel() {
    val playlists: StateFlow<List<PlaylistEntity>?> = c.playlists.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _busy = MutableStateFlow<Set<Long>>(emptySet())
    val busy = _busy.asStateFlow()
    val adding = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)

    fun addUrl(name: String, url: String, epg: String, ua: String, onDone: () -> Unit) {
        viewModelScope.launch {
            adding.value = true
            c.playlists.addFromUrl(name, url, epg, ua)
                .onSuccess { message.value = "Lista añadida: $it elementos."; onDone() }
                .onFailure { message.value = it.message; if (it !is IllegalArgumentException) onDone() }
            adding.value = false
        }
    }

    fun addFile(name: String, uri: Uri) {
        viewModelScope.launch {
            adding.value = true
            c.playlists.addFromFile(name, uri)
                .onSuccess { message.value = "Lista importada: $it elementos." }
                .onFailure { message.value = it.message }
            adding.value = false
        }
    }

    fun refresh(id: Long) {
        viewModelScope.launch {
            _busy.value = _busy.value + id
            c.playlists.refresh(id)
                .onSuccess { message.value = "Lista actualizada: $it elementos." }
                .onFailure { message.value = it.message }
            _busy.value = _busy.value - id
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            val ids = playlists.value.orEmpty().filter { it.enabled }.map { it.id }.toSet()
            _busy.value = ids
            val results = c.playlists.refreshAll()
            val failed = results.count { it.second.isFailure }
            message.value = if (failed == 0) "Todas las listas están actualizadas." else "$failed lista(s) con errores."
            _busy.value = emptySet()
        }
    }

    fun update(p: PlaylistEntity, name: String, url: String, epg: String, ua: String, enabled: Boolean, onDone: () -> Unit) {
        viewModelScope.launch {
            c.playlists.update(p.id, name, url.takeIf { p.sourceType == SourceType.URL }, epg, ua, enabled)
                .onSuccess {
                    onDone()
                    if (p.sourceType == SourceType.URL && url.trim() != p.source) refresh(p.id)
                    else message.value = "Cambios guardados."
                }
                .onFailure { message.value = it.message }
        }
    }

    fun setEnabled(p: PlaylistEntity, enabled: Boolean) = viewModelScope.launch { c.playlists.setEnabled(p.id, enabled) }

    fun delete(p: PlaylistEntity) = viewModelScope.launch {
        c.playlists.delete(p.id); message.value = "Lista eliminada."
    }
}

@Composable
fun PlaylistsScreen(vm: PlaylistsViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val adding by vm.adding.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PlaylistEntity?>(null) }
    var deleting by remember { mutableStateOf<PlaylistEntity?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.addFile("", uri)
    }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.message.value = null }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = { showAdd = true }, enabled = !adding) {
                    Icon(Icons.Outlined.Link, contentDescription = null); Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.playlist_add_url))
                }
                OutlinedButton(
                    onClick = { picker.launch(arrayOf("audio/x-mpegurl", "application/x-mpegurl", "application/vnd.apple.mpegurl", "text/plain", "application/octet-stream", "*/*")) },
                    enabled = !adding
                ) {
                    Icon(Icons.Outlined.FileOpen, contentDescription = null); Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.playlist_import_file))
                }
            }
            if (adding) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 12.dp))
            val list = playlists
            when {
                list == null -> LoadingBox()
                list.isEmpty() -> EmptyBox(stringResource(R.string.empty_no_playlists))
                else -> {
                    TextButton(onClick = { vm.refreshAll() }, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Icon(Icons.Outlined.Sync, contentDescription = null); Spacer(Modifier.width(6.dp))
                        Text("Actualizar todas")
                    }
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        items(list, key = { it.id }) { p ->
                            PlaylistCard(
                                p = p,
                                busy = p.id in busy,
                                onRefresh = { vm.refresh(p.id) },
                                onEdit = { editing = p },
                                onDelete = { deleting = p },
                                onToggle = { vm.setEnabled(p, it) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        PlaylistDialog(
            title = stringResource(R.string.playlist_add_url),
            initial = null,
            busy = adding,
            onDismiss = { showAdd = false },
            onConfirm = { name, url, epg, ua, _ -> vm.addUrl(name, url, epg, ua) { showAdd = false } }
        )
    }
    editing?.let { p ->
        PlaylistDialog(
            title = stringResource(R.string.action_edit),
            initial = p,
            busy = false,
            onDismiss = { editing = null },
            onConfirm = { name, url, epg, ua, enabled -> vm.update(p, name, url, epg, ua, enabled) { editing = null } }
        )
    }
    deleting?.let { p ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.action_delete)) },
            text = { Text(stringResource(R.string.playlist_delete_confirm, p.name)) },
            confirmButton = { TextButton(onClick = { vm.delete(p); deleting = null }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

@Composable
private fun PlaylistCard(
    p: PlaylistEntity,
    busy: Boolean,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).focusHighlight(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (p.sourceType == SourceType.URL) Icons.Outlined.Public else Icons.Outlined.Description,
                    contentDescription = null, tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (p.sourceType == SourceType.URL) p.source.replace(Regex("""(?<=[?&](password|pass|pwd|token)=)[^&]+""", RegexOption.IGNORE_CASE), "•••") else "Archivo local",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(checked = p.enabled, onCheckedChange = onToggle)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill(stringResource(R.string.playlist_items, p.itemCount), MaterialTheme.colorScheme.primary)
                if (p.epgUrl != null) StatusPill("EPG", MaterialTheme.colorScheme.secondary)
                Text(
                    if (p.lastUpdated > 0) Format.dateTime(p.lastUpdated) else stringResource(R.string.playlist_never),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            p.lastError?.let {
                Text(it, color = WibColors.Live, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (busy) CircularProgressIndicator(Modifier.size(28.dp).padding(4.dp))
                else IconButton(onClick = onRefresh) { Icon(Icons.Outlined.Sync, contentDescription = stringResource(R.string.action_refresh)) }
                IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.action_edit)) }
                IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.action_delete)) }
            }
        }
    }
}

@Composable
private fun PlaylistDialog(
    title: String,
    initial: PlaylistEntity?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, url: String, epg: String, ua: String, enabled: Boolean) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var url by remember { mutableStateOf(if (initial?.sourceType == SourceType.FILE) "" else initial?.source.orEmpty()) }
    var epg by remember { mutableStateOf(initial?.epgUrl.orEmpty()) }
    var ua by remember { mutableStateOf(initial?.userAgent.orEmpty()) }
    var enabled by remember { mutableStateOf(initial?.enabled ?: true) }
    val isFile = initial?.sourceType == SourceType.FILE

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.playlist_name)) }, singleLine = true)
                if (!isFile) {
                    OutlinedTextField(
                        url, { url = it }, label = { Text(stringResource(R.string.playlist_url)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                    )
                }
                OutlinedTextField(
                    epg, { epg = it }, label = { Text(stringResource(R.string.playlist_epg)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
                OutlinedTextField(ua, { ua = it }, label = { Text(stringResource(R.string.playlist_user_agent)) }, singleLine = true)
                if (initial != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.playlist_enabled), modifier = Modifier.weight(1f))
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, url, epg, ua, enabled) }, enabled = !busy && (isFile || url.isNotBlank())) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}
