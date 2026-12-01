@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.movies

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.worldiptvbest.app.R
import com.worldiptvbest.app.data.db.ContentType
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.*
import com.worldiptvbest.app.ui.screens.live.ChannelListViewModel

class MoviesViewModel(c: AppContainer) : ChannelListViewModel(c, ContentType.MOVIE)

@Composable
fun MoviesScreen(
    onOpenMovie: (channelId: Long) -> Unit,
    onGoToPlaylists: () -> Unit,
    vm: MoviesViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val query by vm.query.collectAsStateWithLifecycle()
    val group by vm.group.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        SearchField(query, { vm.query.value = it }, stringResource(R.string.search_hint))
        GroupChips(groups, group) { vm.group.value = it }
        val list = items
        when {
            list == null -> LoadingBox()
            list.isEmpty() && groups.isEmpty() -> EmptyBox(
                stringResource(R.string.empty_no_playlists),
                actionLabel = stringResource(R.string.go_to_playlists),
                onAction = onGoToPlaylists
            )
            list.isEmpty() -> EmptyBox("Sin resultados.")
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(112.dp),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(list, key = { it.id }) { m ->
                    PosterCard(
                        title = m.name,
                        imageUrl = m.logo,
                        subtitle = m.year?.toString() ?: m.groupTitle,
                        width = 112.dp,
                        onClick = { onOpenMovie(m.id) }
                    )
                }
            }
        }
    }
}
