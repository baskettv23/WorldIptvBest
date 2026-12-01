@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.worldiptvbest.app.BuildConfig
import com.worldiptvbest.app.R
import com.worldiptvbest.app.core.util.Format
import com.worldiptvbest.app.data.settings.ThemeMode
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun MessageHost(vm: SettingsViewModel, content: @Composable (PaddingValues) -> Unit) {
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.message.value = null } }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets(0, 0, 0, 0), content = content)
}

@Composable
private fun SettingItem(icon: ImageVector, title: String, subtitle: String? = null, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.focusHighlight().clickable(onClick = onClick),
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(title) },
        supportingContent = if (subtitle != null) {
            { Text(subtitle) }
        } else null
    )
}

@Composable
private fun SwitchItem(title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        modifier = Modifier.focusHighlight().clickable { onChange(!checked) },
        headlineContent = { Text(title) },
        supportingContent = if (subtitle != null) {
            { Text(subtitle) }
        } else null,
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) }
    )
}

@Composable
private fun Header(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 4.dp)
    )
}

@Composable
fun SettingsScreen(
    onOpenPlaylists: () -> Unit,
    onOpenPremium: () -> Unit,
    onOpen: (route: String) -> Unit,
    vm: SettingsViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val context = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val working by vm.working.collectAsStateWithLifecycle()
    var themeDialog by remember { mutableStateOf(false) }
    var langDialog by remember { mutableStateOf(false) }
    var historyDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.restoreBackup(uri)
    }
    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { result -> vm.onQrScanned(result.contents) }
    val transferTarget by vm.transferTarget.collectAsStateWithLifecycle()
    val hasCamera = remember { context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY) }

    MessageHost(vm) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 32.dp)) {
            if (working) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            item { Header(stringResource(R.string.settings_section_content)) }
            item { SettingItem(Icons.AutoMirrored.Outlined.PlaylistPlay, stringResource(R.string.settings_playlists), "M3U / M3U8 por URL o archivo", onOpenPlaylists) }
            item { SettingItem(Icons.Outlined.CalendarMonth, stringResource(R.string.settings_epg), "XMLTV global y por lista") { onOpen(com.worldiptvbest.app.ui.navigation.Routes.SETTINGS_EPG) } }
            item {
                SwitchItem("Actualizar listas al abrir la app", "Si tienen más de 12 horas", s.autoRefreshPlaylists, vm::setAutoRefresh)
            }

            item { Header(stringResource(R.string.settings_section_services)) }
            item { SettingItem(Icons.Outlined.Movie, stringResource(R.string.settings_tmdb), "Carteles, sinopsis, reparto y tráilers") { onOpen(com.worldiptvbest.app.ui.navigation.Routes.SETTINGS_TMDB) } }
            item { SettingItem(Icons.Outlined.Cloud, stringResource(R.string.settings_realdebrid), "Autorización OAuth", onOpenPremium) }
            item { SettingItem(Icons.Outlined.CloudQueue, stringResource(R.string.settings_torbox), "API key", onOpenPremium) }

            item { Header(stringResource(R.string.settings_section_app)) }
            item { SettingItem(Icons.Outlined.Face, "Perfiles", "Crea perfiles con emojis épicos; cada uno con sus favoritos e historial") { onOpen(com.worldiptvbest.app.ui.navigation.Routes.PROFILES) } }
            item {
                SettingItem(Icons.Outlined.Language, stringResource(R.string.settings_language), languageLabel(s.language)) { langDialog = true }
            }
            item {
                SettingItem(Icons.Outlined.Palette, stringResource(R.string.settings_theme), themeLabel(s.themeMode)) { themeDialog = true }
            }
            item { SettingItem(Icons.Outlined.PlayCircle, stringResource(R.string.settings_player), "Búfer, reanudar, audio") { onOpen(com.worldiptvbest.app.ui.navigation.Routes.SETTINGS_PLAYER) } }
            item { SettingItem(Icons.Outlined.ClosedCaption, stringResource(R.string.settings_subtitles), "Idioma, tamaño y fondo") { onOpen(com.worldiptvbest.app.ui.navigation.Routes.SETTINGS_PLAYER) } }

            item { Header("Pasar a otro dispositivo") }
            if (hasCamera) {
                item {
                    SettingItem(Icons.Outlined.QrCodeScanner, "Enviar configuración a la TV (QR)", "Escanea el QR que muestra la otra pantalla") {
                        scanLauncher.launch(
                            ScanOptions()
                                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                .setPrompt("Escanea el QR de «Recibir configuración»")
                                .setBeepEnabled(false)
                        )
                    }
                }
            }
            item {
                SettingItem(Icons.Outlined.QrCode2, "Recibir configuración (QR)", "Muestra un QR en esta pantalla (ideal en Google TV)") {
                    onOpen(com.worldiptvbest.app.ui.navigation.Routes.SETTINGS_RECEIVE)
                }
            }

            item { Header(stringResource(R.string.settings_section_data)) }
            item { SettingItem(Icons.Outlined.CleaningServices, stringResource(R.string.settings_cache), "Imágenes y archivos temporales") { vm.clearCache(context) } }
            item { SettingItem(Icons.Outlined.History, stringResource(R.string.settings_history), if (s.historyEnabled) "Activado" else "Desactivado") { historyDialog = true } }
            item {
                SettingItem(Icons.Outlined.Backup, stringResource(R.string.settings_backup), "Listas, favoritos y ajustes (sin claves API)") {
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                    exportLauncher.launch("worldiptvbest-backup-$stamp.json")
                }
            }
            item { SettingItem(Icons.Outlined.Restore, stringResource(R.string.settings_restore), "Desde un archivo .json") { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) } }

            item { Header("World IptvBest") }
            item { SettingItem(Icons.Outlined.SystemUpdate, stringResource(R.string.settings_updates), "Versión ${BuildConfig.VERSION_NAME}") { onOpen(com.worldiptvbest.app.ui.navigation.Routes.SETTINGS_UPDATES) } }
            item { SettingItem(Icons.Outlined.Info, stringResource(R.string.settings_about), null) { onOpen(com.worldiptvbest.app.ui.navigation.Routes.SETTINGS_ABOUT) } }
        }
    }

    if (themeDialog) {
        ChoiceDialog(
            title = stringResource(R.string.settings_theme),
            options = listOf(ThemeMode.DARK to stringResource(R.string.theme_dark), ThemeMode.LIGHT to stringResource(R.string.theme_light), ThemeMode.SYSTEM to stringResource(R.string.theme_system)),
            selected = s.themeMode,
            onDismiss = { themeDialog = false },
            onSelect = { vm.setTheme(it); themeDialog = false }
        )
    }
    if (langDialog) {
        ChoiceDialog(
            title = stringResource(R.string.settings_language),
            options = listOf("system" to stringResource(R.string.language_system), "es" to "Español", "en" to "English"),
            selected = s.language,
            onDismiss = { langDialog = false },
            onSelect = { lang ->
                vm.setLanguage(lang)
                langDialog = false
                AppCompatDelegate.setApplicationLocales(
                    if (lang == "system") LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(lang)
                )
            }
        )
    }
    transferTarget?.let { target ->
        var includeKeys by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { vm.transferTarget.value = null },
            title = { Text("Enviar a ${target.label}") },
            text = {
                Column {
                    Text("Se enviarán tus listas, favoritos y ajustes por la red local.")
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = includeKeys, onCheckedChange = { includeKeys = it })
                        Text("Incluir claves de TMDB, Real-Debrid y TorBox")
                    }
                    Text(
                        "Envíalas solo a un dispositivo tuyo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = { TextButton(onClick = { vm.sendConfig(includeKeys) }) { Text("Enviar") } },
            dismissButton = { TextButton(onClick = { vm.transferTarget.value = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
    if (historyDialog) {
        AlertDialog(
            onDismissRequest = { historyDialog = false },
            title = { Text(stringResource(R.string.settings_history)) },
            text = {
                Column {
                    SwitchItem("Guardar historial", null, s.historyEnabled, vm::setHistoryEnabled)
                    TextButton(onClick = { vm.clearOldHistory(); historyDialog = false }) { Text("Borrar lo de más de 30 días") }
                    TextButton(onClick = { vm.clearHistory(); historyDialog = false }) { Text(stringResource(R.string.history_clear)) }
                }
            },
            confirmButton = { TextButton(onClick = { historyDialog = false }) { Text(stringResource(R.string.action_close)) } }
        )
    }
}

@Composable
private fun languageLabel(v: String) = when (v) {
    "es" -> "Español"
    "en" -> "English"
    else -> stringResource(R.string.language_system)
}

@Composable
private fun themeLabel(v: String) = when (v) {
    ThemeMode.DARK -> stringResource(R.string.theme_dark)
    ThemeMode.LIGHT -> stringResource(R.string.theme_light)
    else -> stringResource(R.string.theme_system)
}

@Composable
private fun ChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (key, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(key) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = key == selected, onClick = { onSelect(key) })
                        Text(label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } }
    )
}

// ---------------------------------------------------------------- Subpantallas

@Composable
fun TmdbSettingsScreen(vm: SettingsViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val configured by vm.tmdbConfigured.collectAsStateWithLifecycle()
    val working by vm.working.collectAsStateWithLifecycle()
    var key by remember { mutableStateOf("") }
    MessageHost(vm) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusPill(
                stringResource(if (configured) R.string.premium_connected else R.string.premium_not_connected),
                if (configured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
            Text(
                "World IptvBest usa la API oficial de The Movie Database. Crea una cuenta gratuita en themoviedb.org, " +
                    "ve a Ajustes → API y copia tu «API Key» (v3) o tu «API Read Access Token» (v4). " +
                    "La clave se guarda cifrada con el Android Keystore y nunca se incluye en las copias de seguridad.",
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedTextField(
                value = key, onValueChange = { key = it },
                label = { Text(if (configured) "Nueva clave (deja vacío para eliminar)" else "Clave API v3 o token v4") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.saveTmdbKey(key); key = "" }, enabled = !working) { Text(stringResource(R.string.action_save)) }
                OutlinedButton(onClick = { vm.verifyTmdb() }, enabled = configured && !working) { Text(stringResource(R.string.action_test)) }
            }
            if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                "Este producto usa la API de TMDB pero no está avalado ni certificado por TMDB.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun EpgSettingsScreen(vm: SettingsViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val working by vm.working.collectAsStateWithLifecycle()
    val count by vm.epgCount.collectAsStateWithLifecycle()
    var url by remember(s.epgUrl) { mutableStateOf(s.epgUrl) }
    MessageHost(vm) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "La guía se asocia a los canales mediante su tvg-id. Puedes definir una guía global aquí; " +
                    "las listas que indiquen url-tvg o tengan su propia URL EPG también se descargan. Se admiten archivos .xml y .xml.gz.",
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedTextField(url, { url = it }, label = { Text("URL XMLTV global") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.saveEpgUrl(url) }) { Text(stringResource(R.string.action_save)) }
                OutlinedButton(onClick = { vm.refreshEpg() }, enabled = !working) { Text("Descargar guía ahora") }
            }
            if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Programas guardados: $count", style = MaterialTheme.typography.bodySmall)
            Text("Última actualización: ${Format.dateTime(s.lastEpgRefresh)}", style = MaterialTheme.typography.bodySmall)
            SwitchItem("Actualizar automáticamente", "Al abrir la app, cada 12 horas", s.epgAutoRefresh, vm::setEpgAuto)
            TextButton(onClick = { vm.clearEpg() }) { Text("Borrar guía guardada") }
        }
    }
}

@Composable
fun PlayerSettingsScreen(vm: SettingsViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val langs = listOf("es" to "Español", "en" to "Inglés", "pt" to "Portugués", "fr" to "Francés", "it" to "Italiano", "de" to "Alemán")
    MessageHost(vm) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Header(stringResource(R.string.settings_player))
            SwitchItem("Reanudar donde lo dejaste", "Películas y episodios", s.resumePlayback, vm::setResume)
            SwitchItem("Mantener pantalla encendida", null, s.keepScreenOn, vm::setKeepScreenOn)
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text("Búfer mínimo: ${s.minBufferMs / 1000} s", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = s.minBufferMs / 1000f,
                    onValueChange = { vm.setBuffer((it * 1000).toInt()) },
                    valueRange = 2f..60f
                )
                Text("Más búfer = menos cortes, pero tarda más en empezar.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LangRow("Idioma de audio preferido", langs, s.preferredAudioLang, vm::setAudioLang)

            Header(stringResource(R.string.settings_subtitles))
            SwitchItem("Activar subtítulos automáticamente", "Si hay una pista en el idioma preferido", s.subtitlesEnabled, vm::setSubsEnabled)
            LangRow("Idioma de subtítulos", langs, s.preferredSubtitleLang, vm::setSubLang)
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text("Tamaño de subtítulos: ${(s.subtitleScale * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                Slider(value = s.subtitleScale, onValueChange = { vm.setSubScale(it) }, valueRange = 0.5f..2.5f)
            }
            SwitchItem("Fondo oscuro detrás del texto", null, s.subtitleBackground, vm::setSubBg)
            Text(
                "Durante la reproducción puedes cambiar de pista de audio y subtítulos con los botones del reproductor.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Composable
private fun LangRow(title: String, langs: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium)
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
            items(langs.size) { i ->
                val (code, label) = langs[i]
                FilterChip(selected = code == selected, onClick = { onSelect(code) }, label = { Text(label) })
            }
        }
    }
}

@Composable
fun AboutScreen() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LogoMark(96.dp)
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
        Text("Versión ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodyMedium)
        Text("Paquete: ${BuildConfig.APPLICATION_ID}", style = MaterialTheme.typography.bodySmall)
        Text("Código fuente y versiones: github.com/${BuildConfig.GITHUB_REPO}", style = MaterialTheme.typography.bodySmall)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text(
            "World IptvBest es un reproductor. No incluye ni vende listas, canales ni contenido. " +
                "Eres responsable de usar solo listas y enlaces que tengas derecho a ver. " +
                "Respeta los derechos de autor y las licencias de cada contenido.",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            "Servicios de terceros: TMDB (themoviedb.org), Real-Debrid, TorBox e Internet Archive. " +
                "Este producto usa la API de TMDB pero no está avalado ni certificado por TMDB.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            "Librerías: AndroidX, Jetpack Compose, Media3/ExoPlayer, Room, Retrofit, OkHttp, Gson, Coil.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
