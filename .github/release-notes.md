Use your Android phone as a microphone, speaker, mouse, keyboard and game controller for your Windows or Linux computer, over Wi-Fi, USB or Bluetooth.

## What's new

**1.8.1: several phones as controllers.** When two or more phones were playing, the computer app's main screen was squeezed and hard to use. It now lists every phone with its player number and its own Stop button. The [guide](https://github.com/Dr-At0mic/Phone-Input/blob/main/USER_GUIDE.md#7-game-controller) explains step by step how to connect up to four phones. Only the computer app needs this update if your phone already has 1.8.0.

**The game controller is no longer experimental, and has 9 new layouts.** Your phone is an Xbox 360 controller for the computer, now with 13 layouts to start from:

| For | Layouts |
|---|---|
| Any game | Standard (Xbox), **PlayStation style**, **Switch style** |
| Shooters, adventure, sports, fighting | Shooter, **Action**, **Sports**, **Arcade fighting** |
| Driving and flying | Racing, **Tilt racing** (steer by tilting the phone), **Flight**, **Drone** |
| Emulators and old games | Retro, **Classic 16-bit** |

The new ones (in bold) appear in the controller's menu by themselves. Layouts you made stay as they are.

> [!WARNING]
> **Some online games treat virtual controllers as cheating** and may not start, kick you out, or ban your account. No game publisher has approved PhoneInput. Don't use it in **Battlefield 6, EA SPORTS FC, F1, EA SPORTS WRC, Call of Duty, Warzone, VALORANT, ARC Raiders** or on **FACEIT**, and keep it offline in any other game with anti-cheat. It's meant for offline games, emulators and playing together on one computer. [Full list and sources](https://github.com/Dr-At0mic/Phone-Input/blob/main/GAMES.md)

- The phone shows this before the controller connects for the first time, and keeps it in the controller's menu. The computer shows it before you install the driver and while a phone is playing.
- Update both apps: the computer app shows the warning only from this version on.
- Use USB or Wi-Fi for the controller. It hasn't been tested over Bluetooth.

**Prefer Google Play?** The Android app is in early access there. With one Google account: join the [Phone Input Beta group](https://groups.google.com/g/phone-input-beta), tap **Become a tester** on the [testing page](https://play.google.com/apps/testing/app.phoneinput), then install it from the link on that page. A new version can take a few days to arrive there. [Steps and help](https://github.com/Dr-At0mic/Phone-Input#get-it-from-google-play-early-access)

**Android says "App blocked to protect your device"?** On some phones Google Play Protect blocks this APK, because Basic-mode screen control uses Android's Accessibility service. Get the app from Google Play as above; [why this happens](https://github.com/Dr-At0mic/Phone-Input#app-blocked-to-protect-your-device-on-android).

Please [report any problems](https://github.com/Dr-At0mic/Phone-Input/issues). Not included yet: clipboard sync. Screen sharing doesn't work over Bluetooth.

## Downloads

| Platform | File | Status |
|---|---|---|
| Android 8.0+ | `PhoneInput-*.apk` | Stable |
| Windows 10/11 | `PhoneInput-*.exe` or `PhoneInput-*.msi` | Stable |
| Linux (Debian / Ubuntu) | `phoneinput_*_amd64.deb` | **Beta** |
| Linux (Fedora / openSUSE) | `phoneinput-*.x86_64.rpm` | **Beta** |

- **Windows** also needs the free [VB-CABLE](https://vb-audio.com/Cable/) driver; PhoneInput offers to install it. Windows may show "Windows protected your PC" because the installer isn't signed yet: click **More info → Run anyway**.
- **Linux (beta)** works with PipeWire (default on Ubuntu 22.10+ and Fedora) or PulseAudio. Choose **PhoneInput Microphone** as the input in other apps. It hasn't been tested on real hardware yet, so please [report issues](https://github.com/Dr-At0mic/Phone-Input/issues).
- Allow UDP ports 5823 and 5824, and TCP ports 5826 (screen sharing) and 5827 (browser mic), through the firewall.

See the [README](https://github.com/Dr-At0mic/Phone-Input#readme) for setup and connection options. Verify downloads with `SHA256SUMS.txt`.
