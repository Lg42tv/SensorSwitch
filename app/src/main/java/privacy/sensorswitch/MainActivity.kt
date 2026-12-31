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
import android.content.res.ColorStateList
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var toggle: MaterialButton
    private lateinit var setupButton: MaterialButton
    private lateinit var timerText: TextView
    private lateinit var heroCard: MaterialCardView
    private lateinit var heroIcon: ImageView
    private lateinit var heroState: TextView
    private lateinit var heroDesc: TextView
    private lateinit var shizukuChip: TextView
    private lateinit var addRow: View
    private lateinit var addTileButton: MaterialButton
    private lateinit var addWidgetButton: MaterialButton
    private var keyboardOpen = false
    private val timerHandler = Handler(Looper.getMainLooper())
    private var appliedTheme = 0
    private var syncing = false

    private val permissionListener =
        Shizuku.OnRequestPermissionResultListener { _, _ -> runOnUiThread { refresh() } }
    private val binderReceived = Shizuku.OnBinderReceivedListener { runOnUiThread { refresh() } }
    private val binderDead = Shizuku.OnBinderDeadListener { runOnUiThread { refresh() } }

    // The state can also change from the notification, the widget or the tile while this screen is open
    private val stateListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == SensorState.KEY_OFF) {
            runOnUiThread { showState(SensorState.isOff(this)) }
        } else if (key == SensorState.KEY_TILE_ADDED) {
            runOnUiThread { updateAddButtons() }
        }
    }

    // The timer chip follows the timer the moment it starts or stops, not on the next tick
    private val timerListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        runOnUiThread { updateTimerText() }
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
        setupButton = findViewById(R.id.setupButton)
        timerText = findViewById(R.id.timerRemaining)
        heroCard = findViewById(R.id.heroCard)
        heroIcon = findViewById(R.id.heroIcon)
        heroState = findViewById(R.id.heroState)
        heroDesc = findViewById(R.id.heroDesc)
        shizukuChip = findViewById(R.id.shizukuChip)

        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permissionListener)

        // Start from the saved state, so the card does not flash "Off" before the real state arrives
        showState(SensorState.isOff(this))
        AllowedAppsSection(this)
        setupSettingsButton()
        setupAddButtons()

        setupButton.setOnClickListener { handleSetup() }
        toggle.addOnCheckedChangeListener { _, checked ->
            if (!syncing) onToggle(checked)
        }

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
        AutoOff.addListener(this, timerListener)
        timerHandler.post(timerTick)
    }

    override fun onStop() {
        timerHandler.removeCallbacks(timerTick)
        SensorState.removeListener(this, stateListener)
        AutoOff.removeListener(this, timerListener)
        super.onStop()
    }

    // The little countdown under the toggle. Only visible while a timer is running.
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
            timerText.text = getString(R.string.timer_remaining, AutoOff.clockText(remaining))
            timerText.visibility = View.VISIBLE
        } else {
            timerText.visibility = View.GONE
        }
    }

    override fun onResume() {
        super.onResume()
        updateAddButtons()
        if (ThemeHelper.signature(this) != appliedTheme) {
            ThemeHelper.fade(this, close = false)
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
                // Not set up yet: put the toggle back and help with the setup
                setToggle(!checked)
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

    /** Shows the real state without triggering the toggle's listener. */
    private fun setToggle(checked: Boolean) {
        syncing = true
        toggle.isChecked = checked
        syncing = false
        toggle.setText(if (checked) R.string.action_turn_off else R.string.action_turn_on)
        showHero(checked)
    }

    /**
     * The status card. On (sensors blocked): primary color, slashed icon. Off: grey card, plain icon.
     * The icons are the same ones the Quick Settings tile uses.
     */
    private fun showHero(on: Boolean) {
        val bgAttr = if (on) com.google.android.material.R.attr.colorPrimary
        else com.google.android.material.R.attr.colorSurfaceContainerHighest
        val fgAttr = if (on) com.google.android.material.R.attr.colorOnPrimary
        else com.google.android.material.R.attr.colorOnSurface
        val bg = MaterialColors.getColor(this, bgAttr, 0xFF3D5F90.toInt())
        val fg = MaterialColors.getColor(this, fgAttr, 0xFFFFFFFF.toInt())
        // The button swaps the card's colors so it stands out from it
        val btnBg = if (on) fg else MaterialColors.getColor(
            this, com.google.android.material.R.attr.colorPrimary, 0xFF3D5F90.toInt()
        )
        val btnFg = if (on) bg else MaterialColors.getColor(
            this, com.google.android.material.R.attr.colorOnPrimary, 0xFFFFFFFF.toInt()
        )

        heroCard.setCardBackgroundColor(bg)
        heroIcon.setImageResource(if (on) R.drawable.ic_tile_on else R.drawable.ic_tile_off)
        heroIcon.imageTintList = ColorStateList.valueOf(fg)
        heroState.setText(if (on) R.string.tile_on else R.string.tile_off)
        heroState.setTextColor(fg)
        heroDesc.setText(if (on) R.string.hero_on_desc else R.string.hero_off_desc)
        heroDesc.setTextColor(fg)
        timerText.setTextColor(fg)
        timerText.compoundDrawableTintList = ColorStateList.valueOf(fg)
        shizukuChip.setTextColor(fg)
        toggle.backgroundTintList = ColorStateList.valueOf(btnBg)
        toggle.setTextColor(btnFg)
    }

    private fun showState(off: Boolean) {
        setToggle(off)
        statusText.text = ""
        statusText.visibility = View.GONE // the status line is only used for setup problems
        setupButton.visibility = View.GONE
        shizukuChip.visibility = View.VISIBLE
        // Off: the timer chip goes at once. On: show it if a timer is already saved.
        if (off) updateTimerText() else timerText.visibility = View.GONE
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
                    statusText.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun showSetup(messageRes: Int, buttonRes: Int) {
        setToggle(false)
        shizukuChip.visibility = View.GONE
        statusText.setText(messageRes)
        statusText.visibility = View.VISIBLE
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

    // ----- Three dots (top right): Settings and About -----
    private fun setupSettingsButton() {
        val menuButton = findViewById<ImageView>(R.id.settingsButton)
        menuButton.setImageResource(R.drawable.ic_more_vert)
        menuButton.setOnClickListener { anchor ->
            val popup = PopupMenu(this, anchor)
            popup.menuInflater.inflate(R.menu.main_menu, popup.menu)
            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.menu_settings -> startActivity(Intent(this, SettingsActivity::class.java))
                    R.id.menu_about -> startActivity(Intent(this, AboutActivity::class.java))
                }
                true
            }
            popup.show()
        }
    }

    // ----- Add tile / widget buttons -----
    private fun setupAddButtons() {
        addRow = findViewById(R.id.addRow)
        addTileButton = findViewById(R.id.addTileButton)
        addWidgetButton = findViewById(R.id.addWidgetButton)
        addTileButton.setOnClickListener { PinHelper.requestAddTile(this) }
        addWidgetButton.setOnClickListener { PinHelper.requestPinWidget(this) }

        // Hide the add buttons while the keyboard is open, so the app list keeps its room
        val root = findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            keyboardOpen = insets.isVisible(WindowInsetsCompat.Type.ime())
            updateAddButtons()
            ViewCompat.onApplyWindowInsets(view, insets)
        }
        updateAddButtons()
    }

    /**
     * Once the Quick Settings tile is added its button goes away and the widget button is
     * centered at the bottom.
     */
    private fun updateAddButtons() {
        val density = resources.displayMetrics.density
        val tileAdded = SensorState.tileAdded(this)
        addRow.visibility = if (keyboardOpen) View.GONE else View.VISIBLE
        addTileButton.visibility = if (tileAdded) View.GONE else View.VISIBLE
        val params = addWidgetButton.layoutParams as LinearLayout.LayoutParams
        if (tileAdded) {
            params.width = ViewGroup.LayoutParams.WRAP_CONTENT
            params.weight = 0f
            params.marginStart = 0
            params.marginEnd = 0
            addWidgetButton.minWidth = (240 * density).toInt()
        } else {
            params.width = 0
            params.weight = 1f
            params.marginStart = (4 * density).toInt()
            params.marginEnd = 0
            addWidgetButton.minWidth = 0
        }
        addWidgetButton.layoutParams = params
    }
}
