# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

TapItTV is an Android phone app that shows an Android TV's screen live over ADB and sends taps, drags, keys and text to it. Nothing is installed on the TV. Kotlin, plain Android views, no AndroidX or Compose.

## Commands

Needs JDK 17+ (Android Studio's bundled `jbr` works; set `JAVA_HOME`) and `sdk.dir` in `local.properties`. Escape the drive colon on Windows (`C\:/Users/...`) or lint fails.

```bash
./gradlew lintDebug testDebugUnitTest assembleDebug          # everything
./gradlew testDebugUnitTest --tests '*LogicTest.screen size*' # one test (names are sentences; use wildcards)
adb -s <phone> install -r --user 0 app/build/outputs/apk/debug/app-debug.apk
```

`--user 0` stops Samsung phones installing a second copy into Dual Messenger. Kotlin has no separate Gradle plugin: AGP 9 compiles it. `kotlin.compiler.execution.strategy=in-process` is there because the Kotlin daemon was dying mid-build.

Debug builds use the ID `com.tvtap.remote.debug`, so they install beside the release and need their own approval on the TV.

`./gradlew assembleRelease` signs with the key named in `~/.android/tapittv-signing.properties` (`storeFile`, `storePassword`, `keyAlias`); without that file the APK comes out unsigned. Raise `versionCode` for each release, and build the APK after committing, because it records the current commit. The app's update check reads the tag of the latest GitHub release and links to its APK, so tag releases `v<versionName>` and name the file `TapItTV-v<versionName>.apk`. Keep the release `applicationId` as `com.tvtap.remote`, despite the app's name, and keep the key: changing either stops existing installs from updating.

## Never overlap screen recordings on a TV

Two simultaneous `screenrecord` processes crashed the video service on a Sony Bravia, after which its encoder refused every recording. Each refused attempt crashed the service again, which can interrupt what the TV is playing. So:

- `TvCommands.video` waits for any running `screenrecord` to end, and prints `BUSY` rather than starting a second one. A recording can take about 3.5 s to stop after its connection closes.
- `LiveVideo` does not retry a failed start. If the TV refused (stream ended with no bytes), `MainActivity` saves the TV's boot ID and uses still pictures until the TV restarts or the user changes a picture setting.
- Don't run `screenrecord` by hand on a TV the app is streaming from. Test streaming changes on an emulator.

## Architecture

`MainActivity` wires everything together and runs on the main thread. ADB calls block, so they run on background threads and post results back.

**Two ADB connections per TV.** `TvSession` carries commands, pings, app listing and still pictures. `LiveVideo` opens its own connection with no reply timeout, because a still screen sends no data; closing that connection is what stops the recording. dadb silently reconnects if used after `close()`, so all `TvSession` calls go through `failAsIo`, which refuses once closed. Without it, queued commands can reach a TV the user has switched away from.

**Which TV:** `TvConnector` decides what to connect to and when, using `TvFinder` (mDNS, `_adb._tcp`), `TvList` (saved TVs, most recent first) and `AutoConnect` (takes turns until a TV answers). Each `SavedTv` has its own preferences file, `tv_<slot>`, which also holds its app list and `AppChoices`; app-wide settings and the list of slots are in `tv`. `TvList` moves the single TV of early test builds into this format.

**Which entry a TV is:** after connecting, `TvList.identify` compares the TV's `android_id` with the saved one. A typed address that now belongs to a different TV gets a separate entry, and two entries with the same ID are joined. So `TvConnector.current` can change as a TV comes online.

**Connection state** lives in `TvLink`, a state machine (`Searching`, `Disconnected`, `AwaitingApproval`, `NotApproved`, `Connecting`, `Reconnecting`, `Online`) that pings and reconnects with backoff. `MainActivity.onState` renders each state; `Guide` decides when explanations and buttons replace the picture and remote, because the user has to act. A `generation` counter discards results from superseded attempts; `pictureRun` in `MainActivity` does the same for video and stills.

**Picture pipeline:** `screenrecord` H.264 → `NalSplitter` → `MediaCodec` → the `TextureView` in `TvScreenView`. `NalSplitter.flush` releases the last unit after a pause, otherwise the newest frame on a still screen would never show. Android ends recordings after 3 minutes, so `LiveVideo` starts another. The fallback is `TvSession.screenshot`, which uses raw `screencap` because PNG compression takes seconds on a TV.

**Touch on the picture:** `TvScreenView` sends a quick tap at once and turns movement into a drag. After 300 ms of holding still it starts aiming: `Loupe` magnifies, and lifting taps at that point. Staying still for 700 ms more sends a long press.

**App buttons:** `TvApp` reads the list and real names from the TV, so never name particular apps in code or tests (the Play Store is the one exception). Apps under `/data/` start out shown. The list is saved with the TV and shown from there, then refreshed on connecting and when Settings opens. Buttons and Settings always read it from `TvConnector.current`, so one TV's apps can't appear for another.

**Rotation:** `TurnLock` forces an orientation for the full screen buttons, then releases it once the phone is held that way.

**Coordinates:** `Viewport` (immutable) maps touches to TV pixels through letterboxing and zoom. Taps use the `wm size` override when there is one, not the physical size (a 4K TV may take taps in 1920x1080).

**Drags** go through `LiveDrag` as separate `input motionevent` commands while the finger moves. Moves are merged when the TV is slow, and every DOWN needs a matching UP. This cannot be tested on an emulator controlling itself, because the injected touch cancels the real one; use a second emulator and connect to `10.0.2.2:<its adb port>`.

**Approval prompts** can get stuck on the TV: if one closes unanswered, Android logs `prompt currently pending, skipping` and shows no more until the TV (or its adbd) restarts.

**Hidden pictures:** apps such as Netflix hide their screen. Video turns black; `screencap` fails with no output on older TVs and returns black on newer ones. `BlackPicture` spots this so the app can explain it. `BlankPicture` asks the TV whether it is asleep instead, both then and when the first picture is late.

**One TV, one entry:** `TvConnector.joinTwins` merges a TV saved both by name and by address, because app buttons belong to an entry.

**Video size:** the `TextureView` always has the TV's own size and is scaled to fit. Resizing it leaves the last frame cropped until the TV sends another.

**Layout:** `Stage` repositions the views for portrait, full screen and picture-off instead of recreating them, and hides the picture with `INVISIBLE` or alpha. Detaching the `TextureView` would destroy its surface and interrupt video. `SettingsScreen` is a dialog, not an activity, so that the connection survives; it saves to preferences and calls back, and `MainActivity` re-reads them.

**Full screen remote:** `FloatingPad` floats over the picture as a dot that opens into arrows, and can be dragged. Its three dots open the full remote, which takes space from the picture. With the live picture off there is no pad.

**Errors:** `RefusedException` carries the TV's own error text, which is only for the log. Show the user a string resource.

**Shell safety:** build every command in `TvCommands`. Typed text and app component names come from outside and must stay quoted or validated there.

`Toggle` and `Quality` names, and the constants in `SavedTv`, are preference keys, so renaming them loses users' settings.

## Design

Before changing any screen or wording, read `PRODUCT.md` (who the app is for and its principles) and `DESIGN.md` (colors, type, shapes and components). Update `DESIGN.md` when a shared style changes.

## Testing

`LogicTest`, `SavedTvTest`, `AppVersionTest` and `GuideTest` cover the logic that needs no Android runtime. For everything else, an emulator can act as both phone and TV: open the app on it and choose its own `10.0.2.16` entry. Adding `127.0.0.1` by address joins that entry, because it is the same device; for a second "TV", change the ID first with `settings put secure android_id <16 hex digits>`. It lists no TV apps, because only `LEANBACK_LAUNCHER` apps are shown, and it cannot pinch. The chooser may also list real TVs on the network, so select by address rather than by position.
