Use your Android phone as a microphone, speaker, mouse and keyboard for your Windows or Linux computer, over Wi-Fi, USB or Bluetooth.

## What's new

**See and control your phone from the computer, and your computer from the phone.**

Screen sharing needs v1.4.0 on both the phone and the computer. It is new, so please [report any problems](https://github.com/Dr-At0mic/Phone-Input/issues).

- **Phone screen on the computer.** Press *Open phone screen* on the computer and tap Allow on the phone. Use the phone with the computer's mouse and keyboard.
  - **Full control** needs USB debugging or Wireless debugging turned on.
  - **Basic mode** works without debugging. Android asks to record the screen each time, and controlling the phone needs *PhoneInput control* turned on in Android's Accessibility settings.
- **Computer screen on the phone.** Open the new *Screen* tab on the phone, tap *Open*, then click Allow on the computer. Tap to click, or move the pointer like a touchpad. The phone can only watch unless you let it use the mouse and keyboard.
- **Phone sound on the computer.** Play the phone's videos and music through the computer's speakers.
- **Encrypted screen connections.** Where a 6-digit code is shown, check that it matches on both devices before you allow.
- **Privacy policy.** It now covers screen sharing and the Accessibility service; see [PRIVACY.md](https://github.com/Dr-At0mic/Phone-Input/blob/main/PRIVACY.md).

Not included yet: clipboard sync. Screen sharing doesn't work over Bluetooth.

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
