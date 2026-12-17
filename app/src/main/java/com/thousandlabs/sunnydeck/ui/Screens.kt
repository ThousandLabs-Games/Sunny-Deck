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
    val keyboardOn = remember(tick) { ModuleStatus.keyboardSelected(ctx) }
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
        item { ModuleCard(Icons.Outlined.Widgets, "Widgets", "Accueil Sunny Deck et accueil HiOS") { go(Screen.WIDGETS) } }
        item {
            ModuleCard(
                Icons.Outlined.Keyboard, "Claviers à thème",
                if (keyboardOn) "Actif" else "Inactif", active = keyboardOn,
            ) { go(Screen.KEYBOARD) }
        }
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
    var columns by remember { mutableIntStateOf(prefs.getInt(Prefs.COLUMNS, 4)) }
    var iconStyle by remember { mutableIntStateOf(prefs.getInt(Prefs.ICON_STYLE, 1)) }
    var showClock by remember { mutableStateOf(prefs.getBoolean(Prefs.SHOW_CLOCK, true)) }
    var swipe by remember { mutableStateOf(prefs.getBoolean(Prefs.SWIPE_DOWN_NOTIF, true)) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        InfoCard(
            if (active) "Actif" else "Inactif",
            if (active) "Sunny Deck est votre écran d'accueil."
            else "Sunny Deck n'est pas encore votre écran d'accueil.",
            highlight = active,
        )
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
            "Pour revenir à l'accueil d'origine, ouvrez la même page et choisissez le lanceur HiOS.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SectionTitle("Affichage")
        ChoiceRow("Colonnes", listOf(4 to "4", 5 to "5"), columns) {
            columns = it
            prefs.edit().putInt(Prefs.COLUMNS, it).apply()
        }
        ChoiceRow("Style des icônes", listOf(1 to "Médaillon doré", 0 to "D'origine"), iconStyle) {
            iconStyle = it
            prefs.edit().putInt(Prefs.ICON_STYLE, it).apply()
        }
        SwitchRow("Afficher l'horloge", "Heure et date en haut de l'écran", showClock) {
            showClock = it
            prefs.edit().putBoolean(Prefs.SHOW_CLOCK, it).apply()
        }
        SwitchRow("Glisser vers le bas", "Ouvre le volet des notifications, si HiOS le permet", swipe) {
            swipe = it
            prefs.edit().putBoolean(Prefs.SWIPE_DOWN_NOTIF, it).apply()
        }
    }
}

// ---------------------------------------------------------------- Fond d'écran animé

@Composable
fun WallpaperScreen(tick: Int) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    val scope = rememberCoroutineScope()
    val active = remember(tick) { SystemActions.isLiveWallpaperActive(ctx) }
    var files by remember { mutableStateOf(WallpaperStore.files(ctx)) }
    var importing by remember { mutableStateOf<String?>(null) }
    var toDelete by remember { mutableStateOf<File?>(null) }
    var interval by remember { mutableIntStateOf(prefs.getInt(Prefs.WP_INTERVAL, 30)) }
    var shuffle by remember { mutableStateOf(prefs.getBoolean(Prefs.WP_SHUFFLE, true)) }
    var motion by remember { mutableStateOf(prefs.getBoolean(Prefs.WP_MOTION, true)) }
    var parallax by remember { mutableStateOf(prefs.getBoolean(Prefs.WP_PARALLAX, true)) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                var ok = 0
                uris.forEachIndexed { i, uri ->
                    importing = "Importation ${i + 1} sur ${uris.size}"
                    if (withContext(Dispatchers.IO) { WallpaperStore.import(ctx, uri, i) }) ok++
                }
                importing = null
                files = WallpaperStore.files(ctx)
                WallpaperStore.notifyChanged(ctx)
                Toast.makeText(ctx, "$ok visuel(s) importé(s)", Toast.LENGTH_SHORT).show()
            }
        }
    }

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
                    if (active) "Actif" else "Inactif",
                    if (active) "Le fond animé Sunny Deck est appliqué."
                    else "Appliquez le fond animé pour le voir sur votre écran d'accueil. Si HiOS le propose, choisissez aussi l'écran de verrouillage.",
                    highlight = active,
                )
                Button(onClick = { SystemActions.applyLiveWallpaper(ctx) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (active) "Appliquer de nouveau" else "Appliquer le fond animé")
                }
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = importing == null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.AddPhotoAlternate, null)
                    Spacer(Modifier.width(8.dp))
                    Text(importing ?: "Importer des visuels")
                }
                Text(
                    "Les visuels sont recadrés automatiquement au format de l'écran. Vos fichiers d'origine ne sont pas modifiés.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                SectionTitle("Animation")
                ChoiceRow(
                    "Changer de visuel toutes les",
                    listOf(10 to "10 s", 30 to "30 s", 60 to "1 min", 300 to "5 min", 900 to "15 min"),
                    interval,
                ) {
                    interval = it
                    prefs.edit().putInt(Prefs.WP_INTERVAL, it).apply()
                }
                SwitchRow("Ordre aléatoire", null, shuffle) {
                    shuffle = it
                    prefs.edit().putBoolean(Prefs.WP_SHUFFLE, it).apply()
                }
                SwitchRow("Mouvement lent", "Zoom et déplacement doux. Désactivez pour économiser la batterie.", motion) {
                    motion = it
                    prefs.edit().putBoolean(Prefs.WP_MOTION, it).apply()
                }
                SwitchRow("Effet de profondeur", "Le visuel suit le défilement des pages d'accueil", parallax) {
                    parallax = it
                    prefs.edit().putBoolean(Prefs.WP_PARALLAX, it).apply()
                }
                SectionTitle("Vos visuels (${files.size})")
                if (files.isEmpty()) {
                    Text(
                        "Aucun visuel pour le moment. Un décor marin animé s'affiche en attendant.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        items(files, key = { it.name }) { f -> Thumbnail(f) { toDelete = f } }
    }

    val pending = toDelete
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Retirer ce visuel ?") },
            text = { Text("Il sera retiré du fond animé. L'image d'origine reste sur votre téléphone.") },
            confirmButton = {
                TextButton(onClick = {
                    pending.delete()
                    toDelete = null
                    files = WallpaperStore.files(ctx)
                    WallpaperStore.notifyChanged(ctx)
                }) { Text("Retirer") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun Thumbnail(file: File, onDelete: () -> Unit) {
    val image by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { WallpaperStore.decodeFile(file, 180, 400)?.asImageBitmap() }
    }
    Box(
        Modifier
            .aspectRatio(9f / 20f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
    ) {
        image?.let {
            Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(32.dp)
                .clip(CircleShape)
                .background(Color(0x99000000)),
        ) {
            Icon(Icons.Outlined.Delete, contentDescription = "Retirer", tint = Color.White, modifier = Modifier.size(18.dp))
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
    "Activer l'écran d'accueil" to "Ouvrez « Écran d'accueil et icônes », puis « Définir comme écran d'accueil ». Choisissez Sunny Deck dans la liste proposée par le téléphone.",
    "Revenir à l'accueil d'origine" to "Ouvrez la même page et choisissez le lanceur HiOS. Rien n'est perdu : vous pouvez repasser sur Sunny Deck à tout moment.",
    "Voir toutes les applications" to "Sur l'écran d'accueil, glissez vers le haut ou touchez la flèche au-dessus du dock. Une barre de recherche permet de trouver une appli rapidement.",
    "Épingler une application" to "Faites un appui long sur une appli, puis choisissez « Ajouter à l'accueil » ou « Ajouter au dock ». Le dock contient jusqu'à 5 applis.",
    "Ouvrir les réglages depuis l'accueil" to "Faites un appui long sur une zone vide de l'écran d'accueil.",
    "Créer le fond animé" to "Ouvrez « Fond d'écran animé », touchez « Importer des visuels » et choisissez vos images, puis « Appliquer le fond animé ». Les visuels défilent en fondu avec un zoom lent.",
    "Écran de verrouillage" to "Au moment d'appliquer le fond animé, si HiOS demande où l'appliquer, choisissez l'écran d'accueil et l'écran de verrouillage. Sinon, il ne s'affichera que sur l'accueil.",
    "Économiser la batterie" to "Le fond animé s'arrête dès qu'il n'est plus visible. Pour consommer encore moins, désactivez « Mouvement lent » et choisissez un intervalle plus long.",
    "Cartes de l'accueil" to "Dans « Widgets », choisissez les cartes affichées sous l'horloge de Sunny Deck : batterie, citation du jour et note rapide. Touchez la citation pour passer à la suivante.",
    "Widgets sur l'accueil HiOS" to "Dans « Widgets », touchez « Ajouter » à côté du widget voulu. Sinon, faites un appui long sur l'accueil HiOS, ouvrez Widgets et cherchez Sunny Deck.",
    "Activer le clavier" to "Dans « Claviers à thème », touchez « Activer le clavier Sunny Deck », cochez-le, puis revenez et touchez « Choisir le clavier Sunny Deck ».",
    "Changer de thème de clavier" to "Glissez le doigt sur la barre d'espace, ou touchez le nom du thème en haut du clavier. Thèmes : Luffy, Gear 5, Zoro, Sanji et Shanks.",
    "Accents et symboles" to "La touche « é à » affiche les lettres accentuées, la touche « 123 » les chiffres et symboles. Deux appuis rapides sur la flèche bloquent les majuscules.",
    "Utiliser la bulle flottante" to "Dans « Éléments flottants », autorisez l'affichage puis touchez « Afficher la bulle ». Touchez la bulle pour ouvrir une note, un chronomètre, un minuteur ou vos raccourcis. Déplacez-la en la faisant glisser.",
    "Gérer les fenêtres flottantes" to "Faites glisser la barre de titre pour déplacer une fenêtre, et le coin en bas à droite pour la redimensionner. Le tiret la réduit, la croix la ferme.",
    "Éviter les coupures de HiOS" to "Ouvrez « Fonctionnement en arrière-plan » et autorisez Sunny Deck.",
    "Sauvegarder" to "Ouvrez « Sauvegarde » et exportez le fichier. Il contient vos réglages, vos applis épinglées et vos visuels.",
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
            "Widgets" to "Horloge, batterie, note rapide, citation du jour et raccourcis, pour l'accueil HiOS. Cartes batterie, citation et note sur l'accueil Sunny Deck.",
            "Claviers à thème" to "Clavier AZERTY complet et hors ligne, avec accents et symboles, en cinq thèmes : Luffy, Gear 5, Zoro, Sanji et Shanks.",
            "Éléments flottants" to "Bulle déplaçable et fenêtres flottantes redimensionnables : note, chronomètre, minuteur et raccourcis, plusieurs à la fois.",
            "Écran d'accueil et fond animé" to "Toujours disponibles : accueil One Piece, icônes en médaillon et diaporama animé de vos visuels.",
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
