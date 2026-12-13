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

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock

/**
 * The "turn off automatically" timer. It starts when Sensor Switch is turned on and, after the
 * time chosen in Settings, turns it off again. The alarm is not exact, so in deep sleep it can
 * fire a few minutes late. That avoids needing the "alarms and reminders" permission.
 */
object AutoOff {
    private const val REQUEST_CODE = 10
    private const val RETRY_DELAY_MS = 2 * 60_000L
    private const val MAX_RETRIES = 5
    private const val PREFS = "settings"
    private const val KEY_RETRIES = "auto_off_retries"

    /** Starts the timer from now, or just stops it if the chosen time is "never". */
    fun schedule(context: Context) {
        cancel(context)
        val minutes = SensorState.autoOffMinutes(context)
        if (minutes <= 0) return
        setAlarm(context, minutes * 60_000L)
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent(context))
        if (retries(context) != 0) setRetries(context, 0)
    }

    /** Shizuku was not ready when the timer ran. Try again in a couple of minutes. */
    fun retryLater(context: Context) {
        val retries = retries(context) + 1
        if (retries > MAX_RETRIES) {
            setRetries(context, 0)
            return
        }
        setRetries(context, retries)
        setAlarm(context, RETRY_DELAY_MS)
    }

    private fun setAlarm(context: Context, delayMs: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        alarms.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + delayMs,
            pendingIntent(context)
        )
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_CODE,
        Intent(context, AutoOffReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun retries(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_RETRIES, 0)

    private fun setRetries(context: Context, value: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_RETRIES, value).apply()
    }
}
