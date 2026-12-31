package com.tvtap.remote

import android.media.MediaCodec
import android.media.MediaFormat
import android.util.Log
import android.view.Surface
import dadb.Dadb
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Plays the TV's screen as live video. Android ends each recording after three minutes, so this
 * starts another whenever one ends. If video does not work, [onUnavailable] is called once, with true
 * if the TV itself refused. There is no retry, because each refusal can crash the TV's video service.
 */
class LiveVideo(
    private val openLink: () -> Dadb,
    private val size: ScreenSize,
    private val bitRate: Int,
    private val surface: Surface,
    private val onPlaying: () -> Unit,
    private val onUnavailable: (isRefused: Boolean) -> Unit,
) {
    private class Chunk(val data: ByteArray, val length: Int)

    @Volatile private var isStopped = false
    @Volatile private var link: Dadb? = null
    @Volatile private var isRefused = false
    private val worker = thread(name = "video", start = false) { run() }

    fun start() = worker.start()

    /** Waits briefly for the decoder to let go of the surface, which may be about to go away. */
    fun stop() {
        isStopped = true
        link?.let { thread(name = "video-close") { it.close() } }
        worker.join(STOP_WAIT_MS)
    }

    private fun run() {
        var frames = 1
        while (!isStopped && frames > 0) {
            settle()
            if (isStopped) return
            isRefused = false
            frames = try {
                playOnce()
            } catch (e: Exception) {
                if (!isStopped) Log.w(TAG, "Video stream ended", e)
                0
            }
        }
        if (!isStopped) onUnavailable(isRefused)
    }

    /** Lets quick changes, such as flipping through settings, finish before asking the TV to record. */
    private fun settle() {
        val end = System.nanoTime() + SETTLE_NS
        while (!isStopped && System.nanoTime() < end) Thread.sleep(POLL_MS)
    }

    /** Plays one recording to its end and returns how many frames were shown. */
    private fun playOnce(): Int {
        val connection = openLink().also { link = it }
        val codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val isDone = AtomicBoolean(false)
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, size.width, size.height)
            format.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
            codec.configure(format, surface, null, 0)
            codec.start()
            val chunks = LinkedBlockingQueue<Chunk>()
            thread(name = "video-read") { read(connection, chunks, isDone) }
            return Playback(codec).play(chunks)
        } finally {
            isDone.set(true)
            codec.release()
            connection.close()
        }
    }

    private fun read(connection: Dadb, chunks: LinkedBlockingQueue<Chunk>, isDone: AtomicBoolean) {
        try {
            connection.open("exec:" + TvCommands.video(size, bitRate)).use { stream ->
                var hasData = false
                while (!isStopped && !isDone.get()) {
                    val data = ByteArray(CHUNK_SIZE)
                    val count = stream.source.read(data)
                    if (count < 0) {
                        isRefused = !hasData
                        break
                    }
                    hasData = true
                    chunks.put(Chunk(data, count))
                }
            }
        } catch (e: Exception) {
            // Expected when the link is closed to stop playback; otherwise run() tries again.
            if (!isStopped && !isDone.get()) Log.w(TAG, "Video read failed", e)
        } finally {
            connection.close() // Playback may have ended while this was still connecting.
            chunks.put(END)
        }
    }

    private inner class Playback(private val codec: MediaCodec) {
        private val info = MediaCodec.BufferInfo()
        private val splitter = NalSplitter()
        private var frames = 0

        fun play(chunks: LinkedBlockingQueue<Chunk>): Int {
            var lastData = System.nanoTime()
            while (!isStopped) {
                val chunk = chunks.poll(POLL_MS, TimeUnit.MILLISECONDS)
                if (chunk === END) break
                if (chunk != null) {
                    lastData = System.nanoTime()
                    // Null means a unit was cut in half, so start a fresh recording.
                    val units = splitter.push(chunk.data, chunk.length) ?: break
                    units.forEach(::queue)
                } else if (System.nanoTime() - lastData > QUIET_NS) {
                    splitter.flush()?.let(::queue)
                }
                showReady()
            }
            return frames
        }

        private fun queue(unit: ByteArray) {
            var index = codec.dequeueInputBuffer(CODEC_WAIT_US)
            while (index < 0) {
                if (isStopped) return
                showReady()
                index = codec.dequeueInputBuffer(CODEC_WAIT_US)
            }
            val input = codec.getInputBuffer(index) ?: return
            input.put(unit)
            val flags = if (NalSplitter.isSetup(unit)) MediaCodec.BUFFER_FLAG_CODEC_CONFIG else 0
            codec.queueInputBuffer(index, 0, unit.size, System.nanoTime() / 1000, flags)
        }

        private fun showReady() {
            while (true) {
                val index = codec.dequeueOutputBuffer(info, 0)
                if (index == MediaCodec.INFO_TRY_AGAIN_LATER) return
                if (index < 0) continue // Format details, not a picture.
                codec.releaseOutputBuffer(index, true)
                if (frames++ == 0) onPlaying()
            }
        }
    }

    private companion object {
        const val TAG = "LiveVideo"
        const val SETTLE_NS = 300_000_000L
        const val CHUNK_SIZE = 64 * 1024
        const val POLL_MS = 15L
        const val QUIET_NS = 120_000_000L
        const val CODEC_WAIT_US = 10_000L
        const val STOP_WAIT_MS = 500L
        val END = Chunk(ByteArray(0), 0)
    }
}
