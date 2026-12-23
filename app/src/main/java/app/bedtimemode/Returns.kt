package app.bedtimemode

import android.app.Notification
import android.app.NotificationManager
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
        // Back on the charger in the same night: the same night goes on.
        val goesOn = p.nightEndsAt != 0L && p.nightEndsAt == p.sessionEndsAt
        if (!goesOn) {
            p.nightStartedAt = now
            p.nightKeys = emptySet()
        }
        p.nightEndsAt = 0L
        p.sessionStartedAt = now
        p.heldKeys = emptySet()
        EventLog.log(ctx, "session start ($reason), ends ${p.sessionEndsAt.let { if (it == Bedtime.FOREVER) "never" else Format.logDayTime(it) }}")
    }

    /** Called after a successful snooze. Re-holding the same key (an update) counts once. */
    fun held(ctx: Context, p: Prefs, sbn: StatusBarNotification, snoozeMs: Long, importance: Int?) {
        val keys = p.heldKeys
        if (sbn.key in keys) return
        p.heldKeys = keys + sbn.key
        // Hidden again after a charger break: it's already in the log.
        val old = sbn.postTime < p.nightStartedAt
        // Silent for the user (below default importance): no sound, no pop-up.
        val quiet = importance != null && importance < NotificationManager.IMPORTANCE_DEFAULT
        if (sbn.key !in p.nightKeys || sbn.postTime >= p.sessionStartedAt) HeldLog.add(ctx, sbn, old, quiet)
        LostCopies.remember(sbn)
        val details = listOfNotNull(
            "channel ${sbn.notification.channelId}",
            importance?.let { "importance $it" },
            "old".takeIf { old },
            "summary".takeIf { sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 },
        ).joinToString(", ")
        EventLog.log(ctx, "held ${sbn.key} for ${snoozeMs / 1000}s ($details)")
    }

    /**
     * Closes the session in [History] and moves its keys to the "must come back" list.
     * [waiting]: only the charger is missing, so the night may go on (see [Prefs.nightEndsAt]).
     */
    fun endSession(ctx: Context, p: Prefs, now: Long, reason: String, waiting: Boolean = false) {
        val keys = p.heldKeys
        // Keep anything older that hasn't come back yet, so it's released too.
        p.pendingReturnKeys = (p.pendingReturnKeys + keys).take(MAX_PENDING).toSet()
        val before = History.read(p).firstOrNull()
            ?.takeIf { p.nightStartedAt != p.sessionStartedAt && it.start == p.nightStartedAt }
        val night = if (before == null) keys else p.nightKeys + keys
        if (before == null) {
            History.add(p, SessionRecord(p.sessionStartedAt, now, keys.size, 0, History.appCounts(keys)))
        } else {
            History.updateLatest(p) { continued(it, now, night, keys, p.pendingReturnKeys) }
        }
        p.nightKeys = if (waiting) night else emptySet()
        p.nightEndsAt = if (waiting) p.sessionEndsAt else 0L
        p.heldKeys = emptySet()
        EventLog.log(ctx, "session end ($reason): ${keys.size} held, ${p.pendingReturnKeys.size} to bring back")
    }

    /**
     * Pure: the night's record after one more part of it. [night] = everything hidden tonight,
     * [again] = hidden in this last part, [pending] = still to come back.
     */
    internal fun continued(r: SessionRecord, end: Long, night: Set<String>, again: Set<String>, pending: Set<String>): SessionRecord {
        val missing = r.missing.filter { it !in again }
        return r.copy(
            end = end,
            held = night.size,
            returned = night.count { it !in pending && it !in missing },
            apps = History.appCounts(night),
            missing = missing,
        )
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
