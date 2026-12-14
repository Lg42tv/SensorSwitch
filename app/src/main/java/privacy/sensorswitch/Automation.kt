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

/** The actions that launcher shortcuts and other apps can ask for. */
internal object Automation {
    const val ACTION_TURN_ON = "privacy.sensorswitch.action.TURN_ON"
    const val ACTION_TURN_OFF = "privacy.sensorswitch.action.TURN_OFF"
    const val ACTION_TOGGLE = "privacy.sensorswitch.action.TOGGLE"

    /**
     * Runs [action]. Returns the new state (true = Sensor Switch is on), or null if the action is
     * unknown or could not be done, for example because Shizuku is not ready.
     */
    suspend fun run(context: Context, action: String?): Boolean? {
        val app = context.applicationContext
        val wanted = when (action) {
            ACTION_TURN_ON -> true
            ACTION_TURN_OFF -> false
            ACTION_TOGGLE -> {
                SensorActions.awaitBinder()
                if (ShizukuClient.status() != ShizukuClient.Status.READY) return null
                try {
                    !ShizukuClient.isSensorsOff(app)
                } catch (t: Throwable) {
                    return null
                }
            }
            else -> return null
        }
        return if (SensorActions.apply(app, wanted)) wanted else null
    }
}
