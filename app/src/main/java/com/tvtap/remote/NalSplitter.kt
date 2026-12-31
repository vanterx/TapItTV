package com.tvtap.remote

/**
 * Cuts a raw H.264 stream into the units a decoder needs.
 *
 * A unit normally ends where the next begins, so on a still screen the newest one would wait
 * indefinitely. [flush] releases it after a pause. If that pause was really a network stall in the
 * middle of a unit, [push] reports it so the stream can be restarted cleanly.
 */
class NalSplitter {
    private var buffer = ByteArray(INITIAL_SIZE)
    private var size = 0
    private var scanFrom = PREFIX
    private var hasFlushed = false

    /** Returns the completed units, or null if an earlier [flush] cut a unit in half. */
    fun push(data: ByteArray, length: Int = data.size): List<ByteArray>? {
        append(data, length)
        if (size < PREFIX) return emptyList()
        if (hasFlushed && !isStart(0)) return null
        hasFlushed = false
        return takeCompleted()
    }

    fun flush(): ByteArray? {
        if (size <= PREFIX || !isStart(0)) return null
        val unit = buffer.copyOf(size)
        size = 0
        scanFrom = PREFIX
        hasFlushed = true
        return unit
    }

    private fun append(data: ByteArray, length: Int) {
        if (size + length > buffer.size) buffer = buffer.copyOf(maxOf(buffer.size * 2, size + length))
        data.copyInto(buffer, size, 0, length)
        size += length
    }

    private fun takeCompleted(): List<ByteArray> {
        val units = mutableListOf<ByteArray>()
        var start = 0
        var i = scanFrom
        while (i + PREFIX <= size) {
            if (isStart(i)) {
                units += buffer.copyOfRange(start, i)
                start = i
                i += PREFIX
            } else {
                i++
            }
        }
        buffer.copyInto(buffer, 0, start, size)
        size -= start
        scanFrom = maxOf(PREFIX, i - start)
        return units
    }

    private fun isStart(i: Int) =
        buffer[i] == ZERO && buffer[i + 1] == ZERO && buffer[i + 2] == ZERO && buffer[i + 3] == ONE

    companion object {
        private const val PREFIX = 4
        private const val INITIAL_SIZE = 256 * 1024
        private const val ZERO: Byte = 0
        private const val ONE: Byte = 1
        private const val TYPE_MASK = 0x1F
        private val SETUP_TYPES = setOf(7, 8)

        /** Setup units describe the video; they are not pictures. */
        fun isSetup(unit: ByteArray) = (unit[PREFIX].toInt() and TYPE_MASK) in SETUP_TYPES
    }
}
