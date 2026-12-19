package app.bedtimemode

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat

/**
 * The charger, for "Only while charging" ([Prefs.whileCharging]). Plugged in counts, even when the
 * phone holds the charge (battery full, smart charging).
 *
 * Plug / unplug is watched only while the option is on. The receiver is registered from code:
 * OnePlus phones don't deliver "unplugged" to a manifest one (found by thebestnom, PR #4). The
 * notification listener keeps the process alive, so it stays registered.
 */
object Power {
    /** A loose cable or a nudge on a wireless charger: only an unplug longer than this counts. */
    const val GRACE_MS = 10_000L

    @Volatile private var lastEventAt = 0L
    private var receiver: BroadcastReceiver? = null
    private val main = Handler(Looper.getMainLooper())
    private var wake: PowerManager.WakeLock? = null

    /**
     * Connected, or (un)plugged less than [GRACE_MS] ago. Right after an event the battery state
     * may still be the old one; by the end of the grace time it has settled.
     */
    fun connected(ctx: Context): Boolean =
        inGrace(lastEventAt, SystemClock.elapsedRealtime()) || plugged(ctx)

    internal fun inGrace(eventAt: Long, now: Long) = eventAt != 0L && now - eventAt < GRACE_MS

    private fun plugged(ctx: Context): Boolean {
        val battery = ctx.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        return (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    }

    /** Starts or stops watching the charger to match the setting. Cheap to call again. */
    @Synchronized
    fun watch(ctx: Context, on: Boolean) {
        if (on == (receiver != null)) return
        val app = ctx.applicationContext
        if (!on) {
            receiver?.let { r -> runCatching { app.unregisterReceiver(r) } }
            receiver = null
            lastEventAt = 0L
            main.removeCallbacksAndMessages(null)
            return
        }
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = onEvent(app, intent.action == Intent.ACTION_POWER_CONNECTED)
        }
        val filter = IntentFilter(Intent.ACTION_POWER_CONNECTED).apply { addAction(Intent.ACTION_POWER_DISCONNECTED) }
        ContextCompat.registerReceiver(app, r, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiver = r
    }

    private fun onEvent(ctx: Context, plugged: Boolean) {
        lastEventAt = SystemClock.elapsedRealtime()
        main.removeCallbacksAndMessages(null)
        val p = Prefs(ctx)

        // Both manual ON and OFF are one-transition overrides. A charger event hands control
        // back to the scheduled charging rules.
        val hadOverride = p.overrideMode != OverrideMode.NONE
        if (hadOverride) {
            p.clearOverride()
            EventLog.log(ctx, "charger transition cleared manual override")
        }
        EventLog.log(ctx, if (plugged) "charger connected" else "charger unplugged")

        if (plugged) {
            Bedtime.sync(ctx, "charger-connected")
            return
        }
        if (!hadOverride && !p.appliedActive) return

        // Keep the CPU on for the grace time, so a brief cable bump doesn't end bedtime.
        val lock = wake ?: ctx.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bedtime:unplugged")
            .apply { setReferenceCounted(false) }.also { wake = it }
        runCatching { lock.acquire(GRACE_MS + 6_000) }
        main.postDelayed({ Bedtime.sync(ctx, "charger-unplugged") }, GRACE_MS + 100)
    }
}
