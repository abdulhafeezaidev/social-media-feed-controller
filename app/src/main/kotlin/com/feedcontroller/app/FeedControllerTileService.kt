package com.feedcontroller.app

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.feedcontroller.data.PreferencesRepository

/**
 * Android Quick Settings Tile allowing 1-tap Pause / Resume of Feed Controller
 * from the notification shade without leaving Instagram, Facebook, or YouTube.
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
        val currentlyEnabled = PreferencesRepository.preferences.value.isFilteringEnabled
        PreferencesRepository.setFilteringEnabled(!currentlyEnabled)
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val prefs = PreferencesRepository.preferences.value
        tile.state = if (prefs.isFilteringEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Feed Controller"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (prefs.isFilteringEnabled) {
                prefs.actionMode.displayName
            } else {
                "Paused"
            }
        }
        tile.updateTile()
    }
}
