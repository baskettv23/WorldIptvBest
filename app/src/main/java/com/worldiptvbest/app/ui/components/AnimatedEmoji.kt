package com.worldiptvbest.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import coil.compose.SubcomposeAsyncImage

/**
 * Emoji animado estilo Telegram usando Noto Animated Emoji de Google (licencia CC BY 4.0).
 * Si un emoji no tiene versión animada o no hay conexión, se muestra el emoji normal.
 */
object NotoEmoji {
    fun animatedUrl(emoji: String): String {
        val code = emoji.codePoints().toArray()
            .filter { it != 0xFE0F }
            .joinToString("_") { Integer.toHexString(it) }
        return "https://fonts.gstatic.com/s/e/notoemoji/latest/$code/512.webp"
    }
}

@Composable
fun AnimatedEmoji(emoji: String, size: Dp, modifier: Modifier = Modifier) {
    val url = remember(emoji) { NotoEmoji.animatedUrl(emoji) }
    val fontSize = with(LocalDensity.current) { (size * 0.82f).toSp() }
    val fallback: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(emoji, fontSize = fontSize) }
    }
    SubcomposeAsyncImage(
        model = url,
        contentDescription = emoji,
        modifier = modifier.size(size),
        loading = { fallback() },
        error = { fallback() }
    )
}
