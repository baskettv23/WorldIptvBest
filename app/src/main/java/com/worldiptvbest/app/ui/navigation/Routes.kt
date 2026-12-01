package com.worldiptvbest.app.ui.navigation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.ui.graphics.vector.ImageVector
import com.worldiptvbest.app.R

enum class Section(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    HOME("home", R.string.nav_home, Icons.Outlined.Home),
    LIVE("live", R.string.nav_live, Icons.Outlined.LiveTv),
    MOVIES("movies", R.string.nav_movies, Icons.Outlined.Movie),
    SERIES("series", R.string.nav_series, Icons.Outlined.Tv),
    FAVORITES("favorites", R.string.nav_favorites, Icons.Outlined.Favorite),
    PLAYLISTS("playlists", R.string.nav_playlists, Icons.AutoMirrored.Outlined.PlaylistPlay),
    TORRENTS("torrents", R.string.nav_torrents, Icons.Outlined.SwapVert),
    PREMIUM("premium", R.string.nav_premium, Icons.Outlined.Cloud),
    ADDONS("addons", R.string.nav_addons, Icons.Outlined.Extension),
    HISTORY("history", R.string.nav_history, Icons.Outlined.History),
    BROWSER("browser", R.string.nav_browser, Icons.Outlined.TravelExplore),
    SETTINGS("settings", R.string.nav_settings, Icons.Outlined.Settings);

    companion object {
        val bottomBar = listOf(HOME, LIVE, MOVIES, SERIES, FAVORITES)
        fun fromRoute(route: String?) = entries.firstOrNull { it.route == route }
    }
}

object Routes {
    const val TMDB_DETAIL = "tmdb/{type}/{id}"
    fun tmdbDetail(type: String, id: Int) = "tmdb/$type/$id"

    const val SERIES_DETAIL = "series_detail/{name}"
    fun seriesDetail(name: String) = "series_detail/${Uri.encode(name)}"

    const val MOVIE_DETAIL = "movie_detail/{channelId}"
    fun movieDetail(channelId: Long) = "movie_detail/$channelId"

    const val TMDB_SEARCH = "tmdb_search"

    const val SETTINGS_TMDB = "settings/tmdb"
    const val SETTINGS_EPG = "settings/epg"
    const val SETTINGS_PLAYER = "settings/player"
    const val SETTINGS_UPDATES = "settings/updates"
    const val SETTINGS_ABOUT = "settings/about"
    const val SETTINGS_RECEIVE = "settings/receive"
    const val PROFILES = "profiles"

    const val ADDON_CATALOGS = "addon_catalogs/{url}"
    fun addonCatalogs(url: String) = "addon_catalogs/${Uri.encode(url)}"

    const val ADDON_META = "addon_meta/{type}/{id}?src={src}"
    fun addonMeta(type: String, id: String, src: String?) =
        "addon_meta/${Uri.encode(type)}/${Uri.encode(id)}" + (src?.let { "?src=${Uri.encode(it)}" } ?: "")
}
