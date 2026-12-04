package app.bedtimemode

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.service.notification.StatusBarNotification
import android.util.Log
import java.util.concurrent.ConcurrentHashMap

/**
 * Some apps (Telegram especially) cancel or replace a notification while it is snoozed; Android
 * then drops it for good and it never comes back. For those, post our own copy (title + text from
 * [HeldLog]) that opens the original app, so the message isn't silently lost.
 */
object LostCopies {
    private const val CHANNEL = "lost_copies"
    private const val GROUP = "app.bedtimemode.LOST"

    /** Tap targets of held notifications; in memory only, so after a restart we open the app. */
    private val taps = ConcurrentHashMap<String, PendingIntent>()

    fun remember(sbn: StatusBarNotification) {
        sbn.notification.contentIntent?.let { taps[sbn.key] = it }
    }

    fun forget(key: String) {
        taps.remove(key)
    }

    fun post(ctx: Context, keys: Set<String>) {
        if (keys.isEmpty() || !StatusNotification.canPost(ctx)) {
            keys.forEach(::forget)
            return
        }
        val nm = ctx.getSystemService(NotificationManager::class.java)
        ensureChannel(nm)
        val byKey = HeldLog.read(ctx).groupBy { it.key }
        var posted = 0
        for (key in keys) {
            val item = byKey[key]?.firstOrNull() // newest first
            val tap = taps.remove(key) ?: launchIntent(ctx, History.pkgOf(key))
            if (item == null) continue // group summary or nothing to show
            val app = appLabel(ctx, item.pkg)
            val n = Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_bedtime)
                .setSubText(app)
                .setContentTitle(item.title.ifBlank { app })
                .setContentText(item.text)
                .setStyle(Notification.BigTextStyle().bigText(item.text))
                .setWhen(item.time)
                .setShowWhen(true)
                .setAutoCancel(true)
                .setGroup(GROUP)
                .apply { if (tap != null) setContentIntent(tap) }
                .build()
            runCatching { nm.notify(key, ID, n) }
                .onSuccess { posted++ }
                .onFailure { Log.w(TAG, "copy failed for $key", it) }
        }
        if (posted > 1) {
            val summary = Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_bedtime)
                .setContentTitle("Notifications from the night")
                .setGroup(GROUP)
                .setGroupSummary(true)
                .setAutoCancel(true)
                .build()
            runCatching { nm.notify(SUMMARY_ID, summary) }
        }
        EventLog.log(ctx, "posted $posted copies of ${keys.size} not-back notifications")
    }

    private const val ID = 100
    private const val SUMMARY_ID = 101

    private fun ensureChannel(nm: NotificationManager) {
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Notifications that didn't come back", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Copies of notifications an app removed while they were hidden"
                setSound(null, null)
                enableVibration(false)
            },
        )
    }

    private fun appLabel(ctx: Context, pkg: String): String = runCatching {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    private fun launchIntent(ctx: Context, pkg: String): PendingIntent? = runCatching {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return null
        PendingIntent.getActivity(ctx, pkg.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }.getOrNull()
}
