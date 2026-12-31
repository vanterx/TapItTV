package com.tvtap.remote

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Layout of uncompressed `screencap` output: width, height and pixel format, then the pixels.
 * The header length varies by Android version, so it is worked out from the total size.
 */
data class RawFrame(val width: Int, val height: Int, val pixelOffset: Int) {
    companion object {
        private const val RGBA_8888 = 1
        private const val BYTES_PER_PIXEL = 4
        private const val MIN_HEADER = 12
        private const val MAX_HEADER = 16
        private const val MAX_SIDE = 8192

        /** Returns null if the data is incomplete or in a format this app cannot show. */
        fun parse(data: ByteArray): RawFrame? {
            if (data.size < MIN_HEADER) return null
            val header = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val width = header.getInt()
            val height = header.getInt()
            val format = header.getInt()
            if (width !in 1..MAX_SIDE || height !in 1..MAX_SIDE || format != RGBA_8888) return null
            val offset = data.size - width * height * BYTES_PER_PIXEL
            return if (offset in MIN_HEADER..MAX_HEADER) RawFrame(width, height, offset) else null
        }
    }
}
