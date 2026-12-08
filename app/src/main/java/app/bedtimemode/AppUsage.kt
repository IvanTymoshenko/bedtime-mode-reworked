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

    /** Last time each app came to the screen since [since], or null without usage access. */
    fun lastOpened(ctx: Context, since: Long, now: Long = System.currentTimeMillis()): Map<String, Long>? {
        if (!hasAccess(ctx)) return null
        return runCatching {
            val events = ctx.getSystemService(UsageStatsManager::class.java).queryEvents(since, now)
            val out = HashMap<String, Long>()
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) out[e.packageName] = e.timeStamp
            }
            out
        }.getOrNull()
    }
}
