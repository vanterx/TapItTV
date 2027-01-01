package com.tvtap.remote

/** Builds the shell commands sent to the TV. */
object TvCommands {
    const val LIST_APPS = "cmd package query-activities " +
        "-a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER"
    /** Made at random when the TV is set up. Cheap TV boxes can share a serial number, so don't use that. */
    const val DEVICE_ID = "settings get secure android_id"
    const val WAKEFULNESS = "dumpsys power | grep mWakefulness="
    private val REAL_ID = Regex("(?!0+$)[0-9a-f]{8,16}")
    private const val LONG_PRESS_MS = 800

    /** What developers usually call the text that holds an app's name. */
    private const val NAME_KEYS = "app_name application_name application_name_tv app_label"

    fun tap(x: Int, y: Int) = "input tap $x $y"

    fun longPress(x: Int, y: Int) = "input swipe $x $y $x $y $LONG_PRESS_MS"

    /** One step of a drag; [action] is DOWN, MOVE or UP. */
    fun touch(action: String, x: Int, y: Int) = "input motionevent $action $x $y"

    /**
     * Prints `package=name` for each app whose name the TV can look up. It cannot search by number, so
     * this tries the usual keys and accepts one only if its number matches: some apps keep other text
     * under them. TVs without this command print nothing.
     */
    fun appNames(apps: List<TvApp>): String {
        val wanted = apps.filter { it.nameId != null }.joinToString(" ") { "${it.packageName}:${it.nameId}" }
        return "for a in $wanted; do p=\${a%:*}; for k in $NAME_KEYS; do " +
            "o=\$(cmd overlay lookup --verbose \$p \$p:string/\$k 2>/dev/null); case \"\$o\" in " +
            "\"Resolution for 0x\${a#*:} \"*) echo \"\$p=\$(echo \"\$o\" | tail -n 1)\"; break;; esac; done; done"
    }

    /** Quoted so the shell does not expand the `$` in nested class names. */
    fun open(app: TvApp) = "am start -n '${app.component}'"

    /**
     * Some TVs' video services crash, and stay broken until a restart, if two recordings overlap. So
     * this waits for any other recording to end, and prints BUSY instead of starting if it does not.
     */
    fun video(size: ScreenSize, bitRate: Int) =
        "i=0; while pgrep -x screenrecord >/dev/null; do i=\$((i+1)); " +
            "[ \$i -gt 100 ] && { echo BUSY; exit; }; sleep 0.1; done; " +
            "exec screenrecord --output-format=h264 --size ${size.width}x${size.height} --bit-rate $bitRate -"

    fun key(name: String) = "input keyevent KEYCODE_$name"

    fun longKey(name: String) = "input keyevent --longpress KEYCODE_$name"

    /** Reads the output of [DEVICE_ID]; null if the TV has none. */
    fun deviceId(output: String) = output.trim().takeIf(REAL_ID::matches)

    /** Reads the output of [WAKEFULNESS]. A screen saver counts as awake, because it has a picture. */
    fun isAsleep(output: String) = "=Asleep" in output || "=Dozing" in output

    /**
     * Android's `input text` only accepts printable ASCII; returns null for anything else. It also
     * reads `%s` as a space, so a typed `%s` is sent as two pieces.
     */
    fun text(value: String): String? {
        if (value.isEmpty() || value.any { it !in ' '..'~' }) return null
        return value.replace("%s", "%\u0000s").split('\u0000').joinToString(" && ") { piece ->
            "input text '${piece.replace("'", "'\\''").replace(" ", "%s")}'"
        }
    }

    /** Types [value], if there is any, then presses Enter. Null if [value] cannot be typed. */
    fun textThenEnter(value: String): String? {
        val enter = key("ENTER")
        return if (value.isEmpty()) enter else text(value)?.let { "$it && $enter" }
    }
}
