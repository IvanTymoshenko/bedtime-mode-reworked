package app.bedtimemode

import android.content.Context
import android.util.Log
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * A small on-device diary of what the engine did: sessions starting and ending, which
 * notifications were held, released and came back. Only times, app names and notification keys,
 * never message text. Logcat forgets within hours; this keeps the last two weeks so a
 * "this one never came back" report can be traced. Users can share it from Settings → About.
 */
object EventLog {
    private const val MAX_BYTES = 600_000L
    private const val TRIM_LINES = 3000
    private const val TRIM_BYTES = 450_000
    private val fmt = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, "events.log")

    /** Writes [message] to the diary and to logcat. */
    @Synchronized
    fun log(ctx: Context, message: String) {
        Log.i(TAG, message)
        // One entry per line, even if a notification key contains a line break (WhatsApp's do).
        val line = message.replace("\n", "\\n")
        runCatching {
            val f = file(ctx)
            f.appendText("${fmt.format(Instant.now())} $line\n")
            // Trim now and then, not on every write.
            if (f.length() > MAX_BYTES) {
                // By size too, so the next write is under the limit and doesn't read it all again.
                var bytes = 0
                val keep = f.readLines().takeLast(TRIM_LINES).takeLastWhile { bytes += it.length + 1; bytes <= TRIM_BYTES }
                f.writeText(keep.joinToString("\n", postfix = "\n"))
            }
        }
    }

    /** The newest [lines] entries, oldest first, for sharing. */
    @Synchronized
    fun tail(ctx: Context, lines: Int = 1500): String =
        runCatching { file(ctx).readLines().takeLast(lines).joinToString("\n") }.getOrDefault("")
}
