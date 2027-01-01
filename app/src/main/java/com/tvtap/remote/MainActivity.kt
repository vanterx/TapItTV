package com.tvtap.remote

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.tvtap.remote.TurnLock.Pose
import com.tvtap.remote.TvLink.State
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private val inputs = Executors.newSingleThreadExecutor()
    private val pendingInputs = AtomicInteger()
    private val prefs by lazy { getSharedPreferences("tv", MODE_PRIVATE) }
    private val connector by lazy { TvConnector(this, ::onState) }
    private val updates by lazy { Updates(this, prefs) }
    private val stage by lazy { Stage(this) }
    private val badge by lazy { ConnectionBadge(this) }
    private val turnLock by lazy { TurnLock(this) }
    private val hint by lazy { PictureHint(findViewById(R.id.picture_hint), prefs) }

    private lateinit var status: TextView
    private lateinit var screen: TvScreenView
    private lateinit var applied: Settings
    private val blank = BlankPicture(main, ::explainBlank)
    private var isPictureBlack = false
    private var surface: Surface? = null
    private var video: LiveVideo? = null

    /** Goes up whenever the picture restarts or stops, so older work knows to give up. */
    @Volatile private var pictureRun = 0
    private var appButtons = emptyList<TvApp>()
    private var settings: SettingsScreen? = null
    private var lastToast: Toast? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.main)
        Splash.play(this)
        status = findViewById(R.id.status)
        status.maxWidth = nameWidth()
        screen = findViewById(R.id.screen)
        screen.onCommand = ::send
        screen.onDragStart = ::startDrag
        screen.onSurface = ::onSurface
        screen.onZoom = { isZoomed ->
            stage.showZoomReset(isZoomed)
            if (isZoomed) hint.finish()
        }
        screen.onAim = hint::finish
        screen.onBlack = ::onBlackPicture
        KEYS.forEach { (id, key) -> onPress(id) { send(TvCommands.key(key)) } }
        HELD_KEYS.forEach { (id, key) -> onPressOrHold(id, key) }
        OK_BUTTONS.forEach(::onHoldOk)
        onPress(R.id.wake_tv) { send(TvCommands.key("WAKEUP")) }
        onPress(R.id.type) { askForText() }
        onPress(R.id.tv_name) { chooseTv() }
        onPress(R.id.connection) { connector.toggle() }
        onPress(R.id.settings) { openSettings() }
        onPress(R.id.zoom_reset) { screen.resetZoom() }
        onPress(R.id.fullscreen) { enterFullscreen() }
        onPress(R.id.exit_fullscreen) { leaveFullscreen() }
        onPress(R.id.toggle_controls) { stage.toggleControls() }
        onPress(R.id.pad_dot) { stage.setPadMinimized(false) }
        onPress(R.id.pad_minimize) { stage.setPadMinimized(true) }
        onPress(R.id.pad_more) { stage.showFullRemote() }
        stage.arrange(resources.configuration)
        apply(Settings.load(prefs))
        if (savedInstanceState == null && applied.isOn(Toggle.START_FULLSCREEN) &&
            applied.isOn(Toggle.LIVE_PICTURE)
        ) enterFullscreen()
    }

    override fun onStart() {
        super.onStart()
        turnLock.resume()
        connector.start()
        showUpdateHint()
        if (applied.isOn(Toggle.CHECK_UPDATES)) updates.checkIfDue(::showUpdateHint)
    }

    override fun onStop() {
        super.onStop()
        main.removeCallbacksAndMessages(null)
        turnLock.pause()
        connector.stop()
        badge.rest()
    }

    override fun onDestroy() {
        super.onDestroy()
        settings?.dismiss()
        inputs.shutdownNow()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        stage.arrange(newConfig)
    }

    @Deprecated("The manifest opts out of predictive back, so this is still called")
    override fun onBackPressed() {
        if (stage.closeFullRemote()) return
        @Suppress("DEPRECATION")
        if (stage.isFullscreen) leaveFullscreen() else super.onBackPressed()
    }

    override fun onUserInteraction() = stage.brighten()

    private fun enterFullscreen() {
        turnLock.turn(Pose.SIDEWAYS)
    }

    private fun leaveFullscreen() {
        turnLock.turn(Pose.UPRIGHT)
    }

    /** The phone's volume buttons change the TV's volume. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val key = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> "VOLUME_UP"
            KeyEvent.KEYCODE_VOLUME_DOWN -> "VOLUME_DOWN"
            else -> null
        }
        if (key == null || connector.session == null || !applied.isOn(Toggle.VOLUME_KEYS)) return super.onKeyDown(keyCode, event)
        sendHeld(key, isRepeat = event.repeatCount > 0)
        return true
    }

    private fun onPress(id: Int, action: () -> Unit) = onPress(findViewById<View>(id), action)

    private fun onPress(view: View, action: () -> Unit) = view.setOnClickListener {
        buzz(it)
        action()
    }

    private fun onPressOrHold(id: Int, key: String) = findViewById<View>(id).run {
        onTapOrHold { isRepeat ->
            if (!isRepeat) buzz(this)
            sendHeld(key, isRepeat)
        }
    }

    /** TV apps often open more choices this way. */
    private fun onHoldOk(id: Int) = findViewById<View>(id).setOnLongClickListener {
        send(TvCommands.longKey("DPAD_CENTER"))
        true
    }

    private fun buzz(view: View) {
        if (applied.isOn(Toggle.VIBRATE)) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    // --- Settings ---

    private fun openSettings() {
        settings = SettingsScreen(this, prefs, connector, updates) {
            showUpdateHint()
            (connector.state as? State.Online)?.let { status.text = connector.current?.label }
            showApps()
            onSettingsChanged()
        }.also { it.show() }
        connector.session?.let(::refreshApps) // The TV may have gained or lost some since it connected.
    }

    /** Colours the settings button when there is a newer version to get. */
    private fun showUpdateHint() = findViewById<ImageButton>(R.id.settings).run {
        val hasUpdate = updates.available != null
        imageTintList = if (hasUpdate) ColorStateList.valueOf(getColor(R.color.accent)) else null
        contentDescription = getString(if (hasUpdate) R.string.settings_with_update else R.string.settings)
    }

    private fun onSettingsChanged() {
        val before = applied
        apply(Settings.load(prefs))
        val isSamePicture = before.quality == applied.quality &&
            before.isOn(Toggle.LIVE_PICTURE) == applied.isOn(Toggle.LIVE_PICTURE)
        if (isSamePicture) return
        connector.current?.refusedBoot = null // Changing the picture is how to ask for another try.
        (connector.state as? State.Online)?.let(::restartPicture)
    }

    private fun apply(next: Settings) {
        applied = next
        val hasPicture = next.isOn(Toggle.LIVE_PICTURE)
        screen.isHapticFeedbackEnabled = next.isOn(Toggle.VIBRATE)
        (HELD_KEYS.keys + OK_BUTTONS).forEach { findViewById<View>(it).isHapticFeedbackEnabled = next.isOn(Toggle.VIBRATE) }
        stage.setPicture(hasPicture)
        findViewById<View>(R.id.fullscreen).visibility = if (hasPicture) View.VISIBLE else View.GONE
        findViewById<View>(R.id.extra_buttons).visibility =
            if (next.isOn(Toggle.EXTRA_BUTTONS)) View.VISIBLE else View.GONE
        stage.place()
        val awake = if (next.isOn(Toggle.KEEP_AWAKE)) WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON else 0
        window.setFlags(awake, WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    // --- Connection state ---

    private fun onState(state: State) {
        stopVideo()
        badge.show(state)
        stage.setRemoteReady(state is State.Online)
        showApps()
        settings?.refreshApps()
        hint.hide()
        val guide = guideFor(state)
        guide?.let(::fillGuide)
        stage.setGuide(guide != null)
        if (state is State.Online) return showOnline(state)
        screen.showNothing()
        val name = connector.current?.label
        // Retrying an unapproved TV passes through several states, so the words would flicker.
        val shown = if (connector.isUnreachable) State.Reconnecting else state
        val (title, help) = when (shown) {
            State.AwaitingApproval -> R.string.awaiting_approval to getString(R.string.approval_help)
            State.NotApproved -> R.string.not_approved to null
            State.Connecting -> R.string.connecting to name
            State.Reconnecting -> R.string.reconnecting to name
            State.Disconnected -> R.string.disconnected to null
            else -> (if (guide?.primary == Guide.Action.CHOOSE) R.string.choose_tv else R.string.searching) to name
        }
        status.setText(title)
        stage.showMessage(if (guide == null) help else null)
    }

    private fun guideFor(state: State): Guide? {
        val current = connector.current
        val hasOthers = connector.unsaved.isNotEmpty() || connector.saved.any { it != current }
        return Guide.of(state, current != null, hasOthers, connector.isOverdue, connector.isUnreachable)
    }

    private fun fillGuide(guide: Guide) {
        val title = getString(guide.title, connector.current?.label)
        findViewById<TextView>(R.id.guide_title).run { if (text.toString() != title) text = title } // Announced once.
        findViewById<TextView>(R.id.guide_help).run {
            text = guide.help?.let(::getString)
            visibility = if (guide.help == null) View.GONE else View.VISIBLE
        }
        fillGuideButton(R.id.guide_primary, guide.primary)
        fillGuideButton(R.id.guide_secondary, guide.secondary)
    }

    private fun fillGuideButton(id: Int, action: Guide.Action) {
        findViewById<TextView>(id).setText(action.label)
        onPress(id) {
            when (action) {
                Guide.Action.CONNECT, Guide.Action.ASK_AGAIN -> connector.current?.let(connector::connect)
                Guide.Action.CHOOSE -> chooseTv()
                Guide.Action.ENTER_ADDRESS -> askForAddress()
                Guide.Action.SET_UP -> openSetUpSteps()
            }
        }
    }

    private fun openSetUpSteps() = try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SET_UP_STEPS)))
    } catch (_: ActivityNotFoundException) {
        toast(getString(R.string.no_browser))
    }

    /** Leaves room for the buttons beside the TV's name on narrow phones. */
    private fun nameWidth(): Int {
        val free = resources.configuration.smallestScreenWidthDp - TOP_BAR_BUTTONS_DP
        return (minOf(free, MAX_NAME_DP) * resources.displayMetrics.density).toInt()
    }

    private fun showOnline(online: State.Online) {
        status.text = connector.current?.label
        screen.setTvSize(online.session.screen)
        restartPicture(online)
        refreshApps(online.session)
    }

    private fun refreshApps(session: TvSession) {
        thread(name = "apps") {
            val installed = try {
                session.apps()
            } catch (_: IOException) {
                return@thread // The link's own check notices a lost connection.
            }
            main.post { if (connector.session === session) saveApps(installed) }
        }
    }

    private fun saveApps(installed: List<TvApp>) {
        if (installed.isEmpty()) return // The TV could not say, so keep what is known.
        connector.current?.apps = installed
        showApps()
        settings?.refreshApps()
    }

    // --- Picture ---

    private fun onSurface(next: Surface?) {
        stopVideo()
        surface?.release()
        surface = next
        (connector.state as? State.Online)?.let(::startVideo)
    }

    private fun startVideo(online: State.Online) {
        val target = surface ?: return
        if (!applied.isOn(Toggle.LIVE_PICTURE)) return
        val run = ++pictureRun
        fun startStills() = thread(name = "stills") { showStills(online.session, run) }
        if (connector.current?.refusedBoot == online.session.bootId) {
            startStills()
            return
        }
        fun ifCurrent(action: () -> Unit) = main.post { if (run == pictureRun) action() }
        video = LiveVideo(
            openLink = { TvSession.openVideoLink(online.address, filesDir) },
            size = online.session.screen.forVideo(applied.quality.longSide),
            bitRate = applied.quality.bitRate,
            surface = target,
            onPlaying = {
                ifCurrent {
                    screen.showVideo()
                    if (screen.isBlack) return@ifCurrent // Playing again, but still hidden.
                    blank.stop()
                    stage.showMessage(null)
                    hint.showIfNew()
                }
            },
            onUnavailable = { isRefused ->
                ifCurrent {
                    if (isRefused) onVideoRefused(online.session)
                    startStills()
                }
            },
        ).also { it.start() }
    }

    /** Apps such as Netflix hide their picture, which looks like a fault unless it is explained. */
    private fun onBlackPicture(isBlack: Boolean) {
        if (isBlack && isPictureBlack) return
        isPictureBlack = isBlack
        if (isBlack) {
            hint.hide()
            connector.session?.let(blank::start)
        } else {
            blank.stop()
            stage.showMessage(null)
            stage.lendPad(false)
        }
    }

    private fun explainBlank(isAsleep: Boolean) {
        val reason = when {
            isAsleep -> R.string.tv_asleep
            isPictureBlack -> R.string.picture_hidden
            else -> R.string.loading_picture
        }
        stage.showMessage(getString(reason), canWake = isAsleep)
        stage.lendPad(isPictureBlack && !isAsleep)
    }

    /** Remembered until the TV restarts, because asking again can disturb what it is playing. */
    private fun onVideoRefused(session: TvSession) {
        connector.current?.refusedBoot = session.bootId
        Toast.makeText(this, R.string.video_refused, Toast.LENGTH_LONG).show()
    }

    private fun restartPicture(online: State.Online) {
        stopVideo()
        screen.showNothing()
        val isOn = applied.isOn(Toggle.LIVE_PICTURE)
        stage.showMessage(if (isOn) getString(R.string.loading_picture) else null)
        startVideo(online)
        if (isOn) blank.start(online.session, SLOW_START_MS)
    }

    private fun stopVideo() {
        pictureRun++
        blank.stop()
        isPictureBlack = false
        stage.lendPad(false)
        video?.stop()
        video = null
    }

    /** Fallback for TVs that cannot stream: a new picture every second or so. */
    private fun showStills(session: TvSession, run: Int) {
        val black = BlackPicture()
        while (run == pictureRun) {
            val picture = try {
                session.screenshot()
            } catch (_: RefusedException) {
                null // An app is hiding its picture. Keep looking, because it returns when the app closes.
            } catch (_: IOException) {
                return // The link's own check notices and reconnects.
            }
            // Older TVs refuse while an app hides its picture; newer ones send a black one.
            val isHidden = picture == null || black.check(PictureWatch.sample(picture))
            main.post { if (run == pictureRun) showStill(picture, isHidden) }
            Thread.sleep(if (picture == null) HIDDEN_GAP_MS else STILL_GAP_MS)
        }
    }

    private fun showStill(picture: Bitmap?, isHidden: Boolean) {
        if (picture == null) screen.showNothing() else screen.showPicture(picture)
        onBlackPicture(isHidden)
    }

    // --- Choosing a TV ---

    private fun chooseTv() {
        val sheet = Sheet(this, R.string.pick_title)
        connector.saved.forEach { tv ->
            val isOnline = tv == connector.current && connector.state is State.Online
            val detail = if (isOnline) getString(R.string.connected)
            else connector.addressOf(tv)?.toString() ?: getString(R.string.not_on_wifi)
            sheet.option(tv.label, detail) { if (!isOnline) connector.connect(tv) }
        }
        connector.unsaved.forEach { (name, address) ->
            sheet.option(name.removePrefix("adb-"), getString(R.string.new_tv, address)) {
                connector.connectToFound(name)
            }
        }
        sheet.option(getString(R.string.enter_ip)) { askForAddress() }.show()
    }

    private fun askForAddress() {
        val type = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        Sheet(this, R.string.enter_ip).field(R.string.ip_hint, type, R.string.connect) { input ->
            TvAddress.parse(input)?.let(connector::connectTo) ?: toast(getString(R.string.bad_ip))
        }.show()
    }

    // --- Sending input ---

    /** Always reads the current TV's own file, so one TV's apps never appear for another. */
    private fun showApps() {
        val next = connector.current?.let { AppChoices.load(it.prefs).shown(it.apps) }.orEmpty()
        if (next == appButtons) return
        appButtons = next
        val row = findViewById<LinearLayout>(R.id.apps)
        row.removeAllViews()
        next.forEach { app ->
            val chip = LayoutInflater.from(this).inflate(R.layout.app_chip, row, false) as TextView
            chip.text = app.label
            onPress(chip) { send(TvCommands.open(app)) }
            row.addView(chip)
        }
    }

    private fun askForText() = Sheet(this, R.string.type_title)
        .typing(
            hint = R.string.type_hint,
            vibrate = applied.isOn(Toggle.VIBRATE),
            onSend = { it.isNotEmpty() && sendTyped(TvCommands.text(it)) },
            onEnter = { sendTyped(TvCommands.textThenEnter(it)) },
            onDelete = { isRepeat -> sendHeld("DEL", isRepeat) },
        ).show()

    /** Returns whether it was sent; [command] is null when the TV cannot be sent that text. */
    private fun sendTyped(command: String?): Boolean {
        if (command == null) toast(getString(R.string.bad_text)) else send(command)
        return command != null && connector.session != null
    }

    /** Skips repeats while the TV is behind, so it stops as soon as the button is let go. */
    private fun sendHeld(key: String, isRepeat: Boolean) {
        if (isRepeat && (connector.session == null || pendingInputs.get() > 0)) return
        send(TvCommands.key(key))
    }

    private fun send(command: String) {
        val active = connector.session ?: return toast(getString(R.string.no_tv))
        pendingInputs.incrementAndGet()
        inputs.execute {
            sendNow(active, command)
            pendingInputs.decrementAndGet()
        }
    }

    private fun startDrag(): LiveDrag? {
        val active = connector.session
        if (active == null) toast(getString(R.string.no_tv))
        return active?.let { LiveDrag(inputs) { command -> sendNow(it, command) } }
    }

    private fun sendNow(active: TvSession, command: String): Boolean = try {
        active.send(command)
        true
    } catch (e: IOException) {
        Log.w(TAG, "Command failed", e)
        val reason = if (e is RefusedException) R.string.refused else R.string.unreachable
        main.post { if (connector.session === active) toast(getString(reason)) }
        false
    }

    /** Replaces the last message, so repeated failures don't queue up. */
    private fun toast(message: String) {
        lastToast?.cancel()
        lastToast = Toast.makeText(this, message, Toast.LENGTH_SHORT).also { it.show() }
    }

    private companion object {
        const val TAG = "TapItTV"
        const val SET_UP_STEPS = "https://github.com/vanterx/TapItTV#set-up-the-tv"
        const val STILL_GAP_MS = 500L
        const val HIDDEN_GAP_MS = 2_000L

        /** A sleeping TV may send no picture at all, so check if the first one is late. */
        const val SLOW_START_MS = 4_000L
        val OK_BUTTONS = listOf(R.id.ok, R.id.pad_ok)
        const val TOP_BAR_BUTTONS_DP = 226
        const val MAX_NAME_DP = 200
        val KEYS = mapOf(
            R.id.ok to "DPAD_CENTER", R.id.back to "BACK",
            R.id.home to "HOME", R.id.play to "MEDIA_PLAY_PAUSE",
            R.id.power to "POWER", R.id.mute to "VOLUME_MUTE", R.id.input to "TV_INPUT",
            R.id.ch_up to "CHANNEL_UP", R.id.ch_down to "CHANNEL_DOWN",
            R.id.pad_ok to "DPAD_CENTER", R.id.pad_back to "BACK", R.id.pad_home to "HOME",
        )

        /** These repeat while held down. */
        val HELD_KEYS = mapOf(
            R.id.up to "DPAD_UP", R.id.down to "DPAD_DOWN",
            R.id.left to "DPAD_LEFT", R.id.right to "DPAD_RIGHT",
            R.id.vol_up to "VOLUME_UP", R.id.vol_down to "VOLUME_DOWN",
            R.id.pad_up to "DPAD_UP", R.id.pad_down to "DPAD_DOWN",
            R.id.pad_left to "DPAD_LEFT", R.id.pad_right to "DPAD_RIGHT",
        )
    }
}
