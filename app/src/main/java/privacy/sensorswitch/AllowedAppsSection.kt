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

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.drawable.Drawable
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The expandable "Allowed apps" list on the main screen. It is collapsed by default and loads
 * the apps the first time it is opened. Only apps with a launcher icon are listed, so no extra
 * permission is needed.
 */
internal class AllowedAppsSection(private val activity: AppCompatActivity) {

    private class AppEntry(
        val label: String,
        val packageName: String,
        val icon: Drawable,
        val system: Boolean
    )

    private val card: View = activity.findViewById(R.id.appsCard)
    private val spacer: View = activity.findViewById(R.id.middleSpace)
    private val header: View = activity.findViewById(R.id.appsHeader)
    private val summary: TextView = activity.findViewById(R.id.appsSummary)
    private val chevron: ImageView = activity.findViewById(R.id.appsChevron)
    private val body: View = activity.findViewById(R.id.appsBody)
    private val status: TextView = activity.findViewById(R.id.appsStatus)
    private val list: LinearLayout = activity.findViewById(R.id.appsList)
    private val info: ImageButton = activity.findViewById(R.id.appsInfo)
    private val systemChip: Chip = activity.findViewById(R.id.appsSystemChip)
    private val search: EditText = activity.findViewById(R.id.appsSearch)

    private var apps: List<AppEntry>? = null
    private var loading = false

    init {
        chevron.setImageResource(R.drawable.ic_chevron_right)
        header.setOnClickListener { toggle() }
        info.setOnClickListener {
            MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.apps_title)
                .setMessage(R.string.apps_caption)
                .setPositiveButton(R.string.ok, null)
                .show()
        }
        systemChip.isChecked = SensorState.showSystemApps(activity)
        systemChip.setOnCheckedChangeListener { _, checked ->
            SensorState.setShowSystemApps(activity, checked)
            render()
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = render()
        })
        search.setOnEditorActionListener { view, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) view.clearFocus()
            false
        }
        updateSummary()
    }

    private fun toggle() {
        val expand = body.visibility != View.VISIBLE
        body.visibility = if (expand) View.VISIBLE else View.GONE
        chevron.rotation = if (expand) 90f else 0f
        info.visibility = if (expand) View.VISIBLE else View.GONE
        // Open: the card takes all the free room, down to the add buttons. Closed: its own height.
        val cardParams = card.layoutParams as LinearLayout.LayoutParams
        val spacerParams = spacer.layoutParams as LinearLayout.LayoutParams
        cardParams.height = if (expand) 0 else ViewGroup.LayoutParams.WRAP_CONTENT
        cardParams.weight = if (expand) 1f else 0f
        spacerParams.weight = if (expand) 0f else 1f
        card.layoutParams = cardParams
        spacer.layoutParams = spacerParams
        if (expand && apps == null) load()
    }

    private fun load() {
        if (loading) return
        loading = true
        status.setText(R.string.apps_loading)
        status.visibility = View.VISIBLE
        activity.lifecycleScope.launch {
            apps = withContext(Dispatchers.IO) { queryApps() }
            loading = false
            render()
        }
    }

    private fun queryApps(): List<AppEntry> {
        val pm = activity.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.applicationInfo }
            .filter { it.packageName != activity.packageName }
            .distinctBy { it.packageName }
            .map { info ->
                // Updated system apps (Chrome, YouTube...) count as normal apps
                val system = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                AppEntry(info.loadLabel(pm).toString(), info.packageName, info.loadIcon(pm), system)
            }
            .sortedBy { it.label.lowercase() }
    }

    private fun render() {
        val all = apps ?: return
        list.removeAllViews()
        val query = search.text.toString().trim()
        val shown = all.filter { systemChip.isChecked || !it.system }
            .filter {
                query.isEmpty() || it.label.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }
        status.setText(R.string.apps_empty)
        status.visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE

        val inflater = LayoutInflater.from(activity)
        val allowed = SensorState.allowedApps(activity)
        for (entry in shown) {
            val row = inflater.inflate(R.layout.item_app, list, false)
            row.findViewById<ImageView>(R.id.appIcon).setImageDrawable(entry.icon)
            row.findViewById<TextView>(R.id.appName).text = entry.label
            row.findViewById<TextView>(R.id.appPackage).text = entry.packageName
            val check = row.findViewById<MaterialCheckBox>(R.id.appCheck)
            check.isChecked = entry.packageName in allowed
            check.setOnCheckedChangeListener { _, checked -> setAllowed(entry.packageName, checked) }
            row.setOnClickListener { check.toggle() }
            list.addView(row)
        }
    }

    private fun setAllowed(packageName: String, allowed: Boolean) {
        val chosen = SensorState.allowedApps(activity).toMutableSet()
        if (allowed) chosen.add(packageName) else chosen.remove(packageName)
        SensorState.setAllowedApps(activity, chosen)
        updateSummary()
        AppWatch.sync(activity) // starts or stops the watcher
    }

    private fun updateSummary() {
        val count = SensorState.allowedApps(activity).size
        summary.text = if (count == 0) {
            activity.getString(R.string.apps_none)
        } else {
            activity.getString(R.string.apps_selected, count)
        }
    }
}
