<img src="docs/logo.png" alt="TapItTV logo" width="160">

# TapItTV

**Turn your phone into a touch screen for your TV.** TapItTV shows your Android TV's screen live on your phone, and you tap, drag and type right on the picture, even on things a normal remote can't reach. Nothing needs to be installed on the TV.

<p>
  <img src="docs/screenshots/remote.png" alt="The app on a phone: the TV's live picture at the top, with app buttons, arrows and volume below" width="240">
</p>

## What you need

- **A TV running Android TV or Google TV**, with USB or network debugging that accepts connections on port 5555. Tested on a Sony Bravia with Android 12.
- **A phone with Android 11 or later.**
- **Both on the same Wi-Fi network.** Guest networks often block devices from seeing each other.

## Set up the TV

Menu names vary by brand.

1. Open **Settings > System > About** and press OK on **Build** (or **Android TV OS build**) seven times, until it says you are a developer.
2. Go back to **System > Developer options**.
3. Turn on **USB debugging** (called **ADB debugging** or **Network debugging** on some TVs).

TVs that only offer **Wireless debugging** with a pairing code are not supported.

## Install the app

1. On your phone, download the `.apk` file from the [latest release](https://github.com/vanterx/TapItTV/releases/latest).
2. Open it. If Android asks, allow your browser or file manager to install apps.

To update, open **Settings** in the app and tap **Check for updates**. If there is a newer version, tap **Get** to download it in your browser, then open the file. Your settings are kept.

## Connect

1. Open TapItTV and tap **Choose TV**, or the name at the top.
2. Choose your TV. If it isn't listed, choose **Enter IP address**; the address is in the TV's network settings.
3. On the TV, tick **Always allow from this computer**, then choose **Allow** (or **OK**).

<img src="docs/screenshots/approve.png" alt="The prompt on the TV, with Always allow from this computer ticked" width="560">

After that, the app reconnects by itself whenever you open it.

## Use it

| To do this | Do this |
|---|---|
| Tap something on the TV | Tap it in the picture |
| Drag or scroll | Do the same in the picture; the TV follows your finger |
| Long press | Hold still on the picture for about a second |
| Hit something small | Hold the picture until a magnifier appears, slide to the spot and lift. Slide off the picture to cancel |
| Open more options in a TV app | Hold OK |
| Move through a long list | Hold an arrow. The volume buttons repeat too |
| Zoom in on small buttons | Pinch the picture; **Reset zoom** returns to normal |
| Fill the phone with the picture | Turn the phone sideways, or tap the full screen button |
| Use the arrows in full screen | Tap the floating dot to open a small see-through pad. The line button shrinks it to a dot again |
| Move the dot or the pad | Drag it |
| Show the full remote in full screen | Tap the three dots on the pad |
| Open an app on the TV | Tap its button under the picture |
| Type on the TV | Select a text box on the TV, tap the keyboard button, type, then tap **Send** |
| Fix what you typed | Tap **Delete on TV**, or hold it to keep deleting |
| Submit a search | Tap **Enter**. Anything still in the box is typed first |
| Disconnect or reconnect | Tap the link button beside the TV's name |
| Change the volume or mute | Use the volume bar, with mute in the middle, or the phone's volume buttons |
| Switch to another TV, or add one | Tap the TV's name at the top |

In full screen, the picture fills the phone. A small dot floats over it and opens a pad with the arrows. The picture moves aside if you open the full remote:

<p>
  <img src="docs/screenshots/full-screen.png" alt="Full screen, with the TV's picture filling the phone" width="400">
  <img src="docs/screenshots/full-screen-remote.png" alt="Full screen with the remote open" width="400">
</p>

### Settings

Tap the sliders button at the top.

- **Your TVs:** tap a TV to rename it, choose whether it connects automatically, or forget it.
- **Picture:** quality (Data saver, Balanced or Sharp), live picture on or off, and opening in full screen.
- **Remote:** extra power, input and channel buttons, what the phone's volume buttons control, vibration, and keeping the phone's screen on.
- **App:** checking for updates, and an optional daily check, which is off to begin with.
- **Apps:** which of the TV's apps get a button, and their order. Each TV has its own list, read from the TV and saved on your phone, so you can change it while the TV is off.

<p>
  <img src="docs/screenshots/settings.png" alt="Settings for your TVs, the picture and the remote" width="240">
  <img src="docs/screenshots/settings-tv.png" alt="Options for one TV: connect automatically, rename and forget" width="240">
  <img src="docs/screenshots/settings-apps.png" alt="Choosing which apps get a button" width="240">
</p>

When the app opens, it connects to the TV you used last. If that one doesn't answer, it tries your other TVs that connect automatically.

## If something goes wrong

| Problem | Try this |
|---|---|
| No TV found | Check that the TV is on, on the same Wi-Fi and has debugging turned on, or enter its IP address |
| "Waiting for your TV", but the TV shows no message | An earlier message can block new ones. Restart the TV, then try again |
| "Not approved" | Tap **Ask again**, then accept the prompt on the TV |
| Picture updates only every second or so | The TV refused live video. Restart the TV, then open the app again |
| "Your TV is asleep" | Tap **Wake TV** |
| Picture is black but the TV is fine | Netflix and some other apps hide their picture, and the app cannot change that. Use the arrows and OK |
| An app ignores your taps | It was built only for remotes. Use the arrows and OK |
| Typed text is rejected | Only plain English letters, numbers and symbols work |
| The power button won't turn the TV back on | Some TVs leave the network when off. Use the TV's own remote |

Many TVs can only record their screen once at a time, so use one phone at a time and don't run `screenrecord` alongside the app.

## Safety

Leaving debugging on lets devices on your network ask to control the TV. Only approve phones and computers you recognise, and turn debugging off if you stop using the app.

Use TapItTV only on a network you trust. The connection is not encrypted and the phone cannot prove which TV it is talking to, so avoid typing important passwords through it.

## Develop

Needs JDK 17 or later and the Android SDK. Debug builds install separately, as "TapItTV Debug".

    ./gradlew lintDebug testDebugUnitTest assembleDebug

See [CLAUDE.md](CLAUDE.md) for how the code fits together. Uses [dadb](https://github.com/mobile-dev-inc/dadb) (Apache 2.0) to talk to the TV.

## License

[MIT](LICENSE)

To report a security problem privately, use **Report a vulnerability** on the [Security tab](https://github.com/vanterx/TapItTV/security).
