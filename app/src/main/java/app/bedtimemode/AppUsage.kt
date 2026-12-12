package app.bedtimemode

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process

/**
 * "Usage access": tells us when the user opened an app. Used so a notification the user already
 * read during bedtime (the app cleared it) isn't brought back as a copy in the morning.
 */
object AppUsage {
    fun hasAccess(ctx: Context): Boolean = runCatching {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) ==
            AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    /**
     * Last time each app was on the screen since [since], or null without usage access. "On the
     * screen" lasts until the app is left, so a notification that arrives while the user is
     * already in the app (opened a moment before it was hidden) also counts as seen.
     */
    fun lastOpened(ctx: Context, since: Long, now: Long = System.currentTimeMillis()): Map<String, Long>? {
        if (!hasAccess(ctx)) return null
        return runCatching {
            val events = ctx.getSystemService(UsageStatsManager::class.java).queryEvents(since, now)
            val list = ArrayList<ScreenEvent>()
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                when (e.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> list += ScreenEvent(e.packageName, true, e.timeStamp)
                    UsageEvents.Event.ACTIVITY_PAUSED -> list += ScreenEvent(e.packageName, false, e.timeStamp)
                }
            }
            lastOnScreen(list, now)
        }.getOrNull()
    }

    /** An app's activity came to the screen ([shown]) or left it. */
    data class ScreenEvent(val pkg: String, val shown: Boolean, val time: Long)

    /**
     * Pure: last moment each app was on the screen, from events in time order. An app still on
     * the screen (shown, not left yet) counts as on the screen [now].
     */
    fun lastOnScreen(events: List<ScreenEvent>, now: Long): Map<String, Long> {
        val out = HashMap<String, Long>()
        val open = HashMap<String, Int>()
        for (ev in events) {
            val n = (open[ev.pkg] ?: 0) + if (ev.shown) 1 else -1
            open[ev.pkg] = n.coerceAtLeast(0)
            out[ev.pkg] = maxOf(out[ev.pkg] ?: 0L, ev.time)
        }
        for ((pkg, n) in open) if (n > 0) out[pkg] = now
        return out
    }
}
