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

import android.app.Activity
import android.content.Context
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** A one-time note about what blocking sensors can affect. */
internal object FirstRunWarning {
    private const val PREFS = "settings"
    private const val KEY_SHOWN = "first_run_warning_shown"

    /**
     * Shows the warning the first time the app is opened, then calls [onDone] once it is dismissed.
     * If it was already shown before, [onDone] is called right away.
     */
    fun showIfNeeded(activity: Activity, onDone: () -> Unit) {
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_SHOWN, false) || activity.isFinishing) {
            onDone()
            return
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.warning_title)
            .setMessage(R.string.warning_message)
            .setCancelable(false)
            .setPositiveButton(R.string.warning_ok) { _, _ ->
                prefs.edit().putBoolean(KEY_SHOWN, true).apply()
                onDone()
            }
            .show()
    }
}
