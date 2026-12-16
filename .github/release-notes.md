Use your Android phone as a microphone, speaker, mouse and keyboard for your Windows or Linux computer, over Wi-Fi, USB or Bluetooth.

## What's new

**Pick your language.** PhoneInput now has a Language setting, and three new languages: **Español**, **Português (Brasil)** and **繁體中文** (Traditional Chinese), alongside English and 简体中文.

- **System default** follows your phone's or computer's language (on the computer, a change shows after PhoneInput restarts).
- Or pick a language by hand: **Settings › Language** on the phone, and **Language** under *This computer* (or in the tray menu) on the computer. It switches right away, no restart.
- On Android 13 and newer it's the same setting as Android's own per-app language (Settings › Apps › PhoneInput › Language).
- Taiwan systems now get Traditional Chinese; mainland Chinese systems keep Simplified Chinese.
- The new translations are first drafts. If you speak one of these languages, corrections are very welcome.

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
- Allow UDP ports 5823 and 5824, and TCP port 5826 (screen sharing), through the firewall.

See the [README](https://github.com/Dr-At0mic/Phone-Input#readme) for setup and connection options. Verify downloads with `SHA256SUMS.txt`.
