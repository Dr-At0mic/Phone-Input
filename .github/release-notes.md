Use your Android phone as a microphone, speaker, mouse and keyboard for your Windows or Linux computer, over Wi-Fi, USB or Bluetooth.

## What's new

**Wi-Fi connections that stay connected.**

- **No more drop and reconnect on Wi-Fi.** Some Wi-Fi cards briefly lose every packet between the phone and the computer, for example when the phone tries a direct Wi-Fi link that the computer's driver can't set up. The computer used to treat 3 seconds of silence as a disconnect, so the phone dropped off and joined again, and had to ask for mouse control again. It now waits up to 15 seconds: after a short outage the phone carries on as the same device, still active and still allowed to control the mouse.

The fix is in the computer app. The phone app only gets the new version number, and v1.3.3 works with v1.3.0 and later on the other side.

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
