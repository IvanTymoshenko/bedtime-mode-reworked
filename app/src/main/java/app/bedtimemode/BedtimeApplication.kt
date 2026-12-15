package app.bedtimemode

import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat

/**
 * Registers power events dynamically, following Home Assistant Companion's approach.
 *
 * Manifest receivers remain responsible for boot, clock and package-update events.
 */
class BedtimeApplication : Application() {
    private lateinit var powerReceiver: SystemEventsReceiver

    override fun onCreate() {
        super.onCreate()

        powerReceiver = SystemEventsReceiver()
        ContextCompat.registerReceiver(
            this,
            powerReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            },
            ContextCompat.RECEIVER_EXPORTED,
        )
    }
}
