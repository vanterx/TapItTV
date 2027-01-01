package com.tvtap.remote

/**
 * An app installed on the TV. The list and the names come from the TV itself, so don't name apps in
 * this code. Suggested apps are shown unless the user turns them off.
 */
data class TvApp(
    val component: String,
    val label: String,
    val isSuggested: Boolean,
    /** The hex number of the text that holds the app's real name, if it has one. */
    val nameId: String? = null,
) {
    val packageName get() = component.substringBefore('/')

    companion object {
        private val ACTIVITY = Regex("""(?m)^\s*Activity #\d+:""")
        private val NAME = Regex("""(?m)^\s*name=([A-Za-z0-9_.$]+)\s*$""")
        private val PACKAGE = Regex("""(?m)^\s*packageName=([A-Za-z0-9_.]+)\s*$""")
        private val LABEL = Regex("""(?m)^\s*labelRes=0x([0-9a-f]+) nonLocalizedLabel=(.*?) icon=""")
        private val REFERENCE = Regex("""^@\d+ -> """)
        private val GENERIC_PARTS =
            setOf("com", "app", "tv", "android", "androidtv", "one", "in", "org", "net", "co")
        private val COMPONENT = Regex("""[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+""")
        private val BREAKS = Regex("""[\t\r\n]+""")
        private const val MAX_LABEL = 40

        /** The one exception: every Android TV has it, and it hides its name from the lookup. */
        private const val STORE = "com.android.vending"

        /** Reads the output of [TvCommands.LIST_APPS]. Names are guesses until [withNames]. */
        fun parseList(output: String): List<TvApp> {
            val apps = output.split(ACTIVITY).drop(1).mapNotNull(::parse).distinctBy(TvApp::packageName)
            // Before its first updates, a TV may have only built-in apps. Showing all beats showing none.
            return if (apps.any(TvApp::isSuggested)) apps else apps.map { it.copy(isSuggested = true) }
        }

        private fun parse(activity: String): TvApp? {
            val name = NAME.find(activity)?.groupValues?.get(1) ?: return null
            val packageName = PACKAGE.find(activity)?.groupValues?.get(1) ?: return null
            // The activity's own label comes first, then the app's, which is what the TV shows too.
            val labels = LABEL.findAll(activity).map { it.groupValues[1] to it.groupValues[2] }
            val (id, text) = labels.firstOrNull { (id, text) -> id != "0" || text != "null" } ?: ("0" to "null")
            return TvApp(
                component = "$packageName/$name",
                label = if (text == "null") guessName(packageName) else tidy(text),
                // Apps someone installed, or that the store keeps updated, rather than the TV's own tools.
                isSuggested = "sourceDir=/data/" in activity,
                nameId = id.takeIf { it != "0" && text == "null" },
            )
        }

        /** Applies the output of [TvCommands.appNames], one `package=name` per line, and sorts by name. */
        fun withNames(apps: List<TvApp>, output: String): List<TvApp> {
            val names = output.lineSequence().filter { '=' in it }
                .associate { it.substringBefore('=') to tidy(it.substringAfter('=').replace(REFERENCE, "")) }
            return apps
                .map { app -> names[app.packageName]?.ifEmpty { null }?.let { app.copy(label = it) } ?: app }
                .sortedWith(compareBy({ !it.isSuggested }, { it.label.lowercase() }))
        }

        /** One app per line, for [load]. [nameId] is left out, as it is only for looking up the name. */
        fun save(apps: List<TvApp>) =
            apps.joinToString("\n") { "${it.component}\t${it.isSuggested}\t${it.label}" }

        /** Skips lines it cannot read. */
        fun load(saved: String): List<TvApp> = saved.lines().mapNotNull { line ->
            val (component, isSuggested, label) = line.split('\t').takeIf { it.size == 3 } ?: return@mapNotNull null
            if (COMPONENT.matches(component)) TvApp(component, label, isSuggested.toBoolean()) else null
        }

        private fun tidy(name: String) = name.replace(BREAKS, " ").trim().take(MAX_LABEL)

        private fun guessName(packageName: String) =
            if (packageName == STORE) "Play Store" else (packageName.split('.').lastOrNull { it !in GENERIC_PARTS } ?: packageName)
                .replaceFirstChar(Char::uppercase)
    }
}
