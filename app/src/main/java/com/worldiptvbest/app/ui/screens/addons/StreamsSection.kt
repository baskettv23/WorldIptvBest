package com.worldiptvbest.app.ui.screens.addons

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.worldiptvbest.app.core.util.Load
import com.worldiptvbest.app.data.addons.AddonStreamResult
import com.worldiptvbest.app.data.addons.StreamAction
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.player.PlayerLauncher
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.SectionTitle
import com.worldiptvbest.app.ui.components.focusHighlight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class StreamsViewModel(private val c: AppContainer) : ViewModel() {
    val streams = MutableStateFlow<Load<List<AddonStreamResult>>>(Load.Idle)
    val warnings = MutableStateFlow<List<String>>(emptyList())
    val action = MutableStateFlow<StreamAction?>(null)
    val resolving = MutableStateFlow(false)
    private var key: String? = null

    fun load(type: String, id: String, force: Boolean = false) {
        if (!force && key == "$type/$id") return
        key = "$type/$id"
        viewModelScope.launch {
            streams.value = Load.Loading
            val (list, errors) = c.addons.streams(type, id)
            warnings.value = errors
            streams.value = Load.Success(list)
        }
    }

    fun choose(r: AddonStreamResult, title: String, type: String) {
        viewModelScope.launch {
            resolving.value = true
            action.value = c.addonPlayback.resolve(r.stream, title, type)
            resolving.value = false
        }
    }
}

/**
 * Lista de fuentes que ofrecen los add-ons para un contenido.
 * [type]: movie | series. [id]: tt123 o tt123:1:2 para episodios.
 */
@Composable
fun StreamsSection(type: String, id: String, title: String) {
    val context = LocalContext.current
    val vm: StreamsViewModel = viewModel(key = "streams-$type-$id", factory = AppViewModelProvider.Factory)
    LaunchedEffect(type, id) { vm.load(type, id) }
    val state by vm.streams.collectAsStateWithLifecycle()
    val warnings by vm.warnings.collectAsStateWithLifecycle()
    val action by vm.action.collectAsStateWithLifecycle()
    val resolving by vm.resolving.collectAsStateWithLifecycle()

    LaunchedEffect(action) {
        when (val a = action) {
            is StreamAction.Play -> PlayerLauncher.play(context, a.playable)
            is StreamAction.OpenExternal -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(a.url))) }
            else -> Unit
        }
        if (action !is StreamAction.Message) vm.action.value = null
    }

    Column {
        SectionTitle("Fuentes de add-ons") {
            TextButton(onClick = { vm.load(type, id, force = true) }) { Text("Recargar") }
        }
        if (resolving) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        (action as? StreamAction.Message)?.let { m ->
            Text(m.text, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
        when (val s = state) {
            is Load.Loading, Load.Idle -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
            is Load.Error -> Text(s.message, modifier = Modifier.padding(16.dp))
            is Load.Success -> {
                if (s.data.isEmpty()) {
                    Text(
                        warnings.firstOrNull() ?: "Tus add-ons no encontraron fuentes para este contenido.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                s.data.take(80).forEach { r ->
                    ListItem(
                        modifier = Modifier.focusHighlight().clickable(enabled = !resolving) { vm.choose(r, title, type) },
                        overlineContent = { Text("${r.addonName} · ${r.stream.kind}") },
                        headlineContent = { Text(r.stream.label, maxLines = 4, overflow = TextOverflow.Ellipsis) },
                        leadingContent = {
                            Icon(
                                when {
                                    r.stream.url != null -> Icons.Outlined.PlayCircle
                                    r.stream.infoHash != null -> Icons.Outlined.Bolt
                                    else -> Icons.Outlined.Link
                                },
                                contentDescription = null
                            )
                        }
                    )
                }
                if (s.data.isNotEmpty() && warnings.isNotEmpty()) {
                    Text(
                        warnings.joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}

/** Diálogo con las fuentes de un episodio. */
@Composable
fun StreamsDialog(type: String, id: String, title: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) { StreamsSection(type, id, title) }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}

