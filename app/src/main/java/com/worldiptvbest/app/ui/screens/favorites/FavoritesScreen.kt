@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.favorites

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
import com.worldiptvbest.app.data.db.ContentType
import com.worldiptvbest.app.data.db.FavoriteEntity
import com.worldiptvbest.app.data.iptv.toPlayable
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.player.PlayerLauncher
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FavoritesViewModel(private val c: AppContainer) : ViewModel() {
    val favorites: StateFlow<List<FavoriteEntity>?> = c.library.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun remove(url: String) {
        viewModelScope.launch { c.library.removeFavorite(url) }
    }
}

@Composable
fun FavoritesScreen(vm: FavoritesViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val context = LocalContext.current
    val favs by vm.favorites.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf<String?>(null) }
    val list = favs
    if (list == null) { LoadingBox(); return }
    if (list.isEmpty()) { EmptyBox(stringResource(R.string.fav_empty)); return }

    val types = listOf(null to R.string.all_groups, ContentType.LIVE to R.string.nav_live, ContentType.MOVIE to R.string.nav_movies, ContentType.SERIES to R.string.nav_series)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            types.forEach { (t, label) ->
                FilterChip(selected = filter == t, onClick = { filter = t }, label = { Text(stringResource(label)) })
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            items(list.filter { filter == null || it.type == filter }, key = { it.url }) { f ->
                ChannelRow(
                    name = f.name,
                    logo = f.logo,
                    subtitle = f.groupTitle,
                    nowPlaying = null,
                    isFavorite = true,
                    onClick = { PlayerLauncher.play(context, f.toPlayable()) },
                    onToggleFavorite = { vm.remove(f.url) }
                )
            }
        }
    }
}
