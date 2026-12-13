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

import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText

/** Settings screen: notification tap, start on boot, auto turn off, mode, color palette and About. */
class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        SystemBars.apply(this)

        val back = findViewById<ImageView>(R.id.backButton)
        back.setImageResource(R.drawable.ic_back)
        back.setOnClickListener { finish() }
        findViewById<ImageView>(R.id.notifIcon).setImageResource(R.drawable.ic_notifications)
        findViewById<ImageView>(R.id.bootIcon).setImageResource(R.drawable.ic_power)
        findViewById<ImageView>(R.id.autoOffIcon).setImageResource(R.drawable.ic_timer)
        findViewById<ImageView>(R.id.modeIcon).setImageResource(R.drawable.ic_dark_mode)
        findViewById<ImageView>(R.id.themeIcon).setImageResource(R.drawable.ic_palette)
        findViewById<ImageView>(R.id.aboutIcon).setImageResource(R.drawable.ic_info)
        findViewById<ImageView>(R.id.aboutChevron).setImageResource(R.drawable.ic_chevron_right)
        findViewById<View>(R.id.aboutRow).setOnClickListener {
            startActivity(android.content.Intent(this, AboutActivity::class.java))
        }

        setupNotificationSwitch()
        setupBootSwitch()
        setupAutoOff()
        setupModeDropdown()
        setupPalettes()
    }

    // ----- Notification: tap turns Sensor Switch off (default) or opens the app -----
    private fun setupNotificationSwitch() {
        val tapSwitch = findViewById<MaterialSwitch>(R.id.notifTapSwitch)
        tapSwitch.isChecked = SensorState.tapTurnsOff(this)
        tapSwitch.setOnCheckedChangeListener { _, checked ->
            SensorState.setTapTurnsOff(this, checked)
            // Rebuild the notification now if it is showing, so it uses the new tap action
            if (SensorState.isOff(this)) SensorNotifier.update(this, true)
        }
    }

    // ----- Start on boot: after a restart, turn Sensor Switch back on once Shizuku is running -----
    private fun setupBootSwitch() {
        val bootSwitch = findViewById<MaterialSwitch>(R.id.bootSwitch)
        bootSwitch.isChecked = SensorState.startOnBoot(this)
        bootSwitch.setOnCheckedChangeListener { _, checked -> SensorState.setStartOnBoot(this, checked) }
    }

    // ----- Turn off automatically: never (default), a preset time or a custom time -----
    private lateinit var autoOffDropdown: MaterialAutoCompleteTextView
    private val presetMinutes = intArrayOf(0, 5, 15, 30, 60, 120)

    private fun autoOffLabels() = listOf(
        getString(R.string.auto_off_never),
        getString(R.string.auto_off_5),
        getString(R.string.auto_off_15),
        getString(R.string.auto_off_30),
        getString(R.string.auto_off_60),
        getString(R.string.auto_off_120),
        getString(R.string.auto_off_custom)
    )

    private fun autoOffText(minutes: Int): String {
        val index = presetMinutes.indexOf(minutes)
        return if (index >= 0) autoOffLabels()[index] else getString(R.string.auto_off_custom_value, minutes)
    }

    private fun setupAutoOff() {
        autoOffDropdown = findViewById(R.id.autoOffDropdown)
        autoOffDropdown.setAdapter(DropdownAdapter(this, autoOffLabels()))
        autoOffDropdown.setText(autoOffText(SensorState.autoOffMinutes(this)), false)
        autoOffDropdown.setOnItemClickListener { _, _, position, _ ->
            if (position < presetMinutes.size) {
                saveAutoOff(presetMinutes[position])
            } else {
                askCustomMinutes()
            }
        }
    }

    /** Saves the time. It is used every time Sensor Switch is turned on, until it is changed. */
    private fun saveAutoOff(minutes: Int) {
        SensorState.setAutoOffMinutes(this, minutes)
        autoOffDropdown.setText(autoOffText(minutes), false)
        // If Sensor Switch is on right now, the new time starts from now (or stops for "never")
        if (SensorState.isOff(this)) {
            AutoOff.schedule(this)
            SensorNotifier.update(this, true) // refresh the time left in the notification
        }
    }

    private fun askCustomMinutes() {
        val view = layoutInflater.inflate(R.layout.dialog_custom_time, null)
        val field = view.findViewById<TextInputEditText>(R.id.customMinutes)
        val current = SensorState.autoOffMinutes(this)
        if (current > 0 && presetMinutes.indexOf(current) < 0) field.setText(current.toString())

        // Put the dropdown back to the saved time unless a valid number is saved below
        val revert = { autoOffDropdown.setText(autoOffText(SensorState.autoOffMinutes(this)), false) }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.auto_off_dialog_title)
            .setView(view)
            .setPositiveButton(R.string.ok) { _, _ ->
                val minutes = field.text?.toString()?.trim()?.toIntOrNull()
                if (minutes == null || minutes !in 1..MAX_CUSTOM_MINUTES) {
                    Toast.makeText(this, R.string.auto_off_invalid, Toast.LENGTH_SHORT).show()
                    revert()
                } else {
                    saveAutoOff(minutes)
                }
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> revert() }
            .setOnCancelListener { revert() }
            .show()
    }

    // ----- Mode dropdown (system, light, dark, high contrast dark) -----
    private fun setupModeDropdown() {
        val dropdown = findViewById<MaterialAutoCompleteTextView>(R.id.themeDropdown)
        // The order matches the ThemeHelper values: system, light, dark, high contrast dark
        val items = listOf(
            getString(R.string.theme_system),
            getString(R.string.theme_light),
            getString(R.string.theme_dark),
            getString(R.string.theme_high_contrast)
        )
        dropdown.setAdapter(DropdownAdapter(this, items))
        dropdown.setText(items[ThemeHelper.get(this)], false)
        dropdown.setOnItemClickListener { _, _, position, _ ->
            if (position != ThemeHelper.get(this)) {
                ThemeHelper.set(this, position)
                SensorWidgetProvider.updateAll(applicationContext, null)
                recreate()
            }
        }
    }

    // ----- Color palettes: a row of round previews -----
    private fun setupPalettes() {
        val container = findViewById<LinearLayout>(R.id.paletteContainer)
        val nameView = findViewById<TextView>(R.id.paletteName)
        val night = ThemeHelper.isNight(this)
        val selected = ThemeHelper.getPalette(this)
        val density = resources.displayMetrics.density
        val size = Math.round(56 * density)
        val margin = Math.round(12 * density)
        for (palette in 0..PaletteData.NAMES.size) {
            if (palette == ThemeHelper.PALETTE_DYNAMIC && !ThemeHelper.isDynamicAvailable()) {
                continue // dynamic color needs Android 12
            }
            val name = getString(ThemeHelper.paletteName(palette))
            val swatch = PaletteSwatchView(
                this, ThemeHelper.swatch(this, palette, night), palette == selected
            )
            val params = LinearLayout.LayoutParams(size, size)
            params.marginEnd = margin
            swatch.layoutParams = params
            swatch.contentDescription = name
            swatch.setOnClickListener {
                if (palette != ThemeHelper.getPalette(this)) {
                    ThemeHelper.setPalette(this, palette)
                    SensorWidgetProvider.updateAll(applicationContext, null)
                    recreate()
                }
            }
            container.addView(swatch)
        }
        nameView.setText(ThemeHelper.paletteName(selected))
    }

    private companion object {
        const val MAX_CUSTOM_MINUTES = 1440 // 24 hours
    }
}
