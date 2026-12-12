package app.bedtimemode

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

data class SetupState(
    val listener: Boolean,
    val dnd: Boolean,
    val exactAlarm: Boolean,
    val battery: Boolean,
    val postNotifications: Boolean,
    /** Optional but on by default: skips morning copies of notifications already read. */
    val usageAccess: Boolean,
    /**
     * Android 14+: may open a calling app's call screen over the lock screen (allowed / repeat
     * callers). Granted at install for the GitHub APK; Google Play does not pre-grant it for us.
     */
    val fullScreenCalls: Boolean,
)

/** Permission checks and the settings screens to grant them. */
object Setup {
    fun state(ctx: Context) = SetupState(
        listener = ctx.packageName in NotificationManagerCompat.getEnabledListenerPackages(ctx),
        dnd = Dnd.hasAccess(ctx),
        exactAlarm = Alarms.canExact(ctx),
        battery = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName),
        postNotifications = StatusNotification.canPost(ctx),
        usageAccess = AppUsage.hasAccess(ctx),
        fullScreenCalls = Build.VERSION.SDK_INT < 34 ||
            ctx.getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent(),
    )

    /** Ask the system to add the Bedtime tile to Quick Settings (Android 13+ shows a one-tap dialog). */
    fun requestAddTile(ctx: Context) =
        requestAddTile(ctx, BedtimeTileService::class.java, R.string.tile_label, R.drawable.ic_bedtime)

    /** Same for the optional "Grey screen" tile. */
    fun requestAddGreyTile(ctx: Context) =
        requestAddTile(ctx, GreyTileService::class.java, R.string.grey_tile_label, R.drawable.ic_grey)

    private fun requestAddTile(ctx: Context, service: Class<*>, label: Int, icon: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val sbm = ctx.getSystemService(android.app.StatusBarManager::class.java)
        runCatching {
            sbm.requestAddTileService(
                android.content.ComponentName(ctx, service),
                ctx.getString(label),
                android.graphics.drawable.Icon.createWithResource(ctx, icon),
                ctx.mainExecutor,
            ) { result -> android.util.Log.i(TAG, "add tile ${service.simpleName} result: $result") }
        }
    }

    private fun pkgUri(ctx: Context) = Uri.parse("package:${ctx.packageName}")

    private fun launch(ctx: Context, vararg intents: Intent) {
        for (i in intents) {
            try {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
    }

    fun openListenerSettings(ctx: Context) {
        val detail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                BedtimeListenerService.component(ctx).flattenToString(),
            )
        } else null
        launch(ctx, *listOfNotNull(detail, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)).toTypedArray())
    }

    /** Usage access has no per-app page on every phone; the list is the fallback. */
    fun openUsageAccessSettings(ctx: Context) = launch(
        ctx,
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, pkgUri(ctx)),
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
    )

    fun openFullScreenCallSettings(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 34) {
            launch(ctx, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkgUri(ctx)), appDetails(ctx))
        }
    }

    fun openDndSettings(ctx: Context) =
        launch(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))

    fun openExactAlarmSettings(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            launch(ctx, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkgUri(ctx)), appDetails(ctx))
        }
    }

    @android.annotation.SuppressLint("BatteryLife")
    fun requestBatteryExemption(ctx: Context) = launch(
        ctx,
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri(ctx)),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    )

    private fun appDetails(ctx: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri(ctx))

    fun openZenSettings(ctx: Context) = launch(
        ctx,
        Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS),
        Intent("android.settings.ZEN_MODE_SETTINGS"),
        Intent(Settings.ACTION_SETTINGS),
    )

    fun openAppNotificationSettings(ctx: Context) = launch(
        ctx,
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName),
        appDetails(ctx),
    )

    /** ColorOS hides "Auto-launch" / "Allow background activity" in the app's info page. */
    fun openAppDetails(ctx: Context) = launch(ctx, appDetails(ctx))
}
