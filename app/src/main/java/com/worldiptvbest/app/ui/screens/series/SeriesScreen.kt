@file:OptIn(ExperimentalMaterial3Api::class, kotlinx.coroutines.FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.worldiptvbest.app.ui.screens.series

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.worldiptvbest.app.R
import com.worldiptvbest.app.data.db.ContentType
import com.worldiptvbest.app.data.db.SeriesSummary
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.*
import kotlinx.coroutines.flow.*

class SeriesViewModel(c: AppContainer) : ViewModel() {
    val query = MutableStateFlow("")
    val group = MutableStateFlow<String?>(null)
    val groups = c.database.channels().observeGroups(ContentType.SERIES)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val series: StateFlow<List<SeriesSummary>?> = combine(query.debounce(250), group) { q, g -> q.trim() to g }
        .flatMapLatest { (q, g) -> c.database.channels().observeSeries(g, q, 2000) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
fun SeriesScreen(
    onOpenSeries: (name: String) -> Unit,
    onGoToPlaylists: () -> Unit,
    vm: SeriesViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val query by vm.query.collectAsStateWithLifecycle()
    val group by vm.group.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val series by vm.series.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        SearchField(query, { vm.query.value = it }, stringResource(R.string.search_hint))
        GroupChips(groups, group) { vm.group.value = it }
        val list = series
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
                items(list, key = { it.seriesName }) { s ->
                    PosterCard(
                        title = s.seriesName,
                        imageUrl = s.logo,
                        subtitle = "${s.episodes} episodios",
                        width = 112.dp,
                        onClick = { onOpenSeries(s.seriesName) }
                    )
                }
            }
        }
    }
}
