package app.bedtimemode

import android.app.Notification
import android.app.Person
import android.content.Context
import android.os.Build
import android.service.notification.StatusBarNotification
import org.json.JSONObject

/**
 * "Anyone who calls twice", for any app that shows a call: the phone app, WhatsApp, Telegram,
 * Signal… Calls are recognised by the notification's call category, never by its text, so the
 * language doesn't matter.
 *
 * Android's own repeat-caller rule only covers regular phone calls, and ColorOS takes the allowed
 * callers from the phone's own Do Not Disturb settings, ignoring what an app's rule asks for. So
 * the app does it itself: when the same person calls through the same app twice within
 * [WINDOW_MS], muting is lifted while that call rings ("ringing through"), and put back as soon
 * as the call stops ringing. Hidden notifications stay hidden the whole time.
 *
 * The calling app has already decided not to ring by then (it checks Do Not Disturb when the
 * call arrives), so the app plays the phone's own ringtone itself while the call shows ([Ringer]).
 */
object RepeatCalls {
    const val WINDOW_MS = 20 * 60_000L

    /** Safety net in case the "call ended" callback never comes. */
    private const val MAX_RING_MS = 2 * 60_000L

    /** Whether muting is lifted for a repeat call right now. */
    fun ringingThrough(p: Prefs, now: Long = System.currentTimeMillis()) =
        p.ringThroughKey != null && p.ringThroughUntil > now

    /**
     * Incoming-call notifications showing right now. Apps re-post the same call notification
     * (WhatsApp twice within milliseconds), and that must not count as a second call.
     */
    private val ringing = HashSet<String>()

    /** Called by the listener for every posted notification. */
    fun onPosted(ctx: Context, sbn: StatusBarNotification, st: Status, p: Prefs) {
        val incoming = isIncomingCall(sbn)
        if (!incoming) {
            ringing.remove(sbn.key)
            // The ringing notification turned into an ongoing call: answered.
            if (sbn.key == p.ringThroughKey) stop(ctx, p, "answered")
            return
        }
        if (!ringing.add(sbn.key)) return // the same call, re-posted
        if (!st.active || !p.useDnd || !p.allowCalls) return

        val now = System.currentTimeMillis()
        val caller = callerId(sbn)
        val calls = recentCalls(p, now)
        val repeat = calls[caller]?.let { now - it < WINDOW_MS } == true
        calls[caller] = now
        p.recentCallsJson = JSONObject(calls as Map<*, *>).toString()
        // Caller ids are hashed in the log: it's shared with bug reports.
        EventLog.log(ctx, "call from ${sbn.packageName} (caller ${caller.hashCode().toUInt().toString(16)}, ${if (repeat) "repeat" else "first"})")
        if (!repeat) return

        p.ringThroughKey = sbn.key
        p.ringThroughUntil = now + MAX_RING_MS
        EventLog.log(ctx, "repeat call: unmuted and ringing while it shows")
        Bedtime.sync(ctx, "repeat-call")
        Ringer.start(ctx, Ringer.callOf(ctx, sbn))
    }

    /** Called by the listener when a notification goes away. */
    fun onRemoved(ctx: Context, sbn: StatusBarNotification, p: Prefs) {
        ringing.remove(sbn.key)
        if (sbn.key != p.ringThroughKey) return
        // Gone can mean "declined / missed", but WhatsApp also removes it once its own call screen
        // is up, and that screen keeps ringing. So stop our ringtone and banner, and mute again
        // only when nothing is ringing any more.
        Ringer.stop()
        waitForSilence(ctx.applicationContext)
    }

    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    private fun waitForSilence(ctx: Context) {
        main.removeCallbacksAndMessages(null)
        main.postDelayed(object : Runnable {
            override fun run() {
                val p = Prefs(ctx)
                if (p.ringThroughKey == null) return // already ended (answered / session over)
                if (Ringer.somethingRinging(ctx) && ringingThrough(p)) {
                    main.postDelayed(this, SILENCE_CHECK_MS)
                } else {
                    stop(ctx, p, "stopped ringing")
                }
            }
        }, SILENCE_CHECK_MS)
    }

    private const val SILENCE_CHECK_MS = 2_000L

    /** Session ended or the safety timer ran out. */
    fun clear(p: Prefs) {
        main.removeCallbacksAndMessages(null)
        p.ringThroughKey = null
        p.ringThroughUntil = 0L
        Ringer.stop()
    }

    private fun stop(ctx: Context, p: Prefs, why: String) {
        clear(p)
        EventLog.log(ctx, "repeat call $why: muted again")
        Bedtime.sync(ctx, "repeat-call-end")
    }

    private fun recentCalls(p: Prefs, now: Long): MutableMap<String, Long> {
        val o = runCatching { JSONObject(p.recentCallsJson ?: "{}") }.getOrDefault(JSONObject())
        return o.keys().asSequence()
            .associateWith { o.optLong(it) }
            .filterValues { now - it < WINDOW_MS }
            .toMutableMap()
    }

    /** Who is calling: the app plus the caller's contact key / URI / name, whichever it gives. */
    private fun callerId(sbn: StatusBarNotification): String {
        val ex = sbn.notification.extras
        val person = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ex.getParcelable(Notification.EXTRA_CALL_PERSON, Person::class.java)
        } else {
            @Suppress("DEPRECATION") ex.getParcelable(Notification.EXTRA_CALL_PERSON) as? Person
        }
        val who = person?.key ?: person?.uri ?: person?.name?.toString()
            ?: ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "?"
        return "${sbn.packageName}|$who"
    }

    /** An incoming (ringing) call, as opposed to an ongoing or missed-call notification. */
    private fun isIncomingCall(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        if (n.category != Notification.CATEGORY_CALL) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val type = n.extras.getInt(Notification.EXTRA_CALL_TYPE, 0)
            if (type != 0) return type == Notification.CallStyle.CALL_TYPE_INCOMING
        }
        return n.fullScreenIntent != null
    }
}
