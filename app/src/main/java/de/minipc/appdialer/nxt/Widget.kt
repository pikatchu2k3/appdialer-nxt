package de.minipc.appdialer.nxt

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Home-Screen-Widget per RemoteViews: Suchleiste + bis zu 4 zuletzt genutzte Ziele. */
open class Widget : AppWidgetProvider() {
    /** v0.14: FavWidget zeigt statt der zuletzt genutzten Ziele die Favoriten. */
    open val favorites = false

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { render(ctx.applicationContext, mgr, ids, favorites) } finally { pending.finish() }
        }
    }

    companion object {
        private val SLOTS = intArrayOf(R.id.w_r0, R.id.w_r1, R.id.w_r2, R.id.w_r3)

        /** Nach jeder Nutzung bzw. Aenderung der Widget-Einstellungen aus der App aufrufen (IO-Thread). Beide Varianten. */
        suspend fun refresh(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            for ((cls, fav) in listOf(Widget::class.java to false, FavWidget::class.java to true)) {
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, cls))
                if (ids.isNotEmpty()) render(ctx, mgr, ids, fav)
            }
        }

        /** Usage-Schluessel -> Eintrag ohne vollen Index ("a:paket/klasse" bzw. "c:id:nummer"). */
        private fun entryOf(key: String): Entry? = when {
            key.startsWith("a:") -> key.substring(2).split('/', limit = 2).takeIf { it.size == 2 }
                ?.let { Entry(key, Kind.APP, "", pkg = it[0], cls = it[1]) }
            key.startsWith("c:") -> key.split(':', limit = 3).getOrNull(2)
                ?.let { Entry(key, Kind.CONTACT, "", number = it) }
            else -> null
        }

        private suspend fun render(ctx: Context, mgr: AppWidgetManager, ids: IntArray, favorites: Boolean) {
            val s = ctx.dataStore.data.first().toSettings()
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val rv = RemoteViews(ctx.packageName, R.layout.widget)
            rv.setOnClickPendingIntent(R.id.w_search, PendingIntent.getActivity(ctx, 0,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags))
            // v0.14: transparent und/oder ohne Suchleiste
            rv.setInt(R.id.w_root, "setBackgroundResource", if (s.widgetTransparent) R.drawable.widget_bg_clear else R.drawable.widget_bg)
            rv.setInt(R.id.w_search, "setBackgroundResource", if (s.widgetTransparent) R.drawable.widget_bar_clear else R.drawable.widget_bar)
            rv.setViewVisibility(R.id.w_search, if (s.widgetSearchBar) View.VISIBLE else View.GONE)

            val keys = if (favorites) s.favorites.asSequence().filter { it !in s.hidden }.sorted()
                else s.usage.entries.asSequence().filter { it.key !in s.hidden }.sortedByDescending { it.value.last }.map { it.key }
            val pm = ctx.packageManager
            val recent = keys
                .mapNotNull { entryOf(it) }
                // deinstallierte Apps fallen raus; der Name (fuer TalkBack) steht nicht im Schluessel und kommt vom System
                .mapNotNull { e ->
                    if (e.kind != Kind.APP) e
                    else runCatching { e.copy(name = pm.getActivityInfo(ComponentName(e.pkg, e.cls), 0).loadLabel(pm).toString()) }.getOrNull()
                }
                .take(SLOTS.size).toList()

            SLOTS.forEachIndexed { i, id ->
                val e = recent.getOrNull(i)
                if (e == null) rv.setViewVisibility(id, View.GONE) else {
                    rv.setViewVisibility(id, View.VISIBLE)
                    val bmp = if (e.kind == Kind.APP) loadIcon(ctx, e, s.packFor(e.key), 96) else null
                    if (bmp != null) rv.setImageViewBitmap(id, bmp) else rv.setImageViewResource(id, R.drawable.ic_widget_person)
                    rv.setContentDescription(id, if (e.kind == Kind.APP) e.name else e.number)
                    // eigene requestCodes je Variante, sonst ueberschreiben sich die PendingIntents gegenseitig
                    rv.setOnClickPendingIntent(id, PendingIntent.getActivity(ctx, (if (favorites) 200 else 100) + i, launchIntent(e), flags))
                }
            }
            rv.setViewVisibility(R.id.w_recent, if (recent.isEmpty()) View.GONE else View.VISIBLE)
            mgr.updateAppWidget(ids, rv)
        }
    }
}

/** v0.14: Widget mit den Favoriten statt der zuletzt genutzten Ziele. */
class FavWidget : Widget() {
    override val favorites = true
}
