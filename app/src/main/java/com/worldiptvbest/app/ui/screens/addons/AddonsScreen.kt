@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.addons

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.worldiptvbest.app.core.net.ErrorMapper
import com.worldiptvbest.app.core.util.Load
import com.worldiptvbest.app.core.util.toLoad
import com.worldiptvbest.app.data.addons.AddonCatalog
import com.worldiptvbest.app.data.addons.AddonMeta
import com.worldiptvbest.app.data.addons.InstalledAddon
import com.worldiptvbest.app.data.db.AddonEntity
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AddonsViewModel(private val c: AppContainer) : ViewModel() {
    val addons: StateFlow<List<InstalledAddon>?> = c.addons.addons
        .map { list -> list.mapNotNull { c.addons.parse(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val installing = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)

    fun install(url: String, onDone: () -> Unit) {
        viewModelScope.launch {
            installing.value = true
            c.addons.install(url)
                .onSuccess { message.value = "Add-on «${it.name}» instalado."; onDone() }
                .onFailure { message.value = ErrorMapper.message(it) }
            installing.value = false
        }
    }

    fun toggle(e: AddonEntity, enabled: Boolean) = viewModelScope.launch { c.addons.setEnabled(e, enabled) }
    fun remove(e: AddonEntity) = viewModelScope.launch { c.addons.remove(e); message.value = "Add-on eliminado." }
    fun refresh(e: AddonEntity) = viewModelScope.launch {
        c.addons.refresh(e).onSuccess { message.value = "Actualizado a la versión ${it.version}." }.onFailure { message.value = ErrorMapper.message(it) }
    }
}

@Composable
fun AddonsScreen(onOpenCatalogs: (String) -> Unit, vm: AddonsViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val addons by vm.addons.collectAsStateWithLifecycle()
    val installing by vm.installing.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var url by remember { mutableStateOf("") }
    var removing by remember { mutableStateOf<AddonEntity?>(null) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.message.value = null } }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        singleLine = true,
                        label = { Text("URL del add-on (manifest.json o stremio://)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (url.isNotBlank()) vm.install(url) { url = "" } }),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { vm.install(url) { url = "" } }, enabled = url.isNotBlank() && !installing) {
                            Icon(Icons.Outlined.Extension, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("Instalar")
                        }
                        if (installing) {
                            Spacer(Modifier.width(12.dp)); CircularProgressIndicator(Modifier.size(24.dp))
                        }
                    }
                    Text(
                        "Compatibles con el formato de add-ons de Stremio. La app no incluye ninguno: tú decides cuáles instalar y eres responsable de que su contenido sea legal.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            val list = addons
            when {
                list == null -> item { LoadingBox() }
                list.isEmpty() -> item { EmptyBox("Aún no tienes add-ons instalados.") }
                else -> items(list, key = { it.entity.url }) { a ->
                    AddonCard(
                        a,
                        onOpen = { onOpenCatalogs(a.entity.url) },
                        onToggle = { vm.toggle(a.entity, it) },
                        onRefresh = { vm.refresh(a.entity) },
                        onRemove = { removing = a.entity }
                    )
                }
            }
        }
    }

    removing?.let { e ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("¿Eliminar «${e.name}»?") },
            confirmButton = { TextButton(onClick = { vm.remove(e); removing = null }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun AddonCard(a: InstalledAddon, onOpen: () -> Unit, onToggle: (Boolean) -> Unit, onRefresh: () -> Unit, onRemove: () -> Unit) {
    val m = a.manifest
    val hasCatalogs = m.catalogs.orEmpty().any { !it.requiresExtra }
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).focusHighlight()
            .clickable(enabled = hasCatalogs, onClick = onOpen),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (m.logo != null) AsyncImage(m.logo, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp))
                    else Icon(Icons.Outlined.Extension, contentDescription = null)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("v${m.version ?: "?"} · ${m.resourceNames.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = a.entity.enabled, onCheckedChange = onToggle)
            }
            m.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (hasCatalogs) TextButton(onClick = onOpen) { Text("Ver catálogos") }
                IconButton(onClick = onRefresh) { Icon(Icons.Outlined.Sync, contentDescription = "Actualizar") }
                IconButton(onClick = onRemove) { Icon(Icons.Outlined.Delete, contentDescription = "Eliminar") }
            }
        }
    }
}

// ---------------------------------------------------------------- Catálogos de un add-on

class AddonCatalogsViewModel(private val c: AppContainer) : ViewModel() {
    val addon = MutableStateFlow<InstalledAddon?>(null)
    val rows = MutableStateFlow<List<Pair<AddonCatalog, Load<List<AddonMeta>>>>>(emptyList())
    private var loaded: String? = null

    fun load(url: String) {
        if (loaded == url) return
        loaded = url
        viewModelScope.launch {
            val a = c.addons.enabled().firstOrNull { it.entity.url == url }
            addon.value = a
            val catalogs = a?.manifest?.catalogs.orEmpty().filter { !it.requiresExtra }
            rows.value = catalogs.map { it to Load.Loading }
            catalogs.forEachIndexed { i, cat ->
                launch {
                    val r = c.addons.catalog(a!!, cat).toLoad()
                    rows.value = rows.value.toMutableList().also { if (i < it.size) it[i] = cat to r }
                }
            }
        }
    }
}

@Composable
fun AddonCatalogsScreen(
    url: String,
    onOpenMeta: (type: String, id: String, src: String) -> Unit,
    vm: AddonCatalogsViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    LaunchedEffect(url) { vm.load(url) }
    val addon by vm.addon.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()

    if (addon == null) {
        EmptyBox("Este add-on está desactivado o ya no está instalado.")
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        items(rows.size) { i ->
            val (cat, state) = rows[i]
            SectionTitle("${cat.name ?: cat.id} · ${if (cat.type == "series") "Series" else if (cat.type == "movie") "Películas" else cat.type}")
            when (state) {
                is Load.Loading, Load.Idle -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
                is Load.Error -> Text(state.message, modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                is Load.Success -> if (state.data.isEmpty()) {
                    Text("Catálogo vacío.", modifier = Modifier.padding(horizontal = 16.dp))
                } else LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.data, key = { it.id }) { m ->
                        PosterCard(
                            title = m.name ?: m.id,
                            imageUrl = m.poster,
                            subtitle = listOfNotNull(m.releaseInfo, m.imdbRating?.let { "★ $it" }).joinToString(" · ").ifBlank { null },
                            onClick = { onOpenMeta(m.type ?: cat.type, m.id, url) }
                        )
                    }
                }
            }
        }
    }
}
