# PhoneInput

**Use your Android phone as a PC microphone**, plus a speaker, mouse, keyboard and second screen, for your Windows or Linux (beta) computer, over Wi-Fi, USB or Bluetooth.

A free, open-source alternative to WO Mic, AudioRelay and DroidCam's audio: no ads, no account, no time limits.

[**Download the latest release**](https://github.com/Dr-At0mic/Phone-Input/releases/latest) (Android APK, Windows EXE/MSI, Linux DEB/RPM) · [**Get the Android app from Google Play (early access)**](#get-it-from-google-play-early-access) · **New here? Read the [user guide](USER_GUIDE.md).** You need the app on both the phone and the computer (or just the computer: any phone's browser can be the mic).

> **Android says "App blocked to protect your device" when you install the APK?** Google Play Protect blocks the GitHub APK on some phones, because one optional feature uses Android's Accessibility service. **Fix:** [get it from Google Play early access](#get-it-from-google-play-early-access) instead. [More details](#app-blocked-to-protect-your-device-on-android).

**Why PhoneInput**

- **Mic and speaker in one**: your phone's mic shows up as a virtual microphone in Discord, Zoom, Teams, OBS and games, and it can play the computer's sound back.
- **All three links**: Wi-Fi, USB and Bluetooth (most free alternatives skip Bluetooth).
- **Clean audio**: built-in noise suppression (Off / Light / Strong), echo cancellation, auto gain, Opus compression and an adaptive jitter buffer.
- **More than a mic**: touchpad, air mouse, presentation remote, keyboard, screen sharing both ways, and a game controller with 13 layouts.
- **No app on the phone? No problem**: scan a QR code and use the phone's browser as the mic (Android; iPhone in **beta**).
- **5 languages**: English, Español, Português (Brasil), 简体中文, 繁體中文.

https://github.com/user-attachments/assets/7dff6e40-04e6-46e1-a393-43e5d807e170

The phone app captures the mic and streams it to the desktop app, which plays it into a virtual microphone that Discord, Zoom, OBS and other apps can select. The phone can also play the computer's audio back ("phone as speaker"), and work as the computer's touchpad, air mouse, presentation remote and keyboard.

## Screenshots

<p align="center">
  <img src="assets/images/desktop/live.png" alt="Desktop app: a phone streaming as the computer's microphone, a second phone on standby" width="760">
</p>

<p align="center">
  <img src="assets/images/mobile/overview.jpg" alt="Phone app: connected, with microphone, speaker, mouse and keyboard" width="180">
  <img src="assets/images/mobile/mic.jpg" alt="Phone app: live microphone with mute and mic choice" width="180">
  <img src="assets/images/mobile/touchpad.jpg" alt="Phone app: touchpad with scroll wheel" width="180">
  <img src="assets/images/mobile/keyboard.jpg" alt="Phone app: keyboard with PC keys and shortcuts" width="180">
</p>

## Features

- **Three links**: Wi-Fi (auto-discovery or QR code), USB (via `adb reverse`) and Bluetooth (RFCOMM).
- **Multiple phones**: up to 8 connected at once; pick the active one from the sidebar, tray menu or Ctrl+1…9.
- **Browser mic** (new in 1.6.0): in **Show QR code › No app (browser)**, scan the code with any phone on the same Wi-Fi and it becomes the mic, with nothing to install. The page comes from your own computer, so nothing needs hosting and the sound stays on your network. The browser warns once that the connection isn't private, because the computer made its own certificate. Works in Chrome on Android; **iPhone support is beta**: it hasn't been tested on a real iPhone yet.
- **Audio quality** (new in 1.6.0): Standard (Opus 96 kbit/s), High (Opus 192 kbit/s) or Uncompressed (PCM), with an adaptive jitter buffer and packet-loss concealment.
- **Connection stats and buffer choice** (new in 1.6.0): delay, loss and buffer on both sides, with a plain Good / Uneven / Poor rating and what to do about it. Pick **Low delay**, **Balanced** or **Stable** on the computer.
- **On-phone audio processing**: noise suppression (Off / Light / Strong) that runs inside PhoneInput, plus the phone's echo cancellation and automatic gain. The computer can also clean up the sound with RNNoise (**Noise removal on this computer**, new in 1.6.0).
- **Keeps running in the background**: the phone app warns when Android's battery saving could cut the mic, with a one-tap fix and tips for brands that are strict about it (new in 1.6.0).
- **Phone as speaker**: stream the computer's audio to the phone in stereo Opus.
- **Mouse and keyboard**: touchpad with gestures (tap, two-finger scroll and right click, drag, three-finger swipes), gyroscope air mouse, presenter remote with laser, and a keyboard with live typing and PC keys (Esc, Tab, arrows, F1–F12, sticky Ctrl/Alt/Win/Shift). Built for low lag: touches are sent the moment they happen and applied on arrival. Each phone must be allowed on the computer first. Windows uses SendInput; Linux uses uinput (works on Wayland and X11, one-time **Enable** with your password).
- **Game controller** (13 layouts since 1.8.0): the phone becomes an Xbox 360 controller that games see like a real one. Two sticks, D-pad, analog triggers, a steering wheel and a look area; aim by moving the phone or steer by tilting it; the game's vibration plays on the phone; up to four phones as four players. Start from Standard (Xbox), PlayStation style, Switch style, Shooter, Action, Sports, Arcade fighting, Racing, Tilt racing, Flight, Drone, Retro and Classic 16-bit, then move, resize, recolor and remap every control, add turbo, toggle and button combos, and share a layout as a QR code or link. The bar on top shows the player and the delay; a USB cable gives the shortest one. Linux needs nothing extra. Windows needs the free [ViGEmBus](https://github.com/nefarius/ViGEmBus) driver, which PhoneInput offers to download and you confirm; without it, **Keyboard and mouse mode** sends keys and mouse moves instead. Games with strict anti-cheat may refuse virtual controllers. **Some online games ban virtual controllers.** Keep it to offline games, emulators and playing together on one computer. See [which games to avoid](GAMES.md).
- **Screen sharing and control, both ways** (new in 1.4.0): see and use the phone from the computer, or the computer from the phone. Full phone control uses USB or Wireless debugging; Basic mode works without it. Each side must allow it first. On the phone, pinch or mark an area to zoom into the computer's screen, scroll with two fingers or a floating wheel, and tap **?** for the gestures. Wireless debugging pairs by QR code: **Wireless setup** on the computer.
- **Halo design**: a dark, high-contrast look with colour that means something (mint for sound, blue-violet for mouse and keyboard, amber when muted, coral for disconnect), smooth motion, and layouts that fit small phones, curved-edge screens, landscape and tablets.
- **Feels like real hardware**: short vibrations for scroll steps (like mouse-wheel notches), clicks, drags, mute, switches, slider ends and connect / disconnect, played on the vibration motor so they work on every phone. A knurled metal scroll wheel sits in the touchpad's corner (the pad gets the full width, and there's a full screen touchpad mode); it turns under your finger, clicks softly each notch, keeps spinning after a flick, and keeps scrolling while you hold near its top or bottom. Two-finger scrolling glides on after a flick too. On the touchpad, the dots are pulled towards your fingers and light up, then spring back when you let go. Vibration and the wheel sound can each be turned off in Settings.
- **No echo in screen shares (Windows)**: the virtual mic bypasses the Windows mixer, so Discord Go Live / OBS desktop audio do not replay your voice.
- **Languages** (new in 1.5.0): English, Español, Português (Brasil), 简体中文 and 繁體中文. Both apps follow the system language, or pick one in **Settings › Language** on the phone and **Language** on the computer (or its tray menu). On Android 13+ this is the same setting as Android's own per-app language.
- **Guided VB-CABLE install** on Windows (downloads VB-Audio's official setup; you confirm it), or send the voice to another virtual cable or playback device such as Voicemeeter (**Send the voice to**, new in 1.6.0).

## Project layout

One Kotlin Multiplatform module, `composeApp` (Compose Multiplatform 1.11, Kotlin 2.3, AGP 8.13):

| Source set | Contents |
|---|---|
| `commonMain` | Wire protocol (`protocol/`), controller layouts and touch mapping (`gamepad/`), level metering (`audio/`), theme tokens, icons and shared UI components (`ui/`) |
| `commonTest` | Protocol, pairing, jitter buffer and noise suppressor tests |
| `androidMain` | `MainActivity`, `AppSettings`, `QrPairing`; `ui/` (Welcome / Guide, Connect, the connected shell with Overview / Mic / Mouse / Keyboard, Settings, Bluetooth panel); `stream/InputChannel` (mouse and keyboard sender), `stream/GamepadChannel` (controller sender); `stream/` (`StreamService` foreground service, `StreamEngine` AudioRecord → link, `Links` Wi-Fi/USB/Bluetooth transports, `SpeakerPlayer`, `DiscoveryClient`) |
| `desktopMain` | `Main.kt` (window + tray), `DesktopController`; `net/` (`StreamServer`, `DiscoveryResponder`, `AdbBridge`, `BluetoothBridge` + `bluetooth/` RFCOMM per OS, `SpeakerStreamer`); `audio/` (`AudioPump`, `VirtualMic`, `WasapiOutput`, `WasapiLoopback`, `PulseMonitorCapture`, `VbCableInstaller`); `win/` (JNA COM / Core Audio helpers); `input/` (`InputRouter`, `WindowsInput` SendInput, `LinuxUinput`); `pad/` (`PadRouter`, virtual controllers: `ViGEmPads` on Windows, `UinputPads` on Linux); `ui/` |
| `desktopTest` | UDP loopback stream server and frame assembler tests |

## Download

Get the latest build from [Releases](https://github.com/Dr-At0mic/Phone-Input/releases):

| Platform | File |
|---|---|
| Android 8.0+ | `PhoneInput-<version>.apk` |
| Windows 10/11 | `PhoneInput-<version>.exe` or `PhoneInput-<version>.msi` (same installer, pick either) |
| Linux (Debian / Ubuntu) — beta | `phoneinput_<version>_amd64.deb` |
| Linux (Fedora / openSUSE) — beta | `phoneinput-<version>.x86_64.rpm` |

### Get it from Google Play (early access)

PhoneInput is in early access on Google Play, so you can't find it by searching there yet. Join once and it installs and updates like any other app. It's free.

1. **Join the group.** Open the [Phone Input Beta group](https://groups.google.com/g/phone-input-beta), sign in and tap **Join group**. Anyone can join.
2. **Become a tester.** Open the [testing page](https://play.google.com/apps/testing/app.phoneinput) and tap **Become a tester**.
3. **Install it.** On the same page, tap the link to download it on Google Play, or open [PhoneInput on Google Play](https://play.google.com/store/apps/details?id=app.phoneinput) on your phone. Tap **Install**.
4. **Get the computer app** for Windows or Linux from [Releases](https://github.com/Dr-At0mic/Phone-Input/releases/latest). You need both.

| If you see | Do this |
|---|---|
| "App not available" or "Item not found" | Use the **same Google account** for the group, the testing page and the Play Store on your phone. Then wait a few minutes and try again. |
| The testing page has no **Become a tester** button | Join the group first (step 1), then reload the page. |
| The app won't install over the one from GitHub | Uninstall that one first. The two are signed differently. This also removes your settings and controller layouts, so share the layouts you want to keep first. |

New versions reach Google Play after Google's review, so it can be a little behind GitHub. The Play version leaves out **Basic mode** of screen control; everything else is the same.

### "App blocked to protect your device" on Android

On some phones, Google Play Protect blocks the APK from this page: *"This app can request access to sensitive data"*. This happens most often in countries where Google's fraud protection is turned on for apps installed from a browser, chat app or file manager. It isn't a virus warning about PhoneInput. Play Protect blocks any app installed this way that can use Android's **Accessibility** service.

PhoneInput uses Accessibility for one feature only: **Basic mode** of screen control, which lets the computer tap and type on your phone without USB or Wireless debugging. It stays off until you turn it on yourself in Settings › Accessibility. The Google Play version leaves this feature out, so Play Protect doesn't block it (full phone control over USB or Wireless debugging still works).

If the APK won't install, [get PhoneInput from Google Play](#get-it-from-google-play-early-access) instead.

Windows: the installer adds PhoneInput to the Start Menu and the desktop. To start it automatically when you sign in, tick **Start with Windows** in its tray menu.

Linux support is **beta**: it is tested in a virtual machine but not yet on real hardware, so please report any issues.

iPhone support is **beta** and works through the browser (no app): it hasn't been tested on a real iPhone yet, so please report how it goes. An iOS app and macOS are planned.

## Updates

PhoneInput updates itself from this repository's [Releases](https://github.com/Dr-At0mic/Phone-Input/releases):

- It checks when it starts and every few hours (desktop) or when you open it (Android), then downloads the new version in the background. Android only downloads on Wi-Fi or another unmetered network. Each download is checked against the release's `SHA256SUMS.txt`.
- When the download is ready, a banner offers **Restart to update** (desktop) or **Install** (Android). Nothing installs until you choose it.
- **Windows** runs the new MSI, whichever installer you used (approve the UAC prompt), then restarts PhoneInput.
- **Linux** installs the new `.deb`/`.rpm` through your package manager (enter your password in the polkit prompt), then restarts PhoneInput. Copies not installed from a package only get a link to the releases page.
- **Android** asks once to let PhoneInput install apps and shows Android's install confirmation. On Android 12+ later updates usually install without asking.
- To turn automatic checks off: Settings › Updates on Android, or **Update automatically** in the tray menu on desktop. The sidebar (desktop) and Settings (Android) can check manually.

## Build & run

Requires JDK 17+ and the Android SDK (`local.properties` → `sdk.dir`).

```bash
./gradlew :composeApp:desktopTest        # protocol, jitter buffer and UDP loopback tests
./gradlew :composeApp:run                # desktop app
./gradlew :composeApp:assembleGithubDebug   # Android APK → composeApp/build/outputs/apk/github/debug/
./gradlew :composeApp:installGithubDebug    # install on a connected phone
./gradlew :composeApp:bundlePlayRelease     # Google Play bundle → composeApp/build/outputs/bundle/playRelease/
./gradlew :composeApp:packageDistributionForCurrentOS   # MSI (needs WiX) / DEB / RPM
```

The Android app has three builds of the same code: **github** (the APK on GitHub Releases, which updates itself from there) and **play** (for Google Play: Play delivers updates, so it has no self-updater and no install-packages permission) and **fdroid** (no Google libraries and no self-updater; see `composeApp/packaging/fdroid/`). All use the package name `app.phoneinput`; Google and F-Droid sign their own builds, so they can't update each other. Privacy policy: [PRIVACY.md](PRIVACY.md).

The Windows app is also built as a **Microsoft Store** package (`composeApp/packaging/msix/make-msix.ps1` after `createDistributable`; identity in `AppxManifest.xml`). It's the same app: when it runs from the Store package it turns off the GitHub updater (Check for updates opens its Store page) and uses Windows' Startup apps setting for "Start with Windows". CI uploads the `.aab` and `.msix` as separate `play-store` and `microsoft-store` artifacts; neither is attached to GitHub releases.

## Virtual microphone setup

- **Windows**: install the free [VB-CABLE](https://vb-audio.com/Cable/) driver (PhoneInput offers to download and launch VB-Audio's setup if it is missing). PhoneInput plays into *CABLE Input*; choose **CABLE Output (VB-Audio Virtual Cable)** as the microphone in other apps.
- **Linux**: works out of the box on PipeWire desktops (Ubuntu 22.10+, Fedora, etc.) using the `pw-loopback`/`pw-cat` tools from `pipewire-bin`; on PulseAudio it uses `pactl`/`pacat` (package `pulseaudio-utils`). PhoneInput creates a **PhoneInput Microphone** source on start and removes it on exit.

Allow PhoneInput through the firewall: UDP **5823** (audio) and **5824** (discovery), TCP **5826** (screen sharing) and TCP **5827** (browser mic). TCP 5825 (USB) listens on 127.0.0.1 only. Windows asks the first time the app starts.

## Protocol (v2)

UDP; every packet starts with `P I <version=2> <type>`. Audio is 48 kHz mono s16le in 10 ms frames (960 bytes + 12-byte header). The phone broadcasts `Discover` to port 5824; desktops reply `Announce`. On port 5823: `Hello` → `HelloAck`, then `Audio` frames, `Ping`/`Pong` every second, `Bye` to end. Up to 8 devices can be connected; the desktop plays one (the active device, chosen in the sidebar, tray menu or with Ctrl+1…9) and tells each phone its role with `State` (active / standby). A session ends after 3 s of silence. See `composeApp/src/commonMain/kotlin/app/phoneinput/protocol/Protocol.kt`.

## Connecting

- **QR**: the desktop shows a QR code (empty state, or sidebar › Show QR code). In the phone app tap **Scan the QR code**; it encodes `phoneinput://connect?n=<name>&h=<ips>&p=5823&os=<code>` and also opens PhoneInput from the phone's camera app. Scanning uses Google's code scanner (Play services), so the app needs no camera permission.
- **Wi-Fi list**: computers on the same network appear automatically (UDP broadcast on 5824).
- **USB**: turn on USB debugging on the phone and plug it in. The desktop finds `adb` (PATH, Android SDK, or downloads Google's platform-tools on request) and keeps `adb reverse tcp:5825 tcp:5825` in place; in the app choose **USB › Connect over USB**. The phone then talks to `127.0.0.1:5825`, carried over the cable as TCP with `<u16 length><packet>` framing (adb only forwards TCP). This also works over Wi-Fi debugging.
- **Bluetooth**: pair the phone with the computer in the OS Bluetooth settings first. The desktop keeps an RFCOMM server open (JNA: Winsock `AF_BTH` on Windows, BlueZ sockets on Linux) and retries every 5 s while Bluetooth is off; in the app choose **Bluetooth** and pick the paired computer. Same `<u16 length><packet>` framing as USB. Windows publishes an SDP record for service UUID `5f1d6c2a-8b3e-4a7d-9c55-2e7b1f0a9d43`; BlueZ only takes SDP records over D-Bus, so on Linux the desktop binds the first free channel of 22–25 and the phone tries those. Bandwidth is ~100 KB/s (48 kHz mono PCM), which classic Bluetooth handles but with less headroom than Wi-Fi/USB.
- **Game controller**: `PadRequest` (repeated every second) asks for a controller; `PadInfo` answers with the status and player. Each `PadUpdate` carries the whole controller state and a sequence number, is sent the moment a finger moves and repeated while something is held, so a lost packet repairs itself. After 300 ms of silence the computer lets go of everything. Only phones allowed to use the mouse and keyboard can do this.
- **Audio path**: the phone offers Opus (Concentus, pure Java, low-delay CELT mode, 96 kbit/s) in Hello and the desktop picks it in HelloAck (optional trailing codec byte, so older builds fall back to PCM); choose under Settings › Audio quality. USB/Bluetooth links write from a queue on their own thread (never blocking the mic), batch the backlog after a stall and drop the oldest past ~300 ms. The desktop jitter buffer adapts its depth to the measured arrival jitter (6 s window, 30–250 ms), trims back when the link calms, fills short Opus gaps with Opus concealment and fades out instead of cutting to silence.
- **Phone as speaker**: on the phone's Live screen, **Play computer audio here** asks the computer (SpeakerRequest, repeated every second) to send what it is playing. The desktop captures its default output only while some phone wants it — Windows: WASAPI loopback via JNA COM, following default-device changes; Linux: `parec` on `@DEFAULT_MONITOR@` — paces it at exactly one 10 ms frame (silence when idle), encodes stereo Opus 128 kbit/s once and sends it to each listening phone over its existing link. The phone decodes into the shared adaptive `JitterBuffer` and plays through a low-latency AudioTrack (media volume). The PC keeps playing through its own speakers too.
- **No echo through screen sharing (Windows)**: the virtual mic is written to CABLE Input in WASAPI **exclusive** mode (24-bit stereo, ~40 ms buffer), which bypasses the Windows mixer, so loopback captures such as Discord Go Live / OBS desktop audio cannot pick up the voice and replay it to viewers. Falls back to shared Java Sound (logged) if another app holds CABLE Input or exclusive mode is disabled. "Play computer audio here" captures with process loopback of every app **except PhoneInput** (Windows 10 2004+; older Windows falls back to default-device loopback), so the phone never receives its own voice or the "Listen on this computer" monitor.

## Logs

- Desktop: `%LOCALAPPDATA%\PhoneInput\logs\phoneinput.log` (Linux: `~/.local/state/phoneinput/phoneinput.log`)
- Android: `adb logcat -s PhoneInput`

## Troubleshooting

- **Phone doesn't see the computer**: both must be on the same network and subnet; check the firewall rules above, or connect by QR / USB instead.
- **Echo of your voice**: if the computer plays out loud, turn on Settings › Echo cancellation on the phone or use headphones. "Listen on this computer" plays through the speakers, so screen shares will include it.
- **No sound in other apps (Windows)**: select *CABLE Output* as the microphone. PhoneInput holds CABLE Input in exclusive mode, so other apps cannot play into it while it runs.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md).

## Not yet implemented

a custom Windows driver, global mute hotkey, iOS app, light theme, bundled Inter / JetBrains Mono fonts.

## License

[GPL-3.0](LICENSE), with additional terms under section 7 for the PhoneInput name and logo: modified versions must use a different name and icon. See [TRADEMARKS.md](TRADEMARKS.md).
