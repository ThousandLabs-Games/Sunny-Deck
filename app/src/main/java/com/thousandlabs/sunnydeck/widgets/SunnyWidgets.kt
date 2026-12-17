package com.thousandlabs.sunnydeck.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.BatteryManager
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import com.thousandlabs.sunnydeck.NoteActivity
import com.thousandlabs.sunnydeck.R
import com.thousandlabs.sunnydeck.data.Prefs
import com.thousandlabs.sunnydeck.data.Quotes
import com.thousandlabs.sunnydeck.launcher.AppRepo

object SunnyWidgets {
    const val ACTION_NEXT_QUOTE = "com.thousandlabs.sunnydeck.NEXT_QUOTE"
    const val ACTION_REFRESH = "com.thousandlabs.sunnydeck.REFRESH_WIDGETS"

    private val providers = listOf(
        ClockWidget::class.java,
        BatteryWidget::class.java,
        NoteWidget::class.java,
        QuoteWidget::class.java,
        ShortcutsWidget::class.java,
    )

    fun updateAll(ctx: Context) {
        try {
            val m = AppWidgetManager.getInstance(ctx) ?: return
            providers.forEach { cls ->
                val ids = m.getAppWidgetIds(ComponentName(ctx, cls))
                ids.forEach { render(ctx, m, cls, it) }
            }
        } catch (t: Throwable) {
        }
    }

    fun render(ctx: Context, m: AppWidgetManager, cls: Class<*>, id: Int) {
        val views = when (cls) {
            ClockWidget::class.java -> clock(ctx)
            BatteryWidget::class.java -> battery(ctx)
            NoteWidget::class.java -> note(ctx)
            QuoteWidget::class.java -> quote(ctx)
            ShortcutsWidget::class.java -> shortcuts(ctx)
            else -> return
        }
        m.updateAppWidget(id, views)
    }

    /** Ajoute un widget sur l'écran d'accueil, si le lanceur le permet. */
    fun requestPin(ctx: Context, cls: Class<*>): Boolean = try {
        val m = AppWidgetManager.getInstance(ctx)
        if (m.isRequestPinAppWidgetSupported) m.requestPinAppWidget(ComponentName(ctx, cls), null, null) else false
    } catch (t: Throwable) {
        false
    }

    private fun flags() = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    private fun broadcast(ctx: Context, cls: Class<*>, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(ctx, code, Intent(ctx, cls).setAction(action), flags())

    private fun clock(ctx: Context) = RemoteViews(ctx.packageName, R.layout.widget_clock).apply {
        val intent = Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)
        setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(ctx, 10, intent, flags()))
    }

    private fun battery(ctx: Context) = RemoteViews(ctx.packageName, R.layout.widget_battery).apply {
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        setTextViewText(R.id.percent, "$level %")
        setProgressBar(R.id.bar, 100, level, false)
        setTextViewText(R.id.status, if (bm.isCharging) "En charge" else "Sur batterie")
        setOnClickPendingIntent(R.id.root, broadcast(ctx, BatteryWidget::class.java, ACTION_REFRESH, 11))
    }

    private fun note(ctx: Context) = RemoteViews(ctx.packageName, R.layout.widget_note).apply {
        val text = Prefs.get(ctx).getString(Prefs.NOTE_TEXT, "") ?: ""
        setTextViewText(R.id.text, text.ifBlank { "Touchez pour écrire une note." })
        val intent = Intent(ctx, NoteActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(ctx, 12, intent, flags()))
    }

    private fun quote(ctx: Context) = RemoteViews(ctx.packageName, R.layout.widget_quote).apply {
        setTextViewText(R.id.text, Quotes.current(ctx))
        setOnClickPendingIntent(R.id.root, broadcast(ctx, QuoteWidget::class.java, ACTION_NEXT_QUOTE, 13))
    }

    private fun shortcuts(ctx: Context) = RemoteViews(ctx.packageName, R.layout.widget_shortcuts).apply {
        val ids = intArrayOf(R.id.s1, R.id.s2, R.id.s3, R.id.s4, R.id.s5)
        val keys = Prefs.list(Prefs.get(ctx), Prefs.DOCK_APPS)
        val apps = AppRepo.load(ctx).associateBy { it.key }
        val list = keys.mapNotNull { apps[it] }.take(5)
        setViewVisibility(R.id.empty, if (list.isEmpty()) View.VISIBLE else View.GONE)
        ids.forEachIndexed { i, viewId ->
            val app = list.getOrNull(i)
            if (app == null) {
                setViewVisibility(viewId, View.GONE)
            } else {
                setViewVisibility(viewId, View.VISIBLE)
                val bmp: Bitmap? = try {
                    ctx.packageManager.getActivityIcon(app.component).toBitmap(120, 120)
                } catch (t: Throwable) {
                    null
                }
                if (bmp != null) setImageViewBitmap(viewId, bmp)
                val launch = Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(app.component)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                setOnClickPendingIntent(viewId, PendingIntent.getActivity(ctx, 20 + i, launch, flags()))
            }
        }
    }
}

abstract class BaseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { SunnyWidgets.render(context, appWidgetManager, javaClass, it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            SunnyWidgets.ACTION_NEXT_QUOTE -> {
                Quotes.next(context)
                SunnyWidgets.updateAll(context)
            }
            SunnyWidgets.ACTION_REFRESH -> SunnyWidgets.updateAll(context)
        }
    }
}

class ClockWidget : BaseWidget()
class BatteryWidget : BaseWidget()
class NoteWidget : BaseWidget()
class QuoteWidget : BaseWidget()
class ShortcutsWidget : BaseWidget()
