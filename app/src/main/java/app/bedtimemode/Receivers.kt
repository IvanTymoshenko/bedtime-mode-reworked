package app.bedtimemode

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Wake-ups from [Alarms]: re-evaluate and apply the current state. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Bedtime.sync(context, "alarm")
}

/** Boot, app update, clock and time zone changes. */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Bedtime.sync(context, intent.action ?: "system")
}

/** The "Turn off" button on the "Bedtime is on" notification. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == StatusNotification.ACTION_TURN_OFF) Bedtime.stopNow(context)
    }
}
