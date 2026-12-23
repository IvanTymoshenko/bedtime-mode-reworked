package app.bedtimemode

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import org.json.JSONObject
import java.io.File

/**
 * [noCopy]: a group summary or a media player, never worth a morning copy (see [LostCopies]).
 * [old]: was already in the shade before bedtime. [quiet]: silent notification (importance below default).
 */
data class HeldItem(
    val time: Long,
    val pkg: String,
    val title: String,
    val text: String,
    val key: String = "",
    val noCopy: Boolean = false,
    val old: Boolean = false,
    val quiet: Boolean = false,
)

/**
 * The app's own copy of every notification it hides (on-device only), so nothing can be missed
 * even if the system loses a notification. Kept for 7 days / 500 entries.
 */
object HeldLog {
    private const val MAX = 500
    private const val MAX_AGE = 7L * 24 * 60 * 60_000

    private fun file(ctx: Context) = File(ctx.filesDir, "held_log.jsonl")

    /** (pkg, title, text) as stored here, to recognise the same notification under another key. */
    fun identity(sbn: StatusBarNotification): Triple<String, String, String> {
        val ex = sbn.notification.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        return Triple(sbn.packageName, title.take(200), text.take(1000))
    }

    @Synchronized
    fun add(ctx: Context, sbn: StatusBarNotification, old: Boolean, quiet: Boolean) {
        val (_, title, text) = identity(sbn)
        // Group summaries usually have no content of their own; their children are logged.
        if (title.isBlank() && text.isBlank()) return
        val line = HeldItem(System.currentTimeMillis(), sbn.packageName, title, text, sbn.key, isNoCopy(sbn), old, quiet)
            .toJson()
        runCatching { file(ctx).appendText(line + "\n") }
    }

    @Synchronized
    fun read(ctx: Context): List<HeldItem> {
        val f = file(ctx)
        if (!f.exists()) return emptyList()
        val cutoff = System.currentTimeMillis() - MAX_AGE
        val items = f.readLines().mapNotNull { l ->
            runCatching {
                val o = JSONObject(l)
                HeldItem(
                    o.getLong("t"), o.getString("p"), o.optString("ti"), o.optString("tx"), o.optString("k"),
                    o.optBoolean("nc"), o.optBoolean("o"), o.optBoolean("q"),
                )
            }.getOrNull()
        }.filter { it.time >= cutoff }
        val kept = items.takeLast(MAX)
        if (kept.size != items.size || items.size > MAX) {
            runCatching { f.writeText(kept.joinToString("") { it.toJson() + "\n" }) }
        }
        return kept.asReversed()
    }

    private fun HeldItem.toJson() = JSONObject().put("t", time).put("p", pkg).put("k", key).put("ti", title).put("tx", text)
        .apply {
            if (noCopy) put("nc", true)
            if (old) put("o", true)
            if (quiet) put("q", true)
        }.toString()

    /**
     * Group summaries repeat the messages under them (a copy of both = duplicates), and media
     * players drop their notification when playback stops; neither is a lost message.
     */
    private fun isNoCopy(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        return n.flags and Notification.FLAG_GROUP_SUMMARY != 0 ||
            n.category == Notification.CATEGORY_TRANSPORT ||
            n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)
    }
}
