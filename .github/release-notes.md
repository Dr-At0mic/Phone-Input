Use your Android phone as a microphone, speaker, mouse and keyboard for your Windows or Linux computer, over Wi-Fi, USB or Bluetooth.

## What's new

**Fixes and easier control for screen sharing.** Update PhoneInput on both the phone and the computer: the fixes need v1.4.1 on both.

**Fixed**

- **Phone sound on the computer** no longer stops, or stays on "Starting…", when you share the phone's screen.
- **Phone control that did nothing.** If the phone can't be controlled yet, both screens now say so and show what to turn on. When USB or Wireless debugging is on, *Use full control* switches over without starting again.
- **Black screen** that could appear when opening the computer's screen on the phone.
- The "Screen shared" strip no longer covers the page, and the bottom bar no longer cuts off the selected tab.

**New when using the computer from the phone**

- **Zoom** up to 6×: pinch, use + and −, or draw a box around the part you want. Taps, drags and scrolling land in the right place while zoomed.
- **Smoother scrolling** with two fingers, in any direction.
- **Floating scroll wheel** you can drag anywhere and close when done.
- **Gesture guide**, shown the first time and from the **?** button.

**New when using the phone from the computer**

- **Wireless setup** pairs a phone for Wireless debugging with a QR code, no cable needed (Android 11 and later). This is new and hasn't been tested on a real phone yet; you can also type the pairing code instead.
- **Ask again** on the phone's *Screen* page undoes "Don't ask again" for a computer.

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
