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
 *
 * Apps also clear notifications the user has already read (opened the app during bedtime), and
 * group summaries / media players disappear on their own: those get no copy (see [plan]).
 * Notifications that were already there before bedtime or were silent get no copy either.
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

    /** Why a not-back notification gets no copy; null = post one. */
    enum class Skip(val why: String) {
        SUMMARY_OR_MEDIA("group summary or media"),
        OLD("was there before bedtime"),
        QUIET("silent notification"),
        OPENED("app opened after it was hidden"),
        BACK("same one is back in the shade"),
        DUPLICATE("same title and text as another copy"),
    }

    /**
     * Decides which lost notifications deserve a copy, skipping old and silent ones too.
     * [opened] = when each app was last opened (null without usage access: then that check is
     * skipped). [shown] = (pkg, title, text) of what is in the shade now.
     */
    internal fun plan(
        items: List<HeldItem>,
        opened: Map<String, Long>?,
        shown: Set<Triple<String, String, String>>,
    ): List<Pair<HeldItem, Skip?>> {
        val seen = HashSet<Triple<String, String, String>>()
        return items.map { item ->
            val id = Triple(item.pkg, item.title, item.text)
            item to when {
                item.noCopy -> Skip.SUMMARY_OR_MEDIA
                item.old -> Skip.OLD
                item.quiet -> Skip.QUIET
                opened != null && (opened[item.pkg] ?: 0L) > item.time -> Skip.OPENED
                id in shown -> Skip.BACK
                !seen.add(id) -> Skip.DUPLICATE
                else -> null
            }
        }
    }

    /** [active] = notifications in the shade now, to skip any that are already back. */
    fun post(ctx: Context, keys: Set<String>, active: Collection<StatusBarNotification>) {
        if (keys.isEmpty() || !StatusNotification.canPost(ctx)) {
            keys.forEach(::forget)
            return
        }
        val byKey = HeldLog.read(ctx).groupBy { it.key }
        // Newest entry per key; oldest first, so a duplicate keeps the earliest copy.
        val items = keys.mapNotNull { byKey[it]?.firstOrNull() }.sortedBy { it.time }
        val opened = items.minOfOrNull { it.time }?.let { AppUsage.lastOpened(ctx, it) }
        val shown = active.mapTo(HashSet()) { HeldLog.identity(it) }
        val nm = ctx.getSystemService(NotificationManager::class.java)
        ensureChannel(nm)
        var posted = 0
        for ((item, skip) in plan(items, opened, shown)) {
            val tap = taps.remove(item.key) ?: launchIntent(ctx, item.pkg)
            if (skip != null) {
                EventLog.log(ctx, "no copy for ${item.key}: ${skip.why}")
                continue
            }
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
            runCatching { nm.notify(item.key, ID, n) }
                .onSuccess { posted++; EventLog.log(ctx, "copy posted for ${item.key}") }
                .onFailure { Log.w(TAG, "copy failed for ${item.key}", it) }
        }
        keys.forEach(::forget)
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
        val usage = if (opened == null) " (no usage access)" else ""
        EventLog.log(ctx, "posted $posted copies of ${keys.size} not-back notifications$usage")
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
