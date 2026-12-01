@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.worldiptvbest.app.R
import com.worldiptvbest.app.data.settings.AppSettings
import com.worldiptvbest.app.data.update.UpdateCheck
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.ui.components.LogoMark
import com.worldiptvbest.app.ui.screens.browser.BrowserScreen
import com.worldiptvbest.app.ui.screens.addons.AddonCatalogsScreen
import com.worldiptvbest.app.ui.screens.addons.AddonMetaScreen
import com.worldiptvbest.app.ui.screens.addons.AddonsScreen
import com.worldiptvbest.app.ui.screens.detail.MovieDetailScreen
import com.worldiptvbest.app.ui.screens.detail.SeriesDetailScreen
import com.worldiptvbest.app.ui.screens.detail.TmdbDetailScreen
import com.worldiptvbest.app.ui.screens.detail.TmdbSearchScreen
import com.worldiptvbest.app.ui.screens.favorites.FavoritesScreen
import com.worldiptvbest.app.ui.screens.history.HistoryScreen
import com.worldiptvbest.app.ui.screens.home.HomeScreen
import com.worldiptvbest.app.ui.screens.live.LiveScreen
import com.worldiptvbest.app.ui.screens.movies.MoviesScreen
import com.worldiptvbest.app.ui.screens.playlists.PlaylistsScreen
import com.worldiptvbest.app.ui.screens.premium.PremiumScreen
import com.worldiptvbest.app.ui.screens.series.SeriesScreen
import com.worldiptvbest.app.ui.screens.settings.AboutScreen
import com.worldiptvbest.app.ui.screens.settings.EpgSettingsScreen
import com.worldiptvbest.app.ui.screens.settings.PlayerSettingsScreen
import com.worldiptvbest.app.ui.screens.settings.SettingsScreen
import com.worldiptvbest.app.ui.screens.settings.TmdbSettingsScreen
import com.worldiptvbest.app.ui.screens.settings.UpdatesScreen
import com.worldiptvbest.app.ui.screens.torrents.TorrentsScreen
import com.worldiptvbest.app.ui.screens.transfer.ReceiveScreen
import com.worldiptvbest.app.ui.screens.profiles.ProfileAvatar
import com.worldiptvbest.app.ui.screens.profiles.ProfilesScreen
import androidx.compose.foundation.clickable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.worldiptvbest.app.ui.theme.WibColors
import kotlinx.coroutines.launch

private fun NavHostController.goToSection(section: Section) {
    navigate(section.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun titleFor(route: String?): String {
    Section.fromRoute(route)?.let { return stringResource(it.label) }
    return when (route) {
        Routes.TMDB_SEARCH -> "Búsqueda avanzada"
        Routes.SETTINGS_TMDB -> stringResource(R.string.settings_tmdb)
        Routes.SETTINGS_EPG -> stringResource(R.string.settings_epg)
        Routes.SETTINGS_PLAYER -> stringResource(R.string.settings_player)
        Routes.SETTINGS_UPDATES -> stringResource(R.string.settings_updates)
        Routes.SETTINGS_ABOUT -> stringResource(R.string.settings_about)
        Routes.SETTINGS_RECEIVE -> "Recibir configuración"
        Routes.PROFILES -> "Perfiles"
        Routes.ADDON_CATALOGS -> "Catálogos"
        Routes.ADDON_META -> "Detalle"
        else -> ""
    }
}

@Composable
fun AppRoot(container: AppContainer, settings: AppSettings?) {
    val nav = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val section = Section.fromRoute(route)
    val activeProfile by container.profiles.active.collectAsStateWithLifecycle(initialValue = null)

    // Comprobación de actualizaciones al iniciar (solo informa; nunca descarga sola).
    var availableUpdate by remember { mutableStateOf<String?>(null) }
    var updateChecked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(settings?.checkUpdatesOnStart) {
        if (settings?.checkUpdatesOnStart == true && !updateChecked) {
            updateChecked = true
            container.updates.check().onSuccess { r ->
                if (r is UpdateCheck.Available) availableUpdate = r.release.version
            }
        }
    }

    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        // En el navegador el gesto de deslizar se reserva para la página web; el menú se abre con ☰.
        gesturesEnabled = drawerState.isOpen || section != Section.BROWSER,
        drawerContent = {
            ModalDrawerSheet {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    LogoMark(48.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
                        Text("IPTV · TMDB · Premium", style = MaterialTheme.typography.bodySmall, color = WibColors.ElectricBlueLight)
                    }
                }
                activeProfile?.let { p ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { nav.navigate(Routes.PROFILES); scope.launch { drawerState.close() } }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProfileAvatar(p.emoji, p.color, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleSmall)
                            Text("Cambiar perfil", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Section.entries.forEach { s ->
                    NavigationDrawerItem(
                        icon = { Icon(s.icon, contentDescription = null) },
                        label = { Text(stringResource(s.label)) },
                        selected = s == section,
                        onClick = {
                            nav.goToSection(s)
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(titleFor(route)) },
                    navigationIcon = {
                        if (section != null) {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Filled.Menu, contentDescription = stringResource(R.string.action_menu))
                            }
                        } else {
                            IconButton(onClick = { nav.popBackStack() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                            }
                        }
                    },
                    actions = {
                        if (section != null) activeProfile?.let { p ->
                            Box(Modifier.padding(end = 4.dp).clickable { nav.navigate(Routes.PROFILES) }) {
                                ProfileAvatar(p.emoji, p.color, 34.dp)
                            }
                        }
                        if (section == Section.HOME || section == Section.MOVIES || section == Section.SERIES) {
                            IconButton(onClick = { nav.navigate(Routes.TMDB_SEARCH) }) {
                                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.action_search))
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
            },
            bottomBar = {
                if (section != null) {
                    NavigationBar {
                        Section.bottomBar.forEach { s ->
                            NavigationBarItem(
                                selected = s == section,
                                onClick = { nav.goToSection(s) },
                                icon = { Icon(s.icon, contentDescription = null) },
                                label = { Text(stringResource(s.label), maxLines = 1) }
                            )
                        }
                    }
                }
            }
        ) { padding ->
            NavHost(nav, startDestination = Section.HOME.route, modifier = Modifier.padding(padding)) {
                val openTmdb: (String, Int) -> Unit = { type, id -> nav.navigate(Routes.tmdbDetail(type, id)) }
                val toPlaylists = { nav.goToSection(Section.PLAYLISTS) }

                composable(Section.HOME.route) {
                    HomeScreen(
                        onOpenTmdb = openTmdb,
                        onGoToPlaylists = toPlaylists,
                        onGoToSettingsTmdb = { nav.navigate(Routes.SETTINGS_TMDB) }
                    )
                }
                composable(Section.LIVE.route) { LiveScreen(onGoToPlaylists = toPlaylists) }
                composable(Section.MOVIES.route) {
                    MoviesScreen(onOpenMovie = { nav.navigate(Routes.movieDetail(it)) }, onGoToPlaylists = toPlaylists)
                }
                composable(Section.SERIES.route) {
                    SeriesScreen(onOpenSeries = { nav.navigate(Routes.seriesDetail(it)) }, onGoToPlaylists = toPlaylists)
                }
                composable(Section.FAVORITES.route) { FavoritesScreen() }
                composable(Section.PLAYLISTS.route) { PlaylistsScreen() }
                composable(Section.TORRENTS.route) { TorrentsScreen() }
                composable(Section.PREMIUM.route) { PremiumScreen() }
                composable(Section.HISTORY.route) { HistoryScreen() }
                composable(Section.BROWSER.route) { BrowserScreen() }
                composable(Section.ADDONS.route) { AddonsScreen(onOpenCatalogs = { nav.navigate(Routes.addonCatalogs(it)) }) }
                composable(Routes.ADDON_CATALOGS, arguments = listOf(navArgument("url") { type = NavType.StringType })) { entry ->
                    AddonCatalogsScreen(
                        url = entry.arguments?.getString("url").orEmpty(),
                        onOpenMeta = { type, id, src -> nav.navigate(Routes.addonMeta(type, id, src)) }
                    )
                }
                composable(
                    Routes.ADDON_META,
                    arguments = listOf(
                        navArgument("type") { type = NavType.StringType },
                        navArgument("id") { type = NavType.StringType },
                        navArgument("src") { type = NavType.StringType; nullable = true; defaultValue = null }
                    )
                ) { entry ->
                    AddonMetaScreen(
                        type = entry.arguments?.getString("type").orEmpty(),
                        id = entry.arguments?.getString("id").orEmpty(),
                        src = entry.arguments?.getString("src")
                    )
                }
                composable(Section.SETTINGS.route) {
                    SettingsScreen(
                        onOpenPlaylists = toPlaylists,
                        onOpenPremium = { nav.goToSection(Section.PREMIUM) },
                        onOpen = { nav.navigate(it) }
                    )
                }

                composable(
                    Routes.TMDB_DETAIL,
                    arguments = listOf(navArgument("type") { type = NavType.StringType }, navArgument("id") { type = NavType.IntType })
                ) { entry ->
                    TmdbDetailScreen(
                        type = entry.arguments?.getString("type") ?: "movie",
                        id = entry.arguments?.getInt("id") ?: 0,
                        onOpenSeries = { nav.navigate(Routes.seriesDetail(it)) }
                    )
                }
                composable(Routes.MOVIE_DETAIL, arguments = listOf(navArgument("channelId") { type = NavType.LongType })) { entry ->
                    MovieDetailScreen(channelId = entry.arguments?.getLong("channelId") ?: 0L)
                }
                composable(Routes.SERIES_DETAIL, arguments = listOf(navArgument("name") { type = NavType.StringType })) { entry ->
                    SeriesDetailScreen(seriesName = entry.arguments?.getString("name").orEmpty())
                }
                composable(Routes.TMDB_SEARCH) { TmdbSearchScreen(onOpen = openTmdb) }
                composable(Routes.SETTINGS_TMDB) { TmdbSettingsScreen() }
                composable(Routes.SETTINGS_EPG) { EpgSettingsScreen() }
                composable(Routes.SETTINGS_PLAYER) { PlayerSettingsScreen() }
                composable(Routes.SETTINGS_UPDATES) { UpdatesScreen() }
                composable(Routes.SETTINGS_ABOUT) { AboutScreen() }
                composable(Routes.SETTINGS_RECEIVE) { ReceiveScreen() }
                composable(Routes.PROFILES) { ProfilesScreen(onPicked = { nav.popBackStack() }) }
            }
        }
    }

    availableUpdate?.let { v ->
        AlertDialog(
            onDismissRequest = { availableUpdate = null },
            title = { Text(stringResource(R.string.update_available, v)) },
            text = { Text("Puedes revisar las novedades y descargarla desde Ajustes → Comprobar actualizaciones.") },
            confirmButton = {
                TextButton(onClick = { availableUpdate = null; nav.navigate(Routes.SETTINGS_UPDATES) }) { Text("Ver novedades") }
            },
            dismissButton = { TextButton(onClick = { availableUpdate = null }) { Text("Más tarde") } }
        )
    }
}
