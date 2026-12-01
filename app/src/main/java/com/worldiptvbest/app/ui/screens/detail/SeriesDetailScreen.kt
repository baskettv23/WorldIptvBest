@file:OptIn(ExperimentalMaterial3Api::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.worldiptvbest.app.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Movie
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
import com.worldiptvbest.app.core.util.Load
import com.worldiptvbest.app.core.util.toLoad
import com.worldiptvbest.app.data.db.ChannelEntity
import com.worldiptvbest.app.data.iptv.toPlayable
import com.worldiptvbest.app.data.tmdb.TmdbDetails
import com.worldiptvbest.app.data.tmdb.TmdbEpisode
import com.worldiptvbest.app.data.tmdb.TmdbImages
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.player.PlayerLauncher
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.focusHighlight
import com.worldiptvbest.app.ui.components.LoadingBox
import com.worldiptvbest.app.ui.components.SectionTitle
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class SeriesDetailViewModel(private val c: AppContainer) : ViewModel() {
    private val name = MutableStateFlow<String?>(null)
    val selectedSeason = MutableStateFlow<Int?>(null)
    val tmdb = MutableStateFlow<Load<TmdbDetails?>>(Load.Loading)
    /** Datos de TMDB para los episodios de la temporada seleccionada (nombre, imagen, sinopsis). */
    val tmdbEpisodes = MutableStateFlow<Map<Int, TmdbEpisode>>(emptyMap())

    val episodes: StateFlow<List<ChannelEntity>?> = name.filterNotNull()
        .flatMapLatest { c.database.channels().observeEpisodes(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun load(seriesName: String) {
        if (name.value == seriesName) return
        name.value = seriesName
        viewModelScope.launch {
            if (!c.tmdb.isConfigured) {
                tmdb.value = Load.Error("Configura TMDB para ver carteles, sinopsis y reparto.", needsConfig = true)
                return@launch
            }
            val year = episodes.filterNotNull().first().firstNotNullOfOrNull { it.year }
            val match = c.tmdb.match(seriesName, "tv", year) ?: c.tmdb.match(seriesName, "tv", null)
            tmdb.value = if (match == null) Load.Success(null) else {
                val r: Result<TmdbDetails?> = c.tmdb.details("tv", match.id)
                r.toLoad()
            }
            loadSeasonInfo()
        }
    }

    fun selectSeason(season: Int?) {
        selectedSeason.value = season
        viewModelScope.launch { loadSeasonInfo() }
    }

    private suspend fun loadSeasonInfo() {
        val d = (tmdb.value as? Load.Success)?.data ?: return
        val season = selectedSeason.value ?: episodes.value?.firstNotNullOfOrNull { it.season } ?: return
        c.tmdb.season(d.id, season).onSuccess { s ->
            tmdbEpisodes.value = s.episodes.orEmpty().associateBy { it.episodeNumber }
        }.onFailure { tmdbEpisodes.value = emptyMap() }
    }
}

@Composable
fun SeriesDetailScreen(seriesName: String, vm: SeriesDetailViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    LaunchedEffect(seriesName) { vm.load(seriesName) }
    val context = LocalContext.current
    val episodes by vm.episodes.collectAsStateWithLifecycle()
    val tmdb by vm.tmdb.collectAsStateWithLifecycle()
    val selected by vm.selectedSeason.collectAsStateWithLifecycle()
    val tmdbEpisodes by vm.tmdbEpisodes.collectAsStateWithLifecycle()

    val list = episodes
    if (list == null) { LoadingBox(); return }
    val details = (tmdb as? Load.Success)?.data
    val seasons = list.map { it.season }.distinct().sortedBy { it ?: Int.MAX_VALUE }
    val currentSeason = selected ?: seasons.firstOrNull()
    val visible = list.filter { it.season == currentSeason }

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item { DetailHeader(details, seriesName, list.firstOrNull()?.logo, extraMeta = "${list.size} episodios") }
        item {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                visible.firstOrNull()?.let { first ->
                    Button(onClick = { PlayerLauncher.play(context, first.toPlayable()) }) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_play))
                    }
                }
                details?.trailerKey?.let { key ->
                    OutlinedButton(onClick = { openTrailer(context, key) }) {
                        Icon(Icons.Outlined.Movie, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.detail_trailer))
                    }
                }
            }
        }
        item {
            (tmdb as? Load.Error)?.let {
                Text(it.message, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            }
            if (tmdb is Load.Loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        }
        item { OverviewBlock(details) }
        item { CastRow(details?.credits?.cast) }
        if (seasons.size > 1 || seasons.firstOrNull() != null) {
            item { SectionTitle(stringResource(R.string.detail_seasons)) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(seasons) { s ->
                        FilterChip(
                            selected = s == currentSeason,
                            onClick = { vm.selectSeason(s) },
                            label = { Text(if (s == null) "Otros" else "Temporada $s") }
                        )
                    }
                }
            }
        }
        item { SectionTitle(stringResource(R.string.detail_episodes)) }
        items(visible, key = { it.id }) { ep ->
            val info = ep.episode?.let { tmdbEpisodes[it] }
            EpisodeRow(ep, info) { PlayerLauncher.play(context, ep.toPlayable()) }
        }
    }
}

@Composable
private fun EpisodeRow(ep: ChannelEntity, info: TmdbEpisode?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(shape)
            .focusHighlight(shape)
            .clickable(onClick = onClick)
            .background(MaterialTheme.colorScheme.surface)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.width(128.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            val img = TmdbImages.still(info?.stillPath) ?: ep.logo
            if (img != null) AsyncImage(img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val number = ep.episode?.let { "E$it · " } ?: ""
            Text(number + (info?.name ?: ep.name), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            info?.overview?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
