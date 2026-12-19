package app.bedtimemode

import android.app.Notification
import android.content.Context
import android.net.Uri
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat

/**
 * "Messages from" ([Prefs.messagesFrom]): messages from these people are not hidden, and can make one
 * short sound ([MessageAlert]). Works for any app that posts normal message notifications (SMS,
 * WhatsApp, Telegram, Signal…). Group chats never count, whoever wrote in them.
 */
object Messages {
    /** A person-to-person message: who sent it, and an id that changes with every new message. */
    data class Message(val from: Callers.Caller, val id: String, val own: Boolean)

    fun enabled(p: Prefs) = p.messagesFrom != CallsFrom.NOBODY

    private fun isSummary(n: Notification) = n.flags and Notification.FLAG_GROUP_SUMMARY != 0

    private fun looksLikeMessage(n: Notification) =
        n.category == Notification.CATEGORY_MESSAGE || n.extras.containsKey(Notification.EXTRA_MESSAGES)

    /** The summary a messaging app posts above its chats. */
    fun isChatSummary(sbn: StatusBarNotification) = sbn.notification.let { isSummary(it) && looksLikeMessage(it) }

    /** Null when it's not a message from one person (a group chat, a summary, anything else). */
    fun of(sbn: StatusBarNotification): Message? {
        val n = sbn.notification
        if (isSummary(n) || !looksLikeMessage(n)) return null
        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        // Android's getMessagesFromBundleArray() requires API 30; use AndroidX
        // to keep message parsing compatible with the app's API 29 minimum.
        val last = NotificationCompat.MessagingStyle
            .extractMessagingStyleFromNotification(n)?.messages?.lastOrNull()
        val sender = last?.person
        val senderName = sender?.name?.toString()?.trim()
        if (isGroup(
                flag = ex.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false),
                conversation = ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim(),
                sender = senderName,
            )
        ) return null
        val uri = sender?.uri
        val names = listOfNotNull(senderName, title).filter { it.isNotEmpty() }.distinct()
        return Message(
            from = Callers.Caller(
                numbers = listOfNotNull(uri?.takeIf { it.startsWith("tel:") }?.let { Uri.decode(it.removePrefix("tel:")) }) +
                    names.filter(::looksLikeNumber),
                lookupUris = listOfNotNull(uri?.takeIf { it.startsWith("content://com.android.contacts/") }?.let(Uri::parse)),
                names = names,
            ),
            id = if (last != null) "${last.timestamp}|${last.text?.hashCode()}"
            else "${n.`when`}|${ex.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.hashCode()}",
            // A reply sent from the notification is added to it without a sender.
            own = last != null && sender == null,
        )
    }

    /** Pure. Some apps name the chat without the flag; in a one-to-one chat that's the sender's name. */
    internal fun isGroup(flag: Boolean, conversation: String?, sender: String?): Boolean =
        flag || (!conversation.isNullOrEmpty() && sender != null && !conversation.equals(sender, ignoreCase = true))

    /** Pure. An unsaved sender is shown as the bare number. */
    internal fun looksLikeNumber(s: String) =
        s.count(Char::isDigit) >= 6 && s.all { it.isDigit() || it in "+-() . ‪‬" }

    /** Contacts lookups are remembered for a while: every sync looks at the whole shade again. */
    private val known = HashMap<String, Pair<Boolean, Long>>()
    private const val KNOWN_MS = 5 * 60_000L

    @Synchronized
    fun allowed(ctx: Context, p: Prefs, m: Message): Boolean {
        val from = p.messagesFrom
        if (from == CallsFrom.NOBODY) return false
        if (!from.needsContacts) return Callers.allowed(ctx, from, p.messageContacts, m.from)
        if (!Callers.hasContactsPermission(ctx)) return false
        val id = "$from|${m.from}"
        val now = android.os.SystemClock.elapsedRealtime()
        known[id]?.let { (ok, at) -> if (now - at < KNOWN_MS) return ok }
        if (known.size > 200) known.clear()
        return Callers.allowed(ctx, from, emptyList(), m.from).also { known[id] = it to now }
    }

    fun allowed(ctx: Context, p: Prefs, sbn: StatusBarNotification): Boolean =
        enabled(p) && of(sbn)?.let { allowed(ctx, p, it) } == true
}
