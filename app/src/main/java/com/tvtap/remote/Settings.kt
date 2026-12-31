package com.tvtap.remote

import android.content.SharedPreferences

/** How much detail to stream. Higher quality needs better Wi-Fi. */
enum class Quality(val label: Int, val detail: Int, val longSide: Int, val bitRate: Int) {
    SAVER(R.string.quality_saver, R.string.quality_saver_detail, 854, 2_000_000),
    BALANCED(R.string.quality_balanced, R.string.quality_balanced_detail, 1280, 6_000_000),
    SHARP(R.string.quality_sharp, R.string.quality_sharp_detail, 1920, 12_000_000),
}

/** On/off settings, in the order they appear. The names are saved on the phone, so don't rename them. */
enum class Toggle(val label: Int, val isOnByDefault: Boolean) {
    LIVE_PICTURE(R.string.set_live_picture, true),
    START_FULLSCREEN(R.string.set_start_fullscreen, false),
    EXTRA_BUTTONS(R.string.set_extra_buttons, false),
    VOLUME_KEYS(R.string.set_volume_keys, true),
    VIBRATE(R.string.set_vibrate, true),
    KEEP_AWAKE(R.string.set_keep_awake, true),
    CHECK_UPDATES(R.string.set_check_updates, false);

    companion object {
        val PICTURE = listOf(LIVE_PICTURE, START_FULLSCREEN)
        val REMOTE = listOf(EXTRA_BUTTONS, VOLUME_KEYS, VIBRATE, KEEP_AWAKE)
        val APP = listOf(CHECK_UPDATES)
    }
}

data class Settings(
    val quality: Quality = Quality.BALANCED,
    val on: Set<Toggle> = Toggle.entries.filter(Toggle::isOnByDefault).toSet(),
) {
    fun isOn(toggle: Toggle) = toggle in on

    fun with(toggle: Toggle, isOn: Boolean) = copy(on = if (isOn) on + toggle else on - toggle)

    fun save(prefs: SharedPreferences) = prefs.edit().apply {
        putString(QUALITY, quality.name)
        Toggle.entries.forEach { putBoolean(it.name, isOn(it)) }
    }.apply()

    companion object {
        private const val QUALITY = "quality"

        fun load(prefs: SharedPreferences): Settings {
            val saved = prefs.getString(QUALITY, null)
            return Settings(
                Quality.entries.firstOrNull { it.name == saved } ?: Quality.BALANCED,
                Toggle.entries.filter { prefs.getBoolean(it.name, it.isOnByDefault) }.toSet(),
            )
        }
    }
}
