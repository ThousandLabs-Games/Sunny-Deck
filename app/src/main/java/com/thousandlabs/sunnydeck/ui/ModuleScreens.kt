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
import com.thousandlabs.sunnydeck.keyboard.KeyboardThemes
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

@Composable
fun WidgetsScreen() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    var battery by remember { mutableStateOf(prefs.getBoolean(Prefs.CARD_BATTERY, true)) }
    var quote by remember { mutableStateOf(prefs.getBoolean(Prefs.CARD_QUOTE, true)) }
    var note by remember { mutableStateOf(prefs.getBoolean(Prefs.CARD_NOTE, false)) }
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
            "Ces cartes s'affichent sous l'horloge de l'écran d'accueil Sunny Deck.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SwitchRow("Batterie", null, battery) { battery = it; prefs.edit().putBoolean(Prefs.CARD_BATTERY, it).apply() }
        SwitchRow("Citation du jour", null, quote) { quote = it; prefs.edit().putBoolean(Prefs.CARD_QUOTE, it).apply() }
        SwitchRow("Note rapide", null, note) { note = it; prefs.edit().putBoolean(Prefs.CARD_NOTE, it).apply() }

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

        SectionTitle("Widgets pour l'accueil du téléphone")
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

// ---------------------------------------------------------------- Claviers

@Composable
fun KeyboardScreen(tick: Int) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    val enabled = remember(tick) { ModuleStatus.keyboardEnabled(ctx) }
    val selected = remember(tick) { ModuleStatus.keyboardSelected(ctx) }
    var theme by remember { mutableStateOf(prefs.getString(Prefs.KB_THEME, KeyboardThemes.all.first().id) ?: "luffy") }
    var vibrate by remember { mutableStateOf(prefs.getBoolean(Prefs.KB_VIBRATE, true)) }
    var test by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        InfoCard(
            when {
                selected -> "Actif"
                enabled -> "Activé, pas encore choisi"
                else -> "Inactif"
            },
            "Clavier AZERTY complet avec accents et symboles. Il fonctionne entièrement hors ligne : il n'a aucun accès à Internet.",
            highlight = selected,
        )
        Button(onClick = { SystemActions.start(ctx, Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }, modifier = Modifier.fillMaxWidth()) {
            Text("1. Activer le clavier Sunny Deck")
        }
        Text(
            "Android affiche un avertissement pour tout clavier installé : c'est normal.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = { ctx.getSystemService(InputMethodManager::class.java)?.showInputMethodPicker() },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("2. Choisir le clavier Sunny Deck") }

        SectionTitle("Thème")
        Text(
            "Vous pouvez aussi changer de thème en glissant sur la barre d'espace, ou en touchant le nom du thème en haut du clavier.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        KeyboardThemes.all.forEach { t ->
            val isSel = t.id == theme
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .border(if (isSel) 2.dp else 1.dp, if (isSel) SunnyColors.Gold else MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    .clickable {
                        theme = t.id
                        prefs.edit().putString(Prefs.KB_THEME, t.id).apply()
                    }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(t.background, t.key, t.accent).forEach { c ->
                        Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(Color(c)))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(t.name, modifier = Modifier.weight(1f), fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal)
                if (isSel) Text("Choisi", color = SunnyColors.Gold, fontSize = 12.sp)
            }
        }
        SwitchRow("Vibration au toucher", null, vibrate) {
            vibrate = it
            prefs.edit().putBoolean(Prefs.KB_VIBRATE, it).apply()
        }
        SectionTitle("Essai")
        OutlinedTextField(
            value = test,
            onValueChange = { test = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Touchez ici pour essayer le clavier") },
        )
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
