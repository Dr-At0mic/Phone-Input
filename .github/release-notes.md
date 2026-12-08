Use your Android phone as a microphone, speaker, mouse and keyboard for your Windows or Linux computer, over Wi-Fi, USB or Bluetooth.

## What's new

**Mute automatically when the room is quiet.**

- **Mute automatically.** Turn on *Settings → Muting → Mute automatically* and pick how long the room has to be quiet (15 seconds to 10 minutes; 30 seconds by default). Any talking, even a short "yes", restarts the count; typing and taps don't. The Mic screen counts down the last 10 seconds and then says the mic was muted because the room was quiet. It has its own switch, separate from *Unmute automatically*.
- **Muting saves battery.** While muted, PhoneInput now turns the phone's microphone off completely, and Android's mic indicator goes away. The only exception is *Tell me if I talk while muted*, which has to keep listening. The computer still hears silence while you're muted.
- **Measure my room** and the **Talking level** slider now also set what counts as talking for auto-mute.
- **Name and logo.** PhoneInput is still GPL-3.0. Modified versions must now use a different name and icon; see [TRADEMARKS.md](https://github.com/Dr-At0mic/Phone-Input/blob/main/TRADEMARKS.md).

Auto-mute is off until you turn it on. The changes are in the phone app; v1.3.6 works with v1.3.0 and later on the computer.

## Downloads

| Platform | File | Status |
|---|---|---|
| Android 8.0+ | `PhoneInput-*.apk` | Stable |
| Windows 10/11 | `PhoneInput-*.exe` or `PhoneInput-*.msi` | Stable |
| Linux (Debian / Ubuntu) | `phoneinput_*_amd64.deb` | **Beta** |
| Linux (Fedora / openSUSE) | `phoneinput-*.x86_64.rpm` | **Beta** |

- **Windows** also needs the free [VB-CABLE](https://vb-audio.com/Cable/) driver; PhoneInput offers to install it. Windows may show "Windows protected your PC" because the installer isn't signed yet: click **More info → Run anyway**.
- **Linux (beta)** works with PipeWire (default on Ubuntu 22.10+ and Fedora) or PulseAudio. Choose **PhoneInput Microphone** as the input in other apps. It hasn't been tested on real hardware yet, so please [report issues](https://github.com/Dr-At0mic/Phone-Input/issues).
- Allow UDP ports 5823 and 5824 through the firewall.

See the [README](https://github.com/Dr-At0mic/Phone-Input#readme) for setup and connection options. Verify downloads with `SHA256SUMS.txt`.
