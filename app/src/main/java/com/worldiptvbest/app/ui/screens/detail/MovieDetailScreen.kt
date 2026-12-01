@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.detail

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.outlined.Movie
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
import com.worldiptvbest.app.core.net.MissingConfigException
import com.worldiptvbest.app.core.util.Load
import com.worldiptvbest.app.core.util.toLoad
import com.worldiptvbest.app.data.db.ChannelEntity
import com.worldiptvbest.app.data.iptv.toPlayable
import com.worldiptvbest.app.data.tmdb.TmdbDetails
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.player.PlayerLauncher
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.ErrorBox
import com.worldiptvbest.app.ui.components.LoadingBox
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MovieDetailViewModel(private val c: AppContainer) : ViewModel() {
    val channel = MutableStateFlow<ChannelEntity?>(null)
    val tmdb = MutableStateFlow<Load<TmdbDetails?>>(Load.Loading)
    val notFound = MutableStateFlow(false)
    val favorites = c.library.favoriteUrls.map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())
    private var loadedId: Long? = null

    fun load(id: Long) {
        if (loadedId == id) return
        loadedId = id
        viewModelScope.launch {
            val ch = c.database.channels().getById(id)
            if (ch == null) { notFound.value = true; return@launch }
            channel.value = ch
            if (!c.tmdb.isConfigured) {
                tmdb.value = Result.failure<TmdbDetails?>(MissingConfigException("Configura TMDB para ver la ficha completa.")).toLoad()
                return@launch
            }
            val match = c.tmdb.match(ch.name, "movie", ch.year)
            tmdb.value = if (match == null) {
                Load.Success(null)
            } else {
                val r: Result<TmdbDetails?> = c.tmdb.details("movie", match.id)
                r.toLoad()
            }
        }
    }

    fun toggleFavorite() {
        val ch = channel.value ?: return
        viewModelScope.launch { c.library.toggleFavorite(ch.toPlayable()) }
    }
}

@Composable
fun MovieDetailScreen(channelId: Long, vm: MovieDetailViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    LaunchedEffect(channelId) { vm.load(channelId) }
    val context = LocalContext.current
    val channel by vm.channel.collectAsStateWithLifecycle()
    val tmdb by vm.tmdb.collectAsStateWithLifecycle()
    val notFound by vm.notFound.collectAsStateWithLifecycle()
    val favs by vm.favorites.collectAsStateWithLifecycle()

    val ch = channel
    if (notFound) { ErrorBox("El elemento ya no existe en tus listas."); return }
    if (ch == null) { LoadingBox(); return }
    val details = (tmdb as? Load.Success)?.data

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        DetailHeader(details, ch.name, ch.logo, extraMeta = if (details == null) ch.year?.toString() else null)
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { PlayerLauncher.play(context, ch.toPlayable()) }) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_play))
            }
            details?.trailerKey?.let { key ->
                OutlinedButton(onClick = { openTrailer(context, key) }) {
                    Icon(Icons.Outlined.Movie, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.detail_trailer))
                }
            }
            val fav = ch.url in favs
            IconButton(onClick = { vm.toggleFavorite() }) {
                Icon(if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, contentDescription = stringResource(if (fav) R.string.favorite_remove else R.string.favorite_add))
            }
        }
        when (val t = tmdb) {
            is Load.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            is Load.Error -> Text(t.message, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            is Load.Success -> if (t.data == null) Text(
                "No se encontró esta película en TMDB.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Load.Idle -> Unit
        }
        OverviewBlock(details)
        CastRow(details?.credits?.cast)
        Text(
            "Lista: ${ch.groupTitle}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}
