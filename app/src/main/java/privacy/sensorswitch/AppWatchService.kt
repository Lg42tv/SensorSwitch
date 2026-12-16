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

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Runs while Sensor Switch is on and apps are chosen under "Allowed apps".
 *
 * It does not poll. It asks the privileged service to register Android's task stack listener, and
 * that tells this service every time the app in the foreground changes. Android has no such
 * event for the screen, so a receiver covers the screen turning off and the phone being unlocked.
 * It shares the normal "Sensor Switch is on" notification.
 */
class AppWatchService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var registeredWith: ISensorService? = null
    private var screenReceiverRegistered = false

    /** Called from the privileged service on a binder thread. */
    private val foregroundListener = object : IForegroundListener.Stub() {
        override fun onForegroundChanged(packageName: String?) {
            AppWatch.lastForeground = packageName
            scope.launch {
                // While the screen is off the app counts as left, whatever the stack does
                if (isInteractive()) AppWatch.evaluate(applicationContext, packageName)
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            scope.launch {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> AppWatch.evaluate(applicationContext, null)
                    Intent.ACTION_USER_PRESENT ->
                        AppWatch.evaluate(applicationContext, AppWatch.lastForeground)
                }
            }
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
        if (!AppWatch.shouldRun(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!screenReceiverRegistered) {
            val filter = IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_USER_PRESENT) }
            ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            screenReceiverRegistered = true
        }
        if (job == null) job = scope.launch { keepRegistered() }
        return START_STICKY
    }

    /**
     * Registers the listener, and registers it again if Shizuku or its helper restarted. This only
     * looks at whether the helper is still alive. It does not look for the foreground app.
     */
    private suspend fun keepRegistered() {
        while (AppWatch.shouldRun(this)) {
            val current = registeredWith
            val lost = current == null || !current.asBinder().pingBinder()
            if (lost && ShizukuClient.status() == ShizukuClient.Status.READY) {
                try {
                    val (service, problem) = ShizukuClient.setForegroundListener(this, foregroundListener)
                    if (problem.isEmpty()) {
                        registeredWith = service
                    } else {
                        AppWatch.reportUnsupported(this, problem)
                        break
                    }
                } catch (t: Throwable) {
                    registeredWith = null // Shizuku not ready yet, try again
                }
            }
            delay(CHECK_ALIVE_MS)
        }
        stopSelf()
    }

    private fun isInteractive(): Boolean =
        getSystemService(PowerManager::class.java)?.isInteractive ?: true

    override fun onDestroy() {
        running = false
        if (screenReceiverRegistered) {
            unregisterReceiver(screenReceiver)
            screenReceiverRegistered = false
        }
        scope.cancel()
        // Tell the helper to stop sending. It dies with the app anyway, so this is best effort.
        val service = registeredWith
        if (service != null) {
            Thread {
                try {
                    service.setForegroundListener(null)
                } catch (t: Throwable) {
                    // The helper is already gone.
                }
            }.start()
        }
        // Still on: keep the notification. Otherwise the system removes it with the service.
        stopForeground(if (SensorState.isOff(this)) STOP_FOREGROUND_DETACH else STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        private const val CHECK_ALIVE_MS = 5_000L

        @Volatile
        var running = false
    }
}
