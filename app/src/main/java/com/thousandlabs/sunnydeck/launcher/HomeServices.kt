package com.thousandlabs.sunnydeck.launcher

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat

/** Compte les notifications par appli pour afficher les pastilles. */
class BadgeService : NotificationListenerService() {
    override fun onListenerConnected() = refresh()
    override fun onListenerDisconnected() {
        counts = emptyMap()
    }
    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() {
        val m = HashMap<String, Int>()
        try {
            activeNotifications?.forEach { sbn ->
                val n = sbn.notification
                if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return@forEach
                if (sbn.isOngoing) return@forEach
                m[sbn.packageName] = (m[sbn.packageName] ?: 0) + 1
            }
        } catch (t: Throwable) {
        }
        counts = m
    }

    companion object {
        var counts by mutableStateOf<Map<String, Int>>(emptyMap())
            private set

        fun enabled(ctx: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

        fun openSettings(ctx: Context) {
            com.thousandlabs.sunnydeck.data.SystemActions.start(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }
}

/** Sert uniquement à verrouiller l'écran par un double appui sur l'accueil. */
class LockService : AccessibilityService() {
    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    companion object {
        private var instance: LockService? = null

        fun lock(): Boolean {
            val s = instance ?: return false
            return if (Build.VERSION.SDK_INT >= 28) s.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) else false
        }

        fun enabled(ctx: Context): Boolean {
            val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
            return list.contains("${ctx.packageName}/")
        }

        fun openSettings(ctx: Context) {
            com.thousandlabs.sunnydeck.data.SystemActions.start(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }
}

/** Raccourcis d'applis (appui long), disponibles quand Sunny Deck est l'écran d'accueil. */
object AppShortcuts {
    fun forApp(ctx: Context, pkg: String): List<ShortcutInfo> = try {
        val la = ctx.getSystemService(LauncherApps::class.java)
        if (la == null || !la.hasShortcutHostPermission()) {
            emptyList()
        } else {
            val q = LauncherApps.ShortcutQuery()
                .setPackage(pkg)
                .setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                )
            (la.getShortcuts(q, Process.myUserHandle()) ?: emptyList())
                .filter { it.isEnabled }
                .sortedBy { it.rank }
                .take(4)
        }
    } catch (t: Throwable) {
        emptyList()
    }

    fun start(ctx: Context, s: ShortcutInfo) {
        try {
            ctx.getSystemService(LauncherApps::class.java)?.startShortcut(s.`package`, s.id, null, null, s.userHandle)
        } catch (t: Throwable) {
            com.thousandlabs.sunnydeck.data.SystemActions.toast(ctx, "Raccourci indisponible.")
        }
    }
}
