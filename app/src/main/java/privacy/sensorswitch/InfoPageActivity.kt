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

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.io.IOException

/** The Open-source licenses and Credits pages, opened from the About screen. */
class InfoPageActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_info_page)
        SystemBars.apply(this)

        val back = findViewById<ImageView>(R.id.backButton)
        back.setImageResource(R.drawable.ic_back)
        back.setOnClickListener { finish() }

        val content = findViewById<LinearLayout>(R.id.pageContent)
        val title = findViewById<TextView>(R.id.pageTitle)
        if (intent.getIntExtra(EXTRA_PAGE, PAGE_LICENSES) == PAGE_CREDITS) {
            title.setText(R.string.about_credits)
            buildCredits(content)
        } else {
            title.setText(R.string.about_licenses)
            buildLicenses(content)
        }
    }

    // ----- Credits: who made what Sensor Switch is built on -----
    private fun buildCredits(content: LinearLayout) {
        val card = newCard(content)
        credit(card, "Sensor Switch", getString(R.string.credit_app), AboutUi.REPO_URL)
        credit(card, "Shizuku", getString(R.string.credit_shizuku), AboutUi.SHIZUKU_URL)
        credit(card, "Shizuku API", getString(R.string.credit_shizuku_api), AboutUi.SHIZUKU_API_URL)
        credit(
            card, "Material Components for Android",
            getString(R.string.credit_material), AboutUi.MATERIAL_URL
        )
    }

    private fun credit(card: LinearLayout, name: String, description: String, url: String) {
        AboutUi.addRow(
            this, card, name, description, R.drawable.ic_open_in_new, AboutUi.openUrl(this, url)
        )
    }

    // ----- Licenses: tap an entry to read its full text (works offline) -----
    private fun buildLicenses(content: LinearLayout) {
        license(
            content, "Sensor Switch", getString(R.string.license_app_type),
            getString(R.string.license_app_intro, AboutUi.REPO_URL), R.raw.license_gpl3
        )
        license(
            content, "Shizuku API", getString(R.string.license_mit_type),
            getString(R.string.license_shizuku_api_intro), R.raw.license_mit_shizuku
        )
        license(
            content, getString(R.string.license_libs_name), getString(R.string.license_apache2_type),
            getString(R.string.license_libs_intro), R.raw.license_apache2
        )
    }

    private fun license(content: LinearLayout, name: String, type: String, intro: String, textRes: Int) {
        val card = newCard(content)
        val text = LayoutInflater.from(this).inflate(R.layout.item_license_text, card, false) as TextView
        val row = AboutUi.addRow(this, card, name, type, R.drawable.ic_chevron_right, null)
        val arrow = row.findViewById<ImageView>(R.id.rowIcon)
        row.setOnClickListener {
            val show = text.visibility != View.VISIBLE
            if (show && text.length() == 0) {
                text.text = intro + "\n\n" + readRaw(textRes)
            }
            text.visibility = if (show) View.VISIBLE else View.GONE
            arrow.rotation = if (show) 90f else 0f
        }
        card.addView(text)
    }

    private fun newCard(content: LinearLayout): LinearLayout {
        val card = LayoutInflater.from(this).inflate(R.layout.item_about_card, content, false) as LinearLayout
        content.addView(card)
        return card
    }

    private fun readRaw(resId: Int): String = try {
        resources.openRawResource(resId).bufferedReader().use { it.readText() }
    } catch (e: IOException) {
        ""
    }

    companion object {
        const val EXTRA_PAGE = "page"
        const val PAGE_LICENSES = 1
        const val PAGE_CREDITS = 2
    }
}
