@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.addons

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.worldiptvbest.app.core.util.Load
import com.worldiptvbest.app.core.util.toLoad
import com.worldiptvbest.app.data.addons.AddonMeta
import com.worldiptvbest.app.data.addons.AddonVideo
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.*
import com.worldiptvbest.app.ui.theme.WibColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class AddonMetaViewModel(private val c: AppContainer) : ViewModel() {
    val meta = MutableStateFlow<Load<AddonMeta>>(Load.Loading)
    private var key: String? = null

    fun load(type: String, id: String, src: String?) {
        if (key == "$type/$id") return
        key = "$type/$id"
        viewModelScope.launch { meta.value = c.addons.meta(type, id, src).toLoad() }
    }
}

@Composable
fun AddonMetaScreen(type: String, id: String, src: String?, vm: AddonMetaViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    LaunchedEffect(type, id) { vm.load(type, id, src) }
    val state by vm.meta.collectAsStateWithLifecycle()
    var season by remember { mutableStateOf<Int?>(null) }
    var episode by remember { mutableStateOf<AddonVideo?>(null) }

    val meta = (state as? Load.Success)?.data
    val videos = meta?.videos.orEmpty()
    val isSeries = type == "series" && videos.isNotEmpty()

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(260.dp)) {
                val bg = meta?.background ?: meta?.poster
                if (bg != null) AsyncImage(bg, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Box(Modifier.fillMaxSize().background(WibColors.brandGradient))
                Box(Modifier.fillMaxSize().background(WibColors.heroScrim))
                Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                    Text(meta?.name ?: id, style = MaterialTheme.typography.headlineSmall, color = WibColors.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val info = listOfNotNull(meta?.releaseInfo, meta?.imdbRating?.let { "★ $it" }, meta?.genres?.take(3)?.joinToString(", ")).joinToString(" · ")
                    if (info.isNotBlank()) Text(info, color = WibColors.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        when (val s = state) {
            is Load.Error -> item { Text(s.message, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            is Load.Loading, Load.Idle -> item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
            is Load.Success -> item {
                s.data.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
                }
            }
        }
        if (isSeries) {
            val seasons = videos.mapNotNull { it.season }.distinct().sorted()
            val current = season ?: seasons.firstOrNull { it > 0 } ?: seasons.firstOrNull()
            item { SectionTitle("Temporadas") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(seasons) { n -> FilterChip(selected = n == current, onClick = { season = n }, label = { Text(if (n == 0) "Especiales" else "Temporada $n") }) }
                }
            }
            items(videos.filter { it.season == current }.sortedBy { it.episode ?: 0 }, key = { it.id }) { v ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp))
                        .focusHighlight().clickable { episode = v }.background(MaterialTheme.colorScheme.surface).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.width(112.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        v.thumbnail?.let { AsyncImage(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("E${v.episode ?: "?"} · ${v.title ?: v.name ?: ""}", style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        v.overview?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        } else if (state !is Load.Loading) {
            item { StreamsSection(type, id, meta?.name ?: id) }
        }
    }

    episode?.let { v ->
        StreamsDialog("series", v.id, "${meta?.name ?: ""} · T${v.season} E${v.episode}") { episode = null }
    }
}
