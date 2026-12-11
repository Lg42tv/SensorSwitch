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
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var actionButton: Button
    private lateinit var sensorSwitch: MaterialSwitch
    private lateinit var tileButton: Button
    private var updating = false

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val permissionListener =
        Shizuku.OnRequestPermissionResultListener { _, _ -> runOnUiThread { refresh() } }
    private val binderReceived = Shizuku.OnBinderReceivedListener { runOnUiThread { refresh() } }
    private val binderDead = Shizuku.OnBinderDeadListener { runOnUiThread { refresh() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.status)
        actionButton = findViewById(R.id.action_button)
        sensorSwitch = findViewById(R.id.sensor_switch)
        tileButton = findViewById(R.id.tile_button)

        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permissionListener)

        actionButton.setOnClickListener {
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

        sensorSwitch.setOnCheckedChangeListener { _, checked ->
            if (updating) return@setOnCheckedChangeListener
            lifecycleScope.launch {
                try {
                    val off = ShizukuClient.setSensorsOff(this@MainActivity, checked)
                    setSwitch(off)
                    SensorWidgetProvider.updateAll(applicationContext, off)
                    if (off != checked) {
                        val details = ShizukuClient.lastError(this@MainActivity)
                        Toast.makeText(
                            this@MainActivity,
                            getString(R.string.toggle_failed, details),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } catch (t: Throwable) {
                    Toast.makeText(this@MainActivity, R.string.tile_error, Toast.LENGTH_SHORT).show()
                    refresh()
                }
            }
        }

        // Needed on Android 13+ to show the status bar icon while sensors are off.
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (Build.VERSION.SDK_INT >= 33) {
            tileButton.visibility = View.VISIBLE
            tileButton.setOnClickListener { requestAddTile() }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(binderReceived)
        Shizuku.removeBinderDeadListener(binderDead)
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        super.onDestroy()
    }

    private fun refresh() {
        when (ShizukuClient.status()) {
            ShizukuClient.Status.NOT_RUNNING -> {
                statusText.setText(R.string.status_not_running)
                actionButton.setText(R.string.open_shizuku)
                actionButton.visibility = View.VISIBLE
                sensorSwitch.isEnabled = false
            }
            ShizukuClient.Status.NEED_PERMISSION -> {
                statusText.setText(R.string.status_need_permission)
                actionButton.setText(R.string.grant_permission)
                actionButton.visibility = View.VISIBLE
                sensorSwitch.isEnabled = false
            }
            ShizukuClient.Status.READY -> {
                statusText.setText(R.string.status_ready)
                actionButton.visibility = View.GONE
                sensorSwitch.isEnabled = true
                lifecycleScope.launch {
                    try {
                        val off = ShizukuClient.isSensorsOff(this@MainActivity)
                        setSwitch(off)
                        SensorWidgetProvider.updateAll(applicationContext, off)
                    } catch (t: Throwable) {
                        statusText.setText(R.string.tile_error)
                    }
                }
            }
        }
    }

    private fun setSwitch(checked: Boolean) {
        updating = true
        sensorSwitch.isChecked = checked
        updating = false
    }

    private fun requestAddTile() {
        if (Build.VERSION.SDK_INT < 33) return
        val sbm = getSystemService(StatusBarManager::class.java)
        sbm.requestAddTileService(
            ComponentName(this, SensorTileService::class.java),
            getString(R.string.tile_label),
            Icon.createWithResource(this, R.drawable.ic_tile_off),
            mainExecutor
        ) { result ->
            if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                Toast.makeText(this, R.string.tile_already_added, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
