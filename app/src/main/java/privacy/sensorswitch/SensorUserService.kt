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

import kotlin.system.exitProcess

/**
 * Runs inside the Shizuku server process with shell (adb) privileges.
 * Uses the same mechanism as `adb shell dumpsys sensorservice restrict|enable`.
 */
class SensorUserService : ISensorService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun isRestricted(): Boolean {
        val dump = sh("dumpsys sensorservice")
        return Regex("mode\\s*:\\s*restricted", RegexOption.IGNORE_CASE).containsMatchIn(dump)
    }

    override fun setRestricted(restricted: Boolean): Boolean {
        sh(if (restricted) "dumpsys sensorservice restrict" else "dumpsys sensorservice enable")
        return isRestricted()
    }

    private fun sh(command: String): String = try {
        val process = ProcessBuilder("sh", "-c", command)
            .redirectErrorStream(true)
            .start()
        val out = process.inputStream.bufferedReader().use { it.readText() }
        process.waitFor()
        out
    } catch (t: Throwable) {
        ""
    }
}
