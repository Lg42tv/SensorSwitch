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

import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Runs while the auto turn off timer is counting down. Its notification is the normal
 * "Sensor Switch is on" notification, with the time left. For timers up to two hours it
 * keeps the CPU awake so the timer ends on time while the screen is off.
 */
class TimerService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wakeLock: PowerManager.WakeLock? = null

    private val tick = object : Runnable {
        override fun run() {
            val context = this@TimerService
            val end = AutoOff.endTime(context)
            if (end <= 0L || !SensorState.isOff(context)) {
                stopSelf()
                return
            }
            val remaining = end - System.currentTimeMillis()
            if (remaining <= 0L) {
                expire()
                return
            }
            // Refresh the time left. Every second in the last minute, otherwise every 10 seconds.
            getSystemService(NotificationManager::class.java)
                ?.notify(SensorNotifier.NOTIFICATION_ID, SensorNotifier.build(context))
            handler.postDelayed(this, minOf(if (remaining > 60_000L) 10_000L else 1_000L, remaining))
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = true
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must happen right away after startForegroundService()
        val notification = SensorNotifier.build(this)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                SensorNotifier.NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(SensorNotifier.NOTIFICATION_ID, notification)
        }

        val end = AutoOff.endTime(this)
        if (end <= 0L || !SensorState.isOff(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        holdWakeLock(end - System.currentTimeMillis())
        handler.removeCallbacks(tick)
        handler.post(tick)
        return START_STICKY
    }

    private fun expire() {
        scope.launch {
            val finished = AutoOff.expire(applicationContext)
            if (finished) {
                stopSelf()
            } else {
                // Shizuku was not ready. A retry is scheduled, keep counting down to it.
                holdWakeLock(AutoOff.endTime(this@TimerService) - System.currentTimeMillis())
                handler.postDelayed(tick, 1_000L)
            }
        }
    }

    private fun holdWakeLock(remainingMs: Long) {
        releaseWakeLock()
        if (remainingMs <= 0L || remainingMs > WAKE_LOCK_MAX_MS) return
        val power = getSystemService(PowerManager::class.java) ?: return
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SensorSwitch:timer").apply {
            setReferenceCounted(false)
            acquire(remainingMs + 30_000L)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacks(tick)
        releaseWakeLock()
        scope.cancel()
        // Sensor Switch still on (timer changed to Never, or gave up): keep the notification.
        // Otherwise the system takes it away together with the service.
        stopForeground(if (SensorState.isOff(this)) STOP_FOREGROUND_DETACH else STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        private const val WAKE_LOCK_MAX_MS = 2 * 60 * 60_000L // timers up to 2 hours

        /** True while the service is alive in this process. A force stop makes it false. */
        @Volatile
        var running = false
    }
}
