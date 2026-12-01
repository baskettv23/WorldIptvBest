package com.worldiptvbest.app.ui.screens.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worldiptvbest.app.R
import com.worldiptvbest.app.ui.components.LogoMark
import com.worldiptvbest.app.ui.theme.WibColors
import kotlinx.coroutines.launch

/** Animación de bienvenida: logo con ondas de transmisión. */
@Composable
fun SplashIntro(onFinished: () -> Unit) {
    val scale = remember { Animatable(0.6f) }
    val alpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val waves = rememberInfiniteTransition(label = "waves")
    val wave by waves.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "wave"
    )

    LaunchedEffect(Unit) {
        launch { alpha.animateTo(1f, tween(500)) }
        scale.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
        textAlpha.animateTo(1f, tween(450))
        kotlinx.coroutines.delay(650)
        onFinished()
    }

    Box(Modifier.fillMaxSize().background(WibColors.Black), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(320.dp)) {
            for (i in 0 until 3) {
                val p = (wave + i / 3f) % 1f
                drawCircle(
                    brush = WibColors.brandGradient,
                    radius = size.minDimension / 2f * (0.35f + p * 0.65f),
                    alpha = (1f - p) * 0.45f,
                    style = Stroke(width = 3.dp.toPx())
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LogoMark(132.dp, Modifier.scale(scale.value).alpha(alpha.value))
            Spacer(Modifier.height(18.dp))
            Text(
                stringResource(R.string.app_name),
                color = WibColors.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 3.sp,
                modifier = Modifier.alpha(textAlpha.value)
            )
            Text(
                "IPTV · TMDB · Premium",
                color = WibColors.ElectricBlueLight,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.alpha(textAlpha.value)
            )
        }
    }
}
