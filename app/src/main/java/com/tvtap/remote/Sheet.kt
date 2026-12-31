package com.tvtap.remote

import android.app.Activity
import android.app.Dialog
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

/** A panel that slides up from the bottom, used for every choice and text entry. */
class Sheet(activity: Activity, title: String) {
    constructor(activity: Activity, title: Int) : this(activity, activity.getString(title))

    private val dialog = Dialog(activity, R.style.Sheet)
    private val inflater = LayoutInflater.from(dialog.context)
    private val content: LinearLayout

    init {
        dialog.setContentView(R.layout.sheet)
        dialog.passVolumeKeysTo(activity)
        content = dialog.findViewById(R.id.sheet_content)
        dialog.findViewById<TextView>(R.id.sheet_title).text = title
        dialog.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
        }
    }

    fun option(title: String, detail: String? = null, onClick: () -> Unit): Sheet {
        val row = inflater.inflate(R.layout.sheet_option, content, false)
        row.findViewById<TextView>(R.id.option_title).text = title
        row.findViewById<TextView>(R.id.option_detail).apply {
            text = detail
            visibility = if (detail == null) View.GONE else View.VISIBLE
        }
        row.setOnClickListener {
            dialog.dismiss()
            onClick()
        }
        content.addView(row)
        return this
    }

    fun switch(title: Int, isOn: Boolean, onChange: (Boolean) -> Unit): Sheet {
        val row = inflater.inflate(R.layout.settings_switch, content, false) as Switch
        row.setPadding(0, 0, 0, 0) // The sheet has its own.
        row.setText(title)
        row.isChecked = isOn
        row.setOnCheckedChangeListener { _, isNowOn -> onChange(isNowOn) }
        content.addView(row)
        return this
    }

    fun field(hint: Int, type: Int, button: Int, text: String = "", onDone: (String) -> Unit): Sheet {
        addField(hint, type, button, text) { input ->
            dialog.dismiss()
            onDone(input.text.toString())
        }
        return this
    }

    /**
     * A text box that stays open after sending, with keys that act on the TV. [onSend] and [onEnter]
     * return whether the text was accepted; if not, it is kept so it can be corrected.
     */
    fun typing(
        hint: Int,
        vibrate: Boolean,
        onSend: (String) -> Boolean,
        onEnter: (String) -> Boolean,
        onDelete: (isRepeat: Boolean) -> Unit,
    ): Sheet {
        val input = addField(hint, InputType.TYPE_CLASS_TEXT, R.string.send) { input ->
            if (onSend(input.text.toString())) input.text.clear()
        }
        val keys = inflater.inflate(R.layout.sheet_typing_keys, content, false)
        keys.findViewById<View>(R.id.typing_delete).apply {
            isHapticFeedbackEnabled = vibrate
            onTapOrHold(onDelete)
        }
        keys.findViewById<View>(R.id.typing_enter).setOnClickListener {
            if (onEnter(input.text.toString())) dialog.dismiss()
        }
        content.addView(keys)
        dialog.window?.setDimAmount(TYPING_DIM) // The TV's picture shows what has been typed.
        return this
    }

    private fun addField(
        hint: Int, type: Int, button: Int, text: String = "", onSubmit: (EditText) -> Unit,
    ): EditText {
        val row = inflater.inflate(R.layout.sheet_field, content, false)
        val input = row.findViewById<EditText>(R.id.field_input)
        input.setHint(hint)
        input.inputType = type
        input.append(text) // Leaves the cursor at the end.
        input.setOnEditorActionListener { _, action, _ ->
            (action == EditorInfo.IME_ACTION_SEND).also { if (it) onSubmit(input) }
        }
        row.findViewById<TextView>(R.id.field_done).apply {
            setText(button)
            setOnClickListener { onSubmit(input) }
        }
        content.addView(row)
        input.requestFocus()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        return input
    }

    fun show() = dialog.show()

    private companion object {
        const val TYPING_DIM = 0.15f
    }
}
