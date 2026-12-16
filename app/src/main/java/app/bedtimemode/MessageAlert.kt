package app.bedtimemode

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.service.notification.StatusBarNotification

/**
 * One short sound and buzz for a message from someone in [Prefs.messagesFrom], if [Prefs.messageSound] is on. The messaging
 * app's own sound was already swallowed by Do Not Disturb, so muting is lifted for a few seconds
 * and the phone's notification sound is played, like [Ringer] does for calls. Follows the ringer
 * switch: vibrate only buzzes, silent does nothing.
 */
object MessageAlert {
    /** ColorOS still mutes sounds right after Do Not Disturb is lifted (see [Ringer]). */
    private const val START_DELAY_MS = 1_500L
    private const val SOUND_MS = 2_500L

    /** Several messages in a row: one sound per this long is enough. */
    private const val MIN_GAP_MS = 10_000L

    private val main = Handler(Looper.getMainLooper())
    private var ringtone: Ringtone? = null
    private var lastAt = 0L

    /** Last message seen per notification: apps re-post the same one many times. */
    private val seen = object : LinkedHashMap<String, String>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > 100
    }

    fun sounding(p: Prefs, now: Long = System.currentTimeMillis()) = p.messageSoundUntil > now

    /** Called by the listener for every posted notification (main thread). */
    fun onPosted(ctx: Context, sbn: StatusBarNotification, st: Status, p: Prefs) {
        // Not muted: the messaging app makes its own sound.
        if (!st.active || !p.useDnd || !p.messageSound || !Messages.enabled(p)) return
        val m = Messages.of(sbn) ?: return
        if (seen.put(sbn.key, m.id) == m.id || m.own || !Messages.allowed(ctx, p, m)) return
        val now = System.currentTimeMillis()
        if (now - lastAt in 0 until MIN_GAP_MS || RepeatCalls.ringingThrough(p, now)) return
        // Already talking on the phone.
        if (ctx.getSystemService(AudioManager::class.java).mode != AudioManager.MODE_NORMAL) return
        lastAt = now
        EventLog.log(ctx, "message from an allowed contact (${sbn.packageName}): short sound")
        play(ctx.applicationContext, p, now)
    }

    private fun play(ctx: Context, p: Prefs, now: Long) {
        val total = START_DELAY_MS + SOUND_MS
        // The phone may be asleep: stay awake until it's muted again.
        val wake = ctx.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bedtime:message")
        runCatching { wake.acquire(total + 2_000) }
        p.messageSoundUntil = now + total + 1_000
        Bedtime.sync(ctx, "message-sound")
        main.postDelayed({ sound(ctx) }, START_DELAY_MS)
        main.postDelayed({
            runCatching { ringtone?.stop() }
            ringtone = null
            p.messageSoundUntil = 0L
            Bedtime.sync(ctx, "message-sound-end")
            runCatching { wake.release() }
        }, total)
    }

    private val notification = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun sound(ctx: Context) {
        val mode = ctx.getSystemService(AudioManager::class.java).ringerMode
        if (mode == AudioManager.RINGER_MODE_SILENT) return
        if (mode == AudioManager.RINGER_MODE_NORMAL) {
            ringtone = runCatching {
                RingtoneManager.getRingtone(ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.apply {
                    audioAttributes = notification
                    play()
                }
            }.getOrNull()
        }
        // As a notification: without that a short buzz counts as touch feedback, which may be off.
        @Suppress("DEPRECATION")
        ctx.getSystemService(Vibrator::class.java)?.takeIf { it.hasVibrator() }
            ?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 200, 150, 200), -1), notification)
    }
}
