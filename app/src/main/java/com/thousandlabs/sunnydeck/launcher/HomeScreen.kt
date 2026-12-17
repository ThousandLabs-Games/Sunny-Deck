package com.thousandlabs.sunnydeck.launcher

import android.app.WallpaperManager
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SouthEast
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.thousandlabs.sunnydeck.MainActivity
import com.thousandlabs.sunnydeck.data.Prefs
import com.thousandlabs.sunnydeck.data.SystemActions
import com.thousandlabs.sunnydeck.ui.SunnyColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.roundToInt

/** Ce que l'on fait glisser : un élément de la grille ou une appli du dock. */
private class Dragging(val item: HomeItem?, val dockKey: String?)

@Composable
fun HomeScreen(
    c: HomeController,
    apps: List<AppEntry>,
    drawerOpen: Boolean,
    setDrawer: (Boolean) -> Unit,
    homeTick: Int,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val prefs = c.prefs
    val layout = c.layout
    val byKey = remember(apps) { apps.associateBy { it.key } }

    val look = remember(c.settingsTick) {
        IconLook(
            style = prefs.getInt(Prefs.ICON_STYLE, 0),
            size = when (prefs.getInt(Prefs.ICON_SIZE, 1)) { 0 -> 46.dp; 2 -> 60.dp; else -> 54.dp },
            labels = prefs.getBoolean(Prefs.SHOW_LABELS, true),
            badges = prefs.getBoolean(Prefs.BADGES, true),
        )
    }
    val swipeNotif = remember(c.settingsTick) { prefs.getBoolean(Prefs.SWIPE_DOWN_NOTIF, true) }
    val doubleTapLock = remember(c.settingsTick) { prefs.getBoolean(Prefs.DOUBLE_TAP_LOCK, false) }

    var dragging by remember { mutableStateOf<Dragging?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var gridBounds by remember { mutableStateOf(Rect.Zero) }
    var dockBounds by remember { mutableStateOf(Rect.Zero) }
    var rootWidth by remember { mutableStateOf(0f) }
    var menuKey by remember { mutableStateOf<String?>(null) }
    var openFolder by remember { mutableStateOf<Long?>(null) }
    var pickerOpen by remember { mutableStateOf(false) }

    val extraPage = c.editMode || dragging != null
    val pagerState = rememberPagerState { layout.pages + if (extraPage) 1 else 0 }
    val canEdit = !c.locked

    LaunchedEffect(homeTick) { if (homeTick > 0) pagerState.animateScrollToPage(0) }
    LaunchedEffect(pagerState) { snapshotFlow { pagerState.currentPage }.collect { c.currentPage = it } }
    // Le fond d'écran suit le défilement des pages (si l'option est active).
    LaunchedEffect(pagerState, layout.pages) {
        snapshotFlow { pagerState.currentPage + pagerState.currentPageOffsetFraction }.collect { pos ->
            try {
                val wm = WallpaperManager.getInstance(ctx)
                val n = layout.pages
                val step = if (n > 1) 1f / (n - 1) else 0f
                wm.setWallpaperOffsetSteps(step, 1f)
                wm.setWallpaperOffsets(view.windowToken, if (n > 1) (pos / (n - 1)).coerceIn(0f, 1f) else 0.5f, 0.5f)
            } catch (t: Throwable) {
            }
        }
    }
    // Changement de page en approchant le bord pendant un déplacement.
    LaunchedEffect(dragging) {
        val edge = with(density) { 36.dp.toPx() }
        while (dragging != null) {
            val x = dragPos.x
            val dir = when {
                x < edge -> -1
                rootWidth > 0 && x > rootWidth - edge -> 1
                else -> 0
            }
            if (dir != 0) {
                delay(550)
                val again = if (dir < 0) dragPos.x < edge else dragPos.x > rootWidth - edge
                val target = pagerState.currentPage + dir
                if (dragging != null && again && target >= 0 && target < pagerState.pageCount) {
                    pagerState.animateScrollToPage(target)
                    delay(300)
                }
            } else {
                delay(80)
            }
        }
    }

    fun drop(d: Dragging, pos: Offset) {
        val page = pagerState.currentPage
        val l = c.layout
        val draggedKey = d.dockKey ?: d.item?.takeIf { it.type == ItemType.APP }?.app
        // Dépôt dans le dock.
        if (dockBounds.contains(pos) && draggedKey != null) {
            val cell = dockBounds.width / 5f
            val idx = floor((pos.x - dockBounds.left) / cell).toInt().coerceIn(0, 4)
            val without = l.dock - draggedKey
            if (d.dockKey == null && without.size >= 5) {
                SystemActions.toast(ctx, "Le dock contient déjà 5 applications.")
                return
            }
            val newDock = without.toMutableList().apply { add(idx.coerceAtMost(size), draggedKey) }
            c.update(l.copy(dock = newDock, items = if (d.item != null) l.items.filter { it.id != d.item.id } else l.items))
            return
        }
        if (!gridBounds.contains(pos)) return
        val cw = gridBounds.width / c.cols
        val ch = gridBounds.height / c.rows
        val cx = floor((pos.x - gridBounds.left) / cw).toInt().coerceIn(0, c.cols - 1)
        val cy = floor((pos.y - gridBounds.top) / ch).toInt().coerceIn(0, c.rows - 1)
        val item = d.item
        if (draggedKey != null) {
            val except = item?.id ?: -1L
            val occupant = LayoutOps.itemAt(l, page, cx, cy, except)
            val baseItems = if (item != null) l.items.filter { it.id != item.id } else l.items
            val baseDock = if (d.dockKey != null) l.dock - d.dockKey else l.dock
            when {
                occupant == null -> {
                    val moved = item?.copy(page = page, x = cx, y = cy)
                        ?: HomeItem(LayoutOps.newId(), ItemType.APP, page, cx, cy, app = draggedKey)
                    c.update(l.copy(items = baseItems + moved, dock = baseDock))
                }
                occupant.type == ItemType.APP -> {
                    val folder = occupant.copy(
                        id = LayoutOps.newId(), type = ItemType.FOLDER, app = "",
                        apps = listOf(occupant.app, draggedKey), name = "Dossier",
                    )
                    c.update(l.copy(items = baseItems.filter { it.id != occupant.id } + folder, dock = baseDock))
                }
                occupant.type == ItemType.FOLDER -> {
                    val folder = occupant.copy(apps = (occupant.apps + draggedKey).distinct())
                    c.update(l.copy(items = baseItems.map { if (it.id == occupant.id) folder else it }, dock = baseDock))
                }
            }
            return
        }
        if (item != null) {
            val tx = (cx - (item.w - 1) / 2).coerceIn(0, c.cols - item.w)
            val ty = (cy - (item.h - 1) / 2).coerceIn(0, c.rows - item.h)
            if (LayoutOps.fits(l, page, tx, ty, item.w, item.h, c.cols, c.rows, item.id)) {
                c.update(l.copy(items = l.items.map { if (it.id == item.id) it.copy(page = page, x = tx, y = ty) else it }))
            }
        }
    }

    // Démarre le déplacement d'un élément à partir de sa position à l'écran.
    fun startDrag(d: Dragging, origin: Offset, local: Offset) {
        dragging = d
        dragPos = origin + local
        menuKey = null
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x1A000000))
            .onGloballyPositioned { rootWidth = it.size.width.toFloat() }
    ) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            if (c.editMode) EditBar(
                onDone = { c.editMode = false },
                onWidgets = { pickerOpen = true },
                onWallpaper = { SystemActions.start(ctx, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, "wallpaper")) },
                onSettings = { SystemActions.start(ctx, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, "launcher")) },
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onGloballyPositioned {
                        gridBounds = it.boundsInRoot()
                        c.gridPx = IntSize(it.size.width, it.size.height)
                    }
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 6,
                    userScrollEnabled = dragging == null,
                    key = { it },
                ) { page ->
                    BoxWithConstraints(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(doubleTapLock, canEdit) {
                                detectTapGestures(
                                    onDoubleTap = { if (doubleTapLock && !LockService.lock()) LockService.openSettings(ctx) },
                                    onLongPress = { if (canEdit) c.editMode = true else SystemActions.toast(ctx, "La disposition est verrouillée.") },
                                )
                            }
                            .pointerInput(swipeNotif) {
                                var total = 0f
                                detectVerticalDragGestures(
                                    onDragStart = { total = 0f },
                                    onDragEnd = {
                                        if (total < -120f) setDrawer(true)
                                        else if (total > 120f && swipeNotif) SystemActions.expandNotifications(ctx)
                                    },
                                ) { _, dy -> total += dy }
                            }
                            .pointerInput(canEdit) {
                                // Pincer l'écran ouvre le mode édition.
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    var startDist = 0f
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val pressed = ev.changes.filter { it.pressed }
                                        if (pressed.isEmpty()) break
                                        if (pressed.size >= 2) {
                                            val d = (pressed[0].position - pressed[1].position).getDistance()
                                            if (startDist == 0f) startDist = d
                                            else if (canEdit && d < startDist * 0.7f) {
                                                c.editMode = true
                                                break
                                            }
                                        }
                                    }
                                }
                            }
                    ) {
                        val cw = maxWidth / c.cols
                        val ch = maxHeight / c.rows
                        if (c.editMode || dragging != null) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .padding(4.dp)
                                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                            )
                        }
                        layout.items.filter { it.page == page }.forEach { item ->
                            key(item.id) {
                                var origin by remember { mutableStateOf(Offset.Zero) }
                                val isDragged = dragging?.item?.id == item.id
                                Box(
                                    Modifier
                                        .offset(cw * item.x, ch * item.y)
                                        .size(cw * item.w, ch * item.h)
                                        .onGloballyPositioned { origin = it.positionInRoot() }
                                ) {
                                    if (!isDragged) {
                                        HomeItemView(
                                            c = c, item = item, byKey = byKey, look = look, canEdit = canEdit,
                                            menuOpen = menuKey == "i${item.id}",
                                            onMenu = { menuKey = if (it) "i${item.id}" else null },
                                            onOpenFolder = { openFolder = item.id },
                                            onDragStart = { local -> startDrag(Dragging(item, null), origin, local) },
                                            onDrag = { delta -> dragPos += delta },
                                            onDragEnd = { moved ->
                                                val d = dragging
                                                dragging = null
                                                if (moved && d != null) drop(d, dragPos)
                                            },
                                            cellW = with(density) { cw.toPx() },
                                            cellH = with(density) { ch.toPx() },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            PageDots(pagerState.pageCount, pagerState.currentPage)
            Icon(
                Icons.Outlined.KeyboardArrowUp,
                contentDescription = "Ouvrir la liste des applications",
                tint = Color.White.copy(alpha = 0.8f),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clip(CircleShape)
                    .clickable { setDrawer(true) }
                    .padding(2.dp)
                    .size(22.dp),
            )
            // Dock
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .onGloballyPositioned { dockBounds = it.boundsInRoot() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val dockApps = layout.dock.mapNotNull { byKey[it] }
                if (dockApps.isEmpty()) {
                    Text(
                        "Faites glisser une application ici",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )
                }
                dockApps.forEach { app -> key(app.key) {
                    var origin by remember(app.key) { mutableStateOf(Offset.Zero) }
                    val mk = "d${app.key}"
                    Box(
                        Modifier
                            .weight(1f)
                            .onGloballyPositioned { origin = it.positionInRoot() }
                            .iconGestures(
                                key = app.key,
                                canDrag = canEdit,
                                onTap = { launchApp(ctx, app) },
                                onLongPress = { menuKey = mk },
                                onDragStart = { startDrag(Dragging(null, app.key), origin, it) },
                                onDrag = { dragPos += it },
                                onDragEnd = { moved ->
                                    val d = dragging
                                    dragging = null
                                    if (moved && d != null) drop(d, dragPos)
                                },
                            )
                    ) {
                        if (dragging?.dockKey != app.key) AppIconBody(app, look, showLabel = false)
                        AppMenu(
                            expanded = menuKey == mk,
                            app = app,
                            onDismiss = { menuKey = null },
                            extra = listOfNotNull(
                                if (canEdit) MenuAction("Retirer du dock", Icons.Outlined.RemoveCircleOutline) {
                                    c.update(c.layout.copy(dock = c.layout.dock - app.key))
                                } else null,
                            ),
                        )
                    }
                } }
                if (dockApps.isNotEmpty()) repeat(5 - dockApps.size.coerceAtMost(5)) { Spacer(Modifier.weight(1f)) }
            }
        }

        // Icône qui suit le doigt pendant un déplacement.
        val d = dragging
        if (d != null) {
            val app = d.dockKey?.let { byKey[it] } ?: d.item?.takeIf { it.type == ItemType.APP }?.let { byKey[it.app] }
            val half = with(density) { (look.size / 2).toPx() }
            Box(
                Modifier
                    .offset { IntOffset((dragPos.x - half).roundToInt(), (dragPos.y - half).roundToInt()) }
                    .size(look.size)
            ) {
                when {
                    app != null -> IconFrame(rememberIcon(ctx, app), look.style, look.size)
                    else -> Box(
                        Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))
                            .background(SunnyColors.Gold.copy(alpha = 0.5f))
                            .border(2.dp, SunnyColors.Gold, RoundedCornerShape(14.dp))
                    )
                }
            }
        }

        val folder = openFolder?.let { id -> layout.items.firstOrNull { it.id == id } }
        if (folder != null) {
            FolderOverlay(c, folder, byKey, look, onClose = { openFolder = null })
        }

        AnimatedVisibility(
            visible = drawerOpen,
            enter = slideInVertically { it / 3 } + fadeIn(),
            exit = slideOutVertically { it / 3 } + fadeOut(),
        ) {
            AppDrawer(c, apps, look, onClose = { setDrawer(false) })
        }

        if (pickerOpen) {
            WidgetPicker(c, onClose = { pickerOpen = false })
        }
    }
}

@Composable
private fun EditBar(onDone: () -> Unit, onWidgets: () -> Unit, onWallpaper: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EditChip(Icons.Outlined.Widgets, "Widgets", onWidgets)
        EditChip(Icons.Outlined.Wallpaper, "Fond", onWallpaper)
        EditChip(Icons.Outlined.Settings, "Réglages", onSettings)
        Spacer(Modifier.weight(1f))
        Button(onClick = onDone) { Text("Terminé") }
    }
}

@Composable
private fun EditChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).background(Color(0x66000000)).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = SunnyColors.Gold, modifier = Modifier.size(20.dp))
        Text(label, color = Color.White, fontSize = 11.sp)
    }
}

@Composable
private fun PageDots(count: Int, current: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center) {
        repeat(count) { i ->
            Box(
                Modifier
                    .padding(horizontal = 4.dp)
                    .size(if (i == current) 8.dp else 7.dp)
                    .clip(CircleShape)
                    .background(if (i == current) Color.White else Color.White.copy(alpha = 0.45f))
            )
        }
    }
}

/** Menu d'appui long d'une appli : raccourcis de l'appli puis actions. */
@Composable
fun AppMenu(expanded: Boolean, app: AppEntry, onDismiss: () -> Unit, extra: List<MenuAction>) {
    val ctx = LocalContext.current
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (expanded) {
            val shortcuts = remember(app.pkg) { AppShortcuts.forApp(ctx, app.pkg) }
            shortcuts.forEach { s ->
                DropdownMenuItem(
                    text = { Text((s.shortLabel ?: s.longLabel ?: "").toString()) },
                    leadingIcon = { Icon(Icons.Outlined.Bolt, null) },
                    onClick = { onDismiss(); AppShortcuts.start(ctx, s) },
                )
            }
            if (shortcuts.isNotEmpty()) HorizontalDivider()
        }
        extra.forEach { a ->
            DropdownMenuItem(text = { Text(a.label) }, leadingIcon = { Icon(a.icon, null) }, onClick = { onDismiss(); a.run() })
        }
        DropdownMenuItem(
            text = { Text("Informations sur l'appli") },
            leadingIcon = { Icon(Icons.Outlined.Info, null) },
            onClick = { onDismiss(); SystemActions.openAppDetails(ctx, app.pkg) },
        )
        if (app.pkg != ctx.packageName) {
            DropdownMenuItem(
                text = { Text("Désinstaller") },
                leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                onClick = { onDismiss(); SystemActions.uninstall(ctx, app.pkg) },
            )
        }
    }
}

@Composable
private fun HomeItemView(
    c: HomeController,
    item: HomeItem,
    byKey: Map<String, AppEntry>,
    look: IconLook,
    canEdit: Boolean,
    menuOpen: Boolean,
    onMenu: (Boolean) -> Unit,
    onOpenFolder: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: (Boolean) -> Unit,
    cellW: Float,
    cellH: Float,
) {
    val ctx = LocalContext.current
    when (item.type) {
        ItemType.APP -> {
            val app = byKey[item.app] ?: return
            Box(
                Modifier.fillMaxSize().iconGestures(
                    key = item.id, canDrag = canEdit,
                    onTap = { launchApp(ctx, app) },
                    onLongPress = { onMenu(true) },
                    onDragStart = onDragStart, onDrag = onDrag, onDragEnd = onDragEnd,
                ),
                contentAlignment = Alignment.Center,
            ) {
                AppIconBody(app, look)
                AppMenu(
                    expanded = menuOpen, app = app, onDismiss = { onMenu(false) },
                    extra = listOfNotNull(
                        if (canEdit) MenuAction("Retirer de l'écran d'accueil", Icons.Outlined.RemoveCircleOutline) { c.remove(item) } else null,
                    ),
                )
            }
        }
        ItemType.FOLDER -> {
            val apps = item.apps.mapNotNull { byKey[it] }
            Box(
                Modifier.fillMaxSize().iconGestures(
                    key = item.id, canDrag = canEdit,
                    onTap = onOpenFolder,
                    onLongPress = { onMenu(true) },
                    onDragStart = onDragStart, onDrag = onDrag, onDragEnd = onDragEnd,
                ),
                contentAlignment = Alignment.Center,
            ) {
                FolderIconBody(item.name, apps, look)
                DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenu(false) }) {
                    DropdownMenuItem(
                        text = { Text("Ouvrir et renommer") },
                        leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
                        onClick = { onMenu(false); onOpenFolder() },
                    )
                    if (canEdit) {
                        DropdownMenuItem(
                            text = { Text("Supprimer le dossier") },
                            leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                            onClick = { onMenu(false); c.remove(item) },
                        )
                    }
                }
            }
        }
        ItemType.SUNNY, ItemType.WIDGET -> {
            Box(Modifier.fillMaxSize()) {
                if (item.type == ItemType.SUNNY) {
                    Box(
                        Modifier.fillMaxSize().then(
                            if (c.editMode) Modifier else Modifier.pointerInput(item.id, canEdit) {
                                detectTapGestures(onLongPress = { if (canEdit) c.editMode = true })
                            }
                        )
                    ) { SunnyWidget(item.sunny, interactive = !c.editMode) }
                } else {
                    AndroidView(
                        factory = { vctx -> c.widgetView(vctx, item.widgetId) },
                        modifier = Modifier.fillMaxSize().padding(2.dp),
                    )
                }
                if (c.editMode && canEdit) WidgetEditOverlay(c, item, onDragStart, onDrag, onDragEnd, cellW, cellH)
            }
        }
    }
}

/** En mode édition : déplacer, redimensionner ou supprimer un widget. */
@Composable
private fun WidgetEditOverlay(
    c: HomeController,
    item: HomeItem,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: (Boolean) -> Unit,
    cellW: Float,
    cellH: Float,
) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(2.dp)
            .border(2.dp, SunnyColors.Gold, RoundedCornerShape(14.dp))
            .background(Color(0x22F2B33D), RoundedCornerShape(14.dp))
            .pointerInput(item.id) {
                var moved = false
                detectDragGestures(
                    onDragStart = { moved = false; onDragStart(it) },
                    onDragEnd = { onDragEnd(moved) },
                    onDragCancel = { onDragEnd(false) },
                ) { change, amount ->
                    change.consume()
                    moved = true
                    onDrag(amount)
                }
            }
    ) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(Color(0xCCC8102E))
                .clickable { c.remove(item) },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Close, "Supprimer", tint = Color.White, modifier = Modifier.size(16.dp)) }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .size(30.dp)
                .clip(CircleShape)
                .background(SunnyColors.Gold)
                .pointerInput(item.id) {
                    var acc = Offset.Zero
                    var startW = item.w
                    var startH = item.h
                    detectDragGestures(
                        onDragStart = {
                            acc = Offset.Zero
                            val cur = c.layout.items.firstOrNull { it.id == item.id }
                            startW = cur?.w ?: item.w
                            startH = cur?.h ?: item.h
                        },
                    ) { change, amount ->
                        change.consume()
                        acc += amount
                        val cur = c.layout.items.firstOrNull { it.id == item.id } ?: return@detectDragGestures
                        val nw = (startW + (acc.x / cellW).roundToInt()).coerceIn(1, c.cols - cur.x)
                        val nh = (startH + (acc.y / cellH).roundToInt()).coerceIn(1, c.rows - cur.y)
                        if ((nw != cur.w || nh != cur.h) &&
                            LayoutOps.fits(c.layout, cur.page, cur.x, cur.y, nw, nh, c.cols, c.rows, cur.id)
                        ) {
                            c.update(c.layout.copy(items = c.layout.items.map { if (it.id == cur.id) cur.copy(w = nw, h = nh) else it }))
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.SouthEast, "Redimensionner", tint = SunnyColors.Navy, modifier = Modifier.size(16.dp)) }
    }
}

@Composable
private fun FolderOverlay(c: HomeController, folder: HomeItem, byKey: Map<String, AppEntry>, look: IconLook, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember(folder.id) { mutableStateOf(folder.name) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    fun save(f: HomeItem) = c.update(c.layout.copy(items = c.layout.items.map { if (it.id == f.id) f else it }))
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .pointerInput(Unit) { detectTapGestures { if (name != folder.name) save(folder.copy(name = name)); onClose() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(24.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xE6142B4F))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(18.dp),
        ) {
            androidx.compose.foundation.text.BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 20.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(SunnyColors.Gold),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            )
            val apps = folder.apps.mapNotNull { byKey[it] }
            apps.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { app ->
                        Box(
                            Modifier.weight(1f).iconGestures(
                                key = app.key, canDrag = false,
                                onTap = { launchApp(ctx, app) },
                                onLongPress = { menuFor = app.key },
                            )
                        ) {
                            AppIconBody(app, look)
                            AppMenu(
                                expanded = menuFor == app.key, app = app, onDismiss = { menuFor = null },
                                extra = listOf(
                                    MenuAction("Retirer du dossier", Icons.Outlined.RemoveCircleOutline) {
                                        val rest = folder.apps - app.key
                                        var l = c.layout.copy(items = c.layout.items.map { if (it.id == folder.id) it.copy(apps = rest, name = name) else it })
                                        l = LayoutOps.add(l, ItemType.APP, 1, 1, c.cols, c.rows, app = app.key, startPage = folder.page)
                                        c.update(l)
                                        if (rest.size <= 1) onClose()
                                    },
                                ),
                            )
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { save(folder.copy(name = name)); onClose() }, modifier = Modifier.align(Alignment.End)) {
                Text("Fermer")
            }
        }
    }
}
