package com.tvtap.remote

import android.app.Activity
import android.app.Dialog
import android.view.KeyEvent

/** A dialog gets the phone's volume buttons first, so this lets [activity] send them to the TV as usual. */
fun Dialog.passVolumeKeysTo(activity: Activity) = setOnKeyListener { _, code, event ->
    val isVolume = code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN
    isVolume && event.action == KeyEvent.ACTION_DOWN && activity.onKeyDown(code, event)
}
