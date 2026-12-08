package org.sensorlight.app.service

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import org.sensorlight.app.R
import org.sensorlight.app.torch.TorchController
import org.sensorlight.app.util.HapticHelper

class TorchTileService : TileService() {

    private var torchController: TorchController? = null

    override fun onStartListening() {
        super.onStartListening()
        if (torchController == null) {
            torchController = TorchController(this) { updateTile() }
        }
        torchController?.register()
        updateTile()
    }

    override fun onStopListening() {
        torchController?.unregister()
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val controller = torchController ?: TorchController(this).also { torchController = it }
        if (controller.toggleTorch()) {
            HapticHelper.vibrateToggle(this, controller.isTorchOn)
        }
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val controller = torchController
        if (controller == null || !controller.hasFlash()) {
            tile.state = Tile.STATE_UNAVAILABLE
        } else {
            tile.state = if (controller.isTorchOn) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        }
        tile.label = getString(R.string.tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_torch)
        tile.updateTile()
    }
}
