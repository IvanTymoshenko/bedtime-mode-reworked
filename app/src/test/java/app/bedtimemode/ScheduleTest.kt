package app.bedtimemode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleTest {
    private val zone = ZoneId.of("Asia/Singapore")
    private val everyDay = DayOfWeek.entries.toSet()

    /** 21:00 → 08:00, like the owner's phone. */
    private val night = ScheduleConfig(true, 21 * 60, 8 * 60, everyDay)

    // 2026-12-02 is a Wednesday.
    private fun at(day: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, day, h, m, 0, 0, zone)

    @Test fun durationCrossesMidnight() {
        assertEquals(11 * 60, Schedule.durationMinutes(night))
        assertEquals(24 * 60, Schedule.durationMinutes(night.copy(endMinute = 21 * 60)))
        assertEquals(60, Schedule.durationMinutes(night.copy(startMinute = 9 * 60, endMinute = 10 * 60)))
    }

    @Test fun insideSessionBeforeMidnight() {
        val (s, e) = Schedule.sessionAt(night, at(2, 22))!!
        assertEquals(at(2, 21), s)
        assertEquals(at(3, 8), e)
    }

    @Test fun insideSessionAfterMidnight() {
        val (s, e) = Schedule.sessionAt(night, at(3, 7, 59))!!
        assertEquals(at(2, 21), s)
        assertEquals(at(3, 8), e)
    }

    @Test fun boundariesAreStartInclusiveEndExclusive() {
        assertNotNull(Schedule.sessionAt(night, at(2, 21)))
        assertNull(Schedule.sessionAt(night, at(3, 8)))
        assertNull(Schedule.sessionAt(night, at(2, 20, 59)))
    }

    @Test fun sessionBelongsToTheDayItStarts() {
        // Only Wednesday enabled: Wed 23:00 and Thu 03:00 are inside, Thu 22:00 is not.
        val wedOnly = night.copy(days = setOf(DayOfWeek.WEDNESDAY))
        assertNotNull(Schedule.sessionAt(wedOnly, at(2, 23)))
        assertNotNull(Schedule.sessionAt(wedOnly, at(3, 3)))
        assertNull(Schedule.sessionAt(wedOnly, at(3, 22)))
        assertEquals(at(9, 21), Schedule.nextStart(wedOnly, at(3, 9)))
    }

    @Test fun disabledOrNoDaysMeansNothing() {
        assertNull(Schedule.sessionAt(night.copy(enabled = false), at(2, 22)))
        assertNull(Schedule.nextStart(night.copy(enabled = false), at(2, 12)))
        assertNull(Schedule.sessionAt(night.copy(days = emptySet()), at(2, 22)))
        assertNull(Schedule.nextStart(night.copy(days = emptySet()), at(2, 12)))
    }

    @Test fun nextStartIsStrictlyAfterNow() {
        assertEquals(at(2, 21), Schedule.nextStart(night, at(2, 12)))
        assertEquals(at(3, 21), Schedule.nextStart(night, at(2, 21)))
    }

    @Test fun nextOccurrenceSkipsTheNextMinute() {
        assertEquals(at(2, 13), Schedule.nextOccurrence(13 * 60, at(2, 12)))
        assertEquals(at(3, 12), Schedule.nextOccurrence(12 * 60, at(2, 12)))
    }
}
