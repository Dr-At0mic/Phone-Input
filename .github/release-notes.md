Use your Android phone as a microphone, speaker, mouse and keyboard for your Windows or Linux computer, over Wi-Fi, USB or Bluetooth.

## What's new

**Game controller (experimental).** Your phone becomes an Xbox 360 controller for games on Windows and Linux.

> **This feature is experimental.** It is new and still being tested, so some games may not work well with it, and games with strict anti-cheat may refuse it. Please [tell us](https://github.com/Dr-At0mic/Phone-Input/issues) which game, computer and phone you used if something goes wrong. The rest of the app is as stable as before.

- Two sticks, D-pad, triggers and all buttons, with the game's vibration on the phone.
- Start from **Standard, Racing, Shooter or Retro**, then move, resize and remap every control. Add turbo, toggles and button combos, and share a layout by QR code or link.
- Aim by moving the phone, or steer by tilting it.
- Up to four phones for four players.
- Tested over Wi-Fi and USB; a **USB cable** gives the steadiest delay. Bluetooth hasn't been tested with it yet. The bar on top shows the delay.

To start, connect the phone and open **Game controller** on **Overview**. Linux needs nothing extra. Windows needs the free [ViGEmBus](https://github.com/nefarius/ViGEmBus) driver, which PhoneInput offers to install; without it, use **Keyboard and mouse mode**. **Update both apps** to 1.7.0.

**Fixed**
- After the computer app closed unexpectedly and started again, the phone reconnected but its mouse and keyboard did nothing.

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
