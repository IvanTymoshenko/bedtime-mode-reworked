package app.bedtimemode

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.PowerManager
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * Hides notifications during bedtime by snoozing them until the session ends. Android itself
 * re-posts snoozed notifications when the snooze expires, so they all come back to the shade
 * in the morning with their original actions intact.
 *
 * After a session the listener also checks that everything really came back, and retries the
 * ones that didn't (see [releasePending]).
 */
class BedtimeListenerService : NotificationListenerService() {

    companion object {
        @Volatile
        private var instance: BedtimeListenerService? = null

        val isConnected get() = instance != null

        /** See [shadeSummary]; null while the listener isn't connected. */
        fun shadeSummary(): String? = instance?.shadeSummary()

        fun component(ctx: Context) = ComponentName(ctx, BedtimeListenerService::class.java)

        /**
         * Bring everything in [Prefs.pendingReturnKeys] back now. If the listener isn't connected,
         * this happens as soon as it reconnects. [onBack] runs when they are all back (or the
         * first release gives up on the ones that never return).
         */
        fun releasePending(ctx: Context, onBack: (() -> Unit)? = null) {
            val svc = instance
            if (svc != null) {
                svc.release(attempt = 1, onBack = onBack)
            } else {
                EventLog.log(ctx, "release: listener not connected, will retry on reconnect")
                runCatching { requestRebind(component(ctx)) }
            }
        }

        /** After "hide system notifications" is switched off mid-session, release those now. */
        fun releaseSystem(ctx: Context) {
            val svc = instance ?: return
            val keys = Prefs(ctx).heldKeys.filter { svc.isSystemSource(History.pkgOf(it)) }
            svc.resnooze(keys, "system notifications", snoozeMs = 1_000)
        }

        /** Hold everything currently in the shade (called on session start / resync). */
        fun holdAll(ctx: Context) {
            val svc = instance
            if (svc != null) {
                svc.holdActive()
            } else {
                EventLog.log(ctx, "hold: listener not connected; requesting rebind")
                runCatching { requestRebind(component(ctx)) }
            }
        }

        /** Delay between a release and checking that everything came back. */
        private const val VERIFY_DELAY_MS = 15_000L
        private const val MAX_ATTEMPTS = 3

        /** Short snooze to bring notifications back as fast as the system allows. */
        private const val RELEASE_SNOOZE_MS = 50L

        /** How often to look for the returned notifications, and how long to keep looking. */
        private const val RETURN_POLL_MS = 50L
        private const val RETURN_POLL_MAX_MS = 4_000L

        /** See the chat summary case in [onNotificationPosted]. */
        private const val SUMMARY_DELAY_MS = 700L

        /** Channel of debug-only test notifications (see DebugNotifyReceiver). */
        const val DEBUG_TEST_CHANNEL = "debug_test"

        /** 3 checks of 15 s plus margin; the timeout releases it if anything goes wrong. */
        private const val RELEASE_AWAKE_MS = 60_000L
    }

    private val handler by lazy { Handler(mainLooper) }

    private val releaseLock by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bedtime:release")
            .apply { setReferenceCounted(false) }
    }

    // ---------- Lifecycle ----------

    override fun onListenerConnected() {
        instance = this
        getSystemService(AudioManager::class.java).run {
            alarmPlaying = activePlaybackConfigurations.any { it.isRingingAlarm() }
            registerAudioPlaybackCallback(playbackCallback, handler)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                stopModeListener()
                val svc = this@BedtimeListenerService
                val l = AudioManager.OnModeChangedListener { mode ->
                    RepeatCalls.onAudioModeChanged(svc, mode) { runCatching { svc.activeNotifications.toList() }.getOrDefault(emptyList()) }
                }
                addOnModeChangedListener(mainExecutor, l)
                modeListener = l
            }
        }
        EventLog.log(this, "listener connected")
        val p = Prefs(this)
        Power.watch(this, p.whileCharging)
        when {
            // Restarted in the middle of a message's sound: mute again.
            p.messageSoundUntil != 0L -> {
                p.messageSoundUntil = 0L
                Bedtime.sync(this, "listener-connected")
                if (!p.appliedActive && p.pendingReturnKeys.isNotEmpty()) release(attempt = 1)
            }
            Bedtime.evaluate(p).active != p.appliedActive -> Bedtime.sync(this, "listener-connected")
            p.appliedActive -> holdActive()
            p.pendingReturnKeys.isNotEmpty() -> release(attempt = 1)
        }
    }

    override fun onListenerDisconnected() {
        instance = null
        runCatching { getSystemService(AudioManager::class.java).unregisterAudioPlaybackCallback(playbackCallback) }
        stopModeListener()
        EventLog.log(this, "listener disconnected; requesting rebind")
        runCatching { requestRebind(component(this)) }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        handler.removeCallbacksAndMessages(null)
        releaseWakeLock()
        runCatching { getSystemService(AudioManager::class.java).unregisterAudioPlaybackCallback(playbackCallback) }
        stopModeListener()
        super.onDestroy()
    }

    /** Do Not Disturb went off ("all" = nothing filtered): ColorOS also drops our grey modes. */
    override fun onInterruptionFilterChanged(interruptionFilter: Int) {
        EventLog.log(this, "do not disturb ${if (interruptionFilter == INTERRUPTION_FILTER_ALL) "off" else "on"} (filter $interruptionFilter)")
        if (interruptionFilter == INTERRUPTION_FILTER_ALL) {
            // Let the system finish switching modes off first.
            handler.postDelayed({ Dnd.onDndTurnedOff(this) }, 500)
        }
    }

    // ---------- Incoming notifications ----------

    /** Debug builds: our own test notifications (DebugNotifyReceiver) are treated like any app's. */
    private fun isOwn(sbn: StatusBarNotification) =
        sbn.packageName == packageName && !(BuildConfig.DEBUG && sbn.notification.channelId.orEmpty().startsWith(DEBUG_TEST_CHANNEL))

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (isOwn(sbn)) return
        val p = Prefs(this)
        val st = Bedtime.evaluate(p)
        // Self-heal if an alarm was missed (e.g. the app got killed by the OEM).
        if (st.active != p.appliedActive) Bedtime.sync(this, "listener-drift")
        if ((st.active || st.waiting) && p.endOnAlarm && isRingingAlarm(sbn)) {
            onAlarmRinging("notification from ${sbn.packageName}")
            return
        }
        RepeatCalls.onPosted(this, sbn, st, p)
        MessageAlert.onPosted(this, sbn, st, p)
        if (st.active && st.endsAt != null) {
            if (Messages.enabled(p) && Messages.isChatSummary(sbn)) {
                // Hiding a summary hides every chat under it, and the chats are often posted just
                // after it: wait for them, then look whether an allowed one is there.
                handler.removeCallbacks(lateSummaries)
                handler.postDelayed(lateSummaries, SUMMARY_DELAY_MS)
                return
            }
            if (hold(sbn, st.endsAt, p)) StatusNotification.update(this, st, p)
        } else {
            Returns.returned(this, p, sbn.key)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName != packageName) RepeatCalls.onRemoved(this, sbn, Prefs(this))
        // If the user swipes our status notification away while bedtime is on, put it back.
        if (sbn.packageName == packageName && sbn.id == StatusNotification.ID) {
            val p = Prefs(this)
            val st = Bedtime.evaluate(p)
            if (st.active) StatusNotification.update(this, st, p)
        }
    }

    // ---------- Holding ----------

    private val lateSummaries = Runnable { holdActive() }

    fun holdActive() {
        val p = Prefs(this)
        val st = Bedtime.evaluate(p)
        val endsAt = st.endsAt
        if (!st.active || endsAt == null) return
        val all = runCatching { activeNotifications }.getOrNull() ?: return
        if (p.endOnAlarm && (alarmPlaying || all.any { isRingingAlarm(it) })) {
            onAlarmRinging("already ringing")
            return
        }
        var any = false
        for (sbn in all) {
            if (!p.hideExisting && sbn.postTime < p.sessionStartedAt && sbn.key !in p.heldKeys) continue
            if (Messages.enabled(p) && Messages.isChatSummary(sbn) && all.any { it.groupKey == sbn.groupKey && Messages.allowed(this, p, it) }) continue
            any = hold(sbn, endsAt, p) || any
        }
        if (any) StatusNotification.update(this, st, p)
    }

    /** Why a notification stays visible during bedtime; null = hide it. */
    private fun keepReason(sbn: StatusBarNotification, p: Prefs): String? {
        val n = sbn.notification
        return when {
            isOwn(sbn) -> "own"
            sbn.packageName in p.allowedPackages -> "allowed app"
            !p.hideSystem && isSystemSource(sbn.packageName) -> "system notification"
            sbn.isOngoing -> "ongoing"
            n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0 -> "ongoing"
            n.category == Notification.CATEGORY_CALL -> "call"
            n.category == Notification.CATEGORY_ALARM -> "alarm"
            Messages.allowed(this, p, sbn) -> "message from an allowed contact"
            else -> null
        }
    }

    /** Keys already in the diary as "not hidden", so an app's updates don't repeat the line. */
    private val keptLogged = HashSet<String>()

    private fun logKept(sbn: StatusBarNotification, reason: String) {
        // Our own and ongoing ones (music, navigation, downloads) are never hidden: not worth a line.
        if (reason == "own" || reason == "ongoing") return
        if (keptLogged.size > 500) keptLogged.clear()
        if (keptLogged.add(sbn.key)) EventLog.log(this, "not hidden ${sbn.key}: $reason")
    }

    private val systemCache = HashMap<String, Boolean>()

    /**
     * "System" = Android itself, System UI, or a preinstalled system package without a launcher
     * icon (background services like battery, hotspot, USB). Preinstalled apps you open yourself
     * (Gmail, Calendar…) count as normal apps.
     */
    fun isSystemSource(pkg: String): Boolean = systemCache.getOrPut(pkg) {
        if (pkg == "android" || pkg == "com.android.systemui") return@getOrPut true
        val info = runCatching { packageManager.getApplicationInfo(pkg, 0) }.getOrNull() ?: return@getOrPut false
        val preinstalled = info.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0
        preinstalled && packageManager.getLaunchIntentForPackage(pkg) == null
    }

    /** Longest single snooze; manual "until off" sessions are released explicitly on stop. */
    private val maxSnoozeMs = 7L * 24 * 60 * 60_000

    /** @return true if the notification was snoozed. */
    private fun hold(sbn: StatusBarNotification, endsAt: Long, p: Prefs): Boolean {
        keepReason(sbn, p)?.let { logKept(sbn, it); return false }
        val remaining = endsAt - System.currentTimeMillis()
        if (remaining < 5_000) return false
        val duration = minOf(remaining, maxSnoozeMs)
        val importance = importance(sbn.key)
        return runCatching { snoozeNotification(sbn.key, duration) }
            .onSuccess { Returns.held(this, p, sbn, duration, importance) }
            .onFailure { EventLog.log(this, "snooze failed for ${sbn.key}: ${it.message}") }
            .isSuccess
    }

    /** How loud the user's settings make it (NotificationManager.IMPORTANCE_*); null = unknown. */
    private fun importance(key: String): Int? = runCatching {
        val r = NotificationListenerService.Ranking()
        if (currentRanking.getRanking(key, r)) r.importance else null
    }.getOrNull()

    /**
     * For the diagnostic log: what is in the shade and what is hidden right now, per app.
     * Whether the hidden list also has other apps' snoozes differs between Android versions.
     */
    private fun shadeSummary(): String {
        fun count(list: Array<StatusBarNotification>?) = list.orEmpty().groupingBy { it.packageName }.eachCount()
            .entries.sortedByDescending { it.value }.joinToString(" ") { "${it.key}=${it.value}" }.ifEmpty { "-" }
        val shown = runCatching { count(activeNotifications) }.getOrDefault("?")
        val hidden = runCatching { count(snoozedNotifications) }.getOrDefault("?")
        return "shown: $shown\nhidden (snoozed): $hidden"
    }

    // ---------- Bringing them back ----------

    private fun activeKeys(): Set<String>? =
        runCatching { activeNotifications.mapTo(HashSet()) { it.key } }.getOrNull()

    /**
     * Android has no public "unsnooze", but re-snoozing a snoozed notification for a very short
     * time replaces its timer, so it returns to the shade right away.
     */
    private fun resnooze(keys: Collection<String>, what: String, snoozeMs: Long = RELEASE_SNOOZE_MS) {
        if (keys.isEmpty()) return
        var ok = 0
        for (k in keys) {
            runCatching { snoozeNotification(k, snoozeMs) }.onSuccess { ok++ }
                .onFailure { EventLog.log(this, "release failed for $k: ${it.message}") }
        }
        EventLog.log(this, "released $ok/${keys.size} $what")
    }

    /**
     * Release whatever hasn't come back yet, then check again a little later. Anything already
     * in the shade counts as back (in case its "posted" callback was missed). After
     * [MAX_ATTEMPTS] the rest is given up on: usually its app removed it during the night.
     */
    private fun release(attempt: Int, onBack: (() -> Unit)? = null) {
        // A new release replaces an older one's checks (unplugged, plugged in, unplugged again).
        nextCheck?.let(handler::removeCallbacks)
        nextCheck = null
        returnPoll?.let(handler::removeCallbacks)
        returnPoll = null
        if (onBack != null) onReleased = onBack
        val p = Prefs(this)
        if (p.appliedActive) { // a new session started; they'll come back after that one
            releaseWakeLock()
            onReleased = null
            return
        }
        val active = activeKeys() ?: return
        for (k in p.pendingReturnKeys intersect active) Returns.returned(this, p, k)
        val todo = p.pendingReturnKeys
        if (todo.isEmpty()) {
            finishRelease(attempt)
            return
        }
        if (attempt > MAX_ATTEMPTS) {
            onReleased = null
            Returns.lost(this, p, todo, runCatching { activeNotifications.toList() }.getOrDefault(emptyList()))
            releaseWakeLock()
            return
        }
        if (attempt == 1) runCatching { releaseLock.acquire(RELEASE_AWAKE_MS) }
        resnooze(todo, "notifications (attempt $attempt)")
        nextCheck = Runnable { release(attempt + 1) }.also { handler.postDelayed(it, VERIFY_DELAY_MS) }
        if (attempt == 1) startReturnPoll()
    }

    private var nextCheck: Runnable? = null
    private var returnPoll: Runnable? = null
    private var onReleased: (() -> Unit)? = null

    /**
     * The first release returns most notifications within a few tens of ms. Poll for them so the
     * caller can lift DND right away instead of waiting the full [RETURN_POLL_MAX_MS] fallback.
     */
    private fun startReturnPoll() {
        val startedAt = SystemClock.elapsedRealtime()
        val poll = object : Runnable {
            override fun run() {
                returnPoll = this
                val p = Prefs(this@BedtimeListenerService)
                if (p.appliedActive) { cancelReturnPoll(); onReleased = null; return }
                val active = activeKeys()
                if (active != null) {
                    for (k in p.pendingReturnKeys intersect active) Returns.returned(this@BedtimeListenerService, p, k)
                }
                if (p.pendingReturnKeys.isEmpty()) {
                    finishRelease(attempt = 1)
                    return
                }
                if (SystemClock.elapsedRealtime() - startedAt >= RETURN_POLL_MAX_MS) {
                    returnPoll = null
                    return
                }
                handler.postDelayed(this, RETURN_POLL_MS)
            }
        }
        returnPoll = poll
        handler.postDelayed(poll, RETURN_POLL_MS)
    }

    private fun cancelReturnPoll() {
        returnPoll?.let(handler::removeCallbacks)
        returnPoll = null
    }

    private fun releaseWakeLock() {
        runCatching { if (releaseLock.isHeld) releaseLock.release() }
    }

    /** Everything is back (or we gave up): stop the checks and tell the caller to lift DND. */
    private fun finishRelease(attempt: Int) {
        nextCheck?.let(handler::removeCallbacks)
        nextCheck = null
        cancelReturnPoll()
        releaseWakeLock()
        if (attempt > 1) EventLog.log(this, "all back after ${attempt - 1} release(s)")
        val cb = onReleased
        onReleased = null
        cb?.invoke()
    }

    // ---------- Ending on alarm ----------

    /**
     * ColorOS's Clock posts no notification while ringing (it shows its own pop-up card), so we
     * also watch for anything starting to play with alarm usage. The list is anonymous (no
     * package), which is fine: "any alarm" is what ends bedtime.
     */
    private var alarmPlaying = false
    /** Ringing -> in a call: a call that rang through was answered (see [RepeatCalls]). */
    private var modeListener: Any? = null // AudioManager.OnModeChangedListener, Android 12+

    private fun stopModeListener() {
        val l = modeListener ?: return
        modeListener = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { getSystemService(AudioManager::class.java).removeOnModeChangedListener(l as AudioManager.OnModeChangedListener) }
        }
    }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
            val playing = configs.any { it.isRingingAlarm() }
            if (playing && !alarmPlaying) onAlarmRinging("alarm sound")
            alarmPlaying = playing
        }
    }

    /**
     * The list also holds idle/paused players, so only count alarm-usage players that are
     * playing. The state getter is a system API, but toString() carries "state:started";
     * if a future Android drops that, fall back to counting any alarm-usage player.
     */
    private fun AudioPlaybackConfiguration.isRingingAlarm(): Boolean {
        if (audioAttributes.usage != AudioAttributes.USAGE_ALARM) return false
        val text = toString()
        return "state:" !in text || "state:started" in text
    }

    /**
     * An alarm that is ringing right now: category ALARM plus a full-screen ringing screen or an
     * ongoing flag. "Upcoming alarm" / "snoozed" reminders have neither, so they don't count.
     */
    private fun isRingingAlarm(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        return sbn.packageName != packageName &&
            n.category == Notification.CATEGORY_ALARM &&
            (n.fullScreenIntent != null || sbn.isOngoing)
    }

    private fun onAlarmRinging(source: String) {
        val p = Prefs(this)
        // Also while waiting for the charger: plugging in after the alarm must not start it again.
        if (!p.endOnAlarm || !Bedtime.evaluate(p).let { it.active || it.waiting }) return
        EventLog.log(this, "alarm ringing ($source); ending bedtime")
        // We may be inside Bedtime.sync(); end the session after it finishes.
        handler.post { Bedtime.stopForAlarm(this) }
    }
}
