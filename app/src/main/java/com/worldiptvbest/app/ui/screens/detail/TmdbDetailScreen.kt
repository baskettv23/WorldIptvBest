@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.detail

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.worldiptvbest.app.R
import com.worldiptvbest.app.core.util.Load
import com.worldiptvbest.app.core.util.toLoad
import com.worldiptvbest.app.data.db.ChannelEntity
import com.worldiptvbest.app.data.db.ContentType
import com.worldiptvbest.app.data.iptv.ContentClassifier
import com.worldiptvbest.app.data.iptv.toPlayable
import com.worldiptvbest.app.data.tmdb.TmdbDetails
import com.worldiptvbest.app.data.tmdb.TmdbEpisode
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.player.PlayerLauncher
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.*
import com.worldiptvbest.app.ui.screens.addons.StreamsDialog
import com.worldiptvbest.app.ui.screens.addons.StreamsSection
import androidx.compose.foundation.clickable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class TmdbDetailViewModel(private val c: AppContainer) : ViewModel() {
    val details = MutableStateFlow<Load<TmdbDetails>>(Load.Loading)
    val localMatches = MutableStateFlow<List<ChannelEntity>>(emptyList())
    val season = MutableStateFlow<Int?>(null)
    val seasonEpisodes = MutableStateFlow<Load<List<TmdbEpisode>>>(Load.Idle)
    private var key: String? = null

    fun load(type: String, id: Int) {
        if (key == "$type/$id") return
        key = "$type/$id"
        viewModelScope.launch {
            details.value = Load.Loading
            val r = c.tmdb.details(type, id)
            details.value = r.toLoad()
            r.onSuccess { d ->
                findLocal(type, d)
                if (type == "tv") d.seasons?.firstOrNull { it.seasonNumber > 0 }?.let { selectSeason(d.id, it.seasonNumber) }
            }
        }
    }

    private suspend fun findLocal(type: String, d: TmdbDetails) {
        val localType = if (type == "tv") ContentType.SERIES else ContentType.MOVIE
        val titles = listOfNotNull(d.displayTitle, d.originalDisplayTitle).map { ContentClassifier.cleanTitle(it) }.filter { it.length >= 2 }.distinct()
        val found = titles.flatMap { c.database.channels().searchByType(localType, it, 40) }.distinctBy { it.id }
        localMatches.value = found
    }

    fun selectSeason(tvId: Int, number: Int) {
        season.value = number
        viewModelScope.launch {
            seasonEpisodes.value = Load.Loading
            seasonEpisodes.value = c.tmdb.season(tvId, number).map { it.episodes.orEmpty() }.toLoad()
        }
    }
}

@Composable
fun TmdbDetailScreen(
    type: String,
    id: Int,
    onOpenSeries: (String) -> Unit,
    vm: TmdbDetailViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    LaunchedEffect(type, id) { vm.load(type, id) }
    val context = LocalContext.current
    val state by vm.details.collectAsStateWithLifecycle()
    val matches by vm.localMatches.collectAsStateWithLifecycle()
    val season by vm.season.collectAsStateWithLifecycle()
    val episodes by vm.seasonEpisodes.collectAsStateWithLifecycle()
    var streamEpisode by remember { mutableStateOf<TmdbEpisode?>(null) }

    when (val s = state) {
        is Load.Loading, Load.Idle -> LoadingBox()
        is Load.Error -> ErrorBox(s.message)
        is Load.Success -> {
            val d = s.data
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item { DetailHeader(d, d.displayTitle, null) }
                item {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        d.trailerKey?.let { key ->
                            Button(onClick = { openTrailer(context, key) }) {
                                Icon(Icons.Outlined.Movie, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.detail_trailer))
                            }
                        }
                    }
                }
                item { OverviewBlock(d) }
                item { SectionTitle(stringResource(R.string.detail_in_lists)) }
                if (matches.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.detail_not_in_lists),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                } else if (type == "tv") {
                    val names = matches.mapNotNull { it.seriesName }.distinct()
                    items(names) { n ->
                        ListItem(
                            headlineContent = { Text(n) },
                            supportingContent = { Text("${matches.count { it.seriesName == n }} episodios en tus listas") },
                            modifier = Modifier.focusHighlight(),
                            trailingContent = { TextButton(onClick = { onOpenSeries(n) }) { Text(stringResource(R.string.action_open)) } }
                        )
                    }
                } else {
                    items(matches, key = { it.id }) { m ->
                        ListItem(
                            headlineContent = { Text(m.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(m.groupTitle) },
                            modifier = Modifier.focusHighlight(),
                            trailingContent = {
                                Button(onClick = { PlayerLauncher.play(context, m.toPlayable()) }) { Text(stringResource(R.string.action_play)) }
                            }
                        )
                    }
                }
                if (type != "tv" && d.imdbId != null) item { StreamsSection("movie", d.imdbId.orEmpty(), d.displayTitle) }
                item { CastRow(d.credits?.cast) }
                if (type == "tv" && !d.seasons.isNullOrEmpty()) {
                    item { SectionTitle(stringResource(R.string.detail_seasons)) }
                    item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(d.seasons.orEmpty()) { ss ->
                                FilterChip(
                                    selected = ss.seasonNumber == season,
                                    onClick = { vm.selectSeason(d.id, ss.seasonNumber) },
                                    label = { Text(ss.name ?: "Temporada ${ss.seasonNumber}") }
                                )
                            }
                        }
                    }
                    when (val e = episodes) {
                        is Load.Loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
                        is Load.Error -> item { ErrorBox(e.message) }
                        is Load.Success -> items(e.data, key = { it.episodeNumber }) { ep ->
                            ListItem(
                                modifier = Modifier.focusHighlight().clickable(enabled = d.imdbId != null) { streamEpisode = ep },
                                headlineContent = { Text("${ep.episodeNumber}. ${ep.name.orEmpty()}") },
                                supportingContent = {
                                    Text(ep.overview.orEmpty(), maxLines = 3, overflow = TextOverflow.Ellipsis)
                                },
                                overlineContent = if (ep.airDate != null) {
                                    { Text(ep.airDate.orEmpty()) }
                                } else null
                            )
                        }
                        Load.Idle -> Unit
                    }
                }
            }
            streamEpisode?.let { ep ->
                val imdb = d.imdbId
                if (imdb != null) {
                    StreamsDialog("series", "$imdb:${ep.seasonNumber}:${ep.episodeNumber}", "${d.displayTitle} · T${ep.seasonNumber} E${ep.episodeNumber}") { streamEpisode = null }
                }
            }
        }
    }
}
