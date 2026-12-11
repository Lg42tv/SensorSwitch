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
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/** About screen: icon, version, source code, licenses and credits. */
class AboutActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)
        SystemBars.apply(this)

        val back = findViewById<ImageView>(R.id.backButton)
        back.setImageResource(R.drawable.ic_back)
        back.setOnClickListener { finish() }

        findViewById<TextView>(R.id.aboutVersion).text = getString(R.string.about_version, versionName())

        val card = findViewById<LinearLayout>(R.id.aboutCard)
        AboutUi.addRow(
            this, card, getString(R.string.about_source),
            AboutUi.REPO_URL.replace("https://", ""), R.drawable.ic_open_in_new,
            AboutUi.openUrl(this, AboutUi.REPO_URL)
        )
        AboutUi.addRow(
            this, card, getString(R.string.about_report), null, R.drawable.ic_open_in_new,
            AboutUi.openUrl(this, AboutUi.REPO_URL + "/issues")
        )
        AboutUi.addRow(
            this, card, getString(R.string.about_licenses), null, R.drawable.ic_chevron_right,
            openPage(InfoPageActivity.PAGE_LICENSES)
        )
        AboutUi.addRow(
            this, card, getString(R.string.about_credits), null, R.drawable.ic_chevron_right,
            openPage(InfoPageActivity.PAGE_CREDITS)
        )
    }

    private fun openPage(page: Int) = View.OnClickListener {
        startActivity(
            Intent(this, InfoPageActivity::class.java).putExtra(InfoPageActivity.EXTRA_PAGE, page)
        )
    }

    @Suppress("DEPRECATION")
    private fun versionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (e: PackageManager.NameNotFoundException) {
        ""
    }
}
