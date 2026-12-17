package com.thousandlabs.sunnydeck.data

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private const val NAME = "sunny_deck"

    const val COLUMNS = "columns"
    const val SHOW_CLOCK = "show_clock"
    const val ICON_STYLE = "icon_style"
    const val SWIPE_DOWN_NOTIF = "swipe_down_notif"
    const val HOME_APPS = "home_apps"
    const val DOCK_APPS = "dock_apps"

    const val WP_INTERVAL = "wp_interval"
    const val WP_SHUFFLE = "wp_shuffle"
    const val WP_MOTION = "wp_motion"
    const val WP_PARALLAX = "wp_parallax"
    const val WP_TICK = "wp_tick"

    const val NOTE_TEXT = "note_text"
    const val QUOTE_OFFSET = "quote_offset"
    const val CARD_BATTERY = "card_battery"
    const val CARD_QUOTE = "card_quote"
    const val CARD_NOTE = "card_note"

    const val KB_THEME = "kb_theme"
    const val KB_VIBRATE = "kb_vibrate"

    const val FLOATING_ON = "floating_on"

    const val GRID_ROWS = "grid_rows"
    const val SHOW_LABELS = "show_labels"
    const val BADGES = "badges"
    const val WP_EXCLUDED = "wp_excluded"
    const val WP_CHANGE = "wp_change"
    const val WP_FADE = "wp_fade"
    const val ICON_SIZE = "icon_size"
    const val DOUBLE_TAP_LOCK = "double_tap_lock"
    const val LOCK_LAYOUT = "lock_layout"
    const val AUTO_ADD = "auto_add"
    const val KNOWN_APPS = "known_apps"
    const val HIDDEN_APPS = "hidden_apps"

    const val REPO_URL = "https://github.com/ThousandLabs-Games/Sunny-Deck"

    fun get(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun list(p: SharedPreferences, key: String): List<String> =
        (p.getString(key, "") ?: "").split("|").filter { it.isNotBlank() }

    fun setList(p: SharedPreferences, key: String, value: List<String>) {
        p.edit().putString(key, value.joinToString("|")).apply()
    }
}
