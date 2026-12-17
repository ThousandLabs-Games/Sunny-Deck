@file:OptIn(ExperimentalComposeUiApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.thousandlabs.sunnydeck.floating

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.drawable.Icon as SystemIcon
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Sailing
import androidx.compose.material.icons.outlined.SouthEast
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.thousandlabs.sunnydeck.MainActivity
import com.thousandlabs.sunnydeck.R
import com.thousandlabs.sunnydeck.data.Prefs
import com.thousandlabs.sunnydeck.launcher.AppEntry
import com.thousandlabs.sunnydeck.launcher.AppRepo
import com.thousandlabs.sunnydeck.launcher.IconCache
import com.thousandlabs.sunnydeck.ui.SunnyColors
import com.thousandlabs.sunnydeck.ui.SunnyTheme
import com.thousandlabs.sunnydeck.widgets.SunnyWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

enum class Tool(val title: String, val icon: ImageVector, val heightDp: Int) {
    NOTE("Note", Icons.Outlined.EditNote, 260),
    STOPWATCH("Chronomètre", Icons.Outlined.Timer, 210),
    TIMER("Minuteur", Icons.Outlined.HourglassEmpty, 260),
    APPS("Raccourcis", Icons.Outlined.Apps, 300),
}

/** Suit un glissement avec les coordonnées de l'écran (la fenêtre bouge sous le doigt). */
class DragTracker(
    private val slop: Float,
    private val onStart: () -> Unit,
    private val onMove: (Float, Float) -> Unit,
    private val onEnd: (moved: Boolean) -> Unit,
) {
    private var sx = 0f
    private var sy = 0f
    private var moved = false

    fun handle(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sx = ev.rawX
                sy = ev.rawY
                moved = false
                onStart()
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.rawX - sx
                val dy = ev.rawY - sy
                if (!moved && abs(dx) + abs(dy) > slop) moved = true
                if (moved) onMove(dx, dy)
            }
            MotionEvent.ACTION_UP -> onEnd(moved)
            MotionEvent.ACTION_CANCEL -> onEnd(true)
        }
        return true
    }
}

private class ToolWindow(val tool: Tool, val view: ComposeView, val params: WindowManager.LayoutParams) {
    var minimized by mutableStateOf(false)
    var savedHeight = params.height
}

/** Bulle flottante et petites fenêtres déplaçables et redimensionnables. */
class FloatingService : Service() {
    private lateinit var wm: WindowManager
    private val owner = OverlayOwner()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private var bubble: ComposeView? = null
    private lateinit var bubbleParams: WindowManager.LayoutParams
    private val windows = LinkedHashMap<Tool, ToolWindow>()
    private var menuOpen by mutableStateOf(false)
    private var onRight by mutableStateOf(false)

    val stopwatch = Stopwatch()
    val countdown = Countdown()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        owner.start()
        startAsForeground()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        try {
            addBubble()
        } catch (t: Throwable) {
            stopSelf()
            return
        }
        running = true
        scope.launch {
            while (isActive) {
                if (countdown.checkFinished()) alarm()
                delay(250)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Prefs.get(this).edit().putBoolean(Prefs.FLOATING_ON, false).apply()
            stopSelf()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        windows.values.forEach { safeRemove(it.view) }
        windows.clear()
        bubble?.let { safeRemove(it) }
        bubble = null
        owner.stop()
        scope.cancel()
        running = false
        super.onDestroy()
    }

    // ------------------------------------------------------------------ outils

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun overlayType() = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    private fun safeRemove(v: ComposeView) {
        try {
            wm.removeView(v)
        } catch (t: Throwable) {
        }
    }

    private fun update(v: ComposeView, p: WindowManager.LayoutParams) {
        try {
            wm.updateViewLayout(v, p)
        } catch (t: Throwable) {
        }
    }

    private fun composeView(content: @Composable () -> Unit) = ComposeView(this).apply {
        setViewTreeLifecycleOwner(owner)
        setViewTreeSavedStateRegistryOwner(owner)
        setContent { SunnyTheme { content() } }
    }

    // ------------------------------------------------------------------ bulle

    private fun addBubble() {
        bubbleParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = dp(180)
        }
        var baseX = 0
        var baseY = 0
        val tracker = DragTracker(
            slop = dp(8).toFloat(),
            onStart = {
                baseX = bubbleParams.x
                baseY = bubbleParams.y
            },
            onMove = { dx, dy ->
                menuOpen = false
                bubbleParams.x = baseX + dx.toInt()
                bubbleParams.y = baseY + dy.toInt()
                bubble?.let { update(it, bubbleParams) }
            },
            onEnd = { moved ->
                if (moved) snapBubble() else menuOpen = !menuOpen
            },
        )
        val view = composeView {
            BubbleContent(
                tracker = tracker,
                menuOpen = menuOpen,
                onRight = onRight,
                onTool = { openTool(it) },
                onHide = {
                    Prefs.get(this).edit().putBoolean(Prefs.FLOATING_ON, false).apply()
                    stopSelf()
                },
            )
        }
        bubble = view
        wm.addView(view, bubbleParams)
    }

    private fun snapBubble() {
        val w = resources.displayMetrics.widthPixels
        val size = dp(56)
        onRight = bubbleParams.x + size / 2 > w / 2
        bubbleParams.x = if (onRight) w - size else 0
        bubble?.let { update(it, bubbleParams) }
    }

    // ------------------------------------------------------------------ fenêtres

    private fun openTool(tool: Tool) {
        menuOpen = false
        windows[tool]?.let {
            // Déjà ouverte : on la ramène au premier plan.
            safeRemove(it.view)
            try {
                wm.addView(it.view, it.params)
            } catch (t: Throwable) {
            }
            return
        }
        var flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        if (tool != Tool.NOTE) flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        val offset = dp(24) * windows.size
        val params = WindowManager.LayoutParams(dp(270), dp(tool.heightDp), overlayType(), flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(40) + offset
            y = dp(140) + offset
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        lateinit var win: ToolWindow
        var baseX = 0
        var baseY = 0
        var baseW = 0
        var baseH = 0
        val move = DragTracker(dp(6).toFloat(),
            onStart = { baseX = params.x; baseY = params.y },
            onMove = { dx, dy ->
                params.x = baseX + dx.toInt()
                params.y = baseY + dy.toInt()
                update(win.view, params)
            },
            onEnd = {},
        )
        val resize = DragTracker(dp(2).toFloat(),
            onStart = { baseW = params.width; baseH = params.height },
            onMove = { dx, dy ->
                params.width = max(dp(180), baseW + dx.toInt())
                params.height = max(dp(140), baseH + dy.toInt())
                win.savedHeight = params.height
                update(win.view, params)
            },
            onEnd = {},
        )
        val view = composeView {
            WindowFrame(
                tool = tool,
                minimized = win.minimized,
                move = move,
                resize = resize,
                onMinimize = { toggleMinimize(win) },
                onClose = { closeTool(tool) },
            ) {
                when (tool) {
                    Tool.NOTE -> NoteTool()
                    Tool.STOPWATCH -> StopwatchTool(stopwatch)
                    Tool.TIMER -> TimerTool(countdown)
                    Tool.APPS -> AppsTool { launchApp(it) }
                }
            }
        }
        win = ToolWindow(tool, view, params)
        windows[tool] = win
        try {
            wm.addView(view, params)
        } catch (t: Throwable) {
            windows.remove(tool)
        }
    }

    private fun toggleMinimize(win: ToolWindow) {
        win.minimized = !win.minimized
        win.params.height = if (win.minimized) dp(44) else win.savedHeight
        update(win.view, win.params)
    }

    private fun closeTool(tool: Tool) {
        windows.remove(tool)?.let { safeRemove(it.view) }
    }

    private fun launchApp(app: AppEntry) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(app.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            startActivity(intent)
        } catch (t: Throwable) {
            Toast.makeText(this, "Impossible d'ouvrir ${app.label}.", Toast.LENGTH_SHORT).show()
        }
        windows[Tool.APPS]?.let { if (!it.minimized) toggleMinimize(it) }
    }

    private fun alarm() {
        Toast.makeText(this, "Minuteur terminé", Toast.LENGTH_LONG).show()
        try {
            val vib = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 600), -1))
        } catch (t: Throwable) {
        }
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ring = RingtoneManager.getRingtone(this, uri)
            ring?.play()
            handler.postDelayed({ ring?.stop() }, 4000)
        } catch (t: Throwable) {
        }
        if (windows[Tool.TIMER] == null) openTool(Tool.TIMER)
    }

    // ------------------------------------------------------------------ notification

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Bulle flottante", NotificationManager.IMPORTANCE_MIN)
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, FloatingService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        val open = PendingIntent.getActivity(
            this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_sunny)
            .setContentTitle("Bulle Sunny Deck active")
            .setContentText("Touchez pour ouvrir les réglages.")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null as SystemIcon?, "Fermer la bulle", stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    companion object {
        private const val CHANNEL = "floating"
        private const val NOTIF_ID = 42
        const val ACTION_STOP = "com.thousandlabs.sunnydeck.STOP_FLOATING"

        var running by mutableStateOf(false)
            private set

        fun start(ctx: Context) {
            Prefs.get(ctx).edit().putBoolean(Prefs.FLOATING_ON, true).apply()
            ctx.startForegroundService(Intent(ctx, FloatingService::class.java))
        }

        fun stop(ctx: Context) {
            Prefs.get(ctx).edit().putBoolean(Prefs.FLOATING_ON, false).apply()
            ctx.stopService(Intent(ctx, FloatingService::class.java))
        }
    }
}

// ---------------------------------------------------------------------- interface

@Composable
private fun BubbleContent(
    tracker: DragTracker,
    menuOpen: Boolean,
    onRight: Boolean,
    onTool: (Tool) -> Unit,
    onHide: () -> Unit,
) {
    Column(horizontalAlignment = if (onRight) Alignment.End else Alignment.Start) {
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(SunnyColors.Navy)
                .border(2.dp, SunnyColors.Gold, CircleShape)
                .pointerInteropFilter { tracker.handle(it) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Sailing, contentDescription = "Sunny Deck", tint = SunnyColors.Gold)
        }
        if (menuOpen) {
            Column(
                Modifier
                    .padding(top = 8.dp)
                    .width(200.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SunnyColors.NavyLight)
                    .border(1.dp, SunnyColors.Gold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(6.dp)
            ) {
                Tool.entries.forEach { t -> MenuLine(t.icon, t.title) { onTool(t) } }
                MenuLine(Icons.Outlined.VisibilityOff, "Masquer la bulle", onHide)
            }
        }
    }
}

@Composable
private fun MenuLine(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = SunnyColors.Gold, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, color = SunnyColors.Cream, fontSize = 14.sp)
    }
}

@Composable
private fun WindowFrame(
    tool: Tool,
    minimized: Boolean,
    move: DragTracker,
    resize: DragTracker,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxSize()
            .clip(shape)
            .background(SunnyColors.Navy.copy(alpha = 0.97f))
            .border(1.5.dp, SunnyColors.Gold, shape)
    ) {
        Row(
            Modifier.fillMaxWidth().height(44.dp).background(SunnyColors.NavyLight).padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).fillMaxSize().pointerInteropFilter { move.handle(it) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(tool.icon, contentDescription = null, tint = SunnyColors.Gold, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tool.title, color = SunnyColors.Cream, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
            Box(
                Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onMinimize),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (minimized) Icons.Outlined.ExpandMore else Icons.Outlined.Remove,
                    contentDescription = if (minimized) "Agrandir" else "Réduire",
                    tint = SunnyColors.Cream,
                    modifier = Modifier.size(20.dp),
                )
            }
            Box(
                Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Close, contentDescription = "Fermer", tint = SunnyColors.Cream, modifier = Modifier.size(20.dp))
            }
        }
        if (!minimized) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Box(Modifier.fillMaxSize().padding(10.dp)) { content() }
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(30.dp)
                        .pointerInteropFilter { resize.handle(it) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.SouthEast, contentDescription = "Redimensionner", tint = SunnyColors.Gold, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun NoteTool() {
    val ctx = LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    var text by remember { mutableStateOf(prefs.getString(Prefs.NOTE_TEXT, "") ?: "") }
    DisposableEffect(Unit) { onDispose { SunnyWidgets.updateAll(ctx) } }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            prefs.edit().putString(Prefs.NOTE_TEXT, it).apply()
        },
        placeholder = { Text("Écrivez votre note") },
        modifier = Modifier.fillMaxSize().padding(bottom = 18.dp),
    )
}

@Composable
private fun BigTime(text: String, color: Color = SunnyColors.Cream) {
    Text(text, color = color, fontSize = 36.sp, fontWeight = FontWeight.Light, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun StopwatchTool(sw: Stopwatch) {
    var shown by remember { mutableLongStateOf(sw.elapsed()) }
    LaunchedEffect(sw.running) {
        while (sw.running) {
            shown = sw.elapsed()
            delay(33)
        }
        shown = sw.elapsed()
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BigTime(formatClock(if (sw.running) shown else sw.elapsed(), true))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { sw.toggle() }) { Text(if (sw.running) "Pause" else "Démarrer") }
            OutlinedButton(onClick = { sw.reset(); shown = 0L }) { Text("Remettre à zéro") }
        }
    }
}

@Composable
private fun TimerTool(cd: Countdown) {
    var shown by remember { mutableLongStateOf(cd.remaining()) }
    LaunchedEffect(cd.running) {
        while (cd.running) {
            shown = cd.remaining()
            delay(200)
        }
        shown = cd.remaining()
    }
    val value = if (cd.running) shown else cd.remaining()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BigTime(if (cd.finished) "Terminé" else formatClock(value + if (cd.running) 999 else 0, false), if (cd.finished) SunnyColors.Gold else SunnyColors.Cream)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(30_000L to "+30 s", 60_000L to "+1 min", 300_000L to "+5 min").forEach { (ms, label) ->
                FilterChip(selected = false, onClick = { cd.add(ms); shown = cd.remaining() }, label = { Text(label, fontSize = 12.sp) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { cd.toggle() }) { Text(if (cd.running) "Pause" else "Démarrer") }
            OutlinedButton(onClick = { cd.reset(); shown = 0L }) { Text("Effacer") }
        }
    }
}

@Composable
private fun AppsTool(onLaunch: (AppEntry) -> Unit) {
    val ctx = LocalContext.current
    val apps by produceState<List<AppEntry>>(emptyList()) {
        value = withContext(Dispatchers.IO) {
            val all = AppRepo.load(ctx)
            val byKey = all.associateBy { it.key }
            val p = Prefs.get(ctx)
            val pinned = (Prefs.list(p, Prefs.DOCK_APPS) + Prefs.list(p, Prefs.HOME_APPS)).distinct().mapNotNull { byKey[it] }
            pinned.ifEmpty { all }
        }
    }
    LazyVerticalGrid(columns = GridCells.Adaptive(64.dp), modifier = Modifier.fillMaxSize()) {
        items(apps, key = { it.key }) { app ->
            val icon by produceState(IconCache.peek(app.key), app.key) {
                if (value == null) value = withContext(Dispatchers.IO) { IconCache.load(ctx, app) }
            }
            Column(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable { onLaunch(app) }.padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(40.dp)) {
                    icon?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
                }
                Text(app.label, color = SunnyColors.Cream, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
