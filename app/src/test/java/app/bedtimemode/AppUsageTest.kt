package app.bedtimemode

import app.bedtimemode.AppUsage.ScreenEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** "Was the app on the screen after this notification was hidden?" */
class AppUsageTest {
    @Test fun leavingTheAppCounts() {
        // Gmail opened 22:22:17, a mail hidden at 22:22:19, Gmail left at 22:23:00: seen.
        val r = AppUsage.lastOnScreen(listOf(ScreenEvent("gm", true, 1000), ScreenEvent("gm", false, 44_000)), now = 100_000)
        assertEquals(44_000L, r["gm"])
    }

    @Test fun stillOpenCountsAsNow() {
        val r = AppUsage.lastOnScreen(listOf(ScreenEvent("gm", true, 1000)), now = 100_000)
        assertEquals(100_000L, r["gm"])
    }

    @Test fun activitySwitchInsideAppStaysOpen() {
        // New activity resumes before the old one pauses: still on screen.
        val r = AppUsage.lastOnScreen(
            listOf(ScreenEvent("gm", true, 1000), ScreenEvent("gm", true, 2000), ScreenEvent("gm", false, 2100)),
            now = 100_000,
        )
        assertEquals(100_000L, r["gm"])
    }

    @Test fun otherAppsDontCount() {
        val r = AppUsage.lastOnScreen(listOf(ScreenEvent("wa", true, 1000), ScreenEvent("wa", false, 2000)), now = 100_000)
        assertNull(r["gm"])
    }
}
