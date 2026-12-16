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

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume

object ShizukuClient {

    enum class Status { NOT_RUNNING, NEED_PERMISSION, READY }

    const val PERMISSION_REQUEST_CODE = 100

    @Volatile
    private var service: ISensorService? = null

    fun status(): Status = try {
        when {
            !Shizuku.pingBinder() || Shizuku.isPreV11() -> Status.NOT_RUNNING
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> Status.READY
            else -> Status.NEED_PERMISSION
        }
    } catch (t: Throwable) {
        Status.NOT_RUNNING
    }

    private suspend fun connect(context: Context): ISensorService {
        service?.takeIf { it.asBinder().pingBinder() }?.let { return it }

        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, SensorUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("sensors")
            .version(3)

        return withTimeout(8_000) {
            suspendCancellableCoroutine { cont ->
                val connection = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        if (binder != null && binder.pingBinder()) {
                            val s = ISensorService.Stub.asInterface(binder)
                            service = s
                            if (cont.isActive) cont.resume(s)
                        }
                    }

                    override fun onServiceDisconnected(name: ComponentName?) {
                        service = null
                    }
                }
                Shizuku.bindUserService(args, connection)
            }
        }
    }

    /**
     * True when Sensor Switch is on. That includes the moments when it is paused because an
     * allowed app is open: the sensors are allowed then, but Sensor Switch is still on.
     */
    suspend fun isSensorsOff(context: Context): Boolean {
        val app = context.applicationContext
        return connect(app).isRestricted || SensorState.suspended(app)
    }

    /** Turns sensors off/on and returns the resulting "off" state. A manual change ends any pause. */
    suspend fun setSensorsOff(context: Context, off: Boolean): Boolean {
        val app = context.applicationContext
        SensorState.setSuspended(app, false)
        return connect(app).setRestricted(off)
    }

    /** For the allowed-apps watcher: changes the real state without touching the paused flag. */
    suspend fun setSensorsOffRaw(context: Context, off: Boolean): Boolean =
        connect(context.applicationContext).setRestricted(off)

    /**
     * Asks the privileged service to tell [listener] which app is in the foreground (null stops it).
     * Returns the service that was used and "" if it works, or the reason it does not.
     */
    suspend fun setForegroundListener(
        context: Context,
        listener: IForegroundListener?
    ): Pair<ISensorService, String> {
        val service = connect(context.applicationContext)
        return service to service.setForegroundListener(listener)
    }

    /** Details about the last failure inside the privileged service. */
    suspend fun lastError(context: Context): String =
        connect(context.applicationContext).lastError()
}
