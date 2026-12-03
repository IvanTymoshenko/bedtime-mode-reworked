package app.bedtimemode

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.service.notification.StatusBarNotification

/**
 * Rings like an incoming call while a repeat call shows (see [RepeatCalls]):
 *  - the phone's own ringtone, looping, plus vibration, following the ringer mode;
 *  - our own copy of the call notification, with the calling app's call screen as full-screen
 *    intent and its Answer / Decline buttons, because the app's own one was suppressed by Do Not
 *    Disturb when the call arrived (screen stays off, no banner).
 */
object Ringer {
    private const val CHANNEL = "repeat_calls"
    private const val BANNER_ID = 2

    private const val START_DELAY_MS = 1_500L

    /** Safety stop, in case nobody calls [stop] (the call can't ring longer than this anyway). */
    private const val MAX_MS = 2 * 60_000L

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var appCtx: Context? = null
    private val main = Handler(Looper.getMainLooper())

    /** What the banner needs from the call notification. */
    class Call(
        val app: String,
        val who: String,
        val open: PendingIntent?,
        val fullScreen: PendingIntent?,
        val answer: PendingIntent?,
        val decline: PendingIntent?,
    )

    fun callOf(ctx: Context, sbn: StatusBarNotification): Call {
        val n = sbn.notification
        val ex = n.extras
        val app = runCatching {
            ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrDefault(sbn.packageName)
        return Call(
            app = app,
            who = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "Someone",
            open = n.contentIntent ?: n.fullScreenIntent,
            fullScreen = n.fullScreenIntent ?: n.contentIntent,
            answer = pendingIntent(ex, "android.answerIntent"),
            decline = pendingIntent(ex, "android.declineIntent"),
        )
    }

    fun start(ctx: Context, call: Call) {
        stop()
        val app = ctx.applicationContext
        appCtx = app
        // Give the system time to lift Do Not Disturb: right after it, ColorOS still mutes the ring
        // stream and won't pop up banners (verified: ~0.4 s is too soon).
        main.postDelayed({
            // If the call is already ringing on its own, the system let it through: add nothing.
            if (somethingRinging(app)) {
                EventLog.log(app, "repeat call already ringing by itself")
                return@postDelayed
            }
            showBanner(app, call)
            ring(app)
        }, START_DELAY_MS)
        main.postDelayed({ stop() }, MAX_MS)
    }

    fun stop() {
        main.removeCallbacksAndMessages(null)
        runCatching { ringtone?.stop() }
        runCatching { vibrator?.cancel() }
        appCtx?.let { runCatching { it.getSystemService(NotificationManager::class.java).cancel(BANNER_ID) } }
        ringtone = null
        vibrator = null
    }

    /** Another app is playing a ringtone right now (same "state:started" trick as the alarm check). */
    fun somethingRinging(ctx: Context): Boolean =
        ctx.getSystemService(AudioManager::class.java).activePlaybackConfigurations.any {
            it.audioAttributes.usage == AudioAttributes.USAGE_NOTIFICATION_RINGTONE && "state:started" in it.toString()
        }

    private fun ring(ctx: Context) {
        val mode = ctx.getSystemService(AudioManager::class.java).ringerMode
        if (mode == AudioManager.RINGER_MODE_SILENT) return
        if (mode == AudioManager.RINGER_MODE_NORMAL) {
            val uri = RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_RINGTONE)
                ?: Settings.System.DEFAULT_RINGTONE_URI
            ringtone = runCatching {
                RingtoneManager.getRingtone(ctx, uri)?.apply {
                    audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    isLooping = true
                    play()
                }
            }.getOrNull()
        }
        vibrator = ctx.getSystemService(Vibrator::class.java)?.takeIf { it.hasVibrator() }?.apply {
            vibrate(VibrationEffect.createWaveform(longArrayOf(0, 1000, 1000), 0))
        }
    }

    /** Our own copy of the call, using the calling app's own intents (tap / Answer / Decline). */
    private fun showBanner(ctx: Context, call: Call) {
        if (!StatusNotification.canPost(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Repeat calls", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Shows a call from someone calling again during bedtime"
                    setSound(null, null) // the ringtone is played separately
                    enableVibration(false)
                    setBypassDnd(true)
                },
            )
        }
        val b = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_bedtime)
            .setContentTitle(call.who)
            .setContentText("Calling again · ${call.app}")
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setAutoCancel(true)
            .setTimeoutAfter(MAX_MS)
            .setContentIntent(call.open)
        // The calling app's own call screen; wakes the screen like a normal incoming call.
        call.fullScreen?.let { b.setFullScreenIntent(it, true) }
        call.decline?.let { b.addAction(Notification.Action.Builder(null, "Decline", it).build()) }
        call.answer?.let { b.addAction(Notification.Action.Builder(null, "Answer", it).build()) }
        runCatching { nm.notify(BANNER_ID, b.build()) }.onFailure { EventLog.log(ctx, "call banner failed: ${it.message}") }
    }

    private fun pendingIntent(ex: android.os.Bundle, key: String): PendingIntent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ex.getParcelable(key, PendingIntent::class.java)
        else @Suppress("DEPRECATION") ex.getParcelable(key) as? PendingIntent
}
