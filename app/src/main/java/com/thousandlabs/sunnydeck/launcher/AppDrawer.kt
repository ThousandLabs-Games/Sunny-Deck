package com.thousandlabs.sunnydeck.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewWeek
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thousandlabs.sunnydeck.data.Prefs
import com.thousandlabs.sunnydeck.ui.SunnyColors
import kotlinx.coroutines.launch
import java.text.Normalizer

private fun initial(label: String): Char {
    val n = Normalizer.normalize(label.trim(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
    val ch = n.firstOrNull()?.uppercaseChar() ?: '#'
    return if (ch in 'A'..'Z') ch else '#'
}

/** Liste de toutes les applis : recherche, catégories, index alphabétique, applis masquées. */
@Composable
fun AppDrawer(c: HomeController, apps: List<AppEntry>, look: IconLook, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var hidden by remember { mutableStateOf(Prefs.list(c.prefs, Prefs.HIDDEN_APPS).toSet()) }
    val visible = remember(apps, hidden) { apps.filter { it.key !in hidden } }
    val categories = remember(visible) {
        listOf("Tout") + visible.map { it.category }.distinct().sortedWith(compareBy({ it == "Autres" }, { it }))
    }
    val shown = remember(visible, query, tab, categories) {
        val q = query.trim()
        when {
            q.isNotEmpty() -> visible.filter { it.label.contains(q, ignoreCase = true) }
            tab == 0 || tab >= categories.size -> visible
            else -> visible.filter { it.category == categories[tab] }
        }
    }
    val gridState = rememberLazyGridState()
    val letters = remember(shown) { shown.map { initial(it.label) }.distinct() }

    Column(
        Modifier
            .fillMaxSize()
            .background(SunnyColors.Navy.copy(alpha = 0.93f))
            .systemBarsPadding()
    ) {
        Row(
            Modifier
                .padding(horizontal = 12.dp)
                .pointerInput(Unit) { detectVerticalDragGestures { _, dy -> if (dy > 20f) onClose() } },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                placeholder = { Text("Rechercher des applications") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(26.dp),
            )
            IconButton(onClick = onClose) {
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Fermer", tint = SunnyColors.Gold)
            }
        }
        if (query.isBlank()) {
            ScrollableTabRow(
                selectedTabIndex = tab.coerceIn(0, categories.size - 1),
                containerColor = Color.Transparent,
                contentColor = Color.White,
                edgePadding = 12.dp,
                divider = {},
            ) {
                categories.forEachIndexed { i, cat ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(cat, fontSize = 15.sp) })
                }
            }
        }
        Row(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(c.cols),
                state = gridState,
                modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 6.dp),
            ) {
                items(shown, key = { it.key }) { app ->
                    Box(
                        Modifier.iconGestures(
                            key = app.key, canDrag = false,
                            onTap = { launchApp(ctx, app); onClose() },
                            onLongPress = { menuFor = app.key },
                        )
                    ) {
                        AppIconBody(app, look, showLabel = true)
                        AppMenu(
                            expanded = menuFor == app.key, app = app, onDismiss = { menuFor = null },
                            extra = listOf(
                                MenuAction("Ajouter à l'écran d'accueil", Icons.Outlined.AddToHomeScreen) { c.addApp(app.key) },
                                MenuAction("Ajouter au dock", Icons.Outlined.ViewWeek) { c.addToDock(app.key) },
                                MenuAction("Masquer l'application", Icons.Outlined.VisibilityOff) {
                                    hidden = hidden + app.key
                                    Prefs.setList(c.prefs, Prefs.HIDDEN_APPS, hidden.toList())
                                },
                            ),
                        )
                    }
                }
            }
            // Index alphabétique : toucher ou glisser pour aller à une lettre.
            if (query.isBlank() && letters.size > 3) {
                fun jump(y: Float, height: Float) {
                    val idx = ((y / height) * letters.size).toInt().coerceIn(0, letters.size - 1)
                    val target = shown.indexOfFirst { initial(it.label) == letters[idx] }
                    if (target >= 0) scope.launch { gridState.scrollToItem(target) }
                }
                Column(
                    Modifier
                        .width(22.dp)
                        .fillMaxHeight()
                        .padding(vertical = 8.dp)
                        .pointerInput(letters) {
                            detectTapGestures { jump(it.y, size.height.toFloat()) }
                        }
                        .pointerInput(letters) {
                            detectVerticalDragGestures { change, _ -> jump(change.position.y, size.height.toFloat()) }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    letters.forEach { l ->
                        Text(l.toString(), color = SunnyColors.Gold, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
