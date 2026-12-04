Use your Android phone as a microphone, speaker, mouse and keyboard for your Windows or Linux computer, over Wi-Fi, USB or Bluetooth.

## What's new

**A touchpad that feels like hardware.**

- **A metal scroll wheel.** A 3D machined alloy wheel with real lighting now sits in the touchpad's corner. It turns in notches like a mouse wheel: each notch scrolls one step with a crisp tick and a click, and it settles into the nearest notch when you let go. Tap it for a middle click.
- **Keep scrolling without lifting.** Flick the wheel and it keeps spinning; hold your finger near its top or bottom and it keeps turning. A two-finger flick on the pad glides on too.
- **Full screen touchpad.** Tap the new full screen icon on the Mouse tab: the pad fills the whole screen, with Buttons (top left) to show Left / Middle / Right / Drag lock, Keyboard (top right), and the wheel bottom right. Back leaves full screen.
- **A bigger touchpad.** The wheel moved into the pad's corner, so the pad now uses the full width.
- **Gravity dots.** The dots on the pad are pulled towards your fingers and light up, then spring back when you let go.
- **Vibration that works on every phone.** Scroll ticks, clicks, mute and connection buzzes now drive the vibration motor directly, so phones such as OPPO / ColorOS that skipped them before now feel them. Turn groups off in Settings as before.
- **Wheel sound.** A soft mechanical click per notch. Turn it off with *Scroll wheel sound* in Settings › Mouse (your mic may pick it up during a call).

The changes are in the phone app. The computer app only gets the new version number, and v1.3.2 works with v1.3.0 and later on the other side.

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
