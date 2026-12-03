Use your Android phone as a microphone, speaker, mouse and keyboard for your Windows or Linux computer, over Wi-Fi, USB or Bluetooth.

## What's new

- **Mouse and keyboard.** The phone is now also your computer's touchpad (tap to click, two-finger scroll and right click, drag, three-finger swipes), air mouse (gyroscope), presentation remote (slides, laser, media keys) and keyboard (live typing plus Esc, Tab, arrows, F1–F12 and Ctrl/Alt/Win/Shift). Built for low lag.
- **Overview.** After connecting, one screen has everything: mic and speaker switches, mouse, keyboard, shortcuts and Disconnect. Phones get a bottom bar; tablets and landscape get a side rail.
- **You stay in control.** The computer asks before a phone can use its mouse and keyboard, and remembers your answer. On Linux, click **Enable** once and enter your password.
- **First-run welcome and user guide.** New users are reminded to install the computer app (with a link to send to it). The [user guide](https://github.com/Dr-At0mic/Phone-Input/blob/main/USER_GUIDE.md) is also in the app under Settings › Help.
- Mic, speaker, mouse and keyboard work in any combination. Turn the mic off and keep using the rest.
- **Update both apps.** Mouse and keyboard need v1.2.0 on the phone and the computer.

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
