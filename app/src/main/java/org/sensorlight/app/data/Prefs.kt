package org.sensorlight.app.data

import android.content.Context
import android.content.SharedPreferences

enum class Sensitivity(val thresholdMs2: Float) {
    LOW(25.0f),
    MEDIUM(18.5f),
    HIGH(13.5f);

    companion object {
        fun fromName(name: String?): Sensitivity =
            entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

enum class PowerMode {
    SMART_WAKE,
    SCREEN_ON_ONLY,
    ALWAYS_ON;

    companion object {
        fun fromName(name: String?): PowerMode =
            entries.firstOrNull { it.name == name } ?: SMART_WAKE
    }
}

object Prefs {
    private const val PREFS_NAME = "sensorlight_prefs"
    private const val KEY_SERVICE_ENABLED = "service_enabled"
    private const val KEY_SENSITIVITY = "sensitivity"
    private const val KEY_POWER_MODE = "power_mode"
    private const val KEY_POCKET_GUARD = "pocket_guard"
    private const val KEY_HAPTIC = "haptic_feedback"
    private const val KEY_START_ON_BOOT = "start_on_boot"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isServiceEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SERVICE_ENABLED, false)

    fun setServiceEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SERVICE_ENABLED, enabled).apply()
    }

    fun getSensitivity(context: Context): Sensitivity =
        Sensitivity.fromName(prefs(context).getString(KEY_SENSITIVITY, Sensitivity.MEDIUM.name))

    fun setSensitivity(context: Context, sensitivity: Sensitivity) {
        prefs(context).edit().putString(KEY_SENSITIVITY, sensitivity.name).apply()
    }

    fun getPowerMode(context: Context): PowerMode =
        PowerMode.fromName(prefs(context).getString(KEY_POWER_MODE, PowerMode.SMART_WAKE.name))

    fun setPowerMode(context: Context, mode: PowerMode) {
        prefs(context).edit().putString(KEY_POWER_MODE, mode.name).apply()
    }

    fun isPocketGuard(context: Context): Boolean =
        prefs(context).getBoolean(KEY_POCKET_GUARD, true)

    fun setPocketGuard(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_POCKET_GUARD, enabled).apply()
    }

    fun isHapticEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HAPTIC, true)

    fun setHapticEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HAPTIC, enabled).apply()
    }

    fun isStartOnBoot(context: Context): Boolean =
        prefs(context).getBoolean(KEY_START_ON_BOOT, true)

    fun setStartOnBoot(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_START_ON_BOOT, enabled).apply()
    }
}
