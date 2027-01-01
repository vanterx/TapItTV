package com.tvtap.remote

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedTvTest {
    private val files = mutableMapOf<String, FakePrefs>()
    private val index = FakePrefs()
    private fun open() = TvList(index, { files.getOrPut(it, ::FakePrefs) }, { files.remove(it) })

    @Test fun `the TV from an older version is kept with its choices`() {
        index.edit().putString("name", "adb-tv").putString("model", "BRAVIA").putBoolean("paired", true)
            .putBoolean("AUTO_CONNECT", false).putStringSet("apps_off", setOf("a.b"))
            .putString("apps_order", "x,y").putString("quality", "SHARP").apply()
        val tv = open().all().single()
        assertEquals(listOf("adb-tv", "BRAVIA"), listOf(tv.networkName, tv.label))
        assertTrue(tv.isApproved)
        assertFalse(tv.connectsAutomatically)
        assertEquals(AppChoices(off = setOf("a.b"), order = listOf("x", "y")), AppChoices.load(tv.prefs))
        assertEquals(setOf("quality", "tvs", "next_tv"), index.all.keys)
        assertEquals(listOf(tv), open().all())
    }

    @Test fun `an older typed address wins over a name`() {
        index.edit().putString("name", "adb-tv").putString("manual", "10.0.0.5").apply()
        val tv = open().all().single()
        assertEquals(TvAddress("10.0.0.5"), tv.address)
        assertNull(tv.networkName)
    }

    @Test fun `TVs are kept apart, most recent first`() {
        val list = open()
        val lounge = list.addFound("adb-1").apply { isApproved = true; nickname = " Lounge " }
        val bedroom = list.addAddress(TvAddress("10.0.0.5")).apply { isApproved = true }
        AppChoices(on = setOf("a.b")).save(bedroom.prefs)
        list.markUsed(bedroom)
        assertEquals(listOf(bedroom, lounge), open().all())
        assertEquals(listOf("10.0.0.5", "Lounge"), open().all().map(SavedTv::label))
        assertEquals(AppChoices(), AppChoices.load(lounge.prefs))
        assertEquals(lounge, list.addFound("adb-1"))
        lounge.nickname = "  "
        assertEquals("1", lounge.label)
    }

    @Test fun `a forgotten TV leaves nothing behind`() {
        val list = open()
        val tv = list.addFound("adb-1").apply { isApproved = true }
        list.forget(tv)
        list.markUsed(tv)
        assertTrue(open().all().isEmpty())
        assertTrue(files.isEmpty())
        assertFalse(list.addFound("adb-1").isApproved)
    }

    @Test fun `an address that never answered is replaced`() {
        val list = open()
        list.addAddress(TvAddress("10.0.0.9"))
        val right = list.addAddress(TvAddress("10.0.0.5"))
        assertEquals(listOf(right), list.all())
    }

    @Test fun `a TV saved by name and by address becomes one, keeping its app buttons`() {
        val list = open()
        val choices = AppChoices(on = setOf("a.b"), order = listOf("a.b"))
        val named = list.addFound("adb-1").apply { isApproved = true; nickname = "Lounge" }
        choices.save(named.prefs)
        val typed = list.addAddress(TvAddress("10.0.0.5")).apply { isApproved = true }
        list.merge(typed, named)
        assertEquals(listOf(typed), open().all())
        assertEquals(listOf("adb-1", "Lounge"), listOf(typed.networkName, typed.nickname))
        assertNull(typed.address)
        assertEquals(choices, AppChoices.load(typed.prefs))
    }

    @Test fun `joining a TV never replaces the choices in use`() {
        val list = open()
        val used = list.addFound("adb-1").apply { isApproved = true; nickname = "Lounge" }
        val other = list.addAddress(TvAddress("10.0.0.5")).apply { isApproved = true; nickname = "Old" }
        AppChoices(on = setOf("a.b")).save(used.prefs)
        AppChoices(off = setOf("c.d")).save(other.prefs)
        list.merge(used, other)
        assertEquals(AppChoices(on = setOf("a.b")), AppChoices.load(used.prefs))
        assertEquals(listOf("adb-1", "Lounge"), listOf(used.networkName, used.nickname))
    }

    private fun TvList.connected(address: String, id: String?) =
        addAddress(TvAddress(address)).apply { isApproved = true; model = "Model" }.let { identify(it, id) }

    private val films = listOf(TvApp("com.example.films/.Main", "Films", isSuggested = true))
    private val radio = listOf(TvApp("com.example.radio/.Main", "Radio", isSuggested = true))

    @Test fun `each TV keeps its own app list until it is forgotten`() {
        val list = open()
        val lounge = list.connected("10.0.0.5", "aaaaaaaa").apply { apps = films }
        val bedroom = list.connected("10.0.0.6", "bbbbbbbb").apply { apps = radio }
        assertEquals(listOf(films, radio), open().all().map(SavedTv::apps))
        list.forget(lounge)
        assertEquals(listOf(bedroom), open().all())
        assertEquals(1, files.size)
    }

    @Test fun `another TV at the same address gets its own entry`() {
        val list = open()
        val choices = AppChoices(on = setOf("a.b"))
        val first = list.connected("10.0.0.5", "aaaaaaaa").apply { apps = films; nickname = "Lounge" }
        choices.save(first.prefs)
        val second = list.identify(first, "bbbbbbbb")
        assertEquals(listOf(first, second), open().all())
        assertEquals(TvAddress("10.0.0.5"), second.address)
        assertTrue(second.isApproved)
        assertNull(second.nickname)
        assertEquals(emptyList<TvApp>(), second.apps)
        assertEquals(AppChoices(), AppChoices.load(second.prefs))
        assertNull(first.address)
        assertEquals(films to choices, first.apps to AppChoices.load(first.prefs))
    }

    @Test fun `TVs that swap addresses are told apart`() {
        val list = open()
        val first = list.connected("10.0.0.5", "aaaaaaaa")
        val second = list.connected("10.0.0.6", "bbbbbbbb")
        assertEquals(second, list.identify(first, "bbbbbbbb"))
        assertEquals(TvAddress("10.0.0.5"), second.address)
        assertEquals(2, list.all().size)
        val named = list.addFound("adb-3").apply { isApproved = true }.let { list.identify(it, "cccccccc") }
        assertEquals(named, list.identify(second, "cccccccc"))
        assertEquals(listOf("adb-3", null), listOf(named.networkName, named.address))
    }

    @Test fun `a TV at a new address keeps its apps and choices`() {
        val list = open()
        val choices = AppChoices(off = setOf("a.b"))
        list.connected("10.0.0.5", "aaaaaaaa").apply {
            apps = films; nickname = "Lounge"; connectsAutomatically = false
        }.let { choices.save(it.prefs) }
        val moved = list.connected("10.0.0.9", "aaaaaaaa")
        assertEquals(listOf(moved), open().all())
        assertEquals(TvAddress("10.0.0.9"), moved.address)
        assertEquals(listOf("Lounge", films, false), listOf(moved.nickname, moved.apps, moved.connectsAutomatically))
        assertEquals(choices, AppChoices.load(moved.prefs))
    }

    @Test fun `a TV with a new network name keeps the new one`() {
        val list = open()
        list.addFound("adb-old").apply { isApproved = true }.let { list.identify(it, "aaaaaaaa") }
        val renamed = list.addFound("adb-new").apply { isApproved = true }
        assertEquals(renamed, list.identify(renamed, "aaaaaaaa"))
        assertEquals("adb-new", list.all().single().networkName)
    }

    @Test fun `a reset TV found by name stays the same TV`() {
        val list = open()
        val tv = list.addFound("adb-1").apply { isApproved = true; deviceId = "aaaaaaaa" }
        assertEquals(tv, list.identify(tv, "bbbbbbbb"))
        assertEquals("bbbbbbbb", list.all().single().deviceId)
    }

    @Test fun `TVs without an ID are never joined by it`() {
        val list = open()
        val first = list.connected("10.0.0.5", null)
        val second = list.connected("10.0.0.6", null)
        assertEquals(listOf(first, second), list.all())
        assertEquals(first, list.identify(first, "aaaaaaaa"))
        assertEquals(first, list.identify(first, null))
        assertEquals("aaaaaaaa", first.deviceId)
    }

    @Test fun `automatic connection takes turns among reachable TVs`() {
        val auto = AutoConnect(listOf("lounge", "bedroom", "garage"))
        val isReachable = { tv: String -> tv != "bedroom" }
        assertEquals("garage", auto.next("lounge", isReachable))
        assertNull(auto.next("garage", isReachable))
        assertEquals("lounge", auto.next("garage", isReachable))
    }

    @Test fun `automatic connection stays with the only TV`() {
        val auto = AutoConnect(listOf("lounge"))
        repeat(3) { assertNull(auto.next("lounge") { true }) }
    }
}

private class FakePrefs : SharedPreferences {
    private val values = mutableMapOf<String, Any?>()

    @Suppress("UNCHECKED_CAST")
    private fun <T> get(key: String, default: T) = if (key in values) values[key] as T else default

    override fun getAll() = values.toMap()
    override fun contains(key: String) = key in values
    override fun getString(key: String, default: String?) = get(key, default)
    override fun getStringSet(key: String, default: Set<String>?) = get(key, default)
    override fun getInt(key: String, default: Int) = get(key, default)
    override fun getLong(key: String, default: Long) = get(key, default)
    override fun getFloat(key: String, default: Float) = get(key, default)
    override fun getBoolean(key: String, default: Boolean) = get(key, default)
    override fun edit() = Editor()
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = Unit

    inner class Editor : SharedPreferences.Editor {
        private val changes = mutableListOf<() -> Unit>()

        private fun set(key: String, value: Any?) = apply {
            changes += { if (value == null) values.remove(key) else values[key] = value }
        }

        override fun putString(key: String, value: String?) = set(key, value)
        override fun putStringSet(key: String, value: Set<String>?) = set(key, value)
        override fun putInt(key: String, value: Int) = set(key, value)
        override fun putLong(key: String, value: Long) = set(key, value)
        override fun putFloat(key: String, value: Float) = set(key, value)
        override fun putBoolean(key: String, value: Boolean) = set(key, value)
        override fun remove(key: String) = set(key, null)
        override fun clear() = apply { changes += { values.clear() } }
        override fun commit() = true.also { apply() }
        override fun apply() = changes.forEach { it() }
    }
}
