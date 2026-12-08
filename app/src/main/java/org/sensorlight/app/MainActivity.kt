package org.sensorlight.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import org.sensorlight.app.data.PowerMode
import org.sensorlight.app.data.Prefs
import org.sensorlight.app.data.Sensitivity
import org.sensorlight.app.service.ChopLightService
import org.sensorlight.app.torch.TorchController
import org.sensorlight.app.update.AppUpdater
import org.sensorlight.app.update.ReleaseInfo
import org.sensorlight.app.update.VersionComparator
import org.sensorlight.app.util.HapticHelper
import java.io.File

class MainActivity : Activity() {

    private companion object {
        const val REQ_NOTIFICATIONS = 101
    }

    private lateinit var txtServiceStatus: TextView
    private lateinit var txtTorchStatus: TextView
    private lateinit var btnToggleService: Button
    private lateinit var btnToggleTorch: Button

    private lateinit var btnSensLow: Button
    private lateinit var btnSensMed: Button
    private lateinit var btnSensHigh: Button

    private lateinit var btnPowerSmart: Button
    private lateinit var btnPowerScreen: Button
    private lateinit var btnPowerAlways: Button
    private lateinit var txtPowerDesc: TextView

    private lateinit var switchPocketGuard: Switch
    private lateinit var switchHaptic: Switch
    private lateinit var switchBoot: Switch
    private lateinit var txtBatteryStatus: TextView
    private lateinit var txtHideListenerNotif: TextView

    private lateinit var txtVersionInfo: TextView
    private lateinit var txtRepoInfo: TextView
    private lateinit var txtUpdateStatus: TextView
    private lateinit var progressUpdate: ProgressBar
    private lateinit var btnCheckUpdate: Button
    private lateinit var btnInstallUpdate: Button

    private lateinit var torchController: TorchController
    private lateinit var appUpdater: AppUpdater
    private var pendingRelease: ReleaseInfo? = null
    private var downloadedApk: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        torchController = TorchController(this) { renderStatus() }
        appUpdater = AppUpdater(this)

        bindViews()
        setupListeners()
        renderAll()

        if (Prefs.consumeFirstLaunch(this)) {
            startListenerWithPermissionCheck()
        } else if (Prefs.isServiceEnabled(this) && !ChopLightService.isRunning) {
            ChopLightService.start(this)
        }
    }

    override fun onStart() {
        super.onStart()
        torchController.register()
        ChopLightService.setStateListener { runOnUiThread { renderStatus() } }
        renderAll()
    }

    override fun onStop() {
        ChopLightService.setStateListener(null)
        torchController.unregister()
        super.onStop()
    }

    override fun onDestroy() {
        appUpdater.shutdown()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_NOTIFICATIONS) {
            ChopLightService.start(this)
            renderStatus()
        }
    }

    private fun bindViews() {
        txtServiceStatus = findViewById(R.id.txtServiceStatus)
        txtTorchStatus = findViewById(R.id.txtTorchStatus)
        btnToggleService = findViewById(R.id.btnToggleService)
        btnToggleTorch = findViewById(R.id.btnToggleTorch)

        btnSensLow = findViewById(R.id.btnSensLow)
        btnSensMed = findViewById(R.id.btnSensMed)
        btnSensHigh = findViewById(R.id.btnSensHigh)

        btnPowerSmart = findViewById(R.id.btnPowerSmart)
        btnPowerScreen = findViewById(R.id.btnPowerScreen)
        btnPowerAlways = findViewById(R.id.btnPowerAlways)
        txtPowerDesc = findViewById(R.id.txtPowerDesc)

        switchPocketGuard = findViewById(R.id.switchPocketGuard)
        switchHaptic = findViewById(R.id.switchHaptic)
        switchBoot = findViewById(R.id.switchBoot)
        txtBatteryStatus = findViewById(R.id.txtBatteryStatus)
        txtHideListenerNotif = findViewById(R.id.txtHideListenerNotif)

        txtVersionInfo = findViewById(R.id.txtVersionInfo)
        txtRepoInfo = findViewById(R.id.txtRepoInfo)
        txtUpdateStatus = findViewById(R.id.txtUpdateStatus)
        progressUpdate = findViewById(R.id.progressUpdate)
        btnCheckUpdate = findViewById(R.id.btnCheckUpdate)
        btnInstallUpdate = findViewById(R.id.btnInstallUpdate)
    }

    private fun setupListeners() {
        btnToggleService.setOnClickListener {
            if (ChopLightService.isRunning) {
                ChopLightService.stop(this)
            } else {
                startListenerWithPermissionCheck()
            }
            renderStatus()
        }

        btnToggleTorch.setOnClickListener {
            if (torchController.toggleTorch()) {
                HapticHelper.vibrateToggle(this, torchController.isTorchOn)
            } else {
                Toast.makeText(this, R.string.torch_toggle_failed, Toast.LENGTH_SHORT).show()
            }
            renderStatus()
        }

        btnSensLow.setOnClickListener { selectSensitivity(Sensitivity.LOW) }
        btnSensMed.setOnClickListener { selectSensitivity(Sensitivity.MEDIUM) }
        btnSensHigh.setOnClickListener { selectSensitivity(Sensitivity.HIGH) }

        btnPowerSmart.setOnClickListener { selectPowerMode(PowerMode.SMART_WAKE) }
        btnPowerScreen.setOnClickListener { selectPowerMode(PowerMode.SCREEN_ON_ONLY) }
        btnPowerAlways.setOnClickListener { selectPowerMode(PowerMode.ALWAYS_ON) }

        switchPocketGuard.setOnCheckedChangeListener { _, checked ->
            Prefs.setPocketGuard(this, checked)
            ChopLightService.refreshConfig(this)
        }
        switchHaptic.setOnCheckedChangeListener { _, checked ->
            Prefs.setHapticEnabled(this, checked)
        }
        switchBoot.setOnCheckedChangeListener { _, checked ->
            Prefs.setStartOnBoot(this, checked)
        }

        txtBatteryStatus.setOnClickListener {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }

        txtHideListenerNotif.setOnClickListener {
            ChopLightService.ensureListenerChannel(this)
            val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, ChopLightService.LISTENER_CHANNEL_ID)
            }
            startActivity(intent)
        }

        btnCheckUpdate.setOnClickListener { checkForUpdates() }
        btnInstallUpdate.setOnClickListener { installPendingUpdate() }
    }

    private fun startListenerWithPermissionCheck() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATIONS)
                return
            }
        }
        ChopLightService.start(this)
    }

    private fun selectSensitivity(sensitivity: Sensitivity) {
        Prefs.setSensitivity(this, sensitivity)
        ChopLightService.refreshConfig(this)
        renderSensitivity()
    }

    private fun selectPowerMode(mode: PowerMode) {
        Prefs.setPowerMode(this, mode)
        ChopLightService.refreshConfig(this)
        renderPowerMode()
    }

    private fun renderAll() {
        renderStatus()
        renderSensitivity()
        renderPowerMode()
        renderOptions()
        renderUpdateHeader()
    }

    private fun renderStatus() {
        val running = ChopLightService.isRunning
        txtServiceStatus.setText(
            if (running) R.string.status_service_running else R.string.status_service_stopped
        )
        btnToggleService.setText(
            if (running) R.string.btn_stop_listener else R.string.btn_start_listener
        )

        if (!torchController.hasFlash()) {
            txtTorchStatus.setText(R.string.status_no_flash)
            btnToggleTorch.isEnabled = false
        } else {
            btnToggleTorch.isEnabled = true
            val on = torchController.isTorchOn
            txtTorchStatus.setText(
                if (on) R.string.status_torch_on else R.string.status_torch_off
            )
            btnToggleTorch.setText(
                if (on) R.string.btn_turn_off_flash else R.string.btn_turn_on_flash
            )
        }
    }

    private fun renderSensitivity() {
        val current = Prefs.getSensitivity(this)
        styleChoice(btnSensLow, current == Sensitivity.LOW)
        styleChoice(btnSensMed, current == Sensitivity.MEDIUM)
        styleChoice(btnSensHigh, current == Sensitivity.HIGH)
    }

    private fun renderPowerMode() {
        val mode = Prefs.getPowerMode(this)
        styleChoice(btnPowerSmart, mode == PowerMode.SMART_WAKE)
        styleChoice(btnPowerScreen, mode == PowerMode.SCREEN_ON_ONLY)
        styleChoice(btnPowerAlways, mode == PowerMode.ALWAYS_ON)
        txtPowerDesc.setText(
            when (mode) {
                PowerMode.SMART_WAKE -> R.string.power_desc_smart
                PowerMode.SCREEN_ON_ONLY -> R.string.power_desc_screen_on
                PowerMode.ALWAYS_ON -> R.string.power_desc_always
            }
        )
    }

    private fun renderOptions() {
        switchPocketGuard.isChecked = Prefs.isPocketGuard(this)
        switchHaptic.isChecked = Prefs.isHapticEnabled(this)
        switchBoot.isChecked = Prefs.isStartOnBoot(this)

        val pm = getSystemService(POWER_SERVICE) as PowerManager
        val exempt = pm.isIgnoringBatteryOptimizations(packageName)
        txtBatteryStatus.setText(
            if (exempt) R.string.battery_exempt_ok else R.string.battery_exempt_hint
        )
    }

    private fun renderUpdateHeader() {
        txtVersionInfo.text = getString(R.string.version_format, BuildConfig.VERSION_NAME)
        txtRepoInfo.text = getString(R.string.repo_format, BuildConfig.GITHUB_REPOSITORY)
    }

    private fun styleChoice(button: Button, selected: Boolean) {
        button.setBackgroundResource(
            if (selected) R.drawable.bg_button_primary else R.drawable.bg_button_subtle
        )
        button.setTextColor(
            getColor(if (selected) R.color.accent_dark_text else R.color.text_primary)
        )
    }

    private fun checkForUpdates() {
        btnCheckUpdate.isEnabled = false
        btnInstallUpdate.visibility = View.GONE
        progressUpdate.visibility = View.GONE
        txtUpdateStatus.visibility = View.VISIBLE
        txtUpdateStatus.setText(R.string.update_checking)

        appUpdater.checkLatestRelease { result ->
            btnCheckUpdate.isEnabled = true
            result.onSuccess { release ->
                if (VersionComparator.isNewer(release.versionName, BuildConfig.VERSION_NAME)) {
                    if (release.apkUrl == null) {
                        txtUpdateStatus.text = getString(R.string.update_no_apk, release.versionName)
                    } else {
                        pendingRelease = release
                        downloadedApk = null
                        val summary = buildString {
                            append(getString(R.string.update_available, release.versionName))
                            if (release.releaseNotes.isNotBlank()) {
                                append("\n\n")
                                append(release.releaseNotes.take(400))
                            }
                        }
                        txtUpdateStatus.text = summary
                        btnInstallUpdate.text = getString(R.string.btn_install_update, release.versionName)
                        btnInstallUpdate.visibility = View.VISIBLE
                    }
                } else {
                    pendingRelease = null
                    txtUpdateStatus.setText(R.string.update_up_to_date)
                }
            }.onFailure { err ->
                txtUpdateStatus.text = getString(
                    R.string.update_error,
                    err.message ?: "Unknown error"
                )
            }
        }
    }

    private fun installPendingUpdate() {
        val existingApk = downloadedApk
        if (existingApk != null && existingApk.exists()) {
            triggerInstall(existingApk)
            return
        }

        val release = pendingRelease ?: return
        val apkUrl = release.apkUrl ?: return

        btnCheckUpdate.isEnabled = false
        btnInstallUpdate.isEnabled = false
        progressUpdate.visibility = View.VISIBLE
        progressUpdate.progress = 0
        txtUpdateStatus.text = getString(R.string.update_downloading, 0)

        appUpdater.downloadApk(
            apkUrl = apkUrl,
            expectedSize = release.apkSizeBytes,
            onProgress = { pct ->
                progressUpdate.progress = pct
                txtUpdateStatus.text = getString(R.string.update_downloading, pct)
            },
            onComplete = { result ->
                btnCheckUpdate.isEnabled = true
                btnInstallUpdate.isEnabled = true
                progressUpdate.visibility = View.GONE
                result.onSuccess { apkFile ->
                    downloadedApk = apkFile
                    triggerInstall(apkFile)
                }.onFailure { err ->
                    txtUpdateStatus.text = getString(
                        R.string.update_error,
                        err.message ?: "Download failed"
                    )
                }
            }
        )
    }

    private fun triggerInstall(apkFile: File) {
        if (!appUpdater.canInstallPackages()) {
            txtUpdateStatus.setText(R.string.update_permission_needed)
            appUpdater.openInstallPermissionSettings(this)
            return
        }
        txtUpdateStatus.setText(R.string.update_ready)
        appUpdater.launchApkInstaller(this, apkFile)
    }
}
