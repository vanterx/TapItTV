package com.tvtap.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test fun `touch maps to the same spot on the TV`() {
        val map = Viewport(960, 540, 1920, 1080)
        assertEquals(Pair(961, 541), map.toTv(480.75f, 270.75f))
    }

    @Test fun `letterbox area is not part of the TV`() {
        val map = Viewport(1000, 1000, 1920, 1080)
        assertFalse(map.contains(500f, 10f))
        assertTrue(map.contains(500f, 500f))
    }

    @Test fun `touches past the edge are clamped`() {
        assertEquals(Pair(1919, 0), Viewport(192, 108, 1920, 1080).toTv(999f, -5f))
    }

    @Test fun `text cannot break out of the shell quotes`() {
        assertEquals("input text 'a'\\'';reboot%s'\\'''", TvCommands.text("a';reboot '"))
    }

    @Test fun `enter types any waiting text first`() {
        assertEquals("input keyevent KEYCODE_ENTER", TvCommands.textThenEnter(""))
        assertEquals("input text 'a%sb' && input keyevent KEYCODE_ENTER", TvCommands.textThenEnter("a b"))
        assertNull(TvCommands.textThenEnter("தமிழ்"))
    }

    @Test fun `only a dark TV counts as asleep`() {
        assertTrue(TvCommands.isAsleep("  mWakefulness=Asleep\n"))
        assertTrue(TvCommands.isAsleep("  mWakefulness=Dozing\n"))
        assertFalse(TvCommands.isAsleep("  mWakefulness=Awake\n"))
        assertFalse(TvCommands.isAsleep("  mWakefulness=Dreaming\n"))
        assertFalse(TvCommands.isAsleep(""))
    }

    @Test fun `unsupported text is rejected`() {
        assertEquals("input text 'a%' && input text 's%sb'", TvCommands.text("a%s b"))
        assertNull(TvCommands.text(""))
        assertNull(TvCommands.text("தமிழ்"))
        assertNull(TvCommands.text("a\nb"))
    }

    @Test fun `addresses are validated`() {
        assertEquals(TvAddress("192.168.0.50", 5555), TvAddress.parse(" 192.168.0.50 "))
        assertEquals(TvAddress("10.0.2.2", 5557), TvAddress.parse("10.0.2.2:5557"))
        assertNull(TvAddress.parse("300.1.1.1"))
        assertNull(TvAddress.parse("tv; reboot"))
        assertNull(TvAddress.parse("1.2.3.4:99999"))
    }

    private fun frame(width: Int, height: Int, format: Int, size: Int) =
        java.nio.ByteBuffer.allocate(size).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            .putInt(width).putInt(height).putInt(format).array()

    @Test fun `raw frames parse with old and new headers`() {
        assertEquals(RawFrame(2, 3, 16), RawFrame.parse(frame(2, 3, 1, 16 + 24)))
        assertEquals(RawFrame(2, 3, 12), RawFrame.parse(frame(2, 3, 1, 12 + 24)))
    }

    @Test fun `bad raw frames are rejected`() {
        assertNull(RawFrame.parse(ByteArray(4)))
        assertNull(RawFrame.parse(frame(2, 3, 4, 40)))
        assertNull(RawFrame.parse(frame(2, 3, 1, 30)))
        assertNull(RawFrame.parse(frame(-1, 3, 1, 40)))
    }

    @Test fun `zoom keeps the point under the fingers and stays in bounds`() {
        val base = Viewport(1920, 1080, 1920, 1080)
        val zoomed = base.zoomedBy(2f, 400f, 300f)
        assertEquals(base.toTv(400f, 300f), zoomed.toTv(400f, 300f))
        assertEquals(0f, zoomed.movedBy(9999f, 9999f).left, 0f)
        assertEquals(-1920f, zoomed.movedBy(-9999f, 0f).left, 0f)
        assertEquals(Viewport.MAX_ZOOM, base.zoomedBy(99f, 0f, 0f).zoom, 0f)
        assertEquals(base.toTv(10f, 10f), zoomed.zoomedBy(0.01f, 5f, 5f).toTv(10f, 10f))
    }

    private fun unit(vararg body: Int) = byteArrayOf(0, 0, 0, 1) + body.map(Int::toByte)

    @Test fun `video units are found however the stream is cut up`() {
        val units = listOf(unit(0x67, 1, 2), unit(0x68, 3), unit(0x65, 0, 0, 4), unit(0x41, 5))
        val stream = units.reduce(ByteArray::plus)
        for (step in 1..stream.size) {
            val splitter = NalSplitter()
            val done = stream.toList().chunked(step).flatMap { splitter.push(it.toByteArray())!! }
            assertEquals(units.map { it.toList() }, (done + listOf(splitter.flush()!!)).map { it.toList() })
        }
        assertTrue(NalSplitter.isSetup(units[0]))
        assertFalse(NalSplitter.isSetup(units[2]))
    }

    @Test fun `a unit cut in half by a stall is reported`() {
        val splitter = NalSplitter()
        splitter.push(unit(0x65, 1, 2))
        splitter.flush()
        assertNull(splitter.push(byteArrayOf(3, 4, 5, 6)))
    }

    @Test fun `streaming continues after a pause between units`() {
        val splitter = NalSplitter()
        splitter.push(unit(0x65, 1))
        splitter.flush()
        assertEquals(1, splitter.push(unit(0x41, 2) + unit(0x41, 3))!!.size)
    }

    @Test fun `screen size prefers the override`() {
        val size = ScreenSize.parse("Physical size: 3840x2160\nOverride size: 1920x1080")
        assertEquals(ScreenSize(1920, 1080), size)
        assertEquals(ScreenSize(1280, 720), size!!.forVideo(1280))
        assertEquals(ScreenSize(576, 1280), ScreenSize(1080, 2400).forVideo(1280))
        assertNull(ScreenSize.parse("error"))
    }

    private fun activity(name: String, id: String, path: String, text: String = "null") = """
        |  Activity #0:
        |    ActivityInfo:
        |      name=$name.Main
        |      packageName=$name
        |      ApplicationInfo:
        |        name=$name.App
        |        packageName=$name
        |        labelRes=0x$id nonLocalizedLabel=$text icon=0x1 banner=0x0
        |        sourceDir=$path/base.apk
        |""".trimMargin()

    @Test fun `apps come from the TV with their real names`() {
        val list = "5 activities found:\n" + activity("com.example.zebra", "7f01", "/data/app/z") +
            activity("com.example.tools", "7f02", "/system/app") +
            activity("com.example.apple", "7f03", "/data/app/a") +
            activity("org.sample.tv", "0", "/data/app/s", "My App") +
            activity("bad;reboot", "7f04", "/data/app/b")
        val found = TvApp.parseList(list)
        assertEquals(listOf("Zebra", "Tools", "Apple", "My App"), found.map(TvApp::label))
        val wanted = "for a in com.example.zebra:7f01 com.example.tools:7f02 com.example.apple:7f03;"
        assertTrue(TvCommands.appNames(found).startsWith(wanted))
        val names = "com.example.zebra=Films = Fun\ncom.example.apple=@213 -> Radio\nnoise\n"
        val apps = TvApp.withNames(found, names)
        assertEquals(listOf("Films = Fun", "My App", "Radio", "Tools"), apps.map(TvApp::label))
        assertEquals(listOf(true, true, true, false), apps.map(TvApp::isSuggested))
        assertEquals("am start -n 'com.example.zebra/com.example.zebra.Main'", TvCommands.open(apps[0]))
    }

    @Test fun `a TV with only built-in apps shows them all`() {
        val tools = activity("com.example.tools", "7f02", "/system/app")
        assertTrue(TvApp.parseList(tools).single().isSuggested)
        assertEquals(emptyList<TvApp>(), TvApp.parseList("No activities found"))
    }

    @Test fun `a saved app list reads back the same`() {
        val apps = listOf(
            TvApp("com.example.video/.Main\$Home", "Films = Fun, 日本", isSuggested = true),
            TvApp("com.example.tools/com.example.Main", "", isSuggested = false),
        )
        assertEquals(apps, TvApp.load(TvApp.save(apps)))
        assertEquals(emptyList<TvApp>(), TvApp.load(""))
        val damaged = "junk\n'; reboot/.Main\ttrue\tBad\n" + TvApp.save(apps.take(1))
        assertEquals(apps.take(1), TvApp.load(damaged))
    }

    @Test fun `names cannot break the saved app list`() {
        val found = TvApp.parseList(activity("org.sample.tv", "0", "/data/app/s", "My\tApp"))
        assertEquals("My App", found.single().label)
        assertEquals("My App", TvApp.load(TvApp.save(found)).single().label)
    }

    @Test fun `only a real device ID identifies a TV`() {
        assertEquals("a1b2c3d4e5f60718", TvCommands.deviceId("a1b2c3d4e5f60718\n"))
        listOf("", "null\n", "0000000000000000", "cmd: not found").forEach { assertNull(TvCommands.deviceId(it)) }
    }

    @Test fun `app choices override the defaults and can be reversed`() {
        val video = TvApp("com.example.video/.Main", "Video", isSuggested = true)
        val tools = TvApp("com.example.tools/.Main", "Tools", isSuggested = false)
        val untouched = AppChoices()
        assertTrue(untouched.isShown(video))
        assertFalse(untouched.isShown(tools))
        val changed = untouched.with(video, false).with(tools, true)
        assertFalse(changed.isShown(video))
        assertTrue(changed.isShown(tools))
        assertTrue(changed.with(video, true).isShown(video))
    }

    @Test fun `apps move past hidden ones and new apps go last`() {
        fun app(name: String, isSuggested: Boolean = true) = TvApp("$name/.Main", name, isSuggested)
        val (a, hidden, b, c) = listOf(app("a"), app("hidden", false), app("b"), app("c"))
        val apps = listOf(a, hidden, b, c)
        val moved = AppChoices().move(apps, b, -1)
        assertEquals(listOf(b, hidden, a, c), moved.arrange(apps))
        assertEquals(moved, moved.move(apps, b, -1))
        assertEquals(moved, moved.move(apps, c, 1))
        val added = app("new")
        assertEquals(listOf(b, hidden, a, c, added), moved.arrange(listOf(added) + apps))
    }

    @Test fun `settings start with the defaults and change one at a time`() {
        val settings = Settings()
        assertTrue(settings.isOn(Toggle.LIVE_PICTURE))
        assertFalse(settings.isOn(Toggle.EXTRA_BUTTONS))
        val changed = settings.with(Toggle.EXTRA_BUTTONS, true).with(Toggle.VIBRATE, false)
        assertEquals(settings.on + Toggle.EXTRA_BUTTONS - Toggle.VIBRATE, changed.on)
        assertEquals(Toggle.entries.toSet(), (Toggle.PICTURE + Toggle.REMOTE + Toggle.APP).toSet())
    }

    @Test fun `every quality gives a size the encoder accepts`() {
        val sizes = Quality.entries.map { ScreenSize(1920, 1080).forVideo(it.longSide) }
        assertEquals(listOf(ScreenSize(848, 480), ScreenSize(1280, 720), ScreenSize(1920, 1080)), sizes)
    }

    @Test fun `a slow TV skips to the newest drag position and still ends the drag`() {
        val tasks = ArrayDeque<Runnable>()
        val sent = mutableListOf<String>()
        val drag = LiveDrag(tasks::add) { sent.add(it.removePrefix("input motionevent ")) }
        drag.start(0, 0)
        (1..5).forEach { drag.move(it, it) }
        tasks.removeFirst().run()
        tasks.removeFirst().run()
        drag.move(6, 6)
        drag.end(6, 6)
        while (tasks.isNotEmpty()) tasks.removeFirst().run()
        assertEquals(listOf("DOWN 0 0", "MOVE 5 5", "MOVE 6 6", "UP 6 6"), sent)
    }

    private fun sentWhenFailing(action: String): List<String> {
        val sent = mutableListOf<String>()
        val drag = LiveDrag(Runnable::run) { command ->
            sent += command.split(' ')[2]
            action !in command
        }
        drag.start(0, 0)
        drag.move(1, 1)
        drag.move(2, 2)
        drag.end(2, 2)
        return sent
    }

    @Test fun `a drag that never started sends nothing more`() {
        assertEquals(listOf("DOWN"), sentWhenFailing("DOWN"))
    }

    @Test fun `a drag still lifts the finger after a move fails`() {
        assertEquals(listOf("DOWN", "MOVE", "UP"), sentWhenFailing("MOVE"))
    }
}
