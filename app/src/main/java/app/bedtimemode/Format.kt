package app.bedtimemode

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Times as shown in the UI and notifications (24-hour). */
object Format {
    private val time = DateTimeFormatter.ofPattern("HH:mm")
    private val dayTime = DateTimeFormatter.ofPattern("EEE HH:mm")
    private fun z(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    fun time(ms: Long): String = time.format(z(ms))
    fun dayTime(ms: Long): String = dayTime.format(z(ms))
    fun minute(m: Int) = "%02d:%02d".format(m / 60, m % 60)
}
