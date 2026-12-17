@file:OptIn(ExperimentalFoundationApi::class)

package com.thousandlabs.sunnydeck.launcher

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewWeek
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thousandlabs.sunnydeck.MainActivity
import com.thousandlabs.sunnydeck.data.Prefs
import com.thousandlabs.sunnydeck.data.SystemActions
import com.thousandlabs.sunnydeck.ui.SunnyColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TextShadow = Shadow(Color(0xAA000000), Offset(0f, 2f), 8f)

class AppMenu(
    val isHome: (AppEntry) -> Boolean,
    val isDock: (AppEntry) -> Boolean,
    val toggleHome: (AppEntry) -> Unit,
    val toggleDock: (AppEntry) -> Unit,
)

@Composable
fun HomeScreen(
    apps: List<AppEntry>,
    refresh: Int,
    drawerOpen: Boolean,
    setDrawer: (Boolean) -> Unit,
) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    var homeKeys by remember(refresh) { mutableStateOf(Prefs.list(prefs, Prefs.HOME_APPS)) }
    var dockKeys by remember(refresh) { mutableStateOf(Prefs.list(prefs, Prefs.DOCK_APPS)) }
    val columns = remember(refresh) { prefs.getInt(Prefs.COLUMNS, 4) }
    val showClock = remember(refresh) { prefs.getBoolean(Prefs.SHOW_CLOCK, true) }
    val iconStyle = remember(refresh) { prefs.getInt(Prefs.ICON_STYLE, 1) }
    val swipeNotif = remember(refresh) { prefs.getBoolean(Prefs.SWIPE_DOWN_NOTIF, true) }
    val byKey = remember(apps) { apps.associateBy { it.key } }

    LaunchedEffect(apps) {
        if (apps.isNotEmpty() && !prefs.contains(Prefs.DOCK_APPS)) {
            val dock = AppRepo.defaultDock(ctx, apps)
            Prefs.setList(prefs, Prefs.DOCK_APPS, dock)
            dockKeys = dock
        }
    }

    val menu = AppMenu(
        isHome = { it.key in homeKeys },
        isDock = { it.key in dockKeys },
        toggleHome = { e ->
            val l = if (e.key in homeKeys) homeKeys - e.key else homeKeys + e.key
            homeKeys = l
            Prefs.setList(prefs, Prefs.HOME_APPS, l)
        },
        toggleDock = { e ->
            if (e.key in dockKeys) {
                dockKeys = dockKeys - e.key
            } else if (dockKeys.size >= 5) {
                SystemActions.toast(ctx, "Le dock contient déjà 5 applications.")
            } else {
                dockKeys = dockKeys + e.key
            }
            Prefs.setList(prefs, Prefs.DOCK_APPS, dockKeys)
        },
    )

    var homeMenu by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0x33000000), Color.Transparent, Color(0x66000000))))
            .pointerInput(swipeNotif, drawerOpen) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (drawerOpen) Unit
                        else if (total < -120f) setDrawer(true)
                        else if (total > 120f && swipeNotif) SystemActions.expandNotifications(ctx)
                    },
                ) { _, dy -> total += dy }
            }
            .pointerInput(Unit) {
                detectTapGestures(onLongPress = { homeMenu = true })
            }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 12.dp)
        ) {
            if (showClock) ClockHeader()
            HomeCards(refresh)
            Spacer(Modifier.weight(1f))
            val homeApps = homeKeys.mapNotNull { byKey[it] }
            if (homeApps.isEmpty()) {
                Text(
                    "Glissez vers le haut pour voir vos applications.\nAppui long sur une application pour l'ajouter ici.",
                    color = Color.White.copy(alpha = 0.8f),
                    style = TextStyle(fontSize = 13.sp, shadow = TextShadow, textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                )
            } else {
                AppGrid(homeApps, columns, iconStyle, menu)
            }
            Spacer(Modifier.height(8.dp))
            Icon(
                Icons.Outlined.KeyboardArrowUp,
                contentDescription = "Ouvrir la liste des applications",
                tint = SunnyColors.Gold,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clip(CircleShape)
                    .clickable { setDrawer(true) }
                    .padding(4.dp)
                    .size(28.dp),
            )
            Dock(dockKeys.mapNotNull { byKey[it] }, iconStyle, menu)
        }

        Box(Modifier.align(Alignment.Center)) {
            DropdownMenu(expanded = homeMenu, onDismissRequest = { homeMenu = false }) {
                DropdownMenuItem(
                    text = { Text("Réglages Sunny Deck") },
                    leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                    onClick = {
                        homeMenu = false
                        SystemActions.start(ctx, Intent(ctx, MainActivity::class.java))
                    },
                )
                DropdownMenuItem(
                    text = { Text("Fond d'écran animé") },
                    leadingIcon = { Icon(Icons.Outlined.Wallpaper, null) },
                    onClick = {
                        homeMenu = false
                        SystemActions.start(
                            ctx,
                            Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, "wallpaper")
                        )
                    },
                )
                DropdownMenuItem(
                    text = { Text("Fonds d'écran du téléphone") },
                    leadingIcon = { Icon(Icons.Outlined.Home, null) },
                    onClick = {
                        homeMenu = false
                        SystemActions.openSystemWallpapers(ctx)
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = drawerOpen,
            enter = slideInVertically { it / 3 } + fadeIn(),
            exit = slideOutVertically { it / 3 } + fadeOut(),
        ) {
            AppDrawer(apps, columns, iconStyle, menu, onClose = { setDrawer(false) })
        }
    }
}

@Composable
private fun ClockHeader() {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000L - now % 60_000L + 50L)
        }
    }
    val time = remember(now) { SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(now)) }
    val date = remember(now) {
        SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(Date(now)).replaceFirstChar { it.uppercase() }
    }
    Column(
        Modifier
            .padding(top = 32.dp, start = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { SystemActions.openAlarms(ctx) }
            .padding(8.dp)
    ) {
        Text(
            time,
            color = Color.White,
            style = TextStyle(fontSize = 64.sp, fontWeight = FontWeight.Light, shadow = TextShadow),
        )
        Text(
            date,
            color = SunnyColors.Gold,
            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, shadow = TextShadow),
        )
    }
}

@Composable
private fun AppGrid(list: List<AppEntry>, columns: Int, style: Int, menu: AppMenu) {
    Column {
        list.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { AppIcon(it, style, menu, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Dock(list: List<AppEntry>, style: Int, menu: AppMenu) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 8.dp)
            .clip(shape)
            .background(Color(0x66000000))
            .border(1.dp, SunnyColors.Gold.copy(alpha = 0.45f), shape)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (list.isEmpty()) {
            Text(
                "Appui long sur une application pour l'ajouter au dock",
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
        } else {
            list.forEach { AppIcon(it, style, menu, Modifier.weight(1f), showLabel = false) }
        }
    }
}

@Composable
private fun AppDrawer(
    apps: List<AppEntry>,
    columns: Int,
    style: Int,
    menu: AppMenu,
    onClose: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val q = query.trim()
        if (q.isEmpty()) apps else apps.filter { it.label.contains(q, ignoreCase = true) }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(SunnyColors.Navy.copy(alpha = 0.95f))
            .systemBarsPadding()
            .padding(horizontal = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.pointerInput(Unit) {
                detectVerticalDragGestures { _, dy -> if (dy > 20f) onClose() }
            },
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                placeholder = { Text("Rechercher une application") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
            )
            IconButton(onClick = onClose) {
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Fermer", tint = SunnyColors.Gold)
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(filtered, key = { it.key }) { AppIcon(it, style, menu) }
        }
    }
}

@Composable
private fun AppIcon(
    entry: AppEntry,
    style: Int,
    menu: AppMenu,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val icon by produceState(IconCache.peek(entry.key), entry.key) {
        if (value == null) value = withContext(Dispatchers.IO) { IconCache.load(ctx, entry) }
    }
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(
                    onClick = { launch(ctx, entry) },
                    onLongClick = { open = true },
                )
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            IconFrame(icon, style, 52.dp)
            if (showLabel) {
                Text(
                    entry.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = Color.White,
                    style = TextStyle(fontSize = 12.sp, shadow = TextShadow, textAlign = TextAlign.Center),
                    modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp),
                )
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(if (menu.isHome(entry)) "Retirer de l'accueil" else "Ajouter à l'accueil") },
                leadingIcon = { Icon(Icons.Outlined.Home, null) },
                onClick = { open = false; menu.toggleHome(entry) },
            )
            DropdownMenuItem(
                text = { Text(if (menu.isDock(entry)) "Retirer du dock" else "Ajouter au dock") },
                leadingIcon = { Icon(Icons.Outlined.ViewWeek, null) },
                onClick = { open = false; menu.toggleDock(entry) },
            )
            DropdownMenuItem(
                text = { Text("Informations sur l'appli") },
                leadingIcon = { Icon(Icons.Outlined.Info, null) },
                onClick = { open = false; SystemActions.openAppDetails(ctx, entry.pkg) },
            )
            if (entry.pkg != ctx.packageName) {
                DropdownMenuItem(
                    text = { Text("Désinstaller") },
                    leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                    onClick = { open = false; SystemActions.uninstall(ctx, entry.pkg) },
                )
            }
        }
    }
}

@Composable
private fun IconFrame(icon: ImageBitmap?, style: Int, size: Dp) {
    if (style == 1) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(SunnyColors.Navy)
                .border(2.dp, SunnyColors.Gold, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(size * 0.7f))
        }
    } else {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.fillMaxSize())
        }
    }
}

private fun launch(ctx: Context, entry: AppEntry) {
    val intent = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setComponent(entry.component)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    if (!SystemActions.start(ctx, intent)) SystemActions.toast(ctx, "Impossible d'ouvrir ${entry.label}.")
}

@Composable
private fun HomeCards(refresh: Int) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    val showBattery = remember(refresh) { prefs.getBoolean(Prefs.CARD_BATTERY, true) }
    val showQuote = remember(refresh) { prefs.getBoolean(Prefs.CARD_QUOTE, true) }
    val showNote = remember(refresh) { prefs.getBoolean(Prefs.CARD_NOTE, false) }
    var quoteTick by remember { mutableStateOf(0) }
    val quote = remember(refresh, quoteTick) { com.thousandlabs.sunnydeck.data.Quotes.current(ctx) }
    val note = remember(refresh) { prefs.getString(Prefs.NOTE_TEXT, "") ?: "" }
    val battery = remember(refresh) {
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
        bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100) to bm.isCharging
    }
    val shape = RoundedCornerShape(18.dp)
    val card = Modifier
        .fillMaxWidth()
        .padding(top = 8.dp)
        .clip(shape)
        .background(Color(0x8C0B1E3A))
        .border(1.dp, SunnyColors.Gold.copy(alpha = 0.4f), shape)
    Column(Modifier.padding(horizontal = 4.dp)) {
        if (showBattery) {
            Row(card.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.BatteryChargingFull, null, tint = SunnyColors.Gold, modifier = Modifier.size(20.dp))
                Text(
                    "  ${battery.first} %",
                    color = Color.White,
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                )
                Text(
                    if (battery.second) "  ·  En charge" else "  ·  Sur batterie",
                    color = SunnyColors.Muted,
                    style = TextStyle(fontSize = 13.sp),
                )
            }
        }
        if (showQuote) {
            Column(card.clickable { com.thousandlabs.sunnydeck.data.Quotes.next(ctx); quoteTick++ }.padding(14.dp)) {
                Text("ESPRIT PIRATE", color = SunnyColors.Gold, style = TextStyle(fontSize = 11.sp, letterSpacing = 1.2.sp))
                Text(quote, color = Color.White, style = TextStyle(fontSize = 15.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic))
            }
        }
        if (showNote) {
            Column(
                card.clickable { SystemActions.start(ctx, Intent(ctx, com.thousandlabs.sunnydeck.NoteActivity::class.java)) }
                    .padding(14.dp)
            ) {
                Text("NOTE", color = SunnyColors.Gold, style = TextStyle(fontSize = 11.sp, letterSpacing = 1.2.sp))
                Text(note.ifBlank { "Touchez pour écrire une note." }, color = Color.White, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
