package com.worldiptvbest.app.ui.screens.detail

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.worldiptvbest.app.R
import com.worldiptvbest.app.data.tmdb.TmdbCast
import com.worldiptvbest.app.data.tmdb.TmdbDetails
import com.worldiptvbest.app.data.tmdb.TmdbImages
import com.worldiptvbest.app.ui.components.SectionTitle
import com.worldiptvbest.app.ui.theme.WibColors

fun openTrailer(context: Context, youtubeKey: String) {
    val app = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$youtubeKey"))
    val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$youtubeKey"))
    try {
        context.startActivity(app)
    } catch (e: ActivityNotFoundException) {
        try { context.startActivity(web) } catch (_: Exception) {}
    }
}

/** Cabecera de ficha con fondo, cartel, título y metadatos de TMDB (o datos de la lista si no hay TMDB). */
@Composable
fun DetailHeader(details: TmdbDetails?, fallbackTitle: String, fallbackPoster: String?, extraMeta: String? = null) {
    Box(Modifier.fillMaxWidth().height(300.dp)) {
        val backdrop = TmdbImages.backdrop(details?.backdropPath, "w1280")
        if (backdrop != null) {
            AsyncImage(backdrop, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Box(Modifier.fillMaxSize().background(WibColors.brandGradient))
        }
        Box(Modifier.fillMaxSize().background(WibColors.heroScrim))
        Row(Modifier.align(Alignment.BottomStart).padding(16.dp), verticalAlignment = Alignment.Bottom) {
            val poster = TmdbImages.poster(details?.posterPath) ?: fallbackPoster
            Box(
                Modifier.width(110.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (poster != null) AsyncImage(poster, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    details?.displayTitle?.takeIf { it.isNotBlank() } ?: fallbackTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = WibColors.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = listOfNotNull(
                    details?.year,
                    details?.runtimeMinutes?.let { "$it min" },
                    details?.numberOfSeasons?.let { "$it temp." },
                    details?.voteAverage?.takeIf { it > 0 }?.let { "★ %.1f".format(it) },
                    extraMeta
                ).joinToString(" · ")
                if (meta.isNotEmpty()) Text(meta, color = WibColors.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
                details?.genres?.takeIf { it.isNotEmpty() }?.let { g ->
                    Text(
                        g.joinToString(", ") { it.name },
                        color = WibColors.ElectricBlueLight,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun OverviewBlock(details: TmdbDetails?) {
    details?.tagline?.takeIf { it.isNotBlank() }?.let {
        Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(horizontal = 16.dp))
    }
    details?.overview?.takeIf { it.isNotBlank() }?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    }
}

@Composable
fun CastRow(cast: List<TmdbCast>?) {
    val list = cast.orEmpty().take(20)
    if (list.isEmpty()) return
    SectionTitle(stringResource(R.string.detail_cast))
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(list, key = { it.id }) { person ->
            Column(Modifier.width(84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    TmdbImages.profile(person.profilePath)?.let {
                        AsyncImage(it, contentDescription = person.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
                Text(person.name.orEmpty(), style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                person.character?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
