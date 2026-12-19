package app.bedtimemode

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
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
    /** A scheduled night is running, but it waits for the charger ("Only while charging"). */
    val waiting: Boolean = false,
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
        val st = evaluate(config(p), p.overrideMode, p.overrideUntil, zoned(now))
        if (!p.whileCharging) return st

        // An alarm ends this scheduled charging window, even if the phone is reconnected.
        if (p.alarmSuppressedUntil > now) {
            return suppressForAlarm(st, p.alarmSuppressedUntil, now)
        }
        if (p.alarmSuppressedUntil != 0L && p.alarmSuppressedUntil <= now) {
            p.alarmSuppressedUntil = 0L
        }

        // Manual overrides bypass the charger. Power.onEvent clears either override on the next
        // plug/unplug transition, returning control to the scheduled charging rules.
        if (st.manual) return st

        val connected = Power.connected(p.app) || RepeatCalls.ringingThrough(p, now)
        if (st.active && connected) {
            // Remember the window that admitted this charging session. It remains active past
            // the scheduled end, but only until the charger is actually disconnected.
            st.endsAt?.let { p.chargingUntil = it }
            return st
        }

        // The scheduled window has ended, but the already-running charging session is still on.
        // Keep an already-running charging session alive after the schedule boundary.
        val continued = continueChargingSession(st, p.appliedActive, p.chargingUntil, connected, now)
        if (continued.active) return continued

        // Unplugging to answer an allowed call must not cut its ringing.
        return needCharger(continued) { connected }
    }

    /** Continue a previously admitted charging session beyond its scheduled end. */
    internal fun continueChargingSession(
        st: Status, appliedActive: Boolean, chargingUntil: Long, connected: Boolean, now: Long,
    ): Status =
        if (!st.active && appliedActive && chargingUntil != 0L && now >= chargingUntil && connected)
            Status(true, FOREVER, null, manual = false)
        else st

    /** An alarm suppresses the scheduled session until its window has ended. */
    internal fun suppressForAlarm(st: Status, suppressedUntil: Long, now: Long): Status =
        if (suppressedUntil > now && !st.manual) st.copy(active = false, endsAt = null, waiting = false)
        else st

    /**
     * Pure rule for "Only while charging": a scheduled night without the charger waits. Turned on
     * by hand stays on either way. [connected] is only asked when it matters.
     */
    internal fun needCharger(st: Status, connected: () -> Boolean): Status =
        if (!st.active || st.manual || connected()) st
        else st.copy(active = false, endsAt = null, waiting = true)

    /**
     * Pure rule (no Android): a manual override wins while it lasts, otherwise the schedule decides.
     * Manual ON reports its own end; manual OFF reports the next scheduled start after the pause.
     */
    fun evaluate(cfg: ScheduleConfig, mode: OverrideMode, until: Long, now: ZonedDateTime): Status {
        if (until > now.toInstant().toEpochMilli()) {
            when (mode) {
                OverrideMode.ON -> return Status(true, until, until.takeIf { it != FOREVER }, manual = true)
                OverrideMode.OFF -> {
                    val next = if (until == FOREVER) Schedule.nextStart(cfg, now)?.toEpochMs()
                        else Schedule.nextStart(cfg, Instant.ofEpochMilli(until).atZone(now.zone))?.toEpochMs()
                    return Status(false, null, until.takeIf { it != FOREVER }, manual = true, nextStartAt = next)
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
     * Where a manual ON should end. Without charging mode it follows the next scheduled night;
     * with charging mode it is a temporary override cleared by the next charger transition.
     */
    fun manualOnUntil(cfg: ScheduleConfig, now: ZonedDateTime, whileCharging: Boolean = false): Long? {
        if (whileCharging) return FOREVER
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
    fun overrideAfterScheduleChange(
        cfg: ScheduleConfig, mode: OverrideMode, until: Long, now: ZonedDateTime, whileCharging: Boolean = false,
    ): Pair<OverrideMode, Long> {
        val none = OverrideMode.NONE to 0L
        if (until <= now.toEpochMs()) return none
        if (whileCharging && mode != OverrideMode.NONE) return mode to FOREVER
        return when (mode) {
            OverrideMode.NONE -> none
            OverrideMode.OFF -> {
                val end = Schedule.sessionAt(cfg, now)?.second
                    ?: Schedule.nextStart(cfg, now)?.takeIf { it.toEpochMs() < until }
                        ?.plusMinutes(Schedule.durationMinutes(cfg).toLong())
                end?.let { OverrideMode.OFF to it.toEpochMs() } ?: none
            }
            OverrideMode.ON -> manualOnUntil(cfg, now, whileCharging)?.let { OverrideMode.ON to it } ?: none
        }
    }

    /** Call after the user changed the bedtime times or days (then [sync]). */
    fun scheduleChanged(p: Prefs) {
        val (mode, until) = overrideAfterScheduleChange(config(p), p.overrideMode, p.overrideUntil, zoned(System.currentTimeMillis()), p.whileCharging)
        if (mode == OverrideMode.NONE) p.clearOverride() else p.setOverride(mode, until)
    }

    /** Manual ON from the app / tile / notification. With charging enabled it lasts to a charger transition. */
    fun startNow(ctx: Context) {
        val p = Prefs(ctx)
        val until = if (p.whileCharging) FOREVER
            else manualOnUntil(config(p), zoned(System.currentTimeMillis()))
        if (until == null) p.clearOverride() else p.setOverride(OverrideMode.ON, until)
        sync(ctx, "start-now")
    }

    /** Manual OFF. With charging enabled it lasts to a charger transition. */
    fun stopNow(ctx: Context) {
        val p = Prefs(ctx)
        val until = if (p.whileCharging) FOREVER
            else manualOffUntil(config(p), zoned(System.currentTimeMillis()))
        if (until == null) p.clearOverride() else p.setOverride(OverrideMode.OFF, until)
        sync(ctx, "stop-now")
    }

    /** An alarm ends the current charging window without creating a manual override. */
    fun stopForAlarm(ctx: Context) {
        val p = Prefs(ctx)
        val now = System.currentTimeMillis()
        if (p.whileCharging) {
            p.alarmSuppressedUntil = Schedule.sessionAt(config(p), zoned(now))
                ?.second?.toInstant()?.toEpochMilli() ?: 0L
            p.chargingUntil = 0L
            p.clearOverride()
        } else {
            val until = manualOffUntil(config(p), zoned(now))
            if (until == null) p.clearOverride() else p.setOverride(OverrideMode.OFF, until)
        }
        sync(ctx, "alarm-ringing")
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
        if (p.overrideMode != OverrideMode.NONE && p.overrideUntil <= now) p.clearOverride()
        if (!p.whileCharging || !p.appliedActive) p.chargingUntil = 0L
        if (!p.whileCharging) p.alarmSuppressedUntil = 0L

        Power.watch(app, p.whileCharging)
        val st = evaluate(p, now)
        Log.i(TAG, "sync($reason): $st wasActive=${p.appliedActive}")

        val ending = !st.active && p.appliedActive
        if (!ending) {
            if (p.ringThroughKey != null && !RepeatCalls.ringingThrough(p, now)) RepeatCalls.clear(p)
            val effects = Dnd.Effects(
                // A repeat call is ringing: lift muting until it stops (see RepeatCalls).
                // Same for the short sound of an allowed message (see MessageAlert).
                mute = st.active && p.useDnd && !RepeatCalls.ringingThrough(p, now) && !MessageAlert.sounding(p, now),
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
            Returns.endSession(app, p, now, reason, waiting = st.waiting)
            p.appliedActive = false
            p.chargingUntil = 0L
            RepeatCalls.clear(p)
            // Release held notifications while DND is still on, so they come back silently,
            // then lift DND a few seconds later.
            BedtimeListenerService.releasePending(app)
            Handler(Looper.getMainLooper()).postDelayed({
                if (!evaluate(Prefs(app)).active) Dnd.apply(app, Dnd.Effects(mute = false, grey = false))
            }, 4_000)
        }

        // Also wake up when a repeat call's safety timer runs out, to mute again.
        val ringEnd = p.ringThroughUntil.takeIf { st.active && p.ringThroughKey != null && it > now }
        Alarms.schedule(app, listOfNotNull(st.nextChangeAt, ringEnd).minOrNull())
        StatusNotification.update(app, st, p)
        BedtimeTileService.refresh(app)
        GreyTileService.refresh(app)
        if (BuildConfig.SELF_UPDATE) {
            Updater.maybeCheckInBackground(app)
            // Not in the middle of a night that only waits for the charger.
            if (!st.active && !st.waiting) Updater.notifyIfPending(app)
        }
    }
}
