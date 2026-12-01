@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.worldiptvbest.app.R
import com.worldiptvbest.app.core.util.Format
import com.worldiptvbest.app.data.db.ContentType
import com.worldiptvbest.app.data.db.HistoryEntity
import com.worldiptvbest.app.data.iptv.toPlayable
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.player.PlayerLauncher
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HistoryViewModel(private val c: AppContainer) : ViewModel() {
    val history: StateFlow<List<HistoryEntity>?> = c.library.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun delete(url: String) = viewModelScope.launch { c.library.deleteHistory(url) }
    fun clear() = viewModelScope.launch { c.library.clearHistory() }
}

@Composable
fun HistoryScreen(vm: HistoryViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val context = LocalContext.current
    val history by vm.history.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    val list = history
    if (list == null) { LoadingBox(); return }
    if (list.isEmpty()) { EmptyBox(stringResource(R.string.history_empty)); return }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${list.size} elementos", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { confirm = true }) {
                Icon(Icons.Outlined.DeleteSweep, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.history_clear))
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            items(list, key = { it.url }) { h ->
                ListItem(
                    modifier = Modifier.focusHighlight().clickable { PlayerLauncher.play(context, h.toPlayable()) },
                    leadingContent = {
                        androidx.compose.foundation.layout.Box(
                            Modifier.size(56.dp).clip(RoundedCornerShape(10.dp))
                        ) {
                            if (h.logo != null) AsyncImage(h.logo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    },
                    headlineContent = { Text(h.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Column {
                            Text(Format.dateTime(h.watchedAt), style = MaterialTheme.typography.bodySmall)
                            if (h.type != ContentType.LIVE && h.durationMs > 0) {
                                LinearProgressIndicator(
                                    progress = { (h.positionMs.toFloat() / h.durationMs).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                )
                            }
                        }
                    },
                    trailingContent = {
                        IconButton(onClick = { vm.delete(h.url) }) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.action_delete)) }
                    }
                )
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.history_clear)) },
            text = { Text("Se borrará todo el historial de reproducción.") },
            confirmButton = { TextButton(onClick = { vm.clear(); confirm = false }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}
