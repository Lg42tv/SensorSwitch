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

import android.os.IBinder
import java.lang.reflect.InvocationTargetException
import kotlin.system.exitProcess

/**
 * Runs inside the Shizuku server process with shell (adb) privileges.
 *
 * Primary path: the same global switch that the Developer options "Sensors off" tile flips,
 * i.e. ISensorPrivacyManager.setSensorPrivacy(boolean) on the "sensor_privacy" system service.
 *
 * Fallback (only if that service can't be used): `dumpsys sensorservice restrict|enable`.
 */
class SensorUserService : ISensorService.Stub() {

    @Volatile
    private var error: String = ""

    override fun destroy() {
        exitProcess(0)
    }

    override fun lastError(): String = error

    override fun isRestricted(): Boolean = privacyEnabled() ?: sensorServiceRestricted()

    override fun setRestricted(restricted: Boolean): Boolean {
        error = ""
        if (privacyEnabled() != null) {
            try {
                val svc = privacyService()!!
                svc.javaClass
                    .getMethod("setSensorPrivacy", java.lang.Boolean.TYPE)
                    .invoke(svc, restricted)
            } catch (t: Throwable) {
                note("setSensorPrivacy failed", t)
            }
        } else {
            sh(
                if (restricted) "/system/bin/dumpsys sensorservice restrict"
                else "/system/bin/dumpsys sensorservice enable"
            )
        }
        val result = isRestricted()
        if (result != restricted && error.isEmpty()) {
            error = "State did not change after request (wanted off=$restricted, got off=$result)"
        }
        return result
    }

    // --- sensor_privacy binder (reflection, hidden API) ---

    private fun privacyService(): Any? = try {
        val sm = Class.forName("android.os.ServiceManager")
        val binder = sm.getMethod("getService", String::class.java)
            .invoke(null, "sensor_privacy") as IBinder?
            ?: throw IllegalStateException("sensor_privacy service not found")
        Class.forName("android.hardware.ISensorPrivacyManager\$Stub")
            .getMethod("asInterface", IBinder::class.java)
            .invoke(null, binder)
    } catch (t: Throwable) {
        note("sensor_privacy lookup failed", t)
        null
    }

    /** Current global privacy state, or null if the service can't be queried. */
    private fun privacyEnabled(): Boolean? {
        val svc = privacyService() ?: return null
        return try {
            svc.javaClass.getMethod("isSensorPrivacyEnabled").invoke(svc) as Boolean
        } catch (t: Throwable) {
            note("isSensorPrivacyEnabled failed", t)
            null
        }
    }

    // --- fallback ---

    private fun sensorServiceRestricted(): Boolean {
        val dump = sh("/system/bin/dumpsys sensorservice")
        return Regex("mode\\s*:\\s*restricted", RegexOption.IGNORE_CASE).containsMatchIn(dump)
    }

    private fun sh(command: String): String = try {
        val process = ProcessBuilder("sh", "-c", command)
            .redirectErrorStream(true)
            .start()
        val out = process.inputStream.bufferedReader().use { it.readText() }
        process.waitFor()
        out
    } catch (t: Throwable) {
        note("shell command failed: $command", t)
        ""
    }

    private fun note(what: String, t: Throwable) {
        val cause = if (t is InvocationTargetException) t.targetException ?: t else t
        error = "$what: ${cause.javaClass.simpleName}: ${cause.message}"
    }
}
