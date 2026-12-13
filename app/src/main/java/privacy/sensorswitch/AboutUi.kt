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
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** Small helpers shared by the About, Licenses and Credits screens. */
internal object AboutUi {
    const val REPO_URL = "https://github.com/Lg42tv/SensorSwitch"
    const val SHIZUKU_URL = "https://github.com/RikkaApps/Shizuku"
    const val SHIZUKU_API_URL = "https://github.com/RikkaApps/Shizuku-API"
    const val MATERIAL_URL = "https://github.com/material-components/material-components-android"

    /** Adds a tappable row to a card, with a thin line above it when it is not the first. */
    fun addRow(
        context: Context,
        card: LinearLayout,
        title: CharSequence,
        subtitle: CharSequence?,
        iconRes: Int,
        onClick: View.OnClickListener?
    ): View {
        val inflater = LayoutInflater.from(context)
        if (card.childCount > 0) {
            inflater.inflate(R.layout.item_stat_divider, card, true)
        }
        val row = inflater.inflate(R.layout.item_about_row, card, false)
        row.findViewById<TextView>(R.id.rowTitle).text = title
        val subtitleView = row.findViewById<TextView>(R.id.rowSubtitle)
        if (subtitle.isNullOrEmpty()) {
            subtitleView.visibility = View.GONE
        } else {
            subtitleView.text = subtitle
        }
        row.findViewById<ImageView>(R.id.rowIcon).setImageResource(iconRes)
        row.setOnClickListener(onClick)
        card.addView(row)
        return row
    }

    fun openUrl(context: Context, url: String): View.OnClickListener = View.OnClickListener {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            if (context !is Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.about_no_browser, Toast.LENGTH_LONG).show()
        }
    }
}
