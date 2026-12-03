package app.bedtimemode

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Optional "Grey screen" Quick Settings tile: black & white on or off anytime, separate from
 * bedtime, without Do Not Disturb and without hiding anything. Users add it themselves
 * (Settings → Black & white screen, or the Quick Settings editor).
 */
class GreyTileService : TileService() {

    companion object {
        fun refresh(ctx: Context) {
            runCatching { requestListeningState(ctx, ComponentName(ctx, GreyTileService::class.java)) }
        }

        fun toggle(ctx: Context) {
            val p = Prefs(ctx)
            // Off if it was switched off elsewhere, even when the user still wanted it.
            val on = !(p.greyScreenOn && Dnd.isGreyScreenOn(ctx))
            p.greyScreenOn = on
            EventLog.log(ctx, "grey screen tile ${if (on) "on" else "off"}")
            Dnd.applyGreyScreen(ctx, on)
            refresh(ctx)
        }
    }

    override fun onStartListening() = update()

    override fun onClick() {
        toggle(this)
        update()
    }

    private fun update() {
        val tile = qsTile ?: return
        val on = Dnd.isGreyScreenOn(this)
        tile.state = when {
            !Dnd.greySupported -> Tile.STATE_UNAVAILABLE
            on -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.label = getString(R.string.grey_tile_label)
        tile.subtitle = if (!Dnd.greySupported) "Needs Android 15" else if (on) "On" else "Off"
        tile.updateTile()
    }
}
