package app.bedtimemode

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

const val TAG = "BedtimeMode"

data class Status(
    val active: Boolean,
    /** When the current session ends (only when active). */
    val endsAt: Long?,
    /** Next moment the state may flip (end of session, or next start). */
    val nextChangeAt: Long?,
    val manual: Boolean,
    /** When bedtime next turns on by schedule (only when off). After "Turn off for tonight"
     *  this is tomorrow's start, not the end of the pause. */
    val nextStartAt: Long? = null,
)

/**
 * The engine. Everything funnels into [sync], which is idempotent: it evaluates the desired
 * state, applies DND, asks the listener to hold notifications, and schedules the next wake-up.
 */
object Bedtime {

    /** Manual "until you turn it off" marker for [Prefs.overrideUntil]. */
    const val FOREVER = Long.MAX_VALUE

    fun config(p: Prefs) = ScheduleConfig(p.scheduleEnabled, p.startMinute, p.endMinute, p.days)

    private fun zoned(ms: Long): ZonedDateTime = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())

    fun evaluate(p: Prefs, now: Long = System.currentTimeMillis()): Status {
        val pluggedIn = p.isPluggedIn()
        // A manual ON started while unplugged is allowed to begin. Once the device has
        // connected to power, charging becomes a normal requirement for the rest of the override.
        if (pluggedIn && p.manualOnWaitingForPlug) p.manualOnWaitingForPlug = false
        val status = evaluate(config(p), p.overrideMode, p.overrideUntil, zoned(now))
        return applyChargingRequirement(status, p.whileCharging, pluggedIn, p.manualOnWaitingForPlug)
    }

    /** Charging gates every active session, except a manual ON waiting for its first plug-in. */
    internal fun applyChargingRequirement(
        status: Status,
        required: Boolean,
        pluggedIn: Boolean,
        manualOnWaitingForPlug: Boolean = false,
    ): Status {
        if (!required || pluggedIn || !status.active || (status.manual && manualOnWaitingForPlug)) return status
        // Keep the scheduled end as the next wake-up. A power broadcast can start the session sooner.
        return status.copy(active = false, endsAt = null)
    }

    /**
     * Pure rule (no Android): a manual override wins while it lasts, otherwise the schedule decides.
     * Manual ON reports its own end; manual OFF reports the next scheduled start after the pause.
     */
    fun evaluate(cfg: ScheduleConfig, mode: OverrideMode, until: Long, now: ZonedDateTime): Status {
        if (until > now.toInstant().toEpochMilli()) {
            when (mode) {
                OverrideMode.ON -> return Status(true, until, until.takeIf { it != FOREVER }, manual = true)
                OverrideMode.OFF -> {
                    val next = Schedule.nextStart(cfg, Instant.ofEpochMilli(until).atZone(now.zone))?.toEpochMs()
                    return Status(false, null, until, manual = true, nextStartAt = next)
                }
                OverrideMode.NONE -> Unit
            }
        }
        Schedule.sessionAt(cfg, now)?.let { (_, end) ->
            val e = end.toEpochMs()
            return Status(true, e, e, manual = false)
        }
        val next = Schedule.nextStart(cfg, now)?.toEpochMs()
        return Status(false, null, next, manual = false, nextStartAt = next)
    }

    /**
     * Where a manual ON should end: the end of the next scheduled night (so forgetting it on
     * can't hide notifications all day), or [FOREVER] when there is no schedule. Null means a
     * scheduled night is running right now, so "on" just means following the schedule.
     */
    fun manualOnUntil(cfg: ScheduleConfig, now: ZonedDateTime): Long? {
        if (Schedule.sessionAt(cfg, now) != null) return null
        return Schedule.nextStart(cfg, now)
            ?.plusMinutes(Schedule.durationMinutes(cfg).toLong())
            ?.toEpochMs() ?: FOREVER
    }

    /** Where a manual OFF should end: the end of the running night, or null if none is running. */
    fun manualOffUntil(cfg: ScheduleConfig, now: ZonedDateTime): Long? =
        Schedule.sessionAt(cfg, now)?.second?.toEpochMs()

    private fun ZonedDateTime.toEpochMs() = toInstant().toEpochMilli()

    /**
     * After the bedtime times or days change: a manual "Turn off for tonight" or "Turn on now"
     * stays, moved onto the new times. A pause covers the night running now under the new times,
     * or the next one if it starts before the pause would have ended; manual ON lasts until the
     * end of the next night again. Returns NONE when there is nothing left to override.
     */
    fun overrideAfterScheduleChange(cfg: ScheduleConfig, mode: OverrideMode, until: Long, now: ZonedDateTime): Pair<OverrideMode, Long> {
        val none = OverrideMode.NONE to 0L
        if (until <= now.toEpochMs()) return none
        return when (mode) {
            OverrideMode.NONE -> none
            OverrideMode.OFF -> {
                val end = Schedule.sessionAt(cfg, now)?.second
                    ?: Schedule.nextStart(cfg, now)?.takeIf { it.toEpochMs() < until }
                        ?.plusMinutes(Schedule.durationMinutes(cfg).toLong())
                end?.let { OverrideMode.OFF to it.toEpochMs() } ?: none
            }
            OverrideMode.ON -> manualOnUntil(cfg, now)?.let { OverrideMode.ON to it } ?: none
        }
    }

    /** Call after the user changed the bedtime times or days (then [sync]). */
    fun scheduleChanged(p: Prefs) {
        val (mode, until) = overrideAfterScheduleChange(config(p), p.overrideMode, p.overrideUntil, zoned(System.currentTimeMillis()))
        if (mode == OverrideMode.NONE) p.clearOverride() else p.setOverride(mode, until)
    }

    /** Manual ON from the app / tile / notification. If a scheduled night was paused, this resumes it. */
    fun startNow(ctx: Context) {
        val p = Prefs(ctx)
        val now = zoned(System.currentTimeMillis())
        val sessionEnd = Schedule.sessionAt(config(p), now)?.second?.toEpochMs()
        val until = manualOnUntil(config(p), now)
        // Manual ON can start while unplugged. It keeps that initial exemption only until
        // the first connection to power; after that, unplugging ends the active session.
        p.manualOnWaitingForPlug = p.whileCharging && !p.isPluggedIn()
        if (p.whileCharging && sessionEnd != null) p.setOverride(OverrideMode.ON, sessionEnd)
        else if (until == null) p.clearOverride() else p.setOverride(OverrideMode.ON, until)
        sync(ctx, "start-now")
    }

    /** Manual OFF. During a scheduled night it's off for the rest of that night only. */
    fun stopNow(ctx: Context) {
        val p = Prefs(ctx)
        val until = manualOffUntil(config(p), zoned(System.currentTimeMillis()))
        p.manualOnWaitingForPlug = false
        if (until == null) p.clearOverride() else p.setOverride(OverrideMode.OFF, until)
        sync(ctx, "stop-now")
    }

    fun toggle(ctx: Context) {
        if (evaluate(Prefs(ctx)).active) stopNow(ctx) else startNow(ctx)
    }

    @Synchronized
    fun sync(ctx: Context, reason: String) {
        val app = ctx.applicationContext
        Format.refresh(app)
        val p = Prefs(app)
        val now = System.currentTimeMillis()
        if (p.overrideMode != OverrideMode.NONE && p.overrideUntil <= now) {
            p.clearOverride()
            p.manualOnWaitingForPlug = false
        }

        val st = evaluate(p, now)

        val ending = !st.active && p.appliedActive
        if (!ending) {
            if (p.ringThroughKey != null && !RepeatCalls.ringingThrough(p, now)) RepeatCalls.clear(p)
            val effects = Dnd.Effects(
                // A repeat call is ringing: lift muting until it stops (see RepeatCalls).
                mute = st.active && p.useDnd && !RepeatCalls.ringingThrough(p, now),
                grey = Dnd.wantsGrey(p, st),
            )
            Dnd.apply(app, effects)
        }

        if (st.active) {
            p.sessionEndsAt = st.endsAt ?: 0L
            if (!p.appliedActive) {
                Returns.startSession(app, p, now, reason)
                p.appliedActive = true
            }
            BedtimeListenerService.holdAll(app)
        } else if (ending) {
            Returns.endSession(app, p, now, reason)
            p.appliedActive = false
            RepeatCalls.clear(p)
            // Release held notifications while DND is still on, so they come back silently,
            // then lift DND a few seconds later.
            BedtimeListenerService.releasePending(app)
            Handler(Looper.getMainLooper()).postDelayed({
                if (!evaluate(Prefs(app)).active) Dnd.apply(app, Dnd.Effects(mute = false, grey = false))
            }, 1_500)
        }

        // Also wake up when a repeat call's safety timer runs out, to mute again.
        val ringEnd = p.ringThroughUntil.takeIf { st.active && p.ringThroughKey != null && it > now }
        Alarms.schedule(app, listOfNotNull(st.nextChangeAt, ringEnd).minOrNull())
        StatusNotification.update(app, st, p)
        BedtimeTileService.refresh(app)
        GreyTileService.refresh(app)
        if (BuildConfig.SELF_UPDATE) {
            Updater.maybeCheckInBackground(app)
            if (!st.active) Updater.notifyIfPending(app)
        }
    }
}
