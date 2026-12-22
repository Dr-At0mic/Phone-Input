Use your Android phone as a microphone, speaker, mouse and keyboard for your Windows or Linux computer, over Wi-Fi, USB or Bluetooth.

## What's new

**The phone stops trying to reconnect after a while.** If the connection to the computer drops, the phone keeps trying for 5 minutes, then ends the session. Before, it kept trying until you stopped it, so the mic and its notification could stay on for hours. Thanks to [@aruwings](https://github.com/aruwings) for the request ([#5](https://github.com/Dr-At0mic/Phone-Input/issues/5)).

- Change the time in **Settings › Connection › Stop trying after**: 1, 5, 15, 30 or 60 minutes, or **No limit** for the old behavior.
- Only the phone app changed; the computer app doesn't need this update.

**Android: "App blocked to protect your device".** On some phones Google Play Protect blocks this APK, because Basic-mode screen control uses Android's Accessibility service. The [README](https://github.com/Dr-At0mic/Phone-Input#app-blocked-to-protect-your-device-on-android) explains why, and how to get PhoneInput from Google Play instead.

The game controller from 1.7.0 is still **experimental**: please [tell us](https://github.com/Dr-At0mic/Phone-Input/issues) which game, computer and phone you used if something goes wrong.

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
