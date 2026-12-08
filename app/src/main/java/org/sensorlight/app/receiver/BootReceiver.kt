package org.sensorlight.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.sensorlight.app.data.Prefs
import org.sensorlight.app.service.ChopLightService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            if (Prefs.isServiceEnabled(context) && Prefs.isStartOnBoot(context)) {
                ChopLightService.start(context)
            }
        }
    }
}
