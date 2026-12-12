package app.bedtimemode

import android.content.Context
import android.service.notification.StatusBarNotification

/**
 * Bookkeeping for hidden notifications: what is held in the current session, and what still has
 * to come back after it. The listener does the actual hiding and releasing; this only keeps
 * score (in [Prefs]) and writes [History] and the [EventLog].
 *
 * Lifecycle of one key: [held] → session ends → pending ([Prefs.pendingReturnKeys]) →
 * [returned] when it shows up in the shade again, or [lost] if it never does (usually because
 * its app removed it during the night).
 */
object Returns {

    fun startSession(ctx: Context, p: Prefs, now: Long, reason: String) {
        p.sessionStartedAt = now
        p.heldKeys = emptySet()
        EventLog.log(ctx, "session start ($reason), ends ${p.sessionEndsAt.let { if (it == Bedtime.FOREVER) "never" else Format.logDayTime(it) }}")
    }

    /** Called after a successful snooze. Re-holding the same key (an update) counts once. */
    fun held(ctx: Context, p: Prefs, sbn: StatusBarNotification, snoozeMs: Long) {
        val keys = p.heldKeys
        if (sbn.key in keys) return
        p.heldKeys = keys + sbn.key
        HeldLog.add(ctx, sbn)
        LostCopies.remember(sbn)
        EventLog.log(ctx, "held ${sbn.key} for ${snoozeMs / 1000}s")
    }

    /** Closes the session in [History] and moves its keys to the "must come back" list. */
    fun endSession(ctx: Context, p: Prefs, now: Long, reason: String) {
        val keys = p.heldKeys
        History.add(p, SessionRecord(p.sessionStartedAt, now, keys.size, 0, History.appCounts(keys)))
        // Keep anything older that hasn't come back yet, so it's released too.
        p.pendingReturnKeys = (p.pendingReturnKeys + keys).take(MAX_PENDING).toSet()
        p.heldKeys = emptySet()
        EventLog.log(ctx, "session end ($reason): ${keys.size} held, ${p.pendingReturnKeys.size} to bring back")
    }

    /** A notification was posted outside bedtime: was it one of ours coming back? */
    fun returned(ctx: Context, p: Prefs, key: String) {
        val pending = p.pendingReturnKeys
        if (key !in pending) return
        p.pendingReturnKeys = pending - key
        LostCopies.forget(key)
        History.updateLatest(p) { it.copy(returned = it.returned + 1) }
        EventLog.log(ctx, "returned $key")
    }

    /** Gave up on [keys] after several release attempts; remembered so the UI can show them. */
    fun lost(ctx: Context, p: Prefs, keys: Set<String>, active: Collection<StatusBarNotification>) {
        if (keys.isEmpty()) return
        p.pendingReturnKeys = p.pendingReturnKeys - keys
        History.updateLatest(p) { it.copy(missing = (it.missing + keys).distinct()) }
        for (k in keys) EventLog.log(ctx, "not back $k")
        LostCopies.post(ctx, keys, active)
    }

    private const val MAX_PENDING = 500
}
