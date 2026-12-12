package app.bedtimemode

import android.content.Context
import android.text.format.DateFormat
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Times as shown in the UI and notifications: 12- or 24-hour, following the phone's setting. */
object Format {
    /** The phone's 12/24-hour setting, as last read by [refresh]. */
    @Volatile var is24h = true
        private set

    /** Re-reads the phone's 12/24-hour setting (it can change while the app runs). */
    fun refresh(ctx: Context) {
        is24h = DateFormat.is24HourFormat(ctx)
    }

    private val time24 = DateTimeFormatter.ofPattern("HH:mm")
    private val time12 = DateTimeFormatter.ofPattern("h:mm a")
    private val dayTime24 = DateTimeFormatter.ofPattern("EEE HH:mm")
    private val dayTime12 = DateTimeFormatter.ofPattern("EEE h:mm a")
    private val log = DateTimeFormatter.ofPattern("EEE HH:mm")
    private fun z(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    fun time(ms: Long): String = (if (is24h) time24 else time12).format(z(ms))
    fun dayTime(ms: Long): String = (if (is24h) dayTime24 else dayTime12).format(z(ms))
    /** Minute of day as a time ("21:30" or "9:30 PM"). */
    fun minute(m: Int): String = (if (is24h) time24 else time12).format(LocalTime.of(m / 60 % 24, m % 60))
    /** An hour for the dial in 12-hour time ("6 pm"). */
    fun hourLabel(h: Int): String = DateTimeFormatter.ofPattern("h a").format(LocalTime.of(h, 0))

    /** Always 24-hour, for logs and the diagnostic file. */
    fun logDayTime(ms: Long): String = log.format(z(ms))
    fun logMinute(m: Int) = "%02d:%02d".format(m / 60, m % 60)
}
