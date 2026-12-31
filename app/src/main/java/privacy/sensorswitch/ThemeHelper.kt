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

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build

/** Stores the chosen mode (system, light, dark, high contrast) and color palette and applies them. */
object ThemeHelper {
    const val SYSTEM = 0
    const val LIGHT = 1
    const val DARK = 2
    const val HIGH_CONTRAST = 3

    /** Palette 0 is dynamic color (wallpaper, Android 12+). Palette n is PaletteData entry n - 1. */
    const val PALETTE_DYNAMIC = 0
    private const val DEFAULT_FIXED_PALETTE = 8 // Blue

    private const val PREFS = "settings"
    private const val KEY_THEME = "theme"
    private const val KEY_PALETTE = "palette"

    fun get(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_THEME, SYSTEM)

    fun set(context: Context, theme: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_THEME, theme).apply()
    }

    fun isDynamicAvailable(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun getPalette(context: Context): Int {
        val fallback = if (isDynamicAvailable()) PALETTE_DYNAMIC else DEFAULT_FIXED_PALETTE
        val palette = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_PALETTE, fallback)
        if (palette < 0 || palette > PaletteData.NAMES.size ||
            (palette == PALETTE_DYNAMIC && !isDynamicAvailable())
        ) {
            return fallback
        }
        return palette
    }

    fun setPalette(context: Context, palette: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_PALETTE, palette).apply()
    }

    fun isNight(context: Context): Boolean = when (get(context)) {
        LIGHT -> false
        DARK, HIGH_CONTRAST -> true
        else -> {
            val mode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            mode == Configuration.UI_MODE_NIGHT_YES
        }
    }

    /** Changes whenever the mode or the palette changes, so screens know to recreate. */
    fun signature(context: Context): Int = get(context) * 100 + getPalette(context)

    /** A short cross-fade for the next screen change, used when the theme is applied again. */
    fun fade(activity: Activity, close: Boolean) {
        if (Build.VERSION.SDK_INT >= 34) {
            activity.overrideActivityTransition(
                if (close) Activity.OVERRIDE_TRANSITION_CLOSE else Activity.OVERRIDE_TRANSITION_OPEN,
                android.R.anim.fade_in, android.R.anim.fade_out
            )
        } else {
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
    }

    /** Call at the very start of onCreate(), before super.onCreate(). */
    fun apply(activity: Activity) {
        activity.setTheme(if (isNight(activity)) R.style.ThemeDark else R.style.ThemeLight)
        applyOverlays(activity, activity.theme)
    }

    /** Adds the saved color palette (and high contrast) on top of a light or dark base theme. */
    fun applyOverlays(context: Context, theme: Resources.Theme) {
        val night = isNight(context)
        val palette = getPalette(context)
        val overlay = if (palette == PALETTE_DYNAMIC) {
            if (night) R.style.PaletteDynamicDark else R.style.PaletteDynamicLight
        } else {
            if (night) PaletteData.DARK_STYLE[palette - 1] else PaletteData.LIGHT_STYLE[palette - 1]
        }
        theme.applyStyle(overlay, true)
        if (get(context) == HIGH_CONTRAST) {
            theme.applyStyle(R.style.OverlayBlack, true)
        }
    }

    /** The three preview colors (primary, secondary, tertiary) of a palette. */
    fun swatch(context: Context, palette: Int, night: Boolean): IntArray {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && palette == PALETTE_DYNAMIC) {
            return if (night) {
                intArrayOf(
                    context.getColor(android.R.color.system_accent1_200),
                    context.getColor(android.R.color.system_accent2_200),
                    context.getColor(android.R.color.system_accent3_200)
                )
            } else {
                intArrayOf(
                    context.getColor(android.R.color.system_accent1_600),
                    context.getColor(android.R.color.system_accent2_600),
                    context.getColor(android.R.color.system_accent3_600)
                )
            }
        }
        val table = if (night) PaletteData.DARK_SWATCH else PaletteData.LIGHT_SWATCH
        return table[(if (palette == PALETTE_DYNAMIC) DEFAULT_FIXED_PALETTE else palette) - 1]
    }

    fun paletteName(palette: Int): Int =
        if (palette == PALETTE_DYNAMIC) R.string.palette_dynamic else PaletteData.NAMES[palette - 1]
}
