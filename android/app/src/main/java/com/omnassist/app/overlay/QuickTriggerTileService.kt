package com.omnassist.app.overlay

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class QuickTriggerTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        EdgeHandleService.trigger(this)
    }
}
