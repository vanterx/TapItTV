package com.tvtap.remote

import android.app.Activity
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** Full-screen settings. A dialog, not a separate activity, so the TV stays connected behind it. */
class SettingsScreen(
    private val activity: Activity,
    private val prefs: SharedPreferences,
    private val connector: TvConnector,
    private val updates: Updates,
    private val onChanged: () -> Unit,
) {
    private val dialog = Dialog(activity, R.style.Page)
    private val inflater = LayoutInflater.from(dialog.context)
    private var listed: Pair<SavedTv, List<TvApp>>? = null

    init {
        dialog.setContentView(R.layout.settings)
        dialog.passVolumeKeysTo(activity)
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        dialog.findViewById<View>(R.id.settings_back).setOnClickListener { dialog.dismiss() }
        dialog.findViewById<View>(R.id.settings_root).setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        dialog.findViewById<View>(R.id.settings_quality).setOnClickListener { chooseQuality() }
        showQuality()
        TvSettings(activity, dialog.findViewById(R.id.settings_tv), connector) {
            onChanged()
            showApps()
        }.show()
        addToggles(R.id.settings_picture, Toggle.PICTURE)
        addToggles(R.id.settings_remote, Toggle.REMOTE)
        showUpdate()
        addToggles(R.id.settings_app, Toggle.APP)
        showApps()
    }

    fun show() = dialog.show()

    fun dismiss() = dialog.dismiss()

    private fun change(edit: (Settings) -> Settings) {
        edit(Settings.load(prefs)).save(prefs)
        onChanged()
    }

    private fun showUpdate(status: Int = R.string.check_updates) {
        val row = dialog.findViewById<View>(R.id.settings_update)
        val newer = updates.available
        dialog.findViewById<TextView>(R.id.settings_version).text =
            activity.getString(R.string.version, updates.installed)
        dialog.findViewById<TextView>(R.id.settings_update_status).apply {
            text = if (newer != null) activity.getString(R.string.get_version, newer) else activity.getString(status)
            setTextColor(activity.getColor(if (newer != null) R.color.accent else R.color.muted))
        }
        row.setOnClickListener { if (newer != null) download(newer) else checkForUpdate() }
    }

    private fun checkForUpdate() {
        showUpdate(R.string.checking)
        updates.check { isOk ->
            showUpdate(if (isOk) R.string.up_to_date else R.string.check_failed)
            onChanged()
        }
    }

    private fun download(version: AppVersion) = try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(version.download)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(activity, R.string.no_browser, Toast.LENGTH_LONG).show()
    }

    private fun chooseQuality() {
        val sheet = Sheet(activity, R.string.set_quality)
        Quality.entries.forEach { quality ->
            sheet.option(activity.getString(quality.label), activity.getString(quality.detail)) {
                change { it.copy(quality = quality) }
                showQuality()
            }
        }
        sheet.show()
    }

    private fun showQuality() =
        dialog.findViewById<TextView>(R.id.settings_quality_value).setText(Settings.load(prefs).quality.label)

    private fun addToggles(listId: Int, toggles: List<Toggle>) {
        val list = dialog.findViewById<LinearLayout>(listId)
        val settings = Settings.load(prefs)
        toggles.forEach { toggle ->
            val row = inflater.inflate(R.layout.settings_switch, list, false) as Switch
            row.setText(toggle.label)
            row.isChecked = settings.isOn(toggle)
            row.setOnCheckedChangeListener { _, isOn -> change { it.with(toggle, isOn) } }
            list.addView(row)
        }
    }

    /** Call when the TV in use, or its apps, may have changed. */
    fun refreshApps() {
        if (dialog.isShowing && connector.current?.let { it to it.apps } != listed) showApps()
    }

    private fun showApps() {
        val list = dialog.findViewById<LinearLayout>(R.id.settings_apps)
        list.removeAllViews()
        val tv = connector.current
        val apps = tv?.apps.orEmpty()
        listed = tv?.let { it to apps }
        dialog.findViewById<TextView>(R.id.settings_apps_help).text =
            if (tv == null || apps.isEmpty()) activity.getString(R.string.apps_need_tv)
            else activity.getString(R.string.apps_help, tv.label)
        val choices = AppChoices.load(tv?.prefs ?: return)
        val arranged = choices.arrange(apps)
        val shown = arranged.filter(choices::isShown)
        arranged.forEach { app ->
            val row = inflater.inflate(R.layout.settings_app, list, false)
            row.findViewById<TextView>(R.id.app_name).text = app.label
            row.findViewById<Switch>(R.id.app_switch).apply {
                contentDescription = app.label
                isChecked = app in shown
                setOnCheckedChangeListener { _, isOn -> changeApps(tv) { it.with(app, isOn) } }
            }
            setMover(row, R.id.app_up, R.string.move_up, app, app in shown.drop(1)) {
                changeApps(tv) { it.move(apps, app, -1) }
            }
            setMover(row, R.id.app_down, R.string.move_down, app, app in shown.dropLast(1)) {
                changeApps(tv) { it.move(apps, app, 1) }
            }
            list.addView(row)
        }
    }

    private fun setMover(row: View, id: Int, label: Int, app: TvApp, canMove: Boolean, move: () -> Unit) {
        row.findViewById<View>(id).apply {
            contentDescription = activity.getString(label, app.label)
            visibility = if (canMove) View.VISIBLE else View.INVISIBLE
            setOnClickListener { move() }
        }
    }

    private fun changeApps(tv: SavedTv, edit: (AppChoices) -> AppChoices) {
        edit(AppChoices.load(tv.prefs)).save(tv.prefs)
        onChanged()
        // Posted so the switch that was tapped is not removed while it is still handling the tap.
        dialog.findViewById<View>(R.id.settings_apps).post(::showApps)
    }
}
