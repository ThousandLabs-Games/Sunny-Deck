package com.thousandlabs.sunnydeck.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thousandlabs.sunnydeck.NoteActivity
import com.thousandlabs.sunnydeck.data.Prefs
import com.thousandlabs.sunnydeck.data.Quotes
import com.thousandlabs.sunnydeck.data.SystemActions
import com.thousandlabs.sunnydeck.ui.SunnyColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val HomeShadow = Shadow(Color(0xAA000000), Offset(0f, 2f), 8f)

/** Réglages d'affichage des icônes. */
data class IconLook(val style: Int, val size: Dp, val labels: Boolean, val badges: Boolean)

/**
 * Geste d'une icône : appui court, appui long sans bouger (menu),
 * appui long puis glisser (déplacement).
 */
fun Modifier.iconGestures(
    key: Any,
    canDrag: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onDragStart: (Offset) -> Unit = {},
    onDrag: (Offset) -> Unit = {},
    onDragEnd: (moved: Boolean) -> Unit = {},
): Modifier = this.pointerInput(key, canDrag) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()
        var result = 0
        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            val up = waitForUpOrCancellation()
            result = if (up != null) 1 else 2
        }
        if (result == 1) {
            onTap()
            return@awaitEachGesture
        }
        if (result == 2) return@awaitEachGesture
        if (!canDrag) {
            onLongPress()
            return@awaitEachGesture
        }
        onDragStart(down.position)
        var moved = false
        var total = Offset.Zero
        while (true) {
            val ev = awaitPointerEvent()
            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
            if (!ch.pressed) break
            val delta = ch.positionChange()
            total += delta
            if (total.getDistance() > viewConfiguration.touchSlop) moved = true
            ch.consume()
            onDrag(delta)
        }
        onDragEnd(moved)
        if (!moved) onLongPress()
    }
}

@Composable
fun rememberIcon(ctx: Context, app: AppEntry): ImageBitmap? {
    val icon by produceState(IconCache.peek(app.key), app.key) {
        if (value == null) value = withContext(Dispatchers.IO) { IconCache.load(ctx, app) }
    }
    return icon
}

@Composable
fun IconFrame(icon: ImageBitmap?, style: Int, size: Dp) {
    if (style == 1) {
        Box(
            Modifier.size(size).clip(CircleShape).background(SunnyColors.Navy).border(2.dp, SunnyColors.Gold, CircleShape),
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

@Composable
fun Badge(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    Box(
        modifier.size(20.dp).clip(CircleShape).background(Color(0xFFE53935)),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (count > 99) "99" else count.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun IconLabel(text: String, show: Boolean) {
    if (!show) return
    Text(
        text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = Color.White,
        style = TextStyle(fontSize = 12.sp, shadow = HomeShadow, textAlign = TextAlign.Center),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, start = 2.dp, end = 2.dp),
    )
}

/** Icône d'appli avec pastille de notifications. */
@Composable
fun AppIconBody(app: AppEntry, look: IconLook, showLabel: Boolean = look.labels) {
    val ctx = LocalContext.current
    val icon = rememberIcon(ctx, app)
    val count = if (look.badges) BadgeService.counts[app.pkg] ?: 0 else 0
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            IconFrame(icon, look.style, look.size)
            Badge(count, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-4).dp))
        }
        IconLabel(app.label, showLabel)
    }
}

/** Icône de dossier : aperçu des 4 premières applis. */
@Composable
fun FolderIconBody(name: String, apps: List<AppEntry>, look: IconLook) {
    val ctx = LocalContext.current
    val count = if (look.badges) apps.sumOf { BadgeService.counts[it.pkg] ?: 0 } else 0
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Box(
                Modifier.size(look.size).clip(RoundedCornerShape(14.dp)).background(Color(0x66FFFFFF)).padding(5.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    apps.take(4).chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            row.forEach { a ->
                                val ic = rememberIcon(ctx, a)
                                Box(Modifier.size((look.size - 13.dp) / 2)) {
                                    if (ic != null) Image(ic, null, Modifier.fillMaxSize())
                                }
                            }
                        }
                    }
                }
            }
            Badge(count, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-4).dp))
        }
        IconLabel(name.ifBlank { "Dossier" }, look.labels)
    }
}

// ------------------------------------------------------------------ widgets Sunny Deck

private val cardShape = RoundedCornerShape(22.dp)

private fun Modifier.sunnyCard() = this
    .fillMaxSize()
    .padding(4.dp)
    .clip(cardShape)
    .background(Color(0x8C0B1E3A))
    .border(1.dp, SunnyColors.Gold.copy(alpha = 0.45f), cardShape)

@Composable
fun SunnyWidget(kind: String, interactive: Boolean = true) {
    val ctx = LocalContext.current
    when (kind) {
        "clock" -> {
            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) {
                while (true) {
                    now = System.currentTimeMillis()
                    delay(60_000L - now % 60_000L + 50L)
                }
            }
            val time = remember(now) { SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(now)) }
            val date = remember(now) {
                SimpleDateFormat("EEE d MMM", Locale.FRANCE).format(Date(now)).replaceFirstChar { it.uppercase() }
            }
            BoxWithConstraints(
                Modifier.fillMaxSize().clickable(enabled = interactive) { SystemActions.openAlarms(ctx) }.padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                val big = (maxHeight.value * 0.42f).coerceIn(28f, 96f)
                Column {
                    Text(time, color = Color.White, style = TextStyle(fontSize = big.sp, fontWeight = FontWeight.Medium, shadow = HomeShadow))
                    Text(date, color = Color.White.copy(alpha = 0.9f), style = TextStyle(fontSize = (big * 0.3f).sp, shadow = HomeShadow))
                }
            }
        }
        "battery" -> {
            val bm = remember { ctx.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager }
            var tick by remember { mutableIntStateOf(0) }
            LaunchedEffect(Unit) {
                while (true) {
                    delay(60_000)
                    tick++
                }
            }
            val level = remember(tick) { bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100) }
            val charging = remember(tick) { bm.isCharging }
            Row(Modifier.sunnyCard().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.BatteryChargingFull, null, tint = SunnyColors.Gold)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("$level %", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    Text(if (charging) "En charge" else "Sur batterie", color = SunnyColors.Muted, fontSize = 12.sp)
                }
            }
        }
        "quote" -> {
            var tick by remember { mutableIntStateOf(0) }
            val quote = remember(tick) { Quotes.current(ctx) }
            Column(
                Modifier.sunnyCard().clickable(enabled = interactive) { Quotes.next(ctx); tick++ }.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text("ESPRIT PIRATE", color = SunnyColors.Gold, fontSize = 10.sp, letterSpacing = 1.2.sp)
                Text(quote, color = Color.White, fontSize = 14.sp, fontStyle = FontStyle.Italic, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        "note" -> {
            val note = remember { Prefs.get(ctx).getString(Prefs.NOTE_TEXT, "") ?: "" }
            Column(
                Modifier.sunnyCard().clickable(enabled = interactive) {
                    SystemActions.start(ctx, Intent(ctx, NoteActivity::class.java))
                }.padding(12.dp)
            ) {
                Text("NOTE", color = SunnyColors.Gold, fontSize = 10.sp, letterSpacing = 1.2.sp)
                Text(note.ifBlank { "Touchez pour écrire une note." }, color = Color.White, fontSize = 13.sp, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Lignes du menu d'appui long d'une appli, avec ses raccourcis. */
class MenuAction(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val run: () -> Unit)

fun shortcutActions(ctx: Context, pkg: String, close: () -> Unit): List<Pair<ShortcutInfo, () -> Unit>> =
    AppShortcuts.forApp(ctx, pkg).map { s -> s to { close(); AppShortcuts.start(ctx, s) } }

fun launchApp(ctx: Context, app: AppEntry) {
    val intent = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setComponent(app.component)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    if (!SystemActions.start(ctx, intent)) SystemActions.toast(ctx, "Impossible d'ouvrir ${app.label}.")
}
