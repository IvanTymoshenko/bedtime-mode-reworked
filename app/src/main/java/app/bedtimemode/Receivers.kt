package app.bedtimemode

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

/** Wake-ups from [Alarms]: re-evaluate and apply the current state. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Bedtime.sync(context, "alarm")
}

/** Boot, app update, clock and time zone changes; power events are registered dynamically. */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: "system"
        if (action == Intent.ACTION_POWER_CONNECTED || action == Intent.ACTION_POWER_DISCONNECTED) {
            val app = context.applicationContext
            val prefs = Prefs(app)
            // The power broadcast can arrive before ACTION_BATTERY_CHANGED reflects the new
            // plugged state. Keep the broadcast alive until the delayed sync has completed:
            // callbacks posted to a Handler after onReceive() returns are not guaranteed to run.
            val pendingResult = goAsync()
            val posted = Handler(Looper.getMainLooper()).postDelayed({
                try {
                    Bedtime.sync(app, "power-event:$action")
                } finally {
                    pendingResult.finish()
                }
            }, POWER_STATE_SETTLE_MS)
            if (!posted) {
                pendingResult.finish()
            }
        } else {
            Bedtime.sync(context, action)
        }
    }

    companion object {
        private const val POWER_STATE_SETTLE_MS = 750L
    }
}

/** The "Turn off" button on the "Bedtime is on" notification. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == StatusNotification.ACTION_TURN_OFF) Bedtime.stopNow(context)
    }
}

