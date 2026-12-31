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
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The "turn off automatically" timer.
 *
 * It starts when Sensor Switch is turned on. [TimerService] keeps it running with a notification
 * that shows the time left, and an alarm backs it up in case the service was killed. When the
 * time is up Sensor Switch is turned off. If Shizuku is not ready, it tries again after a minute,
 * three times, and then shows a notification that it failed.
 */
object AutoOff {
    const val FAILURE_NOTIFICATION_ID = 3
    private const val FAILURE_CHANNEL_ID = "auto_off_failed"
    private const val REQUEST_CODE = 10
    private const val RETRY_DELAY_MS = 60_000L
    private const val MAX_RETRIES = 3
    private const val PREFS = "timer_state"
    private const val KEY_END = "end_time"
    private const val KEY_RETRIES = "retries"

    private val expiring = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Lets a screen react the moment the timer starts or stops. Keep a reference to the listener. */
    fun addListener(context: Context, listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs(context.applicationContext).registerOnSharedPreferenceChangeListener(listener)
    }

    fun removeListener(context: Context, listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs(context.applicationContext).unregisterOnSharedPreferenceChangeListener(listener)
    }

    /** When the timer ends (wall clock, in ms), or 0 when no timer is running. */
    fun endTime(context: Context): Long = prefs(context).getLong(KEY_END, 0L)

    private fun retries(context: Context): Int = prefs(context).getInt(KEY_RETRIES, 0)

    /** Starts the timer from now with the time chosen in Settings. "Never" just stops it. */
    fun schedule(context: Context) {
        val app = context.applicationContext
        val minutes = SensorState.autoOffMinutes(app)
        if (minutes > 0 && !notificationsEnabled(app)) {
            // The timer needs notifications (it shows the time left in one)
            SensorState.setAutoOffMinutes(app, 0)
            cancel(app)
            return
        }
        if (minutes <= 0) {
            cancel(app)
            return
        }
        val delay = minutes * 60_000L
        prefs(app).edit()
            .putLong(KEY_END, System.currentTimeMillis() + delay)
            .putInt(KEY_RETRIES, 0)
            .apply()
        armAlarm(app, delay)
        try {
            app.startForegroundService(Intent(app, TimerService::class.java))
        } catch (t: Throwable) {
            // The system did not allow the service right now. The alarm still ends the timer.
        }
    }

    fun notificationsEnabled(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() ?: true

    /**
     * The timer needs notifications. If they were turned off, set the timer to Never and stop it.
     * Returns true if the setting was changed.
     */
    fun resetIfNotificationsOff(context: Context): Boolean {
        val app = context.applicationContext
        if (SensorState.autoOffMinutes(app) <= 0 || notificationsEnabled(app)) return false
        SensorState.setAutoOffMinutes(app, 0)
        cancel(app) // Sensor Switch itself stays as it is
        return true
    }

    /**
     * Picks the timer up again after the app was force stopped or killed. A force stop cancels
     * the alarm and the service but leaves the saved end time. If the time ran out meanwhile,
     * Sensor Switch is turned off now.
     */
    fun resumeIfNeeded(context: Context) {
        val app = context.applicationContext
        val end = endTime(app)
        if (end <= 0L || !SensorState.isOff(app) || TimerService.running) return
        val remaining = end - System.currentTimeMillis()
        if (remaining <= 0L) {
            scope.launch { expire(app) }
            return
        }
        armAlarm(app, remaining)
        try {
            app.startForegroundService(Intent(app, TimerService::class.java))
        } catch (t: Throwable) {
            // Not allowed right now. The alarm still ends the timer.
        }
    }

    /** Stops the timer, its alarm and the service. */
    fun cancel(context: Context) {
        val app = context.applicationContext
        if (endTime(app) == 0L) return // nothing is running
        app.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent(app))
        prefs(app).edit().putLong(KEY_END, 0L).putInt(KEY_RETRIES, 0).apply()
        app.stopService(Intent(app, TimerService::class.java))
    }

    /** "4:32" or "1:04:32", for the countdown on the main screen. */
    fun clockText(remainingMs: Long): String {
        val total = (remainingMs + 999) / 1000
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        return if (hours > 0) {
            String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
        }
    }

    /** "Turns off in 4 min", or null when no timer is running. */
    fun remainingText(context: Context): String? {
        val end = endTime(context)
        if (end <= 0L) return null
        val remaining = end - System.currentTimeMillis()
        if (remaining <= 0L) return context.getString(R.string.notif_off_now)
        if (remaining < 60_000L) {
            return context.getString(R.string.notif_off_in_sec, (remaining + 999) / 1000)
        }
        val minutes = (remaining + 59_999) / 60_000
        return if (minutes >= 60) {
            context.getString(R.string.notif_off_in_hm, minutes / 60, minutes % 60)
        } else {
            context.getString(R.string.notif_off_in_min, minutes)
        }
    }

    /**
     * The time is up. Turns Sensor Switch off. Returns true when this is finished (done, or
     * given up), false when it will try again in a minute.
     */
    suspend fun expire(context: Context): Boolean {
        val app = context.applicationContext
        if (!expiring.compareAndSet(false, true)) return false // already being handled
        try {
            if (!SensorState.isOff(app)) {
                cancel(app)
                return true
            }
            if (SensorActions.apply(app, false)) return true

            val retries = retries(app) + 1
            if (retries > MAX_RETRIES) {
                // Give up. Sensor Switch stays on, so show the plain notification again and tell the user.
                cancel(app)
                SensorNotifier.update(app, true)
                showFailure(app)
                return true
            }
            prefs(app).edit()
                .putLong(KEY_END, System.currentTimeMillis() + RETRY_DELAY_MS)
                .putInt(KEY_RETRIES, retries)
                .apply()
            armAlarm(app, RETRY_DELAY_MS)
            return false
        } finally {
            expiring.set(false)
        }
    }

    /** An alarm that ends the timer even if the service was killed. It can be a little late in deep sleep. */
    fun armAlarm(context: Context, delayMs: Long) {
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

    private fun showFailure(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                FAILURE_CHANNEL_ID,
                context.getString(R.string.auto_off_failed_channel),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        val open = PendingIntent.getActivity(
            context, 6,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        nm.notify(
            FAILURE_NOTIFICATION_ID,
            Notification.Builder(context, FAILURE_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_tile_on)
                .setContentTitle(context.getString(R.string.auto_off_failed_title))
                .setContentText(context.getString(R.string.auto_off_failed_text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        )
    }
}
