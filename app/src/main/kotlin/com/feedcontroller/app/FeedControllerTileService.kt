package com.feedcontroller.app

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.feedcontroller.data.PreferencesRepository

/**
 * Android Quick Settings Tile allowing 1-tap toggle of the Focus Redirect Shield
 * from the notification shade.
 */
class FeedControllerTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        PreferencesRepository.init(applicationContext)
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        PreferencesRepository.init(applicationContext)
        val currentlyEnabled = PreferencesRepository.preferences.value.isShieldEnabled
        PreferencesRepository.setShieldEnabled(!currentlyEnabled)
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val prefs = PreferencesRepository.preferences.value
        tile.state = if (prefs.isShieldEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Focus Shield"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (prefs.isShieldEnabled) prefs.activeTopicTitle else "Paused"
        }
        tile.updateTile()
    }
}
