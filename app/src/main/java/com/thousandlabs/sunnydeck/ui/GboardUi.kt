package com.thousandlabs.sunnydeck.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thousandlabs.sunnydeck.data.SystemActions
import com.thousandlabs.sunnydeck.data.VisualKind
import com.thousandlabs.sunnydeck.data.WallpaperStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val KB_W = 1080
private const val KB_H = 760

/** Prépare une image au format du clavier, assombrie pour lire les touches. */
private fun renderTheme(file: File, dark: Float): Bitmap? {
    val src = WallpaperStore.decodeFile(file, KB_W, KB_H) ?: return null
    val out = Bitmap.createBitmap(KB_W, KB_H, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val r = WallpaperStore.sourceRect(src.width, src.height, null, KB_W, KB_H)
    c.drawBitmap(src, Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()), Rect(0, 0, KB_W, KB_H), Paint(Paint.FILTER_BITMAP_FLAG))
    c.drawColor(((dark * 255).toInt() shl 24))
    src.recycle()
    return out
}

private fun saveToGallery(ctx: Context, bmp: Bitmap): Boolean = try {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "SunnyDeck-clavier-${System.currentTimeMillis()}.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Sunny Deck")
        }
    }
    val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
    if (uri == null) false else {
        ctx.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.JPEG, 94, it) }
        true
    }
} catch (t: Throwable) {
    false
}

@Composable
fun GboardScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val files = remember { WallpaperStore.files(ctx).filter { WallpaperStore.kind(it) != VisualKind.VIDEO } }
    var selected by remember { mutableStateOf(files.firstOrNull()) }
    var dark by remember { mutableFloatStateOf(0.35f) }
    var busy by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        InfoCard(
            null,
            "Gboard garde toutes ses fonctions (suggestions, correction, écriture gestuelle, dictée, presse-papiers, GIF). " +
                "Sunny Deck prépare des images de thème au bon format, à partir de vos visuels, et les range dans l'album « Sunny Deck » de votre galerie.",
        )
        if (files.isEmpty()) {
            Text(
                "Importez d'abord des images dans « Fond d'écran animé ».",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        SectionTitle("1. Choisir un visuel")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(files, key = { it.name }) { f ->
                val img by produceState<ImageBitmap?>(null, f) {
                    value = withContext(Dispatchers.IO) { WallpaperStore.thumbnail(f, 120, 260)?.asImageBitmap() }
                }
                Box(
                    Modifier.width(72.dp).height(150.dp).clip(RoundedCornerShape(10.dp))
                        .border(if (selected == f) 3.dp else 0.dp, SunnyColors.Gold, RoundedCornerShape(10.dp))
                        .clickable { selected = f }
                ) { img?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) } }
            }
        }
        SectionTitle("2. Aperçu du clavier")
        val sel = selected
        val preview by produceState<ImageBitmap?>(null, sel) {
            value = if (sel == null) null else withContext(Dispatchers.IO) { renderTheme(sel, 0f)?.asImageBitmap() }
        }
        Box(Modifier.fillMaxWidth().aspectRatio(KB_W.toFloat() / KB_H).clip(RoundedCornerShape(12.dp)).background(Color.Black)) {
            preview?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dark)))
            Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                listOf("azertyuiop", "qsdfghjklm", "wxcvbn").forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { ch ->
                            Text(ch.toString(), color = Color.White, fontSize = 18.sp)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.fillMaxWidth(0.5f).height(26.dp).clip(RoundedCornerShape(13.dp)).background(Color.White.copy(alpha = 0.25f)))
                }
            }
        }
        Text("Assombrir pour mieux lire les touches", style = MaterialTheme.typography.bodyLarge)
        Slider(value = dark, onValueChange = { dark = it }, valueRange = 0f..0.7f)
        Button(
            onClick = {
                val f = selected ?: return@Button
                busy = true
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { renderTheme(f, dark)?.let { saveToGallery(ctx, it) } ?: false }
                    busy = false
                    SystemActions.toast(ctx, if (ok) "Image enregistrée dans l'album Sunny Deck." else "L'enregistrement a échoué.")
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("3. Enregistrer l'image du thème") }
        OutlinedButton(
            onClick = {
                val launch = ctx.packageManager.getLaunchIntentForPackage("com.google.android.inputmethod.latin")
                if (launch == null || !SystemActions.start(ctx, launch)) SystemActions.start(ctx, Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("4. Ouvrir Gboard") }
        InfoCard(
            "Dans Gboard",
            "Ouvrez Thème, puis « Mes images » et touchez +. Choisissez l'image dans l'album Sunny Deck, ajustez le cadrage, réglez la luminosité, puis Appliquer.",
        )
    }
}
