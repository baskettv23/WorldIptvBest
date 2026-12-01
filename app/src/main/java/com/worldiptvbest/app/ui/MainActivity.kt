package com.worldiptvbest.app.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.worldiptvbest.app.WorldApp
import com.worldiptvbest.app.data.settings.AppSettings
import com.worldiptvbest.app.data.settings.ThemeMode
import com.worldiptvbest.app.ui.navigation.AppRoot
import com.worldiptvbest.app.ui.screens.splash.SplashIntro
import com.worldiptvbest.app.ui.screens.profiles.ProfilesScreen
import com.worldiptvbest.app.ui.theme.WorldTheme

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as WorldApp).container
        val firstLaunch = savedInstanceState == null

        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null as AppSettings?)
            WorldTheme(themeMode = settings?.themeMode ?: ThemeMode.DARK) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    var showIntro by rememberSaveable { mutableStateOf(firstLaunch) }
                    // «¿Quién está viendo?» al abrir la app cuando hay más de un perfil.
                    var profilePicked by rememberSaveable { mutableStateOf(!firstLaunch) }
                    val profiles by container.profiles.profiles.collectAsStateWithLifecycle(initialValue = null)
                    when {
                        showIntro -> SplashIntro(onFinished = { showIntro = false })
                        !profilePicked && profiles == null -> Unit
                        !profilePicked && (profiles?.size ?: 0) > 1 -> ProfilesScreen(onPicked = { profilePicked = true })
                        else -> AppRoot(container, settings)
                    }
                }
            }
        }
    }
}
