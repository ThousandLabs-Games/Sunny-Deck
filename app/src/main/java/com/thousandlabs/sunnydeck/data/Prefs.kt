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

    const val REPO_URL = "https://github.com/ThousandLabs-Games/Sunny-Deck"

    fun get(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun list(p: SharedPreferences, key: String): List<String> =
        (p.getString(key, "") ?: "").split("|").filter { it.isNotBlank() }

    fun setList(p: SharedPreferences, key: String, value: List<String>) {
        p.edit().putString(key, value.joinToString("|")).apply()
    }
}
