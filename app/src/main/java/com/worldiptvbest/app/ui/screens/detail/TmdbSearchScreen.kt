@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.detail

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.worldiptvbest.app.core.util.Load
import com.worldiptvbest.app.core.util.toLoad
import com.worldiptvbest.app.data.tmdb.TmdbGenre
import com.worldiptvbest.app.data.tmdb.TmdbImages
import com.worldiptvbest.app.data.tmdb.TmdbItem
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

data class SearchFilters(
    val type: String = "movie",
    val genreId: Int? = null,
    val year: String = "",
    val minRating: Float = 0f,
    val sortBy: String = "popularity.desc"
)

class TmdbSearchViewModel(private val c: AppContainer) : ViewModel() {
    val query = MutableStateFlow("")
    val filters = MutableStateFlow(SearchFilters())
    val genres = MutableStateFlow<List<TmdbGenre>>(emptyList())
    val results = MutableStateFlow<Load<List<TmdbItem>>>(Load.Idle)

    init {
        loadGenres()
        search()
    }

    private fun loadGenres() {
        viewModelScope.launch { genres.value = c.tmdb.genres(filters.value.type).getOrNull().orEmpty() }
    }

    fun setType(type: String) {
        filters.value = filters.value.copy(type = type, genreId = null)
        loadGenres(); search()
    }

    fun update(f: SearchFilters) {
        filters.value = f; search()
    }

    fun search() {
        val f = filters.value
        val q = query.value.trim()
        viewModelScope.launch {
            results.value = Load.Loading
            val year = f.year.toIntOrNull()
            val minRating = f.minRating.toDouble().takeIf { it > 0 }
            results.value = if (q.isNotEmpty()) {
                // La búsqueda por texto de TMDB no admite filtros: se aplican sobre los resultados.
                c.tmdb.search(q).map { list ->
                    list.filter { it.mediaType == f.type }
                        .filter { year == null || it.year == year.toString() }
                        .filter { f.genreId == null || it.genreIds.orEmpty().contains(f.genreId) }
                        .filter { minRating == null || (it.voteAverage ?: 0.0) >= minRating }
                }.toLoad()
            } else {
                c.tmdb.discover(f.type, f.genreId, year, minRating, f.sortBy).toLoad()
            }
        }
    }
}

@Composable
fun TmdbSearchScreen(
    onOpen: (type: String, id: Int) -> Unit,
    vm: TmdbSearchViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val query by vm.query.collectAsStateWithLifecycle()
    val f by vm.filters.collectAsStateWithLifecycle()
    val genres by vm.genres.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    var showFilters by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { vm.query.value = it },
            singleLine = true,
            label = { Text("Buscar en TMDB") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.search() }),
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        )
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = f.type == "movie", onClick = { vm.setType("movie") }, label = { Text("Películas") })
            FilterChip(selected = f.type == "tv", onClick = { vm.setType("tv") }, label = { Text("Series") })
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showFilters = !showFilters }) { Text(if (showFilters) "Ocultar filtros" else "Filtros avanzados") }
        }
        if (showFilters) {
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { FilterChip(selected = f.genreId == null, onClick = { vm.update(f.copy(genreId = null)) }, label = { Text("Todos los géneros") }) }
                items(genres, key = { it.id }) { g ->
                    FilterChip(selected = f.genreId == g.id, onClick = { vm.update(f.copy(genreId = g.id)) }, label = { Text(g.name) })
                }
            }
            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = f.year,
                    onValueChange = { v -> if (v.length <= 4 && v.all(Char::isDigit)) vm.filters.value = f.copy(year = v) },
                    label = { Text("Año") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.search() }),
                    modifier = Modifier.width(110.dp)
                )
                Column(Modifier.weight(1f)) {
                    Text("Puntuación mínima: ${"%.1f".format(f.minRating)}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = f.minRating,
                        onValueChange = { vm.filters.value = f.copy(minRating = it) },
                        onValueChangeFinished = { vm.search() },
                        valueRange = 0f..9f,
                        steps = 8
                    )
                }
            }
            val sorts = listOf("popularity.desc" to "Popularidad", "vote_average.desc" to "Puntuación", "primary_release_date.desc" to "Más recientes")
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(sorts) { (key, label) ->
                    val realKey = if (f.type == "tv" && key.startsWith("primary_release_date")) "first_air_date.desc" else key
                    FilterChip(selected = f.sortBy == realKey, onClick = { vm.update(f.copy(sortBy = realKey)) }, label = { Text(label) })
                }
            }
        }
        when (val r = results) {
            is Load.Loading, Load.Idle -> LoadingBox()
            is Load.Error -> ErrorBox(r.message, onRetry = { vm.search() })
            is Load.Success -> if (r.data.isEmpty()) EmptyBox("Sin resultados.") else LazyVerticalGrid(
                columns = GridCells.Adaptive(112.dp),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(r.data, key = { "${it.mediaType}-${it.id}" }) { item ->
                    PosterCard(
                        title = item.displayTitle,
                        imageUrl = TmdbImages.poster(item.posterPath),
                        subtitle = listOfNotNull(item.year, item.voteAverage?.let { "★ %.1f".format(it) }).joinToString(" · "),
                        width = 112.dp,
                        onClick = { onOpen(item.resolvedType(f.type), item.id) }
                    )
                }
            }
        }
    }
}
