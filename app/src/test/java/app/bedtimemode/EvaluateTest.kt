package app.bedtimemode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

/** The on/off rules: schedule, manual on (tile / app) and manual off ("Turn off for tonight"). */
class EvaluateTest {
    private val zone = ZoneId.of("Asia/Singapore")
    private val night = ScheduleConfig(true, 21 * 60, 8 * 60, DayOfWeek.entries.toSet())
    private val noSchedule = night.copy(enabled = false)

    private fun at(day: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, day, h, m, 0, 0, zone)
    private fun ms(z: ZonedDateTime) = z.toInstant().toEpochMilli()

    private fun eval(cfg: ScheduleConfig, now: ZonedDateTime, mode: OverrideMode = OverrideMode.NONE, until: Long = 0) =
        Bedtime.evaluate(cfg, mode, until, now)

    @Test fun scheduledNight() {
        val st = eval(night, at(2, 23))
        assertTrue(st.active)
        assertFalse(st.manual)
        assertEquals(ms(at(3, 8)), st.endsAt)
        assertEquals(ms(at(3, 8)), st.nextChangeAt)
    }

    @Test fun chargingRequirementWaitsForPowerDuringScheduledSession() {
        val scheduled = eval(night, at(2, 23))
        val waiting = Bedtime.applyChargingRequirement(scheduled, required = true, pluggedIn = false)
        assertFalse(waiting.active)
        assertNull(waiting.endsAt)
        assertEquals(ms(at(3, 8)), waiting.nextChangeAt)
    }

    @Test fun chargingRequirementAllowsScheduledSessionWhenPluggedIn() {
        val scheduled = eval(night, at(2, 23))
        val active = Bedtime.applyChargingRequirement(scheduled, required = true, pluggedIn = true)
        assertTrue(active.active)
        assertEquals(scheduled, active)
    }

    @Test fun manualOnCanStartUnpluggedUntilFirstPlugIn() {
        val until = ms(at(3, 8))
        val manual = eval(night, at(2, 23), OverrideMode.ON, until)
        assertTrue(Bedtime.applyChargingRequirement(
            manual, required = true, pluggedIn = false, manualOnWaitingForPlug = true,
        ).active)
    }

    @Test fun manualOnIsGatedAfterFirstPlugIn() {
        val until = ms(at(3, 8))
        val manual = eval(night, at(2, 23), OverrideMode.ON, until)
        assertFalse(Bedtime.applyChargingRequirement(
            manual, required = true, pluggedIn = false, manualOnWaitingForPlug = false,
        ).active)
    }

    @Test fun manualOnRemainsActiveWhilePluggedInAfterFirstPlugIn() {
        val until = ms(at(3, 8))
        val manual = eval(night, at(2, 23), OverrideMode.ON, until)
        assertTrue(Bedtime.applyChargingRequirement(
            manual, required = true, pluggedIn = true, manualOnWaitingForPlug = false,
        ).active)
    }

    @Test fun manualOnOutsideScheduleCanStartUnplugged() {
        val until = Bedtime.manualOnUntil(night, at(3, 12))!!
        val manual = eval(night, at(3, 12), OverrideMode.ON, until)
        assertTrue(Bedtime.applyChargingRequirement(
            manual, required = true, pluggedIn = false, manualOnWaitingForPlug = true,
        ).active)
        assertFalse(Bedtime.applyChargingRequirement(
            manual, required = true, pluggedIn = false, manualOnWaitingForPlug = false,
        ).active)
    }

    @Test fun daytimeShowsNextStart() {
        val st = eval(night, at(3, 12))
        assertFalse(st.active)
        assertEquals(ms(at(3, 21)), st.nextStartAt)
        assertEquals(ms(at(3, 21)), st.nextChangeAt)
    }

    @Test fun manualOnDuringTheDayLastsUntilEndOfNextNight() {
        val until = Bedtime.manualOnUntil(night, at(3, 12))
        assertEquals(ms(at(4, 8)), until)
        val st = eval(night, at(3, 12), OverrideMode.ON, until!!)
        assertTrue(st.active)
        assertTrue(st.manual)
        assertEquals(ms(at(4, 8)), st.endsAt)
    }

    @Test fun manualOnDuringANightJustFollowsTheSchedule() {
        assertNull(Bedtime.manualOnUntil(night, at(2, 23)))
    }

    @Test fun manualOnWithoutScheduleIsForever() {
        val until = Bedtime.manualOnUntil(noSchedule, at(3, 12))
        assertEquals(Bedtime.FOREVER, until)
        val st = eval(noSchedule, at(3, 12), OverrideMode.ON, until!!)
        assertTrue(st.active)
        assertEquals(Bedtime.FOREVER, st.endsAt)
        assertNull(st.nextChangeAt)
    }

    @Test fun turnOffForTonight() {
        val until = Bedtime.manualOffUntil(night, at(3, 2))
        assertEquals(ms(at(3, 8)), until)
        val st = eval(night, at(3, 2), OverrideMode.OFF, until!!)
        assertFalse(st.active)
        assertTrue(st.manual)
        assertEquals(ms(at(3, 8)), st.nextChangeAt)
        // The next bedtime is tonight's start, not the end of the pause.
        assertEquals(ms(at(3, 21)), st.nextStartAt)
    }

    @Test fun manualOffOutsideANightIsNothing() {
        assertNull(Bedtime.manualOffUntil(night, at(3, 12)))
    }

    @Test fun expiredOverrideIsIgnored() {
        val st = eval(night, at(3, 12), OverrideMode.ON, ms(at(3, 11)))
        assertFalse(st.active)
        assertFalse(st.manual)
    }

    // --- Changing the times keeps "Turn off for tonight" / "Turn on now" ---

    private fun afterChange(cfg: ScheduleConfig, now: ZonedDateTime, mode: OverrideMode, until: Long) =
        Bedtime.overrideAfterScheduleChange(cfg, mode, until, now)

    @Test fun pauseKeptWhenEndTimeMoves() {
        // Paused at 23:00 (until 08:00), then wake-up moved to 07:00: still paused, until 07:00.
        val r = afterChange(night.copy(endMinute = 7 * 60), at(2, 23), OverrideMode.OFF, ms(at(3, 8)))
        assertEquals(OverrideMode.OFF to ms(at(3, 7)), r)
    }

    @Test fun pauseCoversLaterStartTonight() {
        // Paused at 21:30, then bedtime moved to 23:00: tonight's 23:00 night is skipped too.
        val r = afterChange(night.copy(startMinute = 23 * 60), at(2, 21, 30), OverrideMode.OFF, ms(at(3, 8)))
        assertEquals(OverrideMode.OFF to ms(at(3, 8)), r)
        assertFalse(eval(night.copy(startMinute = 23 * 60), at(2, 23, 30), r.first, r.second).active)
        assertTrue(eval(night.copy(startMinute = 23 * 60), at(3, 23, 30), r.first, r.second).active)
    }

    @Test fun pauseDroppedWhenNoNightLeftToSkip() {
        // Paused at 07:00 (until 08:00), then wake-up moved to 06:30: tonight's night is already over.
        val r = afterChange(night.copy(endMinute = 6 * 60 + 30), at(3, 7), OverrideMode.OFF, ms(at(3, 8)))
        assertEquals(OverrideMode.NONE to 0L, r)
    }

    @Test fun manualOnMovesToNewNightEnd() {
        val r = afterChange(night.copy(endMinute = 9 * 60), at(3, 12), OverrideMode.ON, ms(at(4, 8)))
        assertEquals(OverrideMode.ON to ms(at(4, 9)), r)
    }

    @Test fun expiredOverrideIsCleared() {
        assertEquals(OverrideMode.NONE to 0L, afterChange(night, at(3, 12), OverrideMode.OFF, ms(at(3, 8))))
    }
}
