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
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

/** Turning Sensor Switch on or off from the background (timer, restart). */
internal object SensorActions {

    /** Sets the state and returns true if it now is what was asked for. */
    suspend fun apply(context: Context, off: Boolean): Boolean {
        awaitBinder()
        if (ShizukuClient.status() != ShizukuClient.Status.READY) return false
        return try {
            val result = ShizukuClient.setSensorsOff(context, off)
            SensorWidgetProvider.updateAll(context, result)
            result == off
        } catch (t: Throwable) {
            false
        }
    }

    /** After a cold start, Shizuku's binder can take a moment to arrive. */
    suspend fun awaitBinder() {
        withTimeoutOrNull(2_000) {
            while (!Shizuku.pingBinder()) delay(100)
        }
    }
}
