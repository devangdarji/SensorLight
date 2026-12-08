package org.sensorlight.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.sensorlight.app.MainActivity
import org.sensorlight.app.R
import org.sensorlight.app.data.PowerMode
import org.sensorlight.app.data.Prefs
import org.sensorlight.app.sensor.ChopDetector
import org.sensorlight.app.torch.TorchController

class ChopLightService : Service(), SensorEventListener {

    companion object {
        const val ACTION_START = "org.sensorlight.app.action.START"
        const val ACTION_STOP = "org.sensorlight.app.action.STOP"
        const val ACTION_TOGGLE_TORCH = "org.sensorlight.app.action.TOGGLE_TORCH"
        const val ACTION_REFRESH_CONFIG = "org.sensorlight.app.action.REFRESH_CONFIG"

        private const val CHANNEL_ID = "sensorlight_listener"
        private const val NOTIFICATION_ID = 1001
        private const val ACCEL_SAMPLING_US = 33_333 // ~30 Hz
        private const val ACCEL_BATCH_LATENCY_US = 80_000 // 80ms batching reduces CPU wakeups
        private const val SMART_WAKE_WINDOW_MS = 6_000L
        private const val TORCH_ACTIVE_WAKELOCK_MS = 10 * 60 * 1000L

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        private var stateListener: (() -> Unit)? = null

        fun setStateListener(listener: (() -> Unit)?) {
            stateListener = listener
        }

        fun start(context: Context) {
            val intent = Intent(context, ChopLightService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ChopLightService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }

        fun refreshConfig(context: Context) {
            if (!isRunning) return
            val intent = Intent(context, ChopLightService::class.java).setAction(ACTION_REFRESH_CONFIG)
            context.startService(intent)
        }
    }

    private lateinit var sensorManager: SensorManager
    private lateinit var powerManager: PowerManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var torchController: TorchController

    private var accelerometer: Sensor? = null
    private var significantMotion: Sensor? = null
    private var proximitySensor: Sensor? = null

    private var wakeLock: PowerManager.WakeLock? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val chopDetector = ChopDetector()

    private var accelRegistered = false
    private var proximityRegistered = false
    private var sigMotionArmed = false
    private var smartWakeActiveUntilMs = 0L
    private var isProximityNear = false
    private var isScreenOn = true

    private val smartWakeTimeoutRunnable = Runnable {
        smartWakeActiveUntilMs = 0L
        releaseWakeLock()
        updateSensorSubscriptions()
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> {
                    isScreenOn = true
                    smartWakeActiveUntilMs = 0L
                    mainHandler.removeCallbacks(smartWakeTimeoutRunnable)
                    releaseWakeLock()
                    updateSensorSubscriptions()
                }
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    smartWakeActiveUntilMs = 0L
                    mainHandler.removeCallbacks(smartWakeTimeoutRunnable)
                    updateSensorSubscriptions()
                }
            }
        }
    }

    private val triggerListener = object : TriggerEventListener() {
        override fun onTrigger(event: TriggerEvent?) {
            sigMotionArmed = false
            if (!isRunning) return
            if (!isScreenOn && Prefs.getPowerMode(this@ChopLightService) == PowerMode.SMART_WAKE) {
                acquireTimedWakeLock(SMART_WAKE_WINDOW_MS + 500L)
                smartWakeActiveUntilMs = System.currentTimeMillis() + SMART_WAKE_WINDOW_MS
                mainHandler.removeCallbacks(smartWakeTimeoutRunnable)
                mainHandler.postDelayed(smartWakeTimeoutRunnable, SMART_WAKE_WINDOW_MS)
                updateSensorSubscriptions()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        powerManager = getSystemService(POWER_SERVICE) as PowerManager
        isScreenOn = powerManager.isInteractive
        notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        significantMotion = sensorManager.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION)
        proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)

        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SensorLight:MotionWake").apply {
            setReferenceCounted(false)
        }

        torchController = TorchController(this) { _ ->
            if (isRunning) {
                updateNotification()
                updateSensorSubscriptions()
            }
            stateListener?.invoke()
        }
        torchController.register()

        createNotificationChannel()
        registerScreenReceiver()
        applyPreferences()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                Prefs.setServiceEnabled(this, false)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_TORCH -> {
                ensureForeground()
                val next = !torchController.isTorchOn
                if (torchController.setTorch(next)) {
                    vibrateToggle(next)
                }
                updateNotification()
                updateSensorSubscriptions()
                return START_STICKY
            }
            ACTION_REFRESH_CONFIG -> {
                ensureForeground()
                applyPreferences()
                updateSensorSubscriptions()
                return START_STICKY
            }
            else -> {
                Prefs.setServiceEnabled(this, true)
                ensureForeground()
                applyPreferences()
                updateSensorSubscriptions()
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        isRunning = false
        mainHandler.removeCallbacks(smartWakeTimeoutRunnable)
        unregisterAccelerometer()
        unregisterProximity()
        cancelSignificantMotion()
        releaseWakeLock()
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Exception) {
        }
        torchController.unregister()
        stateListener?.invoke()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                val maxRange = event.sensor.maximumRange
                isProximityNear = event.values[0] < maxRange && event.values[0] < 5f
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val nowMs = System.currentTimeMillis()
                val triggered = chopDetector.onSample(
                    event.values[0],
                    event.values[1],
                    event.values[2],
                    nowMs
                )
                if (triggered) {
                    handleChopGesture()
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun handleChopGesture() {
        val currentlyOn = torchController.isTorchOn
        // Pocket guard only blocks turning ON while covered; turning OFF is always allowed.
        if (!currentlyOn && Prefs.isPocketGuard(this) && isProximityNear) {
            return
        }

        val nextState = !currentlyOn
        if (torchController.setTorch(nextState)) {
            vibrateToggle(nextState)
            updateNotification()
            stateListener?.invoke()

            if (nextState) {
                smartWakeActiveUntilMs = 0L
                mainHandler.removeCallbacks(smartWakeTimeoutRunnable)
                if (!isScreenOn) {
                    acquireTimedWakeLock(TORCH_ACTIVE_WAKELOCK_MS)
                }
            } else if (!isScreenOn && Prefs.getPowerMode(this) == PowerMode.SMART_WAKE) {
                smartWakeActiveUntilMs = 0L
                mainHandler.removeCallbacks(smartWakeTimeoutRunnable)
                releaseWakeLock()
            }
            updateSensorSubscriptions()
        }
    }

    private fun ensureForeground() {
        if (!isRunning) {
            startForeground(NOTIFICATION_ID, buildNotification())
            isRunning = true
            stateListener?.invoke()
        }
    }

    private fun applyPreferences() {
        chopDetector.thresholdMs2 = Prefs.getSensitivity(this).thresholdMs2
    }

    private fun updateSensorSubscriptions() {
        val screenOn = isScreenOn
        val torchOn = torchController.isTorchOn
        val powerMode = Prefs.getPowerMode(this)
        val inSmartWakeWindow = System.currentTimeMillis() < smartWakeActiveUntilMs

        val shouldListenAccel = when {
            screenOn -> true
            torchOn -> true
            powerMode == PowerMode.ALWAYS_ON -> true
            powerMode == PowerMode.SMART_WAKE && inSmartWakeWindow -> true
            else -> false
        }

        if (shouldListenAccel) {
            cancelSignificantMotion()
            registerAccelerometer()
            if (Prefs.isPocketGuard(this) && !torchOn) {
                registerProximity()
            } else {
                unregisterProximity()
                isProximityNear = false
            }
            if (!screenOn && powerMode == PowerMode.ALWAYS_ON) {
                acquireTimedWakeLock(TORCH_ACTIVE_WAKELOCK_MS)
            }
        } else {
            unregisterAccelerometer()
            unregisterProximity()
            isProximityNear = false
            releaseWakeLock()
            if (!screenOn && powerMode == PowerMode.SMART_WAKE && significantMotion != null) {
                armSignificantMotion()
            } else {
                cancelSignificantMotion()
            }
        }
    }

    private fun registerAccelerometer() {
        val sensor = accelerometer ?: return
        if (!accelRegistered) {
            chopDetector.reset()
            accelRegistered = sensorManager.registerListener(
                this,
                sensor,
                ACCEL_SAMPLING_US,
                ACCEL_BATCH_LATENCY_US
            )
        }
    }

    private fun unregisterAccelerometer() {
        if (accelRegistered) {
            sensorManager.unregisterListener(this, accelerometer)
            accelRegistered = false
        }
    }

    private fun registerProximity() {
        val sensor = proximitySensor ?: return
        if (!proximityRegistered) {
            proximityRegistered = sensorManager.registerListener(
                this,
                sensor,
                SensorManager.SENSOR_DELAY_NORMAL
            )
        }
    }

    private fun unregisterProximity() {
        if (proximityRegistered) {
            sensorManager.unregisterListener(this, proximitySensor)
            proximityRegistered = false
        }
    }

    private fun armSignificantMotion() {
        val sensor = significantMotion ?: return
        if (!sigMotionArmed) {
            sigMotionArmed = sensorManager.requestTriggerSensor(triggerListener, sensor)
        }
    }

    private fun cancelSignificantMotion() {
        val sensor = significantMotion ?: return
        if (sigMotionArmed) {
            sensorManager.cancelTriggerSensor(triggerListener, sensor)
            sigMotionArmed = false
        }
    }

    private fun acquireTimedWakeLock(timeoutMs: Long) {
        wakeLock?.acquire(timeoutMs)
    }

    private fun releaseWakeLock() {
        wakeLock?.let { wl ->
            if (wl.isHeld) {
                try {
                    wl.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun registerScreenReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenReceiver, filter)
        }
    }

    private fun vibrateToggle(turnedOn: Boolean) {
        if (!Prefs.isHapticEnabled(this)) return
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as Vibrator
        }
        if (!vibrator.hasVibrator()) return
        val duration = if (turnedOn) 45L else 28L
        vibrator.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun updateNotification() {
        notificationManager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ChopLightService::class.java).setAction(ACTION_TOGGLE_TORCH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, ChopLightService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val textRes = if (torchController.isTorchOn) {
            R.string.notif_text_torch_on
        } else {
            R.string.notif_text_waiting
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_torch)
            .setContentTitle(getString(R.string.notif_title_active))
            .setContentText(getString(textRes))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.notif_action_toggle), toggleIntent)
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)
            .build()
    }
}
