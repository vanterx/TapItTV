package com.tvtap.remote

/** A release number such as 1.2 or 1.2.1. */
data class AppVersion(private val parts: List<Int>) : Comparable<AppVersion> {
    /** Built only from the checked number, so nothing a server sends can change where this points. */
    val download get() = "$RELEASES/download/v$this/TapItTV-v$this.apk"

    override fun toString() = parts.joinToString(".")

    override fun compareTo(other: AppVersion): Int {
        val length = maxOf(parts.size, other.parts.size)
        return (0 until length).map { part(it).compareTo(other.part(it)) }.firstOrNull { it != 0 } ?: 0
    }

    private fun part(index: Int) = parts.getOrElse(index) { 0 }

    companion object {
        const val RELEASES = "https://github.com/vanterx/TapItTV/releases"
        private val NUMBER = Regex("""\d{1,4}(\.\d{1,4}){1,3}""")

        fun parse(text: String) =
            if (NUMBER.matches(text)) AppVersion(text.split('.').map(String::toInt)) else null

        /** GitHub answers a request for the latest release with the address of that release. */
        fun fromReleaseAddress(address: String?): AppVersion? =
            address?.takeIf { it.startsWith("$RELEASES/tag/v") }?.substringAfterLast("/v")?.let(::parse)
    }
}
