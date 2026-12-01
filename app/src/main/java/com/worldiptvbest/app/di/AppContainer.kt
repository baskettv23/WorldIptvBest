package com.worldiptvbest.app.di

import android.content.Context
import com.worldiptvbest.app.core.net.HttpClients
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.worldiptvbest.app.core.security.SecureStore
import com.worldiptvbest.app.data.addons.AddonPlayback
import com.worldiptvbest.app.data.addons.AddonRepository
import com.worldiptvbest.app.data.backup.BackupManager
import com.worldiptvbest.app.data.db.AppDatabase
import com.worldiptvbest.app.data.epg.EpgRepository
import com.worldiptvbest.app.data.iptv.LibraryRepository
import com.worldiptvbest.app.data.iptv.PlaylistRepository
import com.worldiptvbest.app.data.profiles.ProfileRepository
import com.worldiptvbest.app.data.realdebrid.RealDebridRepository
import com.worldiptvbest.app.data.settings.SettingsRepository
import com.worldiptvbest.app.data.tmdb.TmdbRepository
import com.worldiptvbest.app.data.torbox.TorBoxRepository
import com.worldiptvbest.app.data.torrents.LegalTorrentsRepository
import com.worldiptvbest.app.data.transfer.TransferClient
import com.worldiptvbest.app.data.update.UpdateRepository

/** Inyección de dependencias manual: un único punto de creación de módulos. */
class AppContainer(context: Context) {
    private val app = context.applicationContext

    /** Ámbito de vida de la app para tareas que deben terminar aunque se cierre una pantalla. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val http = HttpClients.base(app.cacheDir)
    val secureStore = SecureStore(app)
    val database = AppDatabase.build(app)
    val settings = SettingsRepository(app)

    val playlists = PlaylistRepository(app, database, http)
    val profiles = ProfileRepository(database, settings, appScope)
    val library = LibraryRepository(database, profiles)
    val epg = EpgRepository(database, http, app.cacheDir)

    val tmdb = TmdbRepository(http, secureStore)
    val realDebrid = RealDebridRepository(http, secureStore)
    val torBox = TorBoxRepository(http, secureStore)
    val addons = AddonRepository(http, database)
    val addonPlayback = AddonPlayback(realDebrid, torBox)
    val legalTorrents = LegalTorrentsRepository(http, app.filesDir)

    val updates = UpdateRepository(app, http)
    val backup = BackupManager(app, database, playlists, settings, secureStore, profiles)
    val transfer = TransferClient(http, backup)
}
