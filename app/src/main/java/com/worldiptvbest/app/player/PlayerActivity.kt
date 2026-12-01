package com.worldiptvbest.app.player

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.util.Rational
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.worldiptvbest.app.WorldApp
import com.worldiptvbest.app.core.net.HttpClients
import com.worldiptvbest.app.core.util.Format
import com.worldiptvbest.app.data.db.ContentType
import com.worldiptvbest.app.data.db.EpgProgramEntity
import com.worldiptvbest.app.data.iptv.Playable
import com.worldiptvbest.app.data.settings.AppSettings
import com.worldiptvbest.app.ui.theme.WorldTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Reproductor a pantalla completa basado en Media3 / ExoPlayer.
 * HLS (M3U8), DASH, MPEG-TS y progresivo; pistas de audio y subtítulos; reanudación; EPG en vivo; PiP.
 */
@OptIn(UnstableApi::class)
class PlayerActivity : AppCompatActivity() {

    private val container by lazy { (application as WorldApp).container }

    private lateinit var playerView: PlayerView
    private var player: ExoPlayer? = null
    private var current: Playable? = null
    private var settings = AppSettings()
    private var progressJob: Job? = null

    private var errorMessage by mutableStateOf<String?>(null)
    private var buffering by mutableStateOf(true)
    private var controlsVisible by mutableStateOf(true)
    private var inPip by mutableStateOf(false)
    private var isFavorite by mutableStateOf(false)
    private var epg by mutableStateOf<List<EpgProgramEntity>>(emptyList())
    private var title by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        current = PlayerLauncher.fromIntent(intent)
        if (current == null) {
            finish(); return
        }
        title = current?.title.orEmpty()
        hideSystemBars()

        playerView = PlayerView(this).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setShowSubtitleButton(true)
            setShowNextButton(false)
            setShowPreviousButton(false)
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
                controlsVisible = v == android.view.View.VISIBLE
            })
        }

        setContent {
            WorldTheme(themeMode = "dark") {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    AndroidView(factory = { playerView }, modifier = Modifier.fillMaxSize())

                    if (buffering && errorMessage == null) {
                        CircularProgressIndicator(Modifier.align(Alignment.Center))
                    }

                    AnimatedVisibility(
                        visible = controlsVisible && !inPip,
                        enter = fadeIn(), exit = fadeOut(),
                        modifier = Modifier.align(Alignment.TopCenter)
                    ) { TopOverlay() }

                    errorMessage?.let { msg ->
                        Column(
                            Modifier.align(Alignment.Center).padding(24.dp)
                                .background(Color(0xCC000000), MaterialTheme.shapes.large).padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("No se pudo reproducir", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(msg, color = Color.White.copy(alpha = 0.85f))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(onClick = { retry() }) { Text("Reintentar") }
                                OutlinedButton(onClick = { openExternal() }) { Text("Reproductor externo") }
                            }
                        }
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun TopOverlay() {
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xE6000000), Color.Transparent)))
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { finish() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás", tint = Color.White)
                }
                Text(
                    title, color = Color.White, style = MaterialTheme.typography.titleMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { toggleFavorite() }) {
                    Icon(
                        if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = "Favorito",
                        tint = if (isFavorite) Color(0xFFFFC83D) else Color.White
                    )
                }
                IconButton(onClick = { openExternal() }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Abrir en reproductor externo", tint = Color.White)
                }
            }
            if (epg.isNotEmpty()) {
                Column(Modifier.padding(start = 56.dp, end = 16.dp, bottom = 4.dp)) {
                    epg.take(2).forEachIndexed { i, p ->
                        Row {
                            Text(
                                (if (i == 0) "Ahora " else "Después ") + Format.time(p.start) + "  ",
                                color = if (i == 0) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.7f),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(p.title, color = Color.White, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val next = PlayerLauncher.fromIntent(intent) ?: return
        saveProgress()
        setIntent(intent)
        current = next
        title = next.title
        player?.let { prepare(it, next) }
    }

    override fun onStart() {
        super.onStart()
        if (player == null) lifecycleScope.launch {
            settings = container.settings.current()
            if (player == null && !isFinishing) initializePlayer()
        }
    }

    override fun onStop() {
        super.onStop()
        saveProgress()
        releasePlayer()
    }

    private fun initializePlayer() {
        val s = settings
        val trackSelector = DefaultTrackSelector(this).apply {
            val params = buildUponParameters()
                .setPreferredAudioLanguage(s.preferredAudioLang)
            if (s.subtitlesEnabled) {
                params.setPreferredTextLanguage(s.preferredSubtitleLang).setSelectUndeterminedTextLanguage(true)
            }
            setParameters(params.build())
        }
        val minBuffer = s.minBufferMs.coerceIn(2_000, 60_000)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(minBuffer, maxOf(minBuffer * 3, 50_000), 1_500, 3_000)
            .build()

        val exo = ExoPlayer.Builder(this)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .build()
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING || state == Player.STATE_IDLE
                if (state == Player.STATE_READY) errorMessage = null
            }

            override fun onPlayerError(error: PlaybackException) {
                buffering = false
                errorMessage = describe(error)
            }
        })
        player = exo
        playerView.player = exo
        playerView.keepScreenOn = s.keepScreenOn
        applySubtitleStyle(s)
        current?.let { prepare(exo, it) }
    }

    private fun prepare(exo: ExoPlayer, p: Playable) {
        errorMessage = null
        buffering = true
        val headers = buildMap {
            p.referrer?.let { put("Referer", it) }
        }
        val dataSource = OkHttpDataSource.Factory(container.http)
            .setUserAgent(p.userAgent ?: HttpClients.userAgent)
            .setDefaultRequestProperties(headers)
        val mediaSourceFactory = DefaultMediaSourceFactory(this).setDataSourceFactory(dataSource)

        val lower = p.url.lowercase().substringBefore('?')
        val builder = MediaItem.Builder()
            .setUri(Uri.parse(p.url))
            .setMediaMetadata(MediaMetadata.Builder().setTitle(p.title).build())
        when {
            lower.endsWith(".m3u8") || lower.contains("/hls/") || lower.endsWith(".m3u") -> builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            lower.endsWith(".mpd") -> builder.setMimeType(MimeTypes.APPLICATION_MPD)
        }
        exo.setMediaSource(mediaSourceFactory.createMediaSource(builder.build()))
        exo.prepare()
        exo.playWhenReady = true

        lifecycleScope.launch {
            isFavorite = container.database.favorites().exists(p.url)
            if (p.type != ContentType.LIVE && settings.resumePlayback) {
                val pos = container.library.resumePosition(p.url)
                if (pos > 0) exo.seekTo(pos)
            }
            epg = p.tvgId?.let { container.epg.nowAndNext(it) }.orEmpty()
        }
        startProgressUpdates()
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = lifecycleScope.launch {
            while (isActive) {
                delay(10_000)
                saveProgress()
                current?.tvgId?.let { epg = container.epg.nowAndNext(it) }
            }
        }
    }

    private fun saveProgress() {
        val p = current ?: return
        val exo = player ?: return
        if (!settings.historyEnabled) return
        val pos = exo.currentPosition
        val dur = exo.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        (application as WorldApp).appScope.launch {
            container.library.recordProgress(p, if (p.type == ContentType.LIVE) 0 else pos, if (p.type == ContentType.LIVE) 0 else dur)
        }
    }

    private fun releasePlayer() {
        progressJob?.cancel()
        player?.release()
        player = null
        if (::playerView.isInitialized) playerView.player = null
    }

    private fun retry() {
        val exo = player ?: return
        current?.let { prepare(exo, it) }
    }

    private fun toggleFavorite() {
        val p = current ?: return
        lifecycleScope.launch { isFavorite = container.library.toggleFavorite(p) }
    }

    private fun openExternal() {
        val p = current ?: return
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(p.url), "video/*")
        try {
            startActivity(Intent.createChooser(intent, "Abrir con"))
        } catch (e: Exception) {
            errorMessage = "No hay ningún reproductor externo instalado."
        }
    }

    private fun applySubtitleStyle(s: AppSettings) {
        val sub = playerView.subtitleView ?: return
        sub.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * s.subtitleScale.coerceIn(0.5f, 2.5f))
        sub.setStyle(
            CaptionStyleCompat(
                android.graphics.Color.WHITE,
                if (s.subtitleBackground) 0x99000000.toInt() else android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                android.graphics.Color.BLACK,
                null
            )
        )
    }

    private fun describe(e: PlaybackException): String = when (e.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Sin conexión con el servidor del canal."
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "El servidor rechazó la petición (enlace caducado, bloqueado o sin permiso)."
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "El contenido no existe."
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> "El flujo está dañado o no es un formato compatible."
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> "Tu dispositivo no puede decodificar este formato. Prueba con un reproductor externo."
        PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> "La emisión en directo se ha desfasado. Pulsa reintentar."
        else -> "${e.errorCodeName}: ${e.message ?: "error desconocido"}"
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val exo = player ?: return
        if (exo.isPlaying && packageManager.hasSystemFeature("android.software.picture_in_picture")) {
            try {
                enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
            } catch (_: Exception) {
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
        playerView.useController = !isInPictureInPictureMode
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }
}
