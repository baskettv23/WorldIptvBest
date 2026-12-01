package com.worldiptvbest.app.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.worldiptvbest.app.WorldApp
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.ui.screens.browser.BrowserViewModel
import com.worldiptvbest.app.ui.screens.detail.MovieDetailViewModel
import com.worldiptvbest.app.ui.screens.detail.SeriesDetailViewModel
import com.worldiptvbest.app.ui.screens.detail.TmdbDetailViewModel
import com.worldiptvbest.app.ui.screens.detail.TmdbSearchViewModel
import com.worldiptvbest.app.ui.screens.favorites.FavoritesViewModel
import com.worldiptvbest.app.ui.screens.history.HistoryViewModel
import com.worldiptvbest.app.ui.screens.home.HomeViewModel
import com.worldiptvbest.app.ui.screens.live.LiveViewModel
import com.worldiptvbest.app.ui.screens.movies.MoviesViewModel
import com.worldiptvbest.app.ui.screens.playlists.PlaylistsViewModel
import com.worldiptvbest.app.ui.screens.premium.PremiumViewModel
import com.worldiptvbest.app.ui.screens.series.SeriesViewModel
import com.worldiptvbest.app.ui.screens.settings.SettingsViewModel
import com.worldiptvbest.app.ui.screens.settings.UpdatesViewModel
import com.worldiptvbest.app.ui.screens.torrents.TorrentsViewModel
import com.worldiptvbest.app.ui.screens.transfer.ReceiveViewModel
import com.worldiptvbest.app.ui.screens.profiles.ProfilesViewModel
import com.worldiptvbest.app.ui.screens.addons.AddonCatalogsViewModel
import com.worldiptvbest.app.ui.screens.addons.AddonMetaViewModel
import com.worldiptvbest.app.ui.screens.addons.AddonsViewModel
import com.worldiptvbest.app.ui.screens.addons.StreamsViewModel

private fun CreationExtras.container(): AppContainer =
    (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as WorldApp).container

object AppViewModelProvider {
    val Factory: ViewModelProvider.Factory = viewModelFactory {
        initializer { HomeViewModel(container()) }
        initializer { LiveViewModel(container()) }
        initializer { MoviesViewModel(container()) }
        initializer { SeriesViewModel(container()) }
        initializer { FavoritesViewModel(container()) }
        initializer { HistoryViewModel(container()) }
        initializer { PlaylistsViewModel(container()) }
        initializer { TorrentsViewModel(container()) }
        initializer { PremiumViewModel(container()) }
        initializer { SettingsViewModel(container()) }
        initializer { UpdatesViewModel(container()) }
        initializer { TmdbDetailViewModel(container()) }
        initializer { TmdbSearchViewModel(container()) }
        initializer { MovieDetailViewModel(container()) }
        initializer { SeriesDetailViewModel(container()) }
        initializer { BrowserViewModel(container()) }
        initializer { ReceiveViewModel(container()) }
        initializer { ProfilesViewModel(container()) }
        initializer { AddonsViewModel(container()) }
        initializer { AddonCatalogsViewModel(container()) }
        initializer { AddonMetaViewModel(container()) }
        initializer { StreamsViewModel(container()) }
    }
}
