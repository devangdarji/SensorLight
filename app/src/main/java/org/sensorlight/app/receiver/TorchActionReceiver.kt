package org.sensorlight.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.sensorlight.app.torch.TorchController
import org.sensorlight.app.util.HapticHelper
import org.sensorlight.app.util.TorchNotification

class TorchActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TURN_OFF = "org.sensorlight.app.action.TURN_OFF_TORCH"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TURN_OFF) {
            val controller = TorchController(context)
            if (controller.setTorch(false)) {
                HapticHelper.vibrateToggle(context, false)
            }
            TorchNotification.sync(context, false)
        }
    }
}
