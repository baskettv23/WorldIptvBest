@file:OptIn(ExperimentalMaterial3Api::class, kotlinx.coroutines.FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.worldiptvbest.app.ui.screens.live

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.worldiptvbest.app.R
import com.worldiptvbest.app.core.util.Format
import com.worldiptvbest.app.data.db.ChannelEntity
import com.worldiptvbest.app.data.db.ContentType
import com.worldiptvbest.app.data.db.EpgProgramEntity
import com.worldiptvbest.app.data.iptv.toPlayable
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.player.PlayerLauncher
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** ViewModel reutilizable para listas de canales/películas por tipo. */
open class ChannelListViewModel(protected val c: AppContainer, type: String) : ViewModel() {
    val query = MutableStateFlow("")
    val group = MutableStateFlow<String?>(null)

    val groups = c.database.channels().observeGroups(type)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val items: StateFlow<List<ChannelEntity>?> = combine(query.debounce(250), group) { q, g -> q.trim() to g }
        .flatMapLatest { (q, g) -> c.database.channels().observe(type, g, q, 3000) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val favoriteUrls = c.library.favoriteUrls.map { it.toHashSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun toggleFavorite(ch: ChannelEntity) {
        viewModelScope.launch { c.library.toggleFavorite(ch.toPlayable()) }
    }
}

class LiveViewModel(c: AppContainer) : ChannelListViewModel(c, ContentType.LIVE) {
    /** Programa actual por tvg-id para los canales visibles. */
    val nowPlaying: StateFlow<Map<String, EpgProgramEntity>> = combine(items, c.epg.programCount) { list, _ -> list }
        .mapLatest { list -> c.epg.currentFor(list.orEmpty().mapNotNull { it.tvgId }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
}

@Composable
fun LiveScreen(onGoToPlaylists: () -> Unit, vm: LiveViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val context = LocalContext.current
    val query by vm.query.collectAsStateWithLifecycle()
    val group by vm.group.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val favs by vm.favoriteUrls.collectAsStateWithLifecycle()
    val now by vm.nowPlaying.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        SearchField(query, { vm.query.value = it }, stringResource(R.string.search_hint))
        GroupChips(groups, group) { vm.group.value = it }
        Spacer(Modifier.height(6.dp))
        val list = items
        when {
            list == null -> LoadingBox()
            list.isEmpty() && groups.isEmpty() -> EmptyBox(
                stringResource(R.string.empty_no_playlists),
                actionLabel = stringResource(R.string.go_to_playlists),
                onAction = onGoToPlaylists
            )
            list.isEmpty() -> EmptyBox("Sin resultados.")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                items(list, key = { it.id }) { ch ->
                    val program = ch.tvgId?.let { now[it] }
                    ChannelRow(
                        name = ch.name,
                        logo = ch.logo,
                        subtitle = ch.groupTitle,
                        nowPlaying = program?.let { "${Format.time(it.start)} · ${it.title}" },
                        isFavorite = ch.url in favs,
                        onClick = { PlayerLauncher.play(context, ch.toPlayable()) },
                        onToggleFavorite = { vm.toggleFavorite(ch) }
                    )
                }
            }
        }
    }
}
