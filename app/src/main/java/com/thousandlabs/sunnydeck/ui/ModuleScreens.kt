@file:OptIn(ExperimentalMaterial3Api::class)

package com.thousandlabs.sunnydeck.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thousandlabs.sunnydeck.data.Prefs
import com.thousandlabs.sunnydeck.data.SystemActions
import com.thousandlabs.sunnydeck.floating.FloatingService
import com.thousandlabs.sunnydeck.widgets.BatteryWidget
import com.thousandlabs.sunnydeck.widgets.ClockWidget
import com.thousandlabs.sunnydeck.widgets.NoteWidget
import com.thousandlabs.sunnydeck.widgets.QuoteWidget
import com.thousandlabs.sunnydeck.widgets.ShortcutsWidget
import com.thousandlabs.sunnydeck.widgets.SunnyWidgets

object ModuleStatus {
    fun keyboardEnabled(ctx: Context): Boolean = try {
        val imm = ctx.getSystemService(InputMethodManager::class.java)
        imm.enabledInputMethodList.any { it.packageName == ctx.packageName }
    } catch (t: Throwable) {
        false
    }

    fun keyboardSelected(ctx: Context): Boolean =
        (Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: "")
            .startsWith(ctx.packageName)

    fun overlayAllowed(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)
}

// ---------------------------------------------------------------- Widgets

/** Ajoute un widget Sunny Deck à la disposition enregistrée de l'accueil. */
fun addSunnyToHome(ctx: Context, kind: String) {
    val p = Prefs.get(ctx)
    val cols = p.getInt(Prefs.COLUMNS, 4)
    val rows = p.getInt(Prefs.GRID_ROWS, 6)
    val l = com.thousandlabs.sunnydeck.launcher.HomeStore.load(ctx)
        ?: com.thousandlabs.sunnydeck.launcher.HomeStore.initial(ctx, cols, rows)
    val (w, h) = com.thousandlabs.sunnydeck.launcher.SunnyKinds.size(kind, cols)
    com.thousandlabs.sunnydeck.launcher.HomeStore.save(
        ctx,
        com.thousandlabs.sunnydeck.launcher.LayoutOps.add(l, com.thousandlabs.sunnydeck.launcher.ItemType.SUNNY, w, h, cols, rows, sunny = kind),
    )
}

@Composable
fun WidgetsScreen() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    var noteText by remember { mutableStateOf(prefs.getString(Prefs.NOTE_TEXT, "") ?: "") }

    val widgets = listOf(
        Triple(ClockWidget::class.java, "Horloge", "Heure et date. Touchez pour ouvrir les alarmes."),
        Triple(BatteryWidget::class.java, "Batterie", "Niveau et état de charge. Touchez pour actualiser."),
        Triple(NoteWidget::class.java, "Note rapide", "Votre note du moment. Touchez pour la modifier."),
        Triple(QuoteWidget::class.java, "Citation du jour", "Une phrase « esprit pirate ». Touchez pour la suivante."),
        Triple(ShortcutsWidget::class.java, "Raccourcis", "Les applis de votre dock Sunny Deck."),
    )

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionTitle("Sur l'accueil Sunny Deck")
        Text(
            "Aperçu de chaque widget. Sur l'accueil Sunny Deck, vous pouvez aussi ajouter les widgets de toutes vos applis : appui long sur une zone vide, puis Widgets.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        com.thousandlabs.sunnydeck.launcher.SunnyKinds.all.forEach { kind ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier.fillMaxWidth().height(if (kind == "clock") 120.dp else 76.dp)
                        .clip(RoundedCornerShape(12.dp)).background(SunnyColors.NavyLighter)
                ) { com.thousandlabs.sunnydeck.launcher.SunnyWidget(kind, interactive = false) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(com.thousandlabs.sunnydeck.launcher.SunnyKinds.title(kind), modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        addSunnyToHome(ctx, kind)
                        SystemActions.toast(ctx, "Ajouté à l'accueil Sunny Deck.")
                    }) { Text("Ajouter") }
                }
            }
        }

        SectionTitle("Note rapide")
        OutlinedTextField(
            value = noteText,
            onValueChange = {
                noteText = it
                prefs.edit().putString(Prefs.NOTE_TEXT, it).apply()
                SunnyWidgets.updateAll(ctx)
            },
            modifier = Modifier.fillMaxWidth().height(120.dp),
            placeholder = { Text("Écrivez votre note") },
        )

        SectionTitle("Widgets pour l'accueil HiOS")
        Text(
            "Utilisables sur l'accueil HiOS. Si le bouton « Ajouter » ne fonctionne pas, faites un appui long sur l'accueil HiOS, puis Widgets, et cherchez Sunny Deck.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        widgets.forEach { (cls, title, desc) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = {
                    if (!SunnyWidgets.requestPin(ctx, cls)) {
                        SystemActions.toast(ctx, "Ajout direct impossible ici : passez par le menu Widgets de l'accueil HiOS.")
                    }
                }) {
                    Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ajouter")
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Éléments flottants

@Composable
fun FloatingScreen(tick: Int) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val allowed = remember(tick) { ModuleStatus.overlayAllowed(ctx) }
    val running = FloatingService.running
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        InfoCard(
            if (running) "Actif" else "Inactif",
            "Une bulle déplaçable reste par-dessus vos applis. Touchez-la pour ouvrir de petites fenêtres : note, chronomètre, minuteur et raccourcis. " +
                "Chaque fenêtre se déplace par sa barre de titre, se redimensionne par le coin en bas à droite, se réduit ou se ferme. Plusieurs fenêtres peuvent être ouvertes en même temps.",
            highlight = running,
        )
        if (!allowed) {
            Button(
                onClick = {
                    SystemActions.start(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Autoriser l'affichage par-dessus les autres applis") }
        } else if (running) {
            OutlinedButton(onClick = { FloatingService.stop(ctx) }, modifier = Modifier.fillMaxWidth()) {
                Text("Masquer la bulle")
            }
        } else {
            Button(
                onClick = {
                    if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    FloatingService.start(ctx)
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Afficher la bulle") }
        }
        InfoCard(
            "Bon à savoir",
            "Une notification discrète reste affichée tant que la bulle est active : Android l'exige. Elle permet aussi de fermer la bulle. " +
                "Les fenêtres contiennent les outils de Sunny Deck : Android ne permet pas d'y placer d'autres applis comme YouTube.",
        )
    }
}
