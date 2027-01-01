package com.tvtap.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dadb.AdbKeyPair
import dadb.Dadb
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

/** The TV answered, but could not do what was asked. The message is the TV's own, so don't show it. */
class RefusedException(tvOutput: String) : IOException(tvOutput)

/** One ADB connection to the TV. All calls block, so use a background thread. */
class TvSession private constructor(
    private val adb: Dadb,
    val model: String,
    val screen: ScreenSize,
    /** Changes whenever the TV restarts. */
    val bootId: String,
    /** Stays the same until the TV is reset. Null if it has none. */
    val deviceId: String?,
) : AutoCloseable {
    @Volatile private var isClosed = false

    fun send(command: String) {
        val result = failAsIo { adb.shell(command) }
        if (result.exitCode != 0) throw RefusedException(result.allOutput.trim())
    }

    fun apps(): List<TvApp> {
        val apps = TvApp.parseList(failAsIo { adb.shell(TvCommands.LIST_APPS) }.output)
        return TvApp.withNames(apps, failAsIo { adb.shell(TvCommands.appNames(apps)) }.output)
    }

    fun isAsleep() = TvCommands.isAsleep(failAsIo { adb.shell(TvCommands.WAKEFULNESS) }.output)

    /** Throws if the TV has stopped answering. */
    fun ping() {
        failAsIo { adb.shell("true") }
    }

    /**
     * Uses raw pixels because PNG compression takes seconds on a TV's processor. Throws
     * [RefusedException] if the TV will not show its screen, as when an app such as Netflix hides it.
     */
    fun screenshot(): Bitmap {
        val raw = capture("screencap")
        if (raw.isEmpty()) throw RefusedException("No picture")
        val frame = RawFrame.parse(raw) ?: return compressedScreenshot()
        val pixels = ByteBuffer.wrap(raw, frame.pixelOffset, raw.size - frame.pixelOffset).slice()
        return Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888)
            .apply { copyPixelsFromBuffer(pixels) }
    }

    private fun compressedScreenshot(): Bitmap {
        val png = capture("screencap -p")
        return BitmapFactory.decodeByteArray(png, 0, png.size)
            ?: throw IOException("The TV did not return a picture")
    }

    private fun capture(command: String): ByteArray =
        failAsIo { adb.open("exec:$command").use { it.source.readByteArray() } }

    override fun close() {
        isClosed = true
        adb.close()
    }

    /**
     * The library reconnects if it is used after being closed, so a command still waiting when the
     * user switches TVs would reach the old one. This refuses instead. Closing mid-call makes the
     * library throw IllegalStateException, which is reported as IOException like other failures.
     */
    private inline fun <T> failAsIo(block: () -> T): T {
        if (isClosed) throw IOException("Connection closed")
        try {
            return block()
        } catch (e: IllegalStateException) {
            throw IOException("Connection closed", e)
        } finally {
            if (isClosed) adb.close()
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 5_000

        fun open(address: TvAddress, keyDir: File, replyTimeoutMs: Int): TvSession {
            val adb = Dadb.create(
                address.host, address.port, loadKey(keyDir), CONNECT_TIMEOUT_MS, replyTimeoutMs, true,
            )
            try {
                val model = adb.shell("getprop ro.product.model").output.trim()
                val screen = ScreenSize.parse(adb.shell("wm size").output)
                    ?: throw IOException("The TV did not report its screen size")
                val bootId = adb.shell("cat /proc/sys/kernel/random/boot_id").output.trim()
                val deviceId = TvCommands.deviceId(adb.shell(TvCommands.DEVICE_ID).output)
                return TvSession(adb, model, screen, bootId, deviceId)
            } catch (e: Exception) {
                adb.close()
                throw e
            }
        }

        /**
         * Video gets its own connection. It has no reply timeout, because a still screen sends
         * nothing, and closing it is what stops the recording.
         */
        fun openVideoLink(address: TvAddress, keyDir: File): Dadb =
            Dadb.create(address.host, address.port, loadKey(keyDir), CONNECT_TIMEOUT_MS, 0, true)

        /** The TV remembers this key, so it must stay the same between runs. */
        @Synchronized
        private fun loadKey(dir: File): AdbKeyPair {
            val private = File(dir, "adbkey")
            val public = File(dir, "adbkey.pub")
            if (!private.exists() || !public.exists()) AdbKeyPair.generate(private, public)
            return AdbKeyPair.read(private, public)
        }
    }
}
