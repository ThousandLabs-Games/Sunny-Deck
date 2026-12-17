@file:OptIn(ExperimentalMaterial3Api::class)

package com.thousandlabs.sunnydeck.ui

import android.graphics.Bitmap
import android.graphics.RectF
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.thousandlabs.sunnydeck.data.Prefs
import com.thousandlabs.sunnydeck.data.SystemActions
import com.thousandlabs.sunnydeck.data.VisualKind
import com.thousandlabs.sunnydeck.data.WallpaperStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** Format de l'écran (largeur / hauteur), barres comprises. */
fun screenRatio(ctx: android.content.Context): Float {
    return if (Build.VERSION.SDK_INT >= 30) {
        val b = ctx.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
        b.width().toFloat() / b.height()
    } else {
        val dm = ctx.resources.displayMetrics
        dm.widthPixels.toFloat() / dm.heightPixels
    }
}

@Composable
fun WallpaperScreen(tick: Int) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    val files = remember(version) { WallpaperStore.files(ctx) }
    val activeVideos = remember(version) { WallpaperStore.active(ctx).any { WallpaperStore.kind(it) == VisualKind.VIDEO } }
    val active = remember(tick, version) { SystemActions.isLiveWallpaperActive(ctx) }
    val videoActive = remember(tick, version) { SystemActions.isVideoWallpaperActive(ctx) }
    var importing by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<File?>(null) }

    var change by remember { mutableStateOf(prefs.getBoolean(Prefs.WP_CHANGE, true)) }
    val savedSec = remember { prefs.getLong(Prefs.WP_INTERVAL + "_s", 30L) }
    var unit by remember { mutableIntStateOf(if (savedSec % 3600L == 0L) 3600 else if (savedSec % 60L == 0L) 60 else 1) }
    var amount by remember { mutableStateOf((savedSec / unit).toString()) }
    var shuffle by remember { mutableStateOf(prefs.getBoolean(Prefs.WP_SHUFFLE, true)) }
    var fade by remember { mutableStateOf(prefs.getBoolean(Prefs.WP_FADE, true)) }
    var motion by remember { mutableStateOf(prefs.getBoolean(Prefs.WP_MOTION, false)) }
    var parallax by remember { mutableStateOf(prefs.getBoolean(Prefs.WP_PARALLAX, false)) }

    fun saveInterval() {
        val n = amount.trim().toLongOrNull() ?: return
        prefs.edit().putLong(Prefs.WP_INTERVAL + "_s", (n * unit).coerceAtLeast(3L)).apply()
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                var ok = 0
                uris.forEachIndexed { i, uri ->
                    importing = "Importation ${i + 1} sur ${uris.size}"
                    if (withContext(Dispatchers.IO) { WallpaperStore.import(ctx, uri, i) }) ok++
                }
                importing = null
                WallpaperStore.notifyChanged(ctx)
                version++
                Toast.makeText(ctx, "$ok visuel(s) importé(s)", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val needsReapply = active && (activeVideos != videoActive)

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoCard(
                    when {
                        needsReapply -> "À appliquer de nouveau"
                        active -> "Actif"
                        else -> "Inactif"
                    },
                    when {
                        needsReapply -> "Vous avez changé entre images et vidéos : appliquez de nouveau le fond d'écran."
                        active -> "Le fond d'écran Sunny Deck est appliqué."
                        else -> "L'écran suivant montre un aperçu réel avant de valider. Si HiOS le propose, choisissez aussi l'écran de verrouillage."
                    },
                    highlight = active && !needsReapply,
                )
                Button(onClick = { SystemActions.applyLiveWallpaper(ctx, activeVideos) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (active && !needsReapply) "Voir l'aperçu et appliquer de nouveau" else "Voir l'aperçu et appliquer")
                }
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                    enabled = importing == null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.AddPhotoAlternate, null)
                    Spacer(Modifier.width(8.dp))
                    Text(importing ?: "Importer des images, GIF ou vidéos")
                }

                SectionTitle("Défilement")
                SwitchRow("Faire défiler les visuels cochés", "Désactivé : le premier visuel coché reste affiché", change) {
                    change = it
                    prefs.edit().putBoolean(Prefs.WP_CHANGE, it).apply()
                }
                if (change) {
                    Text("Changer toutes les", style = MaterialTheme.typography.bodyLarge)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = amount,
                            onValueChange = { v ->
                                amount = v.filter { it.isDigit() }.take(5)
                                saveInterval()
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(96.dp),
                        )
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1 to "secondes", 60 to "minutes", 3600 to "heures").forEach { (u, label) ->
                                FilterChip(selected = unit == u, onClick = { unit = u; saveInterval() }, label = { Text(label) })
                            }
                        }
                    }
                    SwitchRow("Ordre aléatoire", null, shuffle) {
                        shuffle = it
                        prefs.edit().putBoolean(Prefs.WP_SHUFFLE, it).apply()
                    }
                    SwitchRow("Fondu entre les images", null, fade) {
                        fade = it
                        prefs.edit().putBoolean(Prefs.WP_FADE, it).apply()
                    }
                }
                SectionTitle("Effets (désactivés par défaut)")
                SwitchRow("Zoom lent", "L'image avance doucement vers vous", motion) {
                    motion = it
                    prefs.edit().putBoolean(Prefs.WP_MOTION, it).apply()
                }
                SwitchRow("Suivre les pages d'accueil", "L'image glisse quand vous changez de page", parallax) {
                    parallax = it
                    prefs.edit().putBoolean(Prefs.WP_PARALLAX, it).apply()
                }

                SectionTitle("Vos visuels (${files.size})")
                Text(
                    "Cochez ceux qui doivent apparaître. Touchez un visuel pour choisir la zone affichée et voir l'aperçu en plein écran. " +
                        "Les vidéos ne se mélangent pas aux images : si une vidéo est cochée, seules les vidéos défilent.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(files, key = { it.name + version }) { f ->
            VisualTile(f, WallpaperStore.isActive(ctx, f),
                onToggle = { on -> WallpaperStore.setActive(ctx, f, on); version++ },
                onOpen = { editing = f })
        }
    }

    editing?.let { f ->
        VisualEditor(f, onClose = { editing = null; version++ })
    }
}

@Composable
private fun VisualTile(file: File, checked: Boolean, onToggle: (Boolean) -> Unit, onOpen: () -> Unit) {
    val image by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { WallpaperStore.thumbnail(file, 180, 400)?.asImageBitmap() }
    }
    val kind = WallpaperStore.kind(file)
    Box(
        Modifier
            .aspectRatio(9f / 20f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(if (checked) 2.dp else 0.dp, if (checked) SunnyColors.Gold else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen)
    ) {
        image?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        Box(
            Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .size(26.dp)
                .clip(CircleShape)
                .background(if (checked) SunnyColors.Gold else Color(0x99000000))
                .border(1.5.dp, Color.White, CircleShape)
                .clickable { onToggle(!checked) },
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(Icons.Outlined.Check, "Coché", tint = SunnyColors.Navy, modifier = Modifier.size(16.dp))
        }
        if (kind != VisualKind.IMAGE) {
            Text(
                if (kind == VisualKind.GIF) "GIF" else "VIDÉO",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(6.dp))
                    .background(Color(0xAA000000)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

/** Plein écran : choisir la zone affichée (glisser, pincer), aperçu, retrait. */
@Composable
fun VisualEditor(file: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val ratio = remember { screenRatio(ctx) }
    val kind = WallpaperStore.kind(file)
    val bmp by produceState<Bitmap?>(null, file) {
        value = withContext(Dispatchers.IO) {
            if (kind == VisualKind.VIDEO) WallpaperStore.thumbnail(file, 540, 1200) else WallpaperStore.decodeFile(file, 1080, 2400)
        }
    }
    var zoom by remember { mutableFloatStateOf(1f) }
    var off by remember { mutableStateOf(Offset.Zero) }
    var frame by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    var initialized by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    BackHandler { if (preview) preview = false else onClose() }

    fun base(b: Bitmap) = max(frame.width / b.width.toFloat(), frame.height / b.height.toFloat())
    fun clampOff(b: Bitmap, o: Offset, z: Float): Offset {
        val s = base(b) * z
        val mx = (b.width * s - frame.width) / 2f
        val my = (b.height * s - frame.height) / 2f
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }
    fun currentCrop(b: Bitmap): RectF {
        val s = base(b) * zoom
        val dw = b.width * s
        val dh = b.height * s
        val tlx = (frame.width - dw) / 2f + off.x
        val tly = (frame.height - dh) / 2f + off.y
        val l = (-tlx / dw).coerceIn(0f, 1f)
        val t = (-tly / dh).coerceIn(0f, 1f)
        return RectF(l, t, (l + frame.width / dw).coerceAtMost(1f), (t + frame.height / dh).coerceAtMost(1f))
    }

    LaunchedEffect(bmp, frame) {
        val b = bmp ?: return@LaunchedEffect
        if (initialized || frame.width == 0) return@LaunchedEffect
        val r = WallpaperStore.crop(ctx, file)
        if (r != null && r.width() > 0f) {
            val s = frame.width / (r.width() * b.width)
            zoom = (s / base(b)).coerceIn(1f, 6f)
            val ss = base(b) * zoom
            val dw = b.width * ss
            val dh = b.height * ss
            off = clampOff(b, Offset(-r.left * dw - (frame.width - dw) / 2f, -r.top * dh - (frame.height - dh) / 2f), zoom)
        }
        initialized = true
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            BoxWithConstraints(
                Modifier
                    .align(Alignment.Center)
                    .then(if (preview) Modifier.fillMaxSize() else Modifier.fillMaxHeight(0.72f))
                    .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                    .clipToBounds()
                    .border(if (preview) 0.dp else 2.dp, SunnyColors.Gold)
                    .pointerInput(bmp, kind) {
                        if (kind == VisualKind.VIDEO) return@pointerInput
                        detectTransformGestures { _, pan, z, _ ->
                            val b = bmp ?: return@detectTransformGestures
                            zoom = (zoom * z).coerceIn(1f, 6f)
                            off = clampOff(b, off + pan, zoom)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val fw = constraints.maxWidth
                val fh = constraints.maxHeight
                LaunchedEffect(fw, fh) {
                    if (frame.width > 0 && frame.width != fw) off = off * (fw / frame.width.toFloat())
                    frame = androidx.compose.ui.unit.IntSize(fw, fh)
                }
                val b = bmp
                if (b != null && frame.width > 0) {
                    val s = base(b) * zoom
                    val dw = with(density) { (b.width * s).toDp() }
                    val dh = with(density) { (b.height * s).toDp() }
                    Image(
                        b.asImageBitmap(), null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.requiredSize(dw, dh).offset { IntOffset(off.x.roundToInt(), off.y.roundToInt()) },
                    )
                }
            }
            if (!preview) {
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().systemBarsPadding().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        if (kind == VisualKind.VIDEO) "Les vidéos sont centrées automatiquement."
                        else "Faites glisser et pincez pour choisir la zone affichée.",
                        color = Color.White, fontSize = 13.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { preview = true }, modifier = Modifier.weight(1f)) { Text("Aperçu") }
                        if (kind != VisualKind.VIDEO) {
                            OutlinedButton(onClick = {
                                zoom = 1f
                                off = Offset.Zero
                                WallpaperStore.setCrop(ctx, file, null)
                            }, modifier = Modifier.weight(1f)) { Text("Centrer") }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { confirmDelete = true }, modifier = Modifier.weight(1f)) { Text("Retirer", color = Color(0xFFFF8A80)) }
                        Button(onClick = {
                            val b = bmp
                            if (b != null && kind != VisualKind.VIDEO) {
                                WallpaperStore.setCrop(ctx, file, if (zoom == 1f && off == Offset.Zero) null else currentCrop(b))
                            }
                            onClose()
                        }, modifier = Modifier.weight(1f)) { Text("Valider") }
                    }
                }
            } else {
                Text(
                    "Aperçu : touchez Retour pour revenir",
                    color = Color.White, fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.TopCenter).systemBarsPadding().padding(12.dp)
                        .clip(RoundedCornerShape(8.dp)).background(Color(0x88000000)).padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Retirer ce visuel ?") },
            text = { Text("Il sera retiré de Sunny Deck. Le fichier d'origine reste sur votre téléphone.") },
            confirmButton = {
                TextButton(onClick = {
                    WallpaperStore.delete(ctx, file)
                    confirmDelete = false
                    onClose()
                }) { Text("Retirer") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }
}
