Use your Android phone as a microphone, speaker, mouse and keyboard for your Windows or Linux computer, over Wi-Fi, USB or Bluetooth.

## What's new

**Use any phone as the mic, with no app.** On the computer open **Show QR code › No app (browser)** and scan the code with a phone on the same Wi-Fi. Your computer serves the page itself, so the sound stays on your network. The browser warns once about the connection, because the computer made its own certificate. **iPhone support is beta**: it hasn't been tested on a real iPhone yet, so please tell us how it goes.

**Better sound, your way**
- **Audio quality** on the phone: Standard, High or Uncompressed.
- **Noise removal on this computer**: an extra noise filter (RNNoise), off by default.
- **Audio buffer** on the computer: Low delay, Balanced or Stable.
- **Connection stats** on both sides: delay, loss and buffer, with advice when the connection is uneven.

**More choice on Windows:** send the voice to VB-CABLE, Virtual Audio Cable or any other playback device, such as Voicemeeter.

**Android**
- A warning when battery saving could cut the mic, with a one-tap fix and tips for your phone's brand.
- "System default" now picks Traditional Chinese for Hong Kong and Macau.

**Fixed**
- **Linux: the app could close by itself** when a phone connected or disconnected after the system tray had gone away, for example when the screen locked. The tray icon now comes back by itself too.
- Numbers and buttons that were cut off on the phone's Mic screen.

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
