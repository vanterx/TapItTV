package com.tvtap.remote

import android.content.SharedPreferences

/** A TV the user has chosen. Each has its own preferences file, which also holds its apps and buttons. */
class SavedTv(val slot: Int, val prefs: SharedPreferences) {
    /** The name it advertises on the Wi-Fi, or null if the user typed an address instead. */
    val networkName get() = prefs.getString(NETWORK_NAME, null)
    val address get() = prefs.getString(ADDRESS, null)?.let(TvAddress::parse)

    var nickname: String?
        get() = prefs.getString(NICKNAME, null)
        set(value) = prefs.edit().putString(NICKNAME, value?.trim()?.ifEmpty { null }).apply()
    var model: String?
        get() = prefs.getString(MODEL, null)
        set(value) = prefs.edit().putString(MODEL, value).apply()
    var isApproved: Boolean
        get() = prefs.getBoolean(APPROVED, false)
        set(value) = prefs.edit().putBoolean(APPROVED, value).apply()
    var connectsAutomatically: Boolean
        get() = prefs.getBoolean(AUTO_CONNECT, true)
        set(value) = prefs.edit().putBoolean(AUTO_CONNECT, value).apply()

    /** Which run of the TV refused live video, if any. */
    var refusedBoot: String?
        get() = prefs.getString(REFUSED_BOOT, null)
        set(value) = prefs.edit().putString(REFUSED_BOOT, value).apply()

    /** Tells TVs apart when they swap addresses. Null until connected, or if the TV has none. */
    var deviceId: String?
        get() = prefs.getString(DEVICE_ID, null)
        set(value) = prefs.edit().putString(DEVICE_ID, value).apply()

    /** As the TV last listed them, so they can be shown before it answers. */
    var apps: List<TvApp>
        get() = TvApp.load(prefs.getString(APPS, null).orEmpty())
        set(value) = prefs.edit().putString(APPS, TvApp.save(value)).apply()

    val label get() = nickname ?: model ?: networkName?.removePrefix("adb-") ?: address.toString()
    val hasConnected get() = isApproved || model != null

    override fun equals(other: Any?) = other is SavedTv && other.slot == slot
    override fun hashCode() = slot

    /** Saved on phones already, so don't rename them. */
    companion object {
        const val NETWORK_NAME = "name"
        const val ADDRESS = "manual"
        const val MODEL = "model"
        const val APPROVED = "paired"
        const val AUTO_CONNECT = "AUTO_CONNECT"
        const val REFUSED_BOOT = "video_refused_boot"
        private const val NICKNAME = "nickname"
        private const val DEVICE_ID = "device_id"
        private const val APPS = "apps"
    }
}
