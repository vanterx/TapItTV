package com.tvtap.remote

import android.content.Context
import android.content.SharedPreferences

/** The TVs the user has chosen, most recently used first. */
class TvList(
    private val index: SharedPreferences,
    private val open: (String) -> SharedPreferences,
    private val delete: (String) -> Unit,
) {
    constructor(context: Context) : this(
        context.getSharedPreferences("tv", Context.MODE_PRIVATE),
        { context.getSharedPreferences(it, Context.MODE_PRIVATE) },
        { context.deleteSharedPreferences(it) },
    )

    init {
        if (!index.contains(SLOTS)) adoptOnlyTv()
    }

    fun all(): List<SavedTv> = slots().map(::load)

    fun addFound(networkName: String) =
        all().firstOrNull { it.networkName == networkName } ?: add(SavedTv.NETWORK_NAME, networkName)

    fun addAddress(address: TvAddress) =
        all().firstOrNull { it.address == address } ?: add(SavedTv.ADDRESS, address.toString())

    /**
     * [tv] answered with this ID, so returns the entry that it really is. Routers can hand a typed
     * address to a different TV, which must not get the first one's name and apps.
     */
    fun identify(tv: SavedTv, deviceId: String?): SavedTv {
        if (deviceId == null) return tv
        val twin = all().firstOrNull { it != tv && it.deviceId == deviceId }
        val address = tv.address
        // Found by name, a new ID only means that the TV was reset.
        if (address != null && tv.deviceId != null && tv.deviceId != deviceId) {
            tv.prefs.edit().remove(SavedTv.ADDRESS).apply()
            if (twin == null) return addAddress(address).also { it.deviceId = deviceId; it.isApproved = true }
            if (twin.networkName == null) twin.prefs.edit().putString(SavedTv.ADDRESS, address.toString()).apply()
            return twin
        }
        tv.deviceId = deviceId
        twin?.let { merge(tv, it) }
        return tv
    }

    /** A typed address turned out to be a TV that is also found by name, which survives a new address. */
    private fun nameTyped(tv: SavedTv, networkName: String) =
        tv.prefs.edit().putString(SavedTv.NETWORK_NAME, networkName).remove(SavedTv.ADDRESS).apply()

    /** Removes [twin], another entry for the same TV as [tv], keeping what the user set only there. */
    fun merge(tv: SavedTv, twin: SavedTv) {
        if (AppChoices.load(tv.prefs) == AppChoices()) AppChoices.load(twin.prefs).save(tv.prefs)
        if (tv.apps.isEmpty()) tv.apps = twin.apps
        if (tv.nickname == null) tv.nickname = twin.nickname
        if (!twin.connectsAutomatically) tv.connectsAutomatically = false
        if (tv.networkName == null) twin.networkName?.let { nameTyped(tv, it) }
        forget(twin)
    }

    fun markUsed(tv: SavedTv) {
        if (tv.slot in slots()) save(listOf(tv.slot) + (slots() - tv.slot))
    }

    fun forget(tv: SavedTv) {
        save(slots() - tv.slot)
        tv.prefs.edit().clear().apply()
        delete(fileName(tv.slot))
    }

    private fun add(key: String, value: String): SavedTv {
        // A TV that never answered, such as a mistyped address, is not worth keeping.
        all().filterNot(SavedTv::hasConnected).forEach(::forget)
        val slot = index.getInt(NEXT_SLOT, 1)
        index.edit().putInt(NEXT_SLOT, slot + 1).apply()
        save(slots() + slot)
        return load(slot).also { it.prefs.edit().putString(key, value).apply() }
    }

    private fun load(slot: Int) = SavedTv(slot, open(fileName(slot)))

    private fun fileName(slot: Int) = "tv_$slot"

    private fun slots() = index.getString(SLOTS, null).orEmpty().split(',').mapNotNull(String::toIntOrNull)

    private fun save(slots: List<Int>) = index.edit().putString(SLOTS, slots.joinToString(",")).apply()

    /** Early test builds had one TV, kept among the app's own settings. */
    private fun adoptOnlyTv() {
        val old = index.all.filterKeys { it in ONLY_TV_KEYS }
        save(emptyList())
        if (SavedTv.NETWORK_NAME in old || SavedTv.ADDRESS in old) {
            val key = if (SavedTv.ADDRESS in old) SavedTv.ADDRESS else SavedTv.NETWORK_NAME
            val copy = add(key, old[key].toString()).prefs.edit()
            (old - SavedTv.ADDRESS - SavedTv.NETWORK_NAME).forEach { (name, value) ->
                when (value) {
                    is Boolean -> copy.putBoolean(name, value)
                    is String -> copy.putString(name, value)
                    is Set<*> -> copy.putStringSet(name, value.map(Any?::toString).toSet())
                }
            }
            copy.apply()
        }
        index.edit().apply { old.keys.forEach(::remove) }.apply()
    }

    private companion object {
        const val SLOTS = "tvs"
        const val NEXT_SLOT = "next_tv"
        val ONLY_TV_KEYS = AppChoices.KEYS + setOf(
            SavedTv.NETWORK_NAME, SavedTv.ADDRESS, SavedTv.MODEL, SavedTv.APPROVED,
            SavedTv.AUTO_CONNECT, SavedTv.REFUSED_BOOT,
        )
    }
}
