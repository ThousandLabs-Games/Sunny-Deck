@file:OptIn(ExperimentalMaterial3Api::class)

package com.thousandlabs.sunnydeck

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.thousandlabs.sunnydeck.data.Updater
import com.thousandlabs.sunnydeck.ui.AboutScreen
import com.thousandlabs.sunnydeck.ui.BackgroundScreen
import com.thousandlabs.sunnydeck.ui.BackupScreen
import com.thousandlabs.sunnydeck.ui.GuideScreen
import com.thousandlabs.sunnydeck.ui.HubScreen
import com.thousandlabs.sunnydeck.ui.LauncherScreen
import com.thousandlabs.sunnydeck.ui.NewsScreen
import com.thousandlabs.sunnydeck.ui.SunnyColors
import com.thousandlabs.sunnydeck.ui.SunnyTheme
import com.thousandlabs.sunnydeck.ui.WallpaperScreen
import com.thousandlabs.sunnydeck.ui.WidgetsScreen
import com.thousandlabs.sunnydeck.ui.GboardScreen
import com.thousandlabs.sunnydeck.ui.FloatingScreen

enum class Screen(val title: String) {
    HUB("Sunny Deck"),
    LAUNCHER("Écran d'accueil et icônes"),
    WALLPAPER("Fond d'écran animé"),
    WIDGETS("Widgets"),
    KEYBOARD("Thèmes de clavier"),
    FLOATING("Éléments flottants"),
    BACKGROUND("Fonctionnement en arrière-plan"),
    BACKUP("Sauvegarde"),
    GUIDE("Comment faire"),
    NEWS("Nouveautés"),
    ABOUT("À propos"),
}

class MainActivity : ComponentActivity() {
    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val start = when (intent?.getStringExtra(EXTRA_SCREEN)) {
            "wallpaper" -> Screen.WALLPAPER
            "launcher" -> Screen.LAUNCHER
            else -> Screen.HUB
        }
        setContent {
            SunnyTheme {
                SunnyApp(start, resumeTick.intValue)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.intValue++
        com.thousandlabs.sunnydeck.widgets.SunnyWidgets.updateAll(this)
    }

    companion object {
        const val EXTRA_SCREEN = "screen"
    }
}

@Composable
private fun SunnyApp(start: Screen, tick: Int) {
    var screen by rememberSaveable { mutableStateOf(start) }
    val updater = remember { Updater() }
    LaunchedEffect(Unit) { updater.check() }
    BackHandler(enabled = screen != Screen.HUB) { screen = Screen.HUB }

    Scaffold(
        containerColor = SunnyColors.Navy,
        topBar = {
            TopAppBar(
                title = { Text(screen.title) },
                navigationIcon = {
                    if (screen != Screen.HUB) {
                        IconButton(onClick = { screen = Screen.HUB }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Retour")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SunnyColors.Navy,
                    titleContentColor = SunnyColors.Cream,
                    navigationIconContentColor = SunnyColors.Gold,
                ),
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (screen) {
                Screen.HUB -> HubScreen(tick, updater) { screen = it }
                Screen.LAUNCHER -> LauncherScreen(tick)
                Screen.WALLPAPER -> WallpaperScreen(tick)
                Screen.WIDGETS -> WidgetsScreen()
                Screen.KEYBOARD -> GboardScreen()
                Screen.FLOATING -> FloatingScreen(tick)
                Screen.BACKGROUND -> BackgroundScreen(tick)
                Screen.BACKUP -> BackupScreen()
                Screen.GUIDE -> GuideScreen()
                Screen.NEWS -> NewsScreen()
                Screen.ABOUT -> AboutScreen(updater)
            }
        }
    }
}
