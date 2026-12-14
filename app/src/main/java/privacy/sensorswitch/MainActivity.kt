/*
 * Sensor Switch - Quick Settings tile to turn system sensors off/on via Shizuku.
 * Copyright (C) 2026 Sensor Switch contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package privacy.sensorswitch

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var toggle: View
    private lateinit var toggleIcon: ImageView
    private lateinit var toggleLabel: TextView
    private lateinit var setupButton: MaterialButton
    private lateinit var timerText: TextView
    private val timerHandler = Handler(Looper.getMainLooper())
    private var appliedTheme = 0
    private var currentOff = false // true = Sensor Switch is on (sensors are turned off)

    private val permissionListener =
        Shizuku.OnRequestPermissionResultListener { _, _ -> runOnUiThread { refresh() } }
    private val binderReceived = Shizuku.OnBinderReceivedListener { runOnUiThread { refresh() } }
    private val binderDead = Shizuku.OnBinderDeadListener { runOnUiThread { refresh() } }

    // The state can also change from the notification, the widget or the tile while this screen is open
    private val stateListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == SensorState.KEY_OFF) {
            runOnUiThread { showState(SensorState.isOff(this)) }
        }
    }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.apply(this)
        appliedTheme = ThemeHelper.signature(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.title)
        toggle = findViewById(R.id.sensorToggle)
        toggleIcon = findViewById(R.id.toggleIcon)
        toggleLabel = findViewById(R.id.toggleLabel)
        setupButton = findViewById(R.id.setupButton)
        timerText = findViewById(R.id.timerRemaining)

        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permissionListener)

        setupSettingsButton()
        setupAddButtons()

        setupButton.setOnClickListener { handleSetup() }
        toggle.setOnClickListener { onToggle(!currentOff) }

        // A short note about what blocking sensors can affect, shown once. The notification
        // permission is asked for after it, so the two prompts do not stack.
        FirstRunWarning.showIfNeeded(this) { requestNotificationPermission() }
    }

    // Needed on Android 13+ to show the status bar icon while sensors are off.
    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onStart() {
        super.onStart()
        SensorState.addListener(this, stateListener)
        timerHandler.post(timerTick)
    }

    override fun onStop() {
        timerHandler.removeCallbacks(timerTick)
        SensorState.removeListener(this, stateListener)
        super.onStop()
    }

    // The little countdown inside the circle. Only visible while a timer is running.
    private val timerTick = object : Runnable {
        override fun run() {
            updateTimerText()
            timerHandler.postDelayed(this, 1_000L)
        }
    }

    private fun updateTimerText() {
        val end = AutoOff.endTime(this)
        val remaining = end - System.currentTimeMillis()
        if (end > 0L && remaining > 0L && SensorState.isOff(this)) {
            timerText.text = AutoOff.clockText(remaining)
            timerText.visibility = View.VISIBLE
        } else {
            timerText.visibility = View.GONE
        }
    }

    override fun onResume() {
        super.onResume()
        if (ThemeHelper.signature(this) != appliedTheme) {
            recreate()
            return
        }
        // Notifications turned off in Android's settings: the timer cannot be used any more
        if (AutoOff.resetIfNotificationsOff(this)) {
            Toast.makeText(this, R.string.timer_reset_toast, Toast.LENGTH_LONG).show()
        }
        // After a force stop the timer is dead but its end time is still saved: pick it up again
        AutoOff.resumeIfNeeded(applicationContext)
        refresh()
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(binderReceived)
        Shizuku.removeBinderDeadListener(binderDead)
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        super.onDestroy()
    }

    // ----- The toggle: On = sensors are turned off -----
    private fun onToggle(checked: Boolean) {
        when (ShizukuClient.status()) {
            ShizukuClient.Status.READY -> Unit
            else -> {
                // Not set up yet: help with the setup
                handleSetup()
                return
            }
        }
        // The timer shows the time left in a notification: suggest turning notifications on
        if (checked && SensorState.autoOffMinutes(this) > 0 && !notificationsEnabled()) {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.notif_prompt_title)
                .setMessage(R.string.notif_prompt_message)
                .setPositiveButton(R.string.notif_prompt_settings) { _, _ ->
                    startActivity(Intent(this, SettingsActivity::class.java))
                }
                .setNegativeButton(R.string.notif_prompt_no, null)
                .show()
        }
        setToggle(checked) // show the change right away, the result below corrects it if needed
        lifecycleScope.launch {
            try {
                val off = ShizukuClient.setSensorsOff(this@MainActivity, checked)
                showState(off)
                SensorWidgetProvider.updateAll(applicationContext, off)
                if (off != checked) {
                    val details = ShizukuClient.lastError(this@MainActivity)
                    Toast.makeText(
                        this@MainActivity, getString(R.string.toggle_failed, details), Toast.LENGTH_LONG
                    ).show()
                }
            } catch (t: Throwable) {
                Toast.makeText(this@MainActivity, R.string.tile_error, Toast.LENGTH_SHORT).show()
                refresh()
            }
        }
    }

    private fun notificationsEnabled(): Boolean =
        getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() ?: true

    /** Draws the round toggle: icon (normal or slashed), On / Off and its colors. */
    private fun setToggle(off: Boolean) {
        currentOff = off
        toggle.isActivated = off
        toggleIcon.setImageResource(if (off) R.drawable.ic_tile_on else R.drawable.ic_tile_off)
        toggleLabel.setText(if (off) R.string.tile_on else R.string.tile_off)
        toggle.contentDescription = getString(if (off) R.string.state_on else R.string.state_off)
    }

    private fun showState(off: Boolean) {
        setToggle(off)
        statusText.setText(R.string.status_ready)
        setupButton.visibility = View.GONE
    }

    private fun refresh() {
        when (ShizukuClient.status()) {
            ShizukuClient.Status.NOT_RUNNING -> showSetup(R.string.status_not_running, R.string.open_shizuku)
            ShizukuClient.Status.NEED_PERMISSION ->
                showSetup(R.string.status_need_permission, R.string.grant_permission)
            ShizukuClient.Status.READY -> lifecycleScope.launch {
                try {
                    val off = ShizukuClient.isSensorsOff(this@MainActivity)
                    showState(off)
                    SensorWidgetProvider.updateAll(applicationContext, off)
                } catch (t: Throwable) {
                    statusText.setText(R.string.tile_error)
                }
            }
        }
    }

    private fun showSetup(messageRes: Int, buttonRes: Int) {
        setToggle(false)
        statusText.setText(messageRes)
        setupButton.setText(buttonRes)
        setupButton.visibility = View.VISIBLE
    }

    private fun handleSetup() {
        when (ShizukuClient.status()) {
            ShizukuClient.Status.NEED_PERMISSION ->
                Shizuku.requestPermission(ShizukuClient.PERMISSION_REQUEST_CODE)
            ShizukuClient.Status.NOT_RUNNING -> {
                val intent = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                if (intent != null) startActivity(intent)
                else Toast.makeText(this, R.string.shizuku_not_installed, Toast.LENGTH_LONG).show()
            }
            ShizukuClient.Status.READY -> Unit
        }
    }

    // ----- Settings gear (top right) -----
    private fun setupSettingsButton() {
        val gear = findViewById<ImageView>(R.id.settingsButton)
        gear.setImageResource(R.drawable.ic_settings)
        gear.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
    }

    // ----- Add tile / widget buttons -----
    private fun setupAddButtons() {
        findViewById<View>(R.id.addTileButton).setOnClickListener { PinHelper.requestAddTile(this) }
        findViewById<View>(R.id.addWidgetButton).setOnClickListener { PinHelper.requestPinWidget(this) }
    }
}
