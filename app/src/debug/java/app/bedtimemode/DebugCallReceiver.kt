package app.bedtimemode

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Debug builds only: fake a repeat call to test [Ringer] without real calls.
 *   adb shell am broadcast -n <pkg>/app.bedtimemode.DebugCallReceiver --es who Name   (start)
 *   adb shell am broadcast -n <pkg>/app.bedtimemode.DebugCallReceiver --ez stop true  (stop)
 */
class DebugCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val p = Prefs(context)
        if (intent.getBooleanExtra("stop", false)) {
            RepeatCalls.clear(p)
            Bedtime.sync(context, "debug-call-end")
            return
        }
        // Same as a real repeat call: lift muting first, then ring.
        p.ringThroughKey = "debug"
        p.ringThroughUntil = System.currentTimeMillis() + 2 * 60_000L
        Bedtime.sync(context, "debug-call")
        val open = PendingIntent.getActivity(
            context, 9, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        Ringer.start(
            context,
            Ringer.Call("Test", intent.getStringExtra("who") ?: "Test caller", open, open, open, open),
        )
    }
}
