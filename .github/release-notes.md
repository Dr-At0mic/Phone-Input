Use your Android phone as a microphone, speaker, mouse and keyboard for your Windows or Linux computer, over Wi-Fi, USB or Bluetooth.

## What's new

**Never talk into a muted mic again.**

- **"You're muted" reminder.** Turn on *Settings → When muted → Tell me if I talk while muted*. If the phone hears you talking while it's muted, it shows a reminder with an **Unmute** button and vibrates. When the app is in the background, the reminder comes as a notification with an Unmute button. Short sounds like typing, taps or a door don't set it off. While you're muted, the computer still hears only silence.
- **Measure my room.** Stay quiet for 5 seconds, then talk for 5 seconds. PhoneInput sets the talking level between your room's noise and your voice, so you don't have to guess. A slider lets you fine-tune it.
- **Unmute automatically.** Optionally turn the mic back on 15 seconds to 10 minutes after you mute it. The Mic screen counts down.

Both are off until you turn them on. The changes are in the phone app; v1.3.5 works with v1.3.0 and later on the computer.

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
