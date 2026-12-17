package com.thousandlabs.sunnydeck.launcher

import android.appwidget.AppWidgetProviderInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.thousandlabs.sunnydeck.ui.SunnyColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max

private class ProviderEntry(val info: AppWidgetProviderInfo, val app: String, val label: String)

/** Choix d'un widget, avec un aperçu de chacun. */
@Composable
fun WidgetPicker(c: HomeController, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val providers by produceState<List<ProviderEntry>>(emptyList()) {
        value = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            c.mgr.installedProviders
                .filter { it.provider.packageName != ctx.packageName }
                .map { info ->
                    val app = try {
                        pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString()
                    } catch (t: Throwable) {
                        info.provider.packageName
                    }
                    ProviderEntry(info, app, info.loadLabel(pm) ?: app)
                }
                .sortedWith(compareBy({ it.app.lowercase() }, { it.label.lowercase() }))
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(SunnyColors.Navy.copy(alpha = 0.97f))
            .systemBarsPadding()
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Ajouter un widget", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Fermer", tint = SunnyColors.Gold) }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Section("Sunny Deck") }
            items(SunnyKinds.all) { kind ->
                val (w, h) = SunnyKinds.size(kind, c.cols)
                PickerTile(title = SunnyKinds.title(kind), size = "$w × $h", onClick = { c.addSunny(kind); onClose() }) {
                    Box(Modifier.fillMaxWidth().height((56 * h).dp.coerceAtMost(130.dp))) { SunnyWidget(kind, interactive = false) }
                }
            }
            var lastApp = ""
            providers.forEach { p ->
                if (p.app != lastApp) {
                    lastApp = p.app
                    item(key = "h" + p.info.provider.flattenToString()) { Section(p.app) }
                }
                item(key = p.info.provider.flattenToString()) {
                    val dm = ctx.resources.displayMetrics
                    val cw = if (c.gridPx.width > 0) c.gridPx.width / c.cols else dm.widthPixels / c.cols
                    val ch = if (c.gridPx.height > 0) c.gridPx.height / c.rows else dm.heightPixels / (c.rows + 3)
                    val w = max(1, ceil(p.info.minWidth.toFloat() / max(1, cw)).toInt()).coerceAtMost(c.cols)
                    val h = max(1, ceil(p.info.minHeight.toFloat() / max(1, ch)).toInt()).coerceAtMost(c.rows)
                    val preview by produceState<ImageBitmap?>(null, p) {
                        value = withContext(Dispatchers.IO) {
                            try {
                                val d = p.info.loadPreviewImage(ctx, dm.densityDpi) ?: p.info.loadIcon(ctx, dm.densityDpi)
                                d?.let {
                                    val iw = it.intrinsicWidth.coerceIn(1, 800)
                                    val ih = it.intrinsicHeight.coerceIn(1, 800)
                                    it.toBitmap(iw, ih).asImageBitmap()
                                }
                            } catch (t: Throwable) {
                                null
                            }
                        }
                    }
                    PickerTile(title = p.label, size = "$w × $h", onClick = { c.addSystemWidget(p.info); onClose() }) {
                        Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
                            preview?.let { Image(it, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title.uppercase(), color = SunnyColors.Gold, fontSize = 12.sp, letterSpacing = 1.2.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun PickerTile(title: String, size: String, onClick: () -> Unit, preview: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x33FFFFFF))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x33000000)).padding(6.dp)) { preview() }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text(size, color = SunnyColors.Muted, fontSize = 13.sp)
        }
    }
}
