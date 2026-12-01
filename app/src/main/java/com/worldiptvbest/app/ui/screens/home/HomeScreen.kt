@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.worldiptvbest.app.data.db.ContentType
import com.worldiptvbest.app.data.iptv.toPlayable
import com.worldiptvbest.app.data.tmdb.TmdbImages
import com.worldiptvbest.app.data.tmdb.TmdbItem
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.player.PlayerLauncher
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.*
import com.worldiptvbest.app.ui.theme.WibColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(private val c: AppContainer) : ViewModel() {
    val trending = MutableStateFlow<Load<List<TmdbItem>>>(Load.Idle)
    val popularMovies = MutableStateFlow<Load<List<TmdbItem>>>(Load.Idle)
    val popularTv = MutableStateFlow<Load<List<TmdbItem>>>(Load.Idle)
    val topRated = MutableStateFlow<Load<List<TmdbItem>>>(Load.Idle)
    val tmdbConfigured = MutableStateFlow(c.tmdb.isConfigured)

    val continueWatching = c.library.continueWatching.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val playlistCount = c.database.playlists().observeCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), -1)
    val stats: StateFlow<Triple<Int, Int, Int>> = combine(
        c.database.channels().observeCount(ContentType.LIVE),
        c.database.channels().observeCount(ContentType.MOVIE),
        c.database.channels().observeCount(ContentType.SERIES)
    ) { a, b, d -> Triple(a, b, d) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Triple(0, 0, 0))

    init { refresh() }

    fun refresh() {
        tmdbConfigured.value = c.tmdb.isConfigured
        if (!c.tmdb.isConfigured) return
        viewModelScope.launch { trending.value = Load.Loading; trending.value = c.tmdb.trending().toLoad() }
        viewModelScope.launch { popularMovies.value = Load.Loading; popularMovies.value = c.tmdb.popular("movie").toLoad() }
        viewModelScope.launch { popularTv.value = Load.Loading; popularTv.value = c.tmdb.popular("tv").toLoad() }
        viewModelScope.launch { topRated.value = Load.Loading; topRated.value = c.tmdb.topRated("movie").toLoad() }
    }
}

@Composable
fun HomeScreen(
    onOpenTmdb: (type: String, id: Int) -> Unit,
    onGoToPlaylists: () -> Unit,
    onGoToSettingsTmdb: () -> Unit,
    vm: HomeViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val context = LocalContext.current
    val trending by vm.trending.collectAsStateWithLifecycle()
    val popularMovies by vm.popularMovies.collectAsStateWithLifecycle()
    val popularTv by vm.popularTv.collectAsStateWithLifecycle()
    val topRated by vm.topRated.collectAsStateWithLifecycle()
    val configured by vm.tmdbConfigured.collectAsStateWithLifecycle()
    val cont by vm.continueWatching.collectAsStateWithLifecycle()
    val playlistCount by vm.playlistCount.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { if (configured != vm.tmdbConfigured.value || trending is Load.Idle) vm.refresh() }

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        // Cabecera destacada
        item {
            val hero = (trending as? Load.Success)?.data?.firstOrNull { it.backdropPath != null }
            HeroHeader(hero, onClick = { hero?.let { onOpenTmdb(it.resolvedType("movie"), it.id) } })
        }
        item {
            Text(
                stringResource(R.string.home_stats, stats.first, stats.second, stats.third),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        if (playlistCount == 0) {
            item {
                EmptyBox(
                    stringResource(R.string.empty_no_playlists),
                    actionLabel = stringResource(R.string.go_to_playlists),
                    onAction = onGoToPlaylists
                )
            }
        }
        if (cont.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.home_continue)) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(cont, key = { it.url }) { h ->
                        Column(Modifier.width(200.dp)) {
                            PosterCard(
                                title = h.title,
                                imageUrl = h.logo,
                                width = 120.dp,
                                subtitle = if (h.durationMs > 0) "${(h.positionMs * 100 / h.durationMs)}%" else null,
                                onClick = { PlayerLauncher.play(context, h.toPlayable()) }
                            )
                        }
                    }
                }
            }
        }
        if (!configured) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(16.dp).clickable(onClick = onGoToSettingsTmdb),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Text(stringResource(R.string.home_tmdb_missing), modifier = Modifier.padding(16.dp))
                }
            }
        } else {
            tmdbRow(R.string.home_trending, trending, vm::refresh, onOpenTmdb, "movie")
            tmdbRow(R.string.home_popular_movies, popularMovies, vm::refresh, onOpenTmdb, "movie")
            tmdbRow(R.string.home_popular_tv, popularTv, vm::refresh, onOpenTmdb, "tv")
            tmdbRow(R.string.home_top_rated, topRated, vm::refresh, onOpenTmdb, "movie")
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.tmdbRow(
    title: Int,
    state: Load<List<TmdbItem>>,
    onRetry: () -> Unit,
    onOpen: (String, Int) -> Unit,
    defaultType: String
) {
    item { SectionTitle(stringResource(title)) }
    item {
        when (state) {
            is Load.Loading, Load.Idle -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is Load.Error -> ErrorBox(state.message, onRetry = onRetry)
            is Load.Success -> LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.data, key = { "${it.resolvedType(defaultType)}-${it.id}" }) { item ->
                    PosterCard(
                        title = item.displayTitle,
                        imageUrl = TmdbImages.poster(item.posterPath),
                        subtitle = listOfNotNull(item.year, item.voteAverage?.let { "★ %.1f".format(it) }).joinToString(" · "),
                        onClick = { onOpen(item.resolvedType(defaultType), item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroHeader(hero: TmdbItem?, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(240.dp)
            .clickable(enabled = hero != null, onClick = onClick)
    ) {
        if (hero != null) {
            AsyncImage(
                model = TmdbImages.backdrop(hero.backdropPath, "w1280"),
                contentDescription = hero.displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(Modifier.fillMaxSize().background(WibColors.brandGradient))
        }
        Box(Modifier.fillMaxSize().background(WibColors.heroScrim))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            if (hero == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LogoMark(56.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, color = WibColors.White)
                }
            } else {
                Text(
                    hero.displayTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = WibColors.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                hero.overview?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = WibColors.White.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Box(
                    Modifier.padding(top = 10.dp).clip(RoundedCornerShape(50)).background(WibColors.brandGradient)
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) { Text(stringResource(R.string.home_trending), color = WibColors.White, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}
