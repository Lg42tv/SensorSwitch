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

import android.app.ActivityManager
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import java.lang.reflect.InvocationHandler
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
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

    // ----- Which app is in the foreground: Android's task stack listener, no polling -----

    private var callback: IForegroundListener? = null
    private var stackListenerRegistered = false
    private var lastPackage: String? = null
    private var taskManager: Any? = null

    override fun setForegroundListener(listener: IForegroundListener?): String {
        synchronized(this) {
            callback = listener
            lastPackage = null
        }
        if (listener == null) return ""
        try {
            listener.asBinder().linkToDeath(
                IBinder.DeathRecipient {
                    synchronized(this) {
                        if (callback?.asBinder() === listener.asBinder()) callback = null
                    }
                },
                0
            )
        } catch (t: Throwable) {
            // The app is already gone. Nothing to tell.
        }
        if (!stackListenerRegistered) {
            val problem = registerStackListener()
            if (problem != null) return problem
            stackListenerRegistered = true
        }
        publishForeground() // tell the current app right away
        return ""
    }

    /** Returns null when the listener is registered, otherwise the reason it could not be. */
    private fun registerStackListener(): String? = try {
        val manager = taskManager()
        val listenerClass = Class.forName("android.app.ITaskStackListener")

        // ITaskStackListener is a one-way Binder interface. Any call on it means the task stack
        // changed, so look again at which app is on top. The details of the call do not matter.
        val binder = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                if (code in IBinder.FIRST_CALL_TRANSACTION..IBinder.LAST_CALL_TRANSACTION) {
                    publishForeground()
                    return true
                }
                return super.onTransact(code, data, reply, flags)
            }
        }
        val listener = Proxy.newProxyInstance(
            SensorUserService::class.java.classLoader,
            arrayOf(listenerClass),
            InvocationHandler { self, method, args ->
                when (method.name) {
                    "asBinder" -> binder
                    "hashCode" -> System.identityHashCode(self)
                    "equals" -> self === args?.firstOrNull()
                    "toString" -> "TaskStackListener"
                    else -> null
                }
            }
        )
        manager.javaClass.getMethod("registerTaskStackListener", listenerClass).invoke(manager, listener)
        null
    } catch (t: Throwable) {
        describe("Could not register the task stack listener", t)
    }

    /** Looks up which app is on top and, if it changed, tells the app. */
    private fun publishForeground() {
        if (synchronized(this) { callback } == null) return
        val top = topPackage() ?: return
        val target = synchronized(this) {
            if (top == lastPackage) null else {
                lastPackage = top
                callback
            }
        } ?: return
        try {
            target.onForegroundChanged(top)
        } catch (t: Throwable) {
            note("foreground callback failed", t)
        }
    }

    /** The package of the most recently used task, which is the one on screen. */
    private fun topPackage(): String? = try {
        val manager = taskManager()
        // The number of parameters differs between Android versions: getTasks(max),
        // getTasks(max, flags), getTasks(max, visibleOnly, keepExtras) and one more with a display id.
        val method = manager.javaClass.methods
            .filter { it.name == "getTasks" }
            .maxByOrNull { it.parameterTypes.size }
            ?: throw NoSuchMethodException("getTasks")
        val intType = Int::class.javaPrimitiveType
        val booleanType = Boolean::class.javaPrimitiveType
        var ints = 0
        val arguments = method.parameterTypes.map { type ->
            when (type) {
                intType -> if (ints++ == 0) 1 else 0 // how many tasks, then flags / display id
                booleanType -> false
                else -> null
            }
        }.toTypedArray()
        val tasks = method.invoke(manager, *arguments) as? List<*>
        val info = tasks?.firstOrNull() as? ActivityManager.RunningTaskInfo
        (info?.topActivity ?: info?.baseActivity)?.packageName
    } catch (t: Throwable) {
        note("could not read the top task", t)
        null
    }

    private fun taskManager(): Any {
        taskManager?.let { return it }
        // Android 10 and newer have ActivityTaskManager. Before that it was ActivityManager.
        val found = try {
            Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)
        } catch (t: Throwable) {
            Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)
        } ?: throw IllegalStateException("no task manager service")
        taskManager = found
        return found
    }

    private fun describe(what: String, t: Throwable): String {
        val cause = if (t is InvocationTargetException) t.targetException ?: t else t
        return "$what: ${cause.javaClass.simpleName}: ${cause.message}"
    }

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
