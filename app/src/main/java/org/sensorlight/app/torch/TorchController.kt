package org.sensorlight.app.torch

import android.content.ComponentName
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.TileService
import org.sensorlight.app.service.TorchTileService
import org.sensorlight.app.util.TorchNotification

class TorchController(
    context: Context,
    private val onTorchStateChanged: ((Boolean) -> Unit)? = null
) {
    private val appContext = context.applicationContext
    private val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val cameraId: String? = findFlashCameraId()

    @Volatile
    var isTorchOn: Boolean = false
        private set

    private var registered = false

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(camId: String, enabled: Boolean) {
            if (camId == cameraId) {
                isTorchOn = enabled
                TorchNotification.sync(appContext, enabled)
                TileService.requestListeningState(
                    appContext,
                    ComponentName(appContext, TorchTileService::class.java)
                )
                onTorchStateChanged?.invoke(enabled)
            }
        }

        override fun onTorchModeUnavailable(camId: String) {
            if (camId == cameraId) {
                isTorchOn = false
                TorchNotification.sync(appContext, false)
                onTorchStateChanged?.invoke(false)
            }
        }
    }

    fun hasFlash(): Boolean = cameraId != null

    fun register() {
        if (!registered && cameraId != null) {
            cameraManager.registerTorchCallback(torchCallback, mainHandler)
            registered = true
        }
    }

    fun unregister() {
        if (registered) {
            cameraManager.unregisterTorchCallback(torchCallback)
            registered = false
        }
    }

    fun toggleTorch(): Boolean = setTorch(!isTorchOn)

    fun setTorch(enabled: Boolean): Boolean {
        val id = cameraId ?: return false
        return try {
            cameraManager.setTorchMode(id, enabled)
            isTorchOn = enabled
            TorchNotification.sync(appContext, enabled)
            TileService.requestListeningState(
                appContext,
                ComponentName(appContext, TorchTileService::class.java)
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun findFlashCameraId(): String? {
        return try {
            var fallbackId: String? = null
            for (id in cameraManager.cameraIdList) {
                val chars = cameraManager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                if (!hasFlash) continue
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                if (facing == CameraCharacteristics.LENS_FACING_BACK) {
                    return id
                }
                if (fallbackId == null) {
                    fallbackId = id
                }
            }
            fallbackId
        } catch (_: Exception) {
            null
        }
    }
}
