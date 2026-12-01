@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.browser

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.worldiptvbest.app.di.AppContainer
import com.worldiptvbest.app.ui.AppViewModelProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.net.URLEncoder

enum class SearchEngine(val label: String, val home: String, private val queryUrl: String) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/", "https://duckduckgo.com/?q="),
    GOOGLE("Google", "https://www.google.com/", "https://www.google.com/search?q="),
    BING("Bing", "https://www.bing.com/", "https://www.bing.com/search?q=");

    fun search(q: String) = queryUrl + URLEncoder.encode(q, "UTF-8")
}

class BrowserViewModel(private val c: AppContainer) : ViewModel() {
    val message = MutableStateFlow<String?>(null)

    /** Añade la página actual como lista IPTV si es un enlace M3U/M3U8. */
    fun addAsPlaylist(url: String) {
        viewModelScope.launch {
            message.value = "Añadiendo lista…"
            c.playlists.addFromUrl("", url, null, null)
                .onSuccess { message.value = "Lista añadida: $it elementos." }
                .onFailure { message.value = it.message }
        }
    }
}

/** Convierte lo escrito en una URL: si parece una dirección la abre, si no la busca. */
fun resolveInput(text: String, engine: SearchEngine): String {
    val t = text.trim()
    if (t.isEmpty()) return engine.home
    if (t.startsWith("http://", true) || t.startsWith("https://", true)) return t
    val looksLikeUrl = !t.contains(' ') && t.contains('.') && !t.endsWith('.')
    return if (looksLikeUrl) "https://$t" else engine.search(t)
}

private fun isPlaylistUrl(url: String): Boolean {
    val path = url.lowercase().substringBefore('?').substringBefore('#')
    return path.endsWith(".m3u") || path.endsWith(".m3u8") || url.contains("type=m3u", ignoreCase = true)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(vm: BrowserViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var engine by rememberSaveable { mutableStateOf(SearchEngine.DUCKDUCKGO) }
    var lastUrl by rememberSaveable { mutableStateOf(SearchEngine.DUCKDUCKGO.home) }
    var input by rememberSaveable { mutableStateOf("") }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var currentUrl by remember { mutableStateOf(lastUrl) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.message.value = null } }

    val webView = remember {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    val scheme = uri.scheme?.lowercase()
                    if (scheme == "http" || scheme == "https") return false
                    // Otros esquemas (intent:, mailto:, tel:…) se entregan a las apps del sistema.
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {
                    }
                    return true
                }

                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    url?.let { currentUrl = it; lastUrl = it }
                }

                override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                    url?.let { currentUrl = it; lastUrl = it }
                    canGoBack = view.canGoBack()
                    canGoForward = view.canGoForward()
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    progress = newProgress
                }
            }
            setDownloadListener { url, _, _, _, _ ->
                if (isPlaylistUrl(url)) {
                    vm.addAsPlaylist(url)
                } else {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {
                    }
                }
            }
            loadUrl(lastUrl)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    BackHandler(enabled = canGoBack) { webView.goBack() }

    fun go(text: String) {
        val url = resolveInput(text, engine)
        focus.clearFocus()
        webView.loadUrl(url)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                placeholder = { Text("Buscar con ${engine.label} o escribir dirección") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { go(input) }),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                IconButton(onClick = { webView.goBack() }, enabled = canGoBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
                }
                IconButton(onClick = { webView.goForward() }, enabled = canGoForward) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Adelante")
                }
                IconButton(onClick = { webView.reload() }) { Icon(Icons.Filled.Refresh, contentDescription = "Recargar") }
                IconButton(onClick = { input = ""; webView.loadUrl(engine.home) }) { Icon(Icons.Outlined.Home, contentDescription = "Inicio") }
                Spacer(Modifier.weight(1f))
                if (isPlaylistUrl(currentUrl)) {
                    IconButton(onClick = { vm.addAsPlaylist(currentUrl) }) {
                        Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, contentDescription = "Añadir como lista IPTV")
                    }
                }
                IconButton(onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
                    } catch (_: Exception) {
                    }
                }) { Icon(Icons.Outlined.OpenInBrowser, contentDescription = "Abrir en el navegador del sistema") }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SearchEngine.entries) { e ->
                    FilterChip(
                        selected = e == engine,
                        onClick = {
                            engine = e
                            if (input.isNotBlank() && !input.contains("://")) go(input) else webView.loadUrl(e.home)
                        },
                        label = { Text(e.label) }
                    )
                }
            }
            if (progress in 1..99) {
                LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            } else {
                Spacer(Modifier.height(8.dp))
            }
            AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
        }
    }
}
