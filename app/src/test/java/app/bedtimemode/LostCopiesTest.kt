package app.bedtimemode

import app.bedtimemode.LostCopies.Skip
import org.junit.Assert.assertEquals
import org.junit.Test

/** Last night's real case (2026-12-08): 12 not back, only 2 deserved a copy. */
class LostCopiesTest {
    private fun item(
        pkg: String,
        at: Long,
        title: String = "t$at",
        text: String = "x",
        noCopy: Boolean = false,
        old: Boolean = false,
        quiet: Boolean = false,
    ) = HeldItem(at, pkg, title, text, "0|$pkg|$at", noCopy, old, quiet)

    private fun skips(items: List<HeldItem>, opened: Map<String, Long>?, shown: Set<Triple<String, String, String>> = emptySet()) =
        LostCopies.plan(items, opened, shown).map { it.second }

    @Test fun groupSummaryAndMediaNeverCopied() {
        val r = skips(listOf(item("gm", 1, noCopy = true), item("namida", 2, noCopy = true), item("gm", 3)), null)
        assertEquals(listOf(Skip.SUMMARY_OR_MEDIA, Skip.SUMMARY_OR_MEDIA, null), r)
    }

    @Test fun appOpenedAfterHidingMeansRead() {
        val items = listOf(item("line", 100), item("line", 300), item("gm", 100))
        val r = skips(items, opened = mapOf("line" to 200L, "gm" to 50L))
        assertEquals(listOf(Skip.OPENED, null, null), r)
    }

    @Test fun withoutUsageAccessOpenedCheckIsSkipped() {
        assertEquals(listOf<Skip?>(null), skips(listOf(item("line", 100)), opened = null))
    }

    @Test fun sameContentCopiedOnce() {
        val a = item("gm", 1, "Simkl", "How was your first week?")
        val b = item("gm", 2, "Simkl", "How was your first week?")
        assertEquals(listOf(null, Skip.DUPLICATE), skips(listOf(a, b), emptyMap()))
    }

    @Test fun alreadyBackUnderAnotherKey() {
        val a = item("gm", 1, "Simkl", "Hi")
        assertEquals(listOf(Skip.BACK), skips(listOf(a), emptyMap(), setOf(Triple("gm", "Simkl", "Hi"))))
    }

    @Test fun oldOnesNeverCopied() {
        val r = skips(listOf(item("gm", 1, old = true), item("gm", 2)), emptyMap())
        assertEquals(listOf(Skip.OLD, null), r)
    }

    @Test fun silentOnesNeverCopied() {
        val r = skips(listOf(item("weather", 1, quiet = true), item("gm", 2)), emptyMap())
        assertEquals(listOf(Skip.QUIET, null), r)
    }
}
