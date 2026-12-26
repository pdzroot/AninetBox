package com.aninetbox.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aninetbox.android.core.AppContainer
import com.aninetbox.android.data.repository.AppSettings
import com.aninetbox.android.navigation.AppNavigation
import com.aninetbox.android.ui.theme.AninetBoxTheme

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("No AppContainer") }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        val container = (application as AninetBoxApp).container
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
            CompositionLocalProvider(LocalContainer provides container) {
                AninetBoxTheme(settings.amoled) { AppNavigation() }
            }
        }
    }
}
