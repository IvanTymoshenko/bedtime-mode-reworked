package app.bedtimemode

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Debug builds only: post a message-like notification that the listener hides like any app's,
 * so "opened the app" can be tested by opening this (debug) app.
 *   adb shell am broadcast -n <pkg>/app.bedtimemode.DebugNotifyReceiver --es tag a --es title T --es text X
 *   (--es sender Name: a chat message from that person, --es chat Title: in a group chat)
 *   (--ez summary true: post as a group summary; --ez cancel true: cancel the one with that tag)
 *   (--ez quiet true: on a silent channel, to test "no copy for silent notifications")
 */
class DebugNotifyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val tag = intent.getStringExtra("tag") ?: "test"
        if (intent.getBooleanExtra("cancel", false)) {
            nm.cancel(tag, 1)
            return
        }
        val quiet = intent.getBooleanExtra("quiet", false)
        val ch = BedtimeListenerService.DEBUG_TEST_CHANNEL + if (quiet) "_quiet" else ""
        if (nm.getNotificationChannel(ch) == null) {
            val importance = if (quiet) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_DEFAULT
            nm.createNotificationChannel(NotificationChannel(ch, "Debug test messages" + if (quiet) " (silent)" else "", importance))
        }
        val open = PendingIntent.getActivity(context, 7, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(context, ch)
            .setSmallIcon(R.drawable.ic_bedtime)
            .setContentTitle(intent.getStringExtra("title") ?: "Test")
            .setContentText(intent.getStringExtra("text") ?: "Test message")
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setContentIntent(open)
            .setGroup("debug_group")
            .setGroupSummary(intent.getBooleanExtra("summary", false))
            .apply {
                val sender = intent.getStringExtra("sender") ?: return@apply
                val me = Person.Builder().setName("Me").build()
                style = Notification.MessagingStyle(me)
                    .addMessage(intent.getStringExtra("text") ?: "Test message", System.currentTimeMillis(), Person.Builder().setName(sender).build())
                    .apply { intent.getStringExtra("chat")?.let { setConversationTitle(it).setGroupConversation(true) } }
            }
            .build()
        nm.notify(tag, 1, n)
    }
}
