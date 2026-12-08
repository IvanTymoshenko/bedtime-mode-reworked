package app.bedtimemode

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Debug builds only: post a message-like notification that the listener hides like any app's,
 * so "opened the app" can be tested by opening this (debug) app.
 *   adb shell am broadcast -n <pkg>/app.bedtimemode.DebugNotifyReceiver --es tag a --es title T --es text X
 *   (--ez summary true: post as a group summary; --ez cancel true: cancel the one with that tag)
 */
class DebugNotifyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val tag = intent.getStringExtra("tag") ?: "test"
        if (intent.getBooleanExtra("cancel", false)) {
            nm.cancel(tag, 1)
            return
        }
        val ch = BedtimeListenerService.DEBUG_TEST_CHANNEL
        if (nm.getNotificationChannel(ch) == null) {
            nm.createNotificationChannel(NotificationChannel(ch, "Debug test messages", NotificationManager.IMPORTANCE_DEFAULT))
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
            .build()
        nm.notify(tag, 1, n)
    }
}
