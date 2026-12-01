@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.profiles

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.worldiptvbest.app.data.db.ProfileEntity
import com.worldiptvbest.app.data.profiles.ProfileStyle
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.AnimatedEmoji
import com.worldiptvbest.app.ui.theme.WibColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfilesViewModel(private val c: AppContainer) : ViewModel() {
    val profiles: StateFlow<List<ProfileEntity>?> = c.profiles.profiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val activeId = c.profiles.activeId
    val message = MutableStateFlow<String?>(null)

    fun select(id: Long, then: () -> Unit) {
        viewModelScope.launch { c.profiles.select(id); then() }
    }

    fun save(existing: ProfileEntity?, name: String, emoji: String, color: Long) {
        viewModelScope.launch {
            if (existing == null) c.profiles.create(name, emoji, color)
            else c.profiles.update(existing.copy(name = name, emoji = emoji, color = color))
        }
    }

    fun delete(p: ProfileEntity) {
        viewModelScope.launch {
            if (!c.profiles.delete(p.id)) message.value = "Debe quedar al menos un perfil."
        }
    }
}

/** Avatar circular con emoji sobre un degradado del color del perfil. */
@Composable
fun ProfileAvatar(emoji: String, color: Long, size: Dp, modifier: Modifier = Modifier, selected: Boolean = false) {
    val base = Color(color)
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(base, base.copy(alpha = 0.55f), WibColors.Black)))
            .then(if (selected) Modifier.border(3.dp, WibColors.brandGradient, CircleShape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        AnimatedEmoji(emoji, size * 0.62f)
    }
}

/**
 * Pantalla «¿Quién está viendo?». Con [manage] activo se pueden crear, editar y borrar perfiles.
 */
@Composable
fun ProfilesScreen(
    onPicked: () -> Unit,
    startInManage: Boolean = false,
    vm: ProfilesViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val activeId by vm.activeId.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    var manage by remember { mutableStateOf(startInManage) }
    var editing by remember { mutableStateOf<ProfileEntity?>(null) }
    var creating by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            if (manage) "Administrar perfiles" else "¿Quién está viendo?",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
        Spacer(Modifier.height(24.dp))
        val list = profiles.orEmpty()
        LazyVerticalGrid(
            columns = GridCells.Adaptive(120.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.weight(1f).widthIn(max = 720.dp)
        ) {
            items(list, key = { it.id }) { p ->
                ProfileTile(p, selected = p.id == activeId, manage = manage) {
                    if (manage) editing = p else vm.select(p.id, onPicked)
                }
            }
            if (list.size < 8) {
                item {
                    Column(
                        Modifier.clip(RoundedCornerShape(16.dp)).clickable { creating = true }.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(96.dp).clip(CircleShape).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(40.dp)) }
                        Text("Añadir perfil", modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
        if (manage) {
            Button(onClick = { manage = false; if (startInManage) onPicked() }) { Text("Listo") }
        } else {
            OutlinedButton(onClick = { manage = true }) {
                Icon(Icons.Filled.Edit, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Administrar perfiles")
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (creating || editing != null) {
        ProfileEditor(
            initial = editing,
            canDelete = editing != null && profiles.orEmpty().size > 1,
            onDismiss = { creating = false; editing = null },
            onSave = { name, emoji, color -> vm.save(editing, name, emoji, color); creating = false; editing = null },
            onDelete = { editing?.let { vm.delete(it) }; editing = null }
        )
    }
}

@Composable
private fun ProfileTile(p: ProfileEntity, selected: Boolean, manage: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, label = "scale")
    Column(
        Modifier
            .scale(scale)
            .clip(RoundedCornerShape(16.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            ProfileAvatar(p.emoji, p.color, 96.dp, selected = selected || focused)
            if (manage) {
                Box(
                    Modifier.size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.Edit, contentDescription = "Editar", modifier = Modifier.size(18.dp)) }
            }
        }
        Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun ProfileEditor(
    initial: ProfileEntity?,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, Long) -> Unit,
    onDelete: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var emoji by remember { mutableStateOf(initial?.emoji ?: ProfileStyle.emojis.random()) }
    var color by remember { mutableStateOf(initial?.color ?: ProfileStyle.colors.random()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var category by remember {
        mutableIntStateOf(ProfileStyle.categories.indexOfFirst { it.second.contains(emoji) }.coerceAtLeast(0))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nuevo perfil" else "Editar perfil") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ProfileAvatar(emoji, color, 84.dp)
                OutlinedTextField(name, { if (it.length <= 20) name = it }, label = { Text("Nombre") }, singleLine = true)
                Text("Elige tu emoji", style = MaterialTheme.typography.labelLarge, modifier = Modifier.fillMaxWidth())
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    items(ProfileStyle.categories.size) { i ->
                        FilterChip(
                            selected = i == category,
                            onClick = { category = i },
                            label = { Text(ProfileStyle.categories[i].first) }
                        )
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(48.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(ProfileStyle.categories[category].second, key = { it }) { e ->
                        Box(
                            Modifier.size(48.dp).clip(CircleShape)
                                .background(if (e == emoji) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .clickable { emoji = e },
                            contentAlignment = Alignment.Center
                        ) { AnimatedEmoji(e, 34.dp) }
                    }
                }
                Text(
                    "Emojis animados: Noto Animated Emoji de Google (CC BY 4.0).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Color", style = MaterialTheme.typography.labelLarge, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    ProfileStyle.colors.take(5).forEach { col -> ColorDot(col, col == color) { color = col } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    ProfileStyle.colors.drop(5).forEach { col -> ColorDot(col, col == color) { color = col } }
                }
                if (canDelete) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Eliminar perfil", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, emoji, color) }, enabled = name.isNotBlank()) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("¿Eliminar «${initial?.name}»?") },
            text = { Text("Se borrarán sus favoritos e historial. Las listas IPTV no se tocan.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun ColorDot(color: Long, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(Color(color))
            .then(if (selected) Modifier.border(3.dp, Color.White, CircleShape) else Modifier)
            .clickable(onClick = onClick)
    )
}
