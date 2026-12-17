package com.thousandlabs.sunnydeck.launcher

import android.content.Context
import com.thousandlabs.sunnydeck.data.Prefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class ItemType { APP, FOLDER, WIDGET, SUNNY }

/** Un élément de l'écran d'accueil : appli, dossier, widget d'une appli ou widget Sunny Deck. */
data class HomeItem(
    val id: Long,
    val type: ItemType,
    val page: Int,
    val x: Int,
    val y: Int,
    val w: Int = 1,
    val h: Int = 1,
    val app: String = "",
    val apps: List<String> = emptyList(),
    val name: String = "",
    val widgetId: Int = -1,
    val sunny: String = "",
)

data class HomeLayout(val pages: Int, val items: List<HomeItem>, val dock: List<String>)

object SunnyKinds {
    val all = listOf("clock", "battery", "quote", "note")
    fun title(kind: String) = when (kind) {
        "clock" -> "Horloge"
        "battery" -> "Batterie"
        "quote" -> "Citation du jour"
        "note" -> "Note rapide"
        else -> kind
    }
    fun size(kind: String, cols: Int): Pair<Int, Int> = when (kind) {
        "clock" -> cols to 2
        "battery" -> 2 to 1
        "quote" -> cols to 1
        "note" -> 2 to 2
        else -> 2 to 1
    }
}

object HomeStore {
    private fun file(ctx: Context) = File(ctx.filesDir, "home_layout.json")

    fun exists(ctx: Context) = file(ctx).exists()

    fun load(ctx: Context): HomeLayout? = try {
        val f = file(ctx)
        if (!f.exists()) null else fromJson(JSONObject(f.readText()))
    } catch (t: Throwable) {
        null
    }

    fun save(ctx: Context, layout: HomeLayout) {
        try {
            val f = file(ctx)
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(toJson(layout).toString())
            tmp.renameTo(f)
        } catch (t: Throwable) {
        }
    }

    /** Première disposition : horloge, applis épinglées de l'ancienne version, dock. */
    fun initial(ctx: Context, cols: Int, rows: Int): HomeLayout {
        val p = Prefs.get(ctx)
        var layout = HomeLayout(1, emptyList(), Prefs.list(p, Prefs.DOCK_APPS))
        layout = LayoutOps.add(layout, ItemType.SUNNY, cols, 2, cols, rows, sunny = "clock")
        Prefs.list(p, Prefs.HOME_APPS).forEach { key ->
            layout = LayoutOps.add(layout, ItemType.APP, 1, 1, cols, rows, app = key)
        }
        return layout
    }

    fun toJson(l: HomeLayout): JSONObject {
        val items = JSONArray()
        l.items.forEach { i ->
            items.put(
                JSONObject()
                    .put("id", i.id).put("type", i.type.name).put("page", i.page)
                    .put("x", i.x).put("y", i.y).put("w", i.w).put("h", i.h)
                    .put("app", i.app).put("apps", JSONArray(i.apps)).put("name", i.name)
                    .put("widgetId", i.widgetId).put("sunny", i.sunny)
            )
        }
        return JSONObject().put("pages", l.pages).put("items", items).put("dock", JSONArray(l.dock))
    }

    fun fromJson(o: JSONObject): HomeLayout {
        val items = mutableListOf<HomeItem>()
        val arr = o.optJSONArray("items") ?: JSONArray()
        for (k in 0 until arr.length()) {
            val j = arr.getJSONObject(k)
            val appsArr = j.optJSONArray("apps") ?: JSONArray()
            items += HomeItem(
                id = j.optLong("id"),
                type = try { ItemType.valueOf(j.optString("type")) } catch (t: Throwable) { ItemType.APP },
                page = j.optInt("page"), x = j.optInt("x"), y = j.optInt("y"),
                w = j.optInt("w", 1), h = j.optInt("h", 1),
                app = j.optString("app"),
                apps = (0 until appsArr.length()).map { appsArr.getString(it) },
                name = j.optString("name"),
                widgetId = j.optInt("widgetId", -1),
                sunny = j.optString("sunny"),
            )
        }
        val dockArr = o.optJSONArray("dock") ?: JSONArray()
        return HomeLayout(
            pages = maxOf(1, o.optInt("pages", 1)),
            items = items,
            dock = (0 until dockArr.length()).map { dockArr.getString(it) },
        )
    }
}

object LayoutOps {
    private var lastId = 0L

    fun newId(): Long {
        val now = System.currentTimeMillis() * 1000
        lastId = if (now > lastId) now else lastId + 1
        return lastId
    }

    fun fits(l: HomeLayout, page: Int, x: Int, y: Int, w: Int, h: Int, cols: Int, rows: Int, except: Long = -1): Boolean {
        if (x < 0 || y < 0 || x + w > cols || y + h > rows) return false
        return l.items.none { it.page == page && it.id != except && overlaps(it, x, y, w, h) }
    }

    private fun overlaps(i: HomeItem, x: Int, y: Int, w: Int, h: Int) =
        i.x < x + w && x < i.x + i.w && i.y < y + h && y < i.y + i.h

    fun itemAt(l: HomeLayout, page: Int, x: Int, y: Int, except: Long = -1): HomeItem? =
        l.items.firstOrNull { it.page == page && it.id != except && x >= it.x && x < it.x + it.w && y >= it.y && y < it.y + it.h }

    fun findFree(l: HomeLayout, page: Int, w: Int, h: Int, cols: Int, rows: Int): Pair<Int, Int>? {
        for (y in 0..rows - h) for (x in 0..cols - w) if (fits(l, page, x, y, w, h, cols, rows)) return x to y
        return null
    }

    /** Ajoute un élément à la première place libre, en créant une page si besoin. */
    fun add(
        l: HomeLayout, type: ItemType, w0: Int, h0: Int, cols: Int, rows: Int,
        app: String = "", widgetId: Int = -1, sunny: String = "", startPage: Int = 0,
    ): HomeLayout {
        val w = w0.coerceIn(1, cols)
        val h = h0.coerceIn(1, rows)
        var page = startPage.coerceIn(0, l.pages - 1)
        var pages = l.pages
        var spot = findFree(l, page, w, h, cols, rows)
        var tries = 0
        while (spot == null && tries < 30) {
            page++
            tries++
            if (page >= pages) pages = page + 1
            spot = findFree(l.copy(pages = pages), page, w, h, cols, rows)
        }
        val (x, y) = spot ?: (0 to 0)
        val item = HomeItem(newId(), type, page, x, y, w, h, app = app, widgetId = widgetId, sunny = sunny)
        return l.copy(pages = pages, items = l.items + item)
    }

    /** Retire les pages vides en fin de liste et remet les éléments dans la grille. */
    fun normalize(l: HomeLayout, cols: Int, rows: Int): HomeLayout {
        var items = l.items.map { i ->
            val w = i.w.coerceIn(1, cols)
            val h = i.h.coerceIn(1, rows)
            i.copy(w = w, h = h, x = i.x.coerceIn(0, cols - w), y = i.y.coerceIn(0, rows - h))
        }.filter { it.type != ItemType.FOLDER || it.apps.isNotEmpty() }
        items = items.map { if (it.type == ItemType.FOLDER && it.apps.size == 1) it.copy(type = ItemType.APP, app = it.apps.first(), apps = emptyList()) else it }
        // Supprime les pages vides intermédiaires.
        val used = items.map { it.page }.toSortedSet().toList()
        val remap = used.withIndex().associate { (idx, p) -> p to idx }
        items = items.map { it.copy(page = remap[it.page] ?: 0) }
        val pages = maxOf(1, (items.maxOfOrNull { it.page } ?: 0) + 1)
        return l.copy(pages = pages, items = items, dock = l.dock.distinct().take(5))
    }
}
