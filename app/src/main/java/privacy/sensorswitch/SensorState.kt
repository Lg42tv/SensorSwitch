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

import android.content.Context
import android.content.SharedPreferences

/** The last known sensor state and the notification option, kept in SharedPreferences. */
object SensorState {
    private const val PREFS = "settings"

    // Live state (on/off, paused, tile added) is kept in its own file so it can be left out of
    // backups. A restored phone must not start out believing Sensor Switch is on.
    private const val STATE_PREFS = "state"
    private const val KEY_MIGRATED = "migrated"
    const val KEY_OFF = "sensors_off"
    const val KEY_TILE_ADDED = "tile_added"
    private const val KEY_TAP_TURNS_OFF = "notification_tap_turns_off"
    private const val KEY_AUTO_OFF_MINUTES = "auto_off_minutes"
    private const val KEY_START_ON_BOOT = "start_on_boot"
    private const val KEY_AUTOMATION = "automation_enabled"
    private const val KEY_ALLOWED_APPS = "allowed_apps"
    private const val KEY_SUSPENDED = "apps_suspended"
    private const val KEY_SHOW_SYSTEM_APPS = "show_system_apps"

    /**
     * The live state file. Values that older versions kept in "settings" are moved over once.
     */
    @Synchronized
    private fun state(context: Context): SharedPreferences {
        val app = context.applicationContext
        val sp = app.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)
        if (!sp.contains(KEY_MIGRATED)) {
            val old = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val keys = listOf(KEY_OFF, KEY_SUSPENDED, KEY_TILE_ADDED)
            val edit = sp.edit()
            for (key in keys) {
                if (old.contains(key)) edit.putBoolean(key, old.getBoolean(key, false))
            }
            edit.putBoolean(KEY_MIGRATED, true).commit()
            val cleanup = old.edit()
            for (key in keys) cleanup.remove(key)
            cleanup.apply()
        }
        return sp
    }

    /** Lets a screen react when the state changes from somewhere else (notification, widget, tile). */
    fun addListener(context: Context, listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        state(context).registerOnSharedPreferenceChangeListener(listener)
    }

    fun removeListener(context: Context, listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        state(context).unregisterOnSharedPreferenceChangeListener(listener)
    }

    /** True when Sensor Switch is on, which means sensors are turned off. */
    fun isOff(context: Context): Boolean =
        state(context).getBoolean(KEY_OFF, false)

    fun setOff(context: Context, off: Boolean) {
        state(context).edit().putBoolean(KEY_OFF, off).apply()
    }

    /** Tapping the notification turns Sensor Switch off (default). Otherwise it opens the app. */
    fun tapTurnsOff(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_TAP_TURNS_OFF, true)

    fun setTapTurnsOff(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_TAP_TURNS_OFF, value).apply()
    }

    /** Minutes after which Sensor Switch turns itself off again. 0 means never (default). */
    fun autoOffMinutes(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_AUTO_OFF_MINUTES, 0)

    fun setAutoOffMinutes(context: Context, minutes: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_AUTO_OFF_MINUTES, minutes).apply()
    }

    /** After a restart, turn Sensor Switch back on once Shizuku is running (default: off). */
    fun startOnBoot(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_START_ON_BOOT, false)

    fun setStartOnBoot(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_START_ON_BOOT, value).apply()
    }

    /** Other apps may turn Sensor Switch on or off with an intent (default: off). */
    fun automationEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTOMATION, false)

    fun setAutomationEnabled(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTOMATION, value).apply()
    }

    /** Apps that may use the sensors while they are open, even when Sensor Switch is on. */
    fun allowedApps(context: Context): Set<String> =
        HashSet(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet(KEY_ALLOWED_APPS, emptySet()) ?: emptySet()
        )

    fun setAllowedApps(context: Context, apps: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY_ALLOWED_APPS, HashSet(apps)).apply()
    }

    /** True while Sensor Switch is paused (sensors allowed) because an allowed app is open. */
    fun suspended(context: Context): Boolean =
        state(context).getBoolean(KEY_SUSPENDED, false)

    fun setSuspended(context: Context, value: Boolean) {
        state(context).edit().putBoolean(KEY_SUSPENDED, value).apply()
    }

    /** Whether the allowed apps list also shows system apps. */
    fun showSystemApps(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SHOW_SYSTEM_APPS, false)

    fun setShowSystemApps(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SHOW_SYSTEM_APPS, value).apply()
    }

    /**
     * Whether the Quick Settings tile is added. Android has no way to ask, so the tile service
     * records it (added, removed, or shown while the panel is open).
     */
    fun tileAdded(context: Context): Boolean =
        state(context).getBoolean(KEY_TILE_ADDED, false)

    fun setTileAdded(context: Context, value: Boolean) {
        state(context).edit().putBoolean(KEY_TILE_ADDED, value).apply()
    }
}
