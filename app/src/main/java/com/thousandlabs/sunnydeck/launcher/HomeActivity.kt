package com.thousandlabs.sunnydeck.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import com.thousandlabs.sunnydeck.ui.SunnyTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Écran d'accueil Sunny Deck (remplace l'accueil HiOS quand il est choisi). */
class HomeActivity : ComponentActivity() {
    private val apps = mutableStateOf<List<AppEntry>>(emptyList())
    private val refresh = mutableIntStateOf(0)
    private val drawerOpen = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                drawerOpen.value = false
            }
        })
        setContent {
            SunnyTheme {
                HomeScreen(
                    apps = apps.value,
                    refresh = refresh.intValue,
                    drawerOpen = drawerOpen.value,
                    setDrawer = { drawerOpen.value = it },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh.intValue++
        com.thousandlabs.sunnydeck.widgets.SunnyWidgets.updateAll(this)
        val prefs = com.thousandlabs.sunnydeck.data.Prefs.get(this)
        if (prefs.getBoolean(com.thousandlabs.sunnydeck.data.Prefs.FLOATING_ON, false) &&
            !com.thousandlabs.sunnydeck.floating.FloatingService.running &&
            android.provider.Settings.canDrawOverlays(this)
        ) {
            try {
                com.thousandlabs.sunnydeck.floating.FloatingService.start(this)
            } catch (t: Throwable) {
            }
        }
        lifecycleScope.launch {
            apps.value = withContext(Dispatchers.IO) { AppRepo.load(this@HomeActivity) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        drawerOpen.value = false
    }
}
