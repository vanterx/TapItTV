package com.tvtap.remote

data class TvAddress(val host: String, val port: Int = DEFAULT_PORT) {
    override fun toString() = if (port == DEFAULT_PORT) host else "$host:$port"

    companion object {
        const val DEFAULT_PORT = 5555
        private val IPV4 = Regex("""(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})(?::(\d{1,5}))?""")

        fun parse(input: String): TvAddress? {
            val parts = IPV4.matchEntire(input.trim())?.groupValues ?: return null
            if (parts.subList(1, 5).any { it.toInt() > 255 }) return null
            val port = parts[5].ifEmpty { "$DEFAULT_PORT" }.toInt()
            if (port !in 1..65535) return null
            return TvAddress(input.trim().substringBefore(':'), port)
        }
    }
}
