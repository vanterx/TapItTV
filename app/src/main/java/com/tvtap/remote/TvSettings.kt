package com.tvtap.remote

import android.app.Activity
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.tvtap.remote.TvLink.State

/** The list of saved TVs at the top of the settings. */
class TvSettings(
    private val activity: Activity,
    private val section: View,
    private val connector: TvConnector,
    private val onChanged: () -> Unit,
) {
    private val list = section.findViewById<LinearLayout>(R.id.settings_tvs)

    fun show() {
        val saved = connector.saved
        section.visibility = if (saved.isEmpty()) View.GONE else View.VISIBLE
        list.removeAllViews()
        saved.forEach { tv ->
            val row = LayoutInflater.from(list.context).inflate(R.layout.settings_tv, list, false)
            row.findViewById<TextView>(R.id.tv_label).text = tv.label
            row.findViewById<TextView>(R.id.tv_state).setText(stateOf(tv))
            row.setOnClickListener { edit(tv) }
            list.addView(row)
        }
    }

    private fun stateOf(tv: SavedTv) = when {
        tv == connector.current && connector.state is State.Online -> R.string.connected
        tv.connectsAutomatically -> R.string.automatic
        else -> R.string.manual
    }

    private fun edit(tv: SavedTv) = Sheet(activity, tv.label)
        .switch(R.string.set_auto_connect, tv.connectsAutomatically) {
            tv.connectsAutomatically = it
            show()
        }
        .option(activity.getString(R.string.rename)) { rename(tv) }
        .option(activity.getString(R.string.forget_tv)) { confirmForget(tv) }
        .show()

    private fun rename(tv: SavedTv) {
        val type = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        Sheet(activity, R.string.rename).field(R.string.rename_hint, type, R.string.save, tv.nickname.orEmpty()) {
            tv.nickname = it
            refresh()
        }.show()
    }

    private fun confirmForget(tv: SavedTv) {
        val name = activity.getString(R.string.forget_named, tv.label)
        Sheet(activity, R.string.forget_tv).option(name, activity.getString(R.string.forget_detail)) {
            connector.forget(tv)
            refresh()
        }.show()
    }

    private fun refresh() {
        show()
        onChanged()
    }
}
