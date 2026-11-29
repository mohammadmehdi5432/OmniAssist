package com.omnassist.app.overlay

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.omnassist.app.EdgeAssistActivity
import com.omnassist.app.OmniAccessibilityService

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
        val fromInput = OmniAccessibilityService.captureEditableTextOrSelection()
        val text = if (fromInput.isNotBlank()) fromInput else EdgeAssistActivity.clipboardText(this)
        if (text.isNotBlank()) {
            EdgeAssistActivity.start(this, text)
        }
    }
}
