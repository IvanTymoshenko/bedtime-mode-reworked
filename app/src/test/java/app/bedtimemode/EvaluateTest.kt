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
}
