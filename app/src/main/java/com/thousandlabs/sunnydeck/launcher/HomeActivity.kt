package com.thousandlabs.sunnydeck.launcher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.lifecycleScope
import com.thousandlabs.sunnydeck.data.Prefs
import com.thousandlabs.sunnydeck.floating.FloatingService
import com.thousandlabs.sunnydeck.ui.SunnyTheme
import com.thousandlabs.sunnydeck.widgets.SunnyWidgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max

/** État de l'écran d'accueil : disposition, widgets hébergés, réglages. */
class HomeController(private val act: HomeActivity) {
    val prefs = Prefs.get(act)
    val host = AppWidgetHost(act, HOST_ID)
    val mgr: AppWidgetManager = AppWidgetManager.getInstance(act)

    var layout by mutableStateOf(HomeLayout(1, emptyList(), emptyList()))
        private set
    var cols by mutableIntStateOf(4)
    var rows by mutableIntStateOf(6)
    var editMode by mutableStateOf(false)
    var gridPx by mutableStateOf(IntSize.Zero)
    var currentPage by mutableIntStateOf(0)
    var settingsTick by mutableIntStateOf(0)
    private var pendingId = -1

    fun reload() {
        cols = prefs.getInt(Prefs.COLUMNS, 4)
        rows = prefs.getInt(Prefs.GRID_ROWS, 6)
        val loaded = HomeStore.load(act) ?: HomeStore.initial(act, cols, rows)
        layout = LayoutOps.normalize(loaded, cols, rows)
        HomeStore.save(act, layout)
        settingsTick++
    }

    fun update(l: HomeLayout) {
        layout = LayoutOps.normalize(l, cols, rows)
        HomeStore.save(act, layout)
        Prefs.setList(prefs, Prefs.DOCK_APPS, layout.dock)
        Prefs.setList(prefs, Prefs.HOME_APPS, layout.items.filter { it.type == ItemType.APP }.map { it.app })
    }

    val locked: Boolean get() = prefs.getBoolean(Prefs.LOCK_LAYOUT, false)

    fun isOnHome(key: String): Boolean =
        layout.dock.contains(key) || layout.items.any { it.app == key || it.apps.contains(key) }

    /** Ajoute les applis récemment installées et retire celles qui ont été désinstallées. */
    fun syncApps(apps: List<AppEntry>) {
        if (apps.isEmpty()) return
        val keys = apps.map { it.key }
        val set = keys.toSet()
        val known = Prefs.list(prefs, Prefs.KNOWN_APPS).toSet()
        var l = layout
        if (known.isEmpty()) {
            if (l.dock.isEmpty()) l = l.copy(dock = AppRepo.defaultDock(act, apps))
        } else if (prefs.getBoolean(Prefs.AUTO_ADD, true)) {
            keys.filter { it !in known && !isOnHome(it) }.forEach { k ->
                l = LayoutOps.add(l, ItemType.APP, 1, 1, cols, rows, app = k, startPage = l.pages - 1)
            }
        }
        l = l.copy(
            items = l.items
                .filter { it.type != ItemType.APP || it.app in set }
                .map { if (it.type == ItemType.FOLDER) it.copy(apps = it.apps.filter { a -> a in set }) else it },
            dock = l.dock.filter { it in set },
        )
        if (l != layout) update(l)
        Prefs.setList(prefs, Prefs.KNOWN_APPS, keys)
    }

    fun addApp(key: String) {
        if (isOnHome(key)) {
            SystemActionsBridge.toast(act, "Cette application est déjà sur l'écran d'accueil.")
            return
        }
        update(LayoutOps.add(layout, ItemType.APP, 1, 1, cols, rows, app = key, startPage = currentPage))
        SystemActionsBridge.toast(act, "Ajoutée à l'écran d'accueil.")
    }

    fun addToDock(key: String) {
        if (layout.dock.contains(key)) return
        if (layout.dock.size >= 5) {
            SystemActionsBridge.toast(act, "Le dock contient déjà 5 applications.")
            return
        }
        update(layout.copy(dock = layout.dock + key))
    }

    fun addSunny(kind: String) {
        val (w, h) = SunnyKinds.size(kind, cols)
        update(LayoutOps.add(layout, ItemType.SUNNY, w, h, cols, rows, sunny = kind, startPage = currentPage))
    }

    fun remove(item: HomeItem) {
        if (item.type == ItemType.WIDGET) {
            try {
                host.deleteAppWidgetId(item.widgetId)
            } catch (t: Throwable) {
            }
        }
        update(layout.copy(items = layout.items.filter { it.id != item.id }))
    }

    // ------------------------------------------------------------ widgets des autres applis

    fun addSystemWidget(info: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId()
        pendingId = id
        val ok = try {
            mgr.bindAppWidgetIdIfAllowed(id, info.provider)
        } catch (t: Throwable) {
            false
        }
        if (ok) configure(id) else act.requestBind(id, info.provider)
    }

    fun onBindResult(ok: Boolean) {
        if (ok && pendingId != -1) configure(pendingId) else cancelPending()
    }

    private fun configure(id: Int) {
        val info = mgr.getAppWidgetInfo(id)
        if (info == null) {
            cancelPending()
            return
        }
        if (info.configure != null) {
            try {
                host.startAppWidgetConfigureActivityForResult(act, id, 0, REQ_CONFIGURE, null)
                return
            } catch (t: Throwable) {
            }
        }
        place(id)
    }

    fun onConfigureResult(ok: Boolean) {
        if (ok && pendingId != -1) place(pendingId) else cancelPending()
    }

    private fun place(id: Int) {
        val info = mgr.getAppWidgetInfo(id)
        val dm = act.resources.displayMetrics
        val cw = if (gridPx.width > 0) gridPx.width / cols else dm.widthPixels / cols
        val ch = if (gridPx.height > 0) gridPx.height / rows else (dm.heightPixels * 0.72f / rows).toInt()
        val w = if (info == null) 2 else ceil(info.minWidth.toFloat() / max(1, cw)).toInt()
        val h = if (info == null) 1 else ceil(info.minHeight.toFloat() / max(1, ch)).toInt()
        update(LayoutOps.add(layout, ItemType.WIDGET, max(1, w), max(1, h), cols, rows, widgetId = id, startPage = currentPage))
        pendingId = -1
    }

    private fun cancelPending() {
        if (pendingId != -1) {
            try {
                host.deleteAppWidgetId(pendingId)
            } catch (t: Throwable) {
            }
        }
        pendingId = -1
    }

    fun widgetView(ctx: android.content.Context, id: Int): View {
        val info = mgr.getAppWidgetInfo(id)
        if (info == null) {
            return TextView(ctx).apply {
                text = "Widget indisponible"
                setTextColor(0xFFF5EBDD.toInt())
            }
        }
        return host.createView(ctx, id, info).apply { setAppWidget(id, info) }
    }

    companion object {
        const val HOST_ID = 2048
        const val REQ_CONFIGURE = 3001
    }
}

private object SystemActionsBridge {
    fun toast(ctx: android.content.Context, t: String) = com.thousandlabs.sunnydeck.data.SystemActions.toast(ctx, t)
}

/** Écran d'accueil Sunny Deck (remplace l'accueil HiOS quand il est choisi). */
class HomeActivity : ComponentActivity() {
    lateinit var controller: HomeController
    private val apps = mutableStateOf<List<AppEntry>>(emptyList())
    private val drawerOpen = mutableStateOf(false)
    private val homeTick = mutableIntStateOf(0)

    private val bindLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        controller.onBindResult(r.resultCode == RESULT_OK)
    }

    fun requestBind(id: Int, provider: ComponentName) {
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
        try {
            bindLauncher.launch(intent)
        } catch (t: Throwable) {
            controller.onBindResult(false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        controller = HomeController(this)
        controller.reload()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    drawerOpen.value -> drawerOpen.value = false
                    controller.editMode -> controller.editMode = false
                    !com.thousandlabs.sunnydeck.data.SystemActions.isDefaultHome(this@HomeActivity) -> finish()
                }
            }
        })
        setContent {
            SunnyTheme {
                HomeScreen(
                    c = controller,
                    apps = apps.value,
                    drawerOpen = drawerOpen.value,
                    setDrawer = { drawerOpen.value = it },
                    homeTick = homeTick.intValue,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        try {
            controller.host.startListening()
        } catch (t: Throwable) {
        }
    }

    override fun onStop() {
        super.onStop()
        try {
            controller.host.stopListening()
        } catch (t: Throwable) {
        }
    }

    override fun onResume() {
        super.onResume()
        controller.reload()
        lifecycleScope.launch {
            val list = withContext(Dispatchers.IO) { AppRepo.load(this@HomeActivity) }
            apps.value = list
            controller.syncApps(list)
        }
        SunnyWidgets.updateAll(this)
        val prefs = Prefs.get(this)
        if (prefs.getBoolean(Prefs.FLOATING_ON, false) && !FloatingService.running &&
            android.provider.Settings.canDrawOverlays(this)
        ) {
            try {
                FloatingService.start(this)
            } catch (t: Throwable) {
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val wasIdle = !drawerOpen.value && !controller.editMode
        drawerOpen.value = false
        controller.editMode = false
        if (wasIdle) homeTick.intValue++
    }

    @Deprecated("Résultat de configuration des widgets")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == HomeController.REQ_CONFIGURE) controller.onConfigureResult(resultCode == RESULT_OK)
    }
}
