package app.bedtimemode

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Debug builds only: fake an alarm ringing to test "End when an alarm rings" and charging-mode
 * alarm suppression without waiting for a real alarm.
 *   adb shell am broadcast -n <pkg>/app.bedtimemode.DebugAlarmReceiver
 */
class DebugAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Bedtime.stopForAlarm(context)
}
