package com.hilight.studio

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

internal fun opensSetup(action: String?): Boolean =
    action == OPEN_SETUP_ACTION || action == TileService.ACTION_QS_TILE_PREFERENCES

internal fun tileSubtitle(
    connected: Boolean,
    enabled: Boolean,
    suppression: Suppression?,
    status: HelperStatus,
    pattern: Pattern,
): Int = when {
    !connected -> R.string.tile_no_renderer
    !enabled -> R.string.tile_off
    suppression != null -> suppression.shortRes
    status.resting -> R.string.tile_resting
    status.ambientHeld -> R.string.tile_timed_out
    else -> pattern.labelRes
}

/**
 * Quick Settings tile: take the array over, or hand it back, without opening the app.
 *
 * A disconnected tile stays tappable so it can take the user directly to Setup.
 */
class HiLightTile : TileService() {

    private val store by lazy { Store.get(this) }

    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    private val refreshAfterBinding = Runnable {
        store.refreshStatus()
        render()
    }

    override fun onStartListening() {
        super.onStartListening()
        store.refreshStatus()
        render()
        // the renderer connection is asynchronous, so re-read shortly after binding
        main.removeCallbacks(refreshAfterBinding)
        main.postDelayed(refreshAfterBinding, 900)
    }

    override fun onStopListening() {
        main.removeCallbacks(refreshAfterBinding)
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        store.refreshStatus()
        if (!store.isRendererConnectedForUi(store.status.value)) {
            openApp()
            return
        }
        store.setEnabled(!store.enabled.value)
        render()
    }

    private fun render() {
        val tile = qsTile ?: return
        val status = store.status.value
        val on = store.enabled.value
        val connected = store.isRendererConnectedForUi(status)
        // Never UNAVAILABLE: this build hides unavailable third-party tiles entirely, and a tile the
        // user cannot even tap to find out why is worse than one that explains itself in the subtitle.
        tile.state = if (on && connected) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        // A TileService is a Context of its own, so the strings come from getString rather than from
        // stringResource: there is no composition out here, and no Activity to borrow one from. The
        // panel calls onStartListening every time it opens, so a language change is picked up the
        // next time the tile is shown.
        tile.label = getString(R.string.tile_label)
        tile.subtitle = getString(
            tileSubtitle(connected, on, store.suppression.value, status, store.ambient.value.pattern),
        )
        tile.updateTile()
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java)
            .setAction(OPEN_SETUP_ACTION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        startActivityAndCollapse(pending)
    }

    companion object {
        /** Nudges the tile to re-read state after the app changes something. */
        fun refresh(ctx: android.content.Context) {
            runCatching {
                requestListeningState(ctx, ComponentName(ctx, HiLightTile::class.java))
            }
        }
    }
}
