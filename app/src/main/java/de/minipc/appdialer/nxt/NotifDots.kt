package de.minipc.appdialer.nxt

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings as SysSettings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.Executors

/**
 * v0.14: Benachrichtigungspunkte an den Kacheln. Laeuft nur, wenn der Nutzer AppDialer den Benachrichtigungszugriff
 * gibt. Gelesen wird ausschliesslich, WELCHE Apps gerade eine Benachrichtigung haben - kein Inhalt, nichts
 * gespeichert, nichts gesendet (die App hat weiterhin keine Internet-Berechtigung).
 */
class NotifDots : NotificationListenerService() {
    companion object {
        /** Pakete mit mindestens einer sichtbaren, nicht dauerhaften Benachrichtigung. */
        val packages = MutableStateFlow<Set<String>>(emptySet())

        fun hasAccess(ctx: Context) = ctx.packageName in NotificationManagerCompat.getEnabledListenerPackages(ctx)

        /** Systemseite fuer den Benachrichtigungszugriff, ab Android 11 direkt auf AppDialer. */
        fun openAccessSettings(ctx: Context) {
            val detail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                Intent(SysSettings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                    SysSettings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    ComponentName(ctx, NotifDots::class.java).flattenToString())
            else null
            val ok = detail != null && runCatching { ctx.startActivity(detail.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
            if (!ok) ctx.startSafely(Intent(SysSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    // Alles auf einem eigenen Thread (die Rueckrufe kommen auf dem Main-Thread); nur dort werden active/ranking angefasst.
    private val worker = Executors.newSingleThreadExecutor()
    private val active = HashMap<String, String>()   // sbn.key -> Paket, nur Kandidaten (nicht dauerhaft, nicht eigene)
    private var ranking: RankingMap? = null

    private fun post(block: () -> Unit) {
        runCatching { worker.execute { runCatching(block); publish() } }
    }

    private fun track(sbn: StatusBarNotification) {
        if (sbn.isOngoing || sbn.packageName == packageName) active.remove(sbn.key) else active[sbn.key] = sbn.packageName
    }

    private fun publish() {
        val r = Ranking()
        // Kanaele, die selbst keinen Punkt wollen (z. B. Medienwiedergabe), zaehlen nicht
        packages.value = active.filterKeys { ranking?.getRanking(it, r) != true || r.canShowBadge() }.values.toSet()
    }

    // Volle Liste nur beim Verbinden; danach pro Meldung nur der eine Eintrag
    override fun onListenerConnected() = post { active.clear(); ranking = currentRanking; activeNotifications.orEmpty().forEach(::track) }
    override fun onListenerDisconnected() = post { active.clear(); ranking = null }
    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) = post { ranking = rankingMap; track(sbn) }
    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap) = post { ranking = rankingMap; active.remove(sbn.key) }
    override fun onNotificationRankingUpdate(rankingMap: RankingMap) = post { ranking = rankingMap }

    override fun onDestroy() {
        worker.shutdown()
        packages.value = emptySet()
        super.onDestroy()
    }
}
