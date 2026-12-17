@file:OptIn(ExperimentalMaterial3Api::class)

package com.thousandlabs.sunnydeck.ui

import android.app.role.RoleManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thousandlabs.sunnydeck.BuildConfig
import com.thousandlabs.sunnydeck.Screen
import com.thousandlabs.sunnydeck.data.Backup
import com.thousandlabs.sunnydeck.data.Prefs
import com.thousandlabs.sunnydeck.data.SystemActions
import com.thousandlabs.sunnydeck.data.Updater
import com.thousandlabs.sunnydeck.data.WallpaperStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// ---------------------------------------------------------------- Accueil des réglages

@Composable
fun HubScreen(tick: Int, updater: Updater, go: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val homeActive = remember(tick) { SystemActions.isDefaultHome(ctx) }
    val wallpaperActive = remember(tick) { SystemActions.isLiveWallpaperActive(ctx) }
    val batteryOk = remember(tick) { SystemActions.isBatteryExempt(ctx) }
    val floatingOn = com.thousandlabs.sunnydeck.floating.FloatingService.running

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(Modifier.padding(bottom = 4.dp)) {
                Text(
                    "Personnalisation One Piece de votre téléphone. Chaque module s'active séparément et se désactive à tout moment.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item { UpdateBanner(updater) }
        item { SectionTitle("Modules") }
        item {
            ModuleCard(
                Icons.Outlined.Home, "Écran d'accueil et icônes",
                if (homeActive) "Actif" else "Inactif", active = homeActive,
            ) { go(Screen.LAUNCHER) }
        }
        item {
            ModuleCard(
                Icons.Outlined.Wallpaper, "Fond d'écran animé",
                if (wallpaperActive) "Actif" else "Inactif", active = wallpaperActive,
            ) { go(Screen.WALLPAPER) }
        }
        item { ModuleCard(Icons.Outlined.Widgets, "Widgets", "Aperçus, accueil Sunny Deck et accueil HiOS") { go(Screen.WIDGETS) } }
        item { ModuleCard(Icons.Outlined.Keyboard, "Thèmes de clavier", "Images One Piece pour Gboard") { go(Screen.KEYBOARD) } }
        item {
            ModuleCard(
                Icons.Outlined.PictureInPictureAlt, "Éléments flottants",
                if (floatingOn) "Actif" else "Inactif", active = floatingOn,
            ) { go(Screen.FLOATING) }
        }
        item { SectionTitle("Système") }
        item {
            ModuleCard(
                Icons.Outlined.BatteryChargingFull, "Fonctionnement en arrière-plan",
                if (batteryOk) "Autorisé" else "À configurer", active = batteryOk,
            ) { go(Screen.BACKGROUND) }
        }
        item { ModuleCard(Icons.Outlined.Backup, "Sauvegarde", "Exporter ou restaurer") { go(Screen.BACKUP) } }
        item { ModuleCard(Icons.AutoMirrored.Outlined.MenuBook, "Comment faire", null) { go(Screen.GUIDE) } }
        item { ModuleCard(Icons.Outlined.NewReleases, "Nouveautés", "Version ${BuildConfig.VERSION_NAME}") { go(Screen.NEWS) } }
        item { ModuleCard(Icons.Outlined.Info, "À propos", null) { go(Screen.ABOUT) } }
    }
}

@Composable
fun UpdateBanner(updater: Updater) {
    val latest = updater.latest ?: return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SunnyColors.Gold.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, SunnyColors.Gold),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.SystemUpdate, null, tint = SunnyColors.Gold)
                Spacer(Modifier.width(10.dp))
                Text("Nouvelle version $latest disponible", style = MaterialTheme.typography.titleSmall)
            }
            val progress = updater.progress
            when {
                progress != null -> LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                updater.ready != null -> Button(onClick = { updater.install(ctx) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Installer")
                }
                else -> Button(onClick = { scope.launch { updater.download(ctx) } }, modifier = Modifier.fillMaxWidth()) {
                    Text("Télécharger")
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Écran d'accueil

@Composable
fun LauncherScreen(tick: Int) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    val active = remember(tick) { SystemActions.isDefaultHome(ctx) }
    val badgesAllowed = remember(tick) { com.thousandlabs.sunnydeck.launcher.BadgeService.enabled(ctx) }
    val lockAllowed = remember(tick) { com.thousandlabs.sunnydeck.launcher.LockService.enabled(ctx) }
    var columns by remember { mutableIntStateOf(prefs.getInt(Prefs.COLUMNS, 4)) }
    var rows by remember { mutableIntStateOf(prefs.getInt(Prefs.GRID_ROWS, 6)) }
    var iconSize by remember { mutableIntStateOf(prefs.getInt(Prefs.ICON_SIZE, 1)) }
    var iconStyle by remember { mutableIntStateOf(prefs.getInt(Prefs.ICON_STYLE, 0)) }
    var labels by remember { mutableStateOf(prefs.getBoolean(Prefs.SHOW_LABELS, true)) }
    var swipe by remember { mutableStateOf(prefs.getBoolean(Prefs.SWIPE_DOWN_NOTIF, true)) }
    var badges by remember { mutableStateOf(prefs.getBoolean(Prefs.BADGES, true)) }
    var doubleTap by remember { mutableStateOf(prefs.getBoolean(Prefs.DOUBLE_TAP_LOCK, false)) }
    var autoAdd by remember { mutableStateOf(prefs.getBoolean(Prefs.AUTO_ADD, true)) }
    var lockLayout by remember { mutableStateOf(prefs.getBoolean(Prefs.LOCK_LAYOUT, false)) }
    var hidden by remember { mutableStateOf(Prefs.list(prefs, Prefs.HIDDEN_APPS)) }
    val labelsByKey = remember(hidden) {
        com.thousandlabs.sunnydeck.launcher.AppRepo.load(ctx).associate { it.key to it.label }
    }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        InfoCard(
            if (active) "Actif" else "Inactif",
            if (active) "Sunny Deck est votre écran d'accueil. Votre accueil HiOS reste intact : vous pouvez y revenir à tout moment."
            else "Essayez d'abord l'aperçu : il ouvre l'accueil Sunny Deck sans rien changer à votre téléphone.",
            highlight = active,
        )
        OutlinedButton(
            onClick = { SystemActions.start(ctx, android.content.Intent(ctx, com.thousandlabs.sunnydeck.launcher.HomeActivity::class.java)) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Aperçu de l'accueil Sunny Deck") }
        Button(
            onClick = {
                var asked = false
                if (!active && Build.VERSION.SDK_INT >= 29) {
                    val rm = ctx.getSystemService(RoleManager::class.java)
                    if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                        roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
                        asked = true
                    }
                }
                if (!asked) SystemActions.openHomeSettings(ctx)
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (active) "Changer d'écran d'accueil" else "Définir comme écran d'accueil") }
        Text(
            "Pour revenir à l'accueil HiOS : Réglages du téléphone, Applications par défaut, Application d'accueil, puis le lanceur HiOS.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SectionTitle("Grille et icônes")
        ChoiceRow("Colonnes", listOf(4 to "4", 5 to "5"), columns) {
            columns = it
            prefs.edit().putInt(Prefs.COLUMNS, it).apply()
        }
        ChoiceRow("Lignes", listOf(5 to "5", 6 to "6", 7 to "7"), rows) {
            rows = it
            prefs.edit().putInt(Prefs.GRID_ROWS, it).apply()
        }
        ChoiceRow("Taille des icônes", listOf(0 to "Petite", 1 to "Normale", 2 to "Grande"), iconSize) {
            iconSize = it
            prefs.edit().putInt(Prefs.ICON_SIZE, it).apply()
        }
        ChoiceRow("Style des icônes", listOf(0 to "D'origine", 1 to "Médaillon doré"), iconStyle) {
            iconStyle = it
            prefs.edit().putInt(Prefs.ICON_STYLE, it).apply()
        }
        SwitchRow("Afficher le nom des applis", null, labels) {
            labels = it
            prefs.edit().putBoolean(Prefs.SHOW_LABELS, it).apply()
        }

        SectionTitle("Comportement")
        SwitchRow("Pastilles de notifications", if (badges && !badgesAllowed) "Autorisation à donner : touchez ici" else "Nombre de notifications sur les icônes", badges) {
            badges = it
            prefs.edit().putBoolean(Prefs.BADGES, it).apply()
            if (it && !badgesAllowed) com.thousandlabs.sunnydeck.launcher.BadgeService.openSettings(ctx)
        }
        SwitchRow("Double appui pour verrouiller l'écran", if (doubleTap && !lockAllowed) "Activez Sunny Deck dans Accessibilité" else null, doubleTap) {
            doubleTap = it
            prefs.edit().putBoolean(Prefs.DOUBLE_TAP_LOCK, it).apply()
            if (it && !lockAllowed) com.thousandlabs.sunnydeck.launcher.LockService.openSettings(ctx)
        }
        SwitchRow("Glisser vers le bas : notifications", null, swipe) {
            swipe = it
            prefs.edit().putBoolean(Prefs.SWIPE_DOWN_NOTIF, it).apply()
        }
        SwitchRow("Ajouter les nouvelles applis à l'accueil", null, autoAdd) {
            autoAdd = it
            prefs.edit().putBoolean(Prefs.AUTO_ADD, it).apply()
        }
        SwitchRow("Verrouiller la disposition", "Empêche les déplacements et suppressions par erreur", lockLayout) {
            lockLayout = it
            prefs.edit().putBoolean(Prefs.LOCK_LAYOUT, it).apply()
        }

        SectionTitle("Applis masquées (${hidden.size})")
        if (hidden.isEmpty()) {
            Text(
                "Pour masquer une appli : appui long sur elle dans la liste des applis, puis « Masquer ».",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        hidden.forEach { key ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(labelsByKey[key] ?: key, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    hidden = hidden - key
                    Prefs.setList(prefs, Prefs.HIDDEN_APPS, hidden)
                }) { Text("Afficher") }
            }
        }
    }
}

// ---------------------------------------------------------------- Arrière-plan

@Composable
fun BackgroundScreen(tick: Int) {
    val ctx = LocalContext.current
    val ok = remember(tick) { SystemActions.isBatteryExempt(ctx) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        InfoCard(
            if (ok) "Autorisé" else "À configurer",
            "HiOS ferme parfois les applis en arrière-plan pour économiser la batterie. " +
                "Autoriser Sunny Deck évite que l'écran d'accueil se recharge ou que le fond animé s'arrête.",
            highlight = ok,
        )
        Button(onClick = { SystemActions.requestBatteryExemption(ctx) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (ok) "Vérifier l'autorisation" else "Autoriser le fonctionnement en arrière-plan")
        }
        OutlinedButton(onClick = { SystemActions.openAppDetails(ctx, ctx.packageName) }, modifier = Modifier.fillMaxWidth()) {
            Text("Ouvrir les réglages de l'appli")
        }
        InfoCard(
            "Conseil",
            "Dans les réglages de l'appli, ouvrez la rubrique batterie et choisissez « Aucune restriction » si elle existe. " +
                "Vous pouvez aussi verrouiller Sunny Deck dans les applis récentes.",
        )
    }
}

// ---------------------------------------------------------------- Sauvegarde

@Composable
fun BackupScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val ok = withContext(Dispatchers.IO) { Backup.export(ctx, uri) }
                busy = false
                SystemActions.toast(ctx, if (ok) "Sauvegarde enregistrée." else "La sauvegarde a échoué.")
            }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val ok = withContext(Dispatchers.IO) { Backup.restore(ctx, uri) }
                busy = false
                SystemActions.toast(ctx, if (ok) "Sauvegarde restaurée." else "Ce fichier n'est pas une sauvegarde Sunny Deck valide.")
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        InfoCard(
            null,
            "La sauvegarde regroupe dans un seul fichier vos réglages, vos applis épinglées et vos visuels. " +
                "Gardez-la avant de changer de téléphone ou de réinstaller l'appli.",
        )
        Button(onClick = { exporter.launch("SunnyDeck-sauvegarde.zip") }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.Backup, null)
            Spacer(Modifier.width(8.dp))
            Text("Exporter une sauvegarde")
        }
        OutlinedButton(
            onClick = { importer.launch(arrayOf("application/zip", "application/octet-stream")) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Outlined.Restore, null)
            Spacer(Modifier.width(8.dp))
            Text("Restaurer une sauvegarde")
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(
            "La restauration remplace les réglages et les visuels actuels.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------- Guide

private val guide = listOf(
    "Essayer avant de choisir" to "Dans « Écran d'accueil », touchez « Aperçu » : l'accueil Sunny Deck s'ouvre sans rien changer. Revenez en arrière pour le quitter.",
    "Activer l'écran d'accueil" to "Touchez « Définir comme écran d'accueil » et choisissez Sunny Deck. Votre accueil HiOS reste intact : choisissez-le de nouveau pour y revenir.",
    "Pages" to "Glissez à gauche ou à droite pour changer de page. Une page se crée quand vous déposez une icône sur la page vide de droite ; une page vide disparaît d'elle-même.",
    "Déplacer une icône" to "Appui long sur l'icône, puis faites-la glisser. Approchez-la du bord pour changer de page, ou déposez-la dans le dock.",
    "Créer un dossier" to "Déposez une appli sur une autre. Touchez le dossier pour l'ouvrir et touchez son nom pour le renommer.",
    "Menu d'une appli" to "Appui long sans bouger : raccourcis de l'appli (par exemple nouveau message), retrait, informations, désinstallation.",
    "Mode édition" to "Appui long sur une zone vide ou pincement de l'écran. Ajoutez des widgets, changez le fond, déplacez ou redimensionnez les widgets avec la poignée dorée.",
    "Widgets" to "En mode édition, touchez Widgets : vous voyez un aperçu de chaque widget de vos applis et de Sunny Deck. Touchez-en un pour l'ajouter.",
    "Liste des applis" to "Glissez vers le haut. Recherche en haut, catégories en onglets, lettres sur le côté pour aller plus vite. Appui long pour ajouter une appli à l'accueil ou la masquer.",
    "Pastilles et double appui" to "Dans « Écran d'accueil », activez les pastilles de notifications et le double appui pour verrouiller. Le téléphone demande une autorisation la première fois.",
    "Fond d'écran" to "Importez des images, des GIF ou des vidéos, puis cochez ceux à afficher. Choisissez l'intervalle librement. Touchez un visuel pour choisir la zone affichée et voir l'aperçu.",
    "Vidéos en fond d'écran" to "Si une vidéo est cochée, seules les vidéos défilent : Android ne permet pas de mélanger vidéos et images. Appliquez de nouveau le fond après ce changement.",
    "Thèmes de clavier" to "Dans « Thèmes de clavier », choisissez un visuel, réglez l'assombrissement, enregistrez l'image, puis ajoutez-la dans Gboard : Thème, Mes images.",
    "Utiliser la bulle flottante" to "Dans « Éléments flottants », autorisez l'affichage puis touchez « Afficher la bulle ». Touchez-la pour ouvrir une note, un chronomètre, un minuteur ou vos raccourcis.",
    "Éviter les coupures de HiOS" to "Ouvrez « Fonctionnement en arrière-plan » et autorisez Sunny Deck.",
    "Sauvegarder" to "Ouvrez « Sauvegarde » et exportez le fichier : réglages, disposition de l'accueil et visuels.",
    "Mettre à jour" to "Quand une nouvelle version existe, un bandeau apparaît en haut des réglages : touchez « Télécharger », puis « Installer ».",
)

@Composable
fun GuideScreen() {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(guide.size) { i -> InfoCard(guide[i].first, guide[i].second) }
    }
}

// ---------------------------------------------------------------- Nouveautés

@Composable
fun NewsScreen() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge, color = SunnyColors.Gold)
        listOf(
            "Nouvel écran d'accueil" to "Pages, glisser-déposer, dossiers, widgets de toutes vos applis redimensionnables, dock, raccourcis d'applis, pastilles de notifications, double appui pour verrouiller, pincement pour le mode édition, ajout automatique des nouvelles applis, disposition verrouillable.",
            "Liste des applis" to "Recherche, onglets de catégories, index alphabétique et applis masquées.",
            "Fond d'écran" to "Images recadrées sans déformation, zone réglable à la main, GIF et vidéos animés, choix des visuels et intervalle libre en secondes, minutes ou heures.",
            "Aperçus" to "Aperçu de l'accueil sans l'activer, aperçu plein écran des visuels, aperçu de chaque widget et du thème de clavier.",
            "Thèmes de clavier" to "Le clavier Sunny Deck laisse la place à Gboard, plus complet : Sunny Deck prépare vos images de thème.",
        ).forEach { (t, b) -> InfoCard(t, b) }

    }
}

// ---------------------------------------------------------------- À propos

@Composable
fun AboutScreen(updater: Updater) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Sunny Deck", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(
            "Version ${BuildConfig.VERSION_NAME}  ·  Thousand Labs Games",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(4.dp))
        UpdateBanner(updater)
        OutlinedButton(
            onClick = {
                scope.launch {
                    updater.check()
                    if (updater.latest == null) SystemActions.toast(ctx, "Vous avez la dernière version.")
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Vérifier les mises à jour") }
        OutlinedButton(onClick = { SystemActions.openUrl(ctx, Prefs.REPO_URL) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null)
            Spacer(Modifier.width(8.dp))
            Text("Dépôt officiel sur GitHub")
        }
        InfoCard(
            "Confidentialité",
            "Aucun compte, aucune publicité, aucun pistage. Internet sert uniquement à vérifier et télécharger les mises à jour sur GitHub. Vos visuels restent sur votre téléphone.",
        )
    }
}
