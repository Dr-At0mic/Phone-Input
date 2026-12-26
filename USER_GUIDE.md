# PhoneInput user guide

PhoneInput turns your Android phone into your computer's **microphone, speaker, mouse, keyboard and game controller**. It has two parts that work together:

| On your phone | On your computer |
|---|---|
| The **PhoneInput** Android app | The **PhoneInput** desktop app for Windows 10/11 or Linux |

You need both. Get the latest version of each from [Releases](https://github.com/Dr-At0mic/Phone-Input/releases/latest).

---

## 1. Set up (once)

1. **Install the computer app.**
   - **Windows:** run `PhoneInput-<version>.exe` (or the `.msi`). If Windows says *"Windows protected your PC"*, click **More info → Run anyway** (the installer isn't signed yet). When PhoneInput offers to install the free **VB-CABLE** driver, say yes; it's needed for the microphone.
   - **Linux:** install `phoneinput_<version>_amd64.deb` (Debian/Ubuntu) or `phoneinput-<version>.x86_64.rpm` (Fedora/openSUSE).
2. **Install the phone app** (Android 8.0 or newer), in one of two ways:
   - **From Google Play (early access):** join the [Phone Input Beta group](https://groups.google.com/g/phone-input-beta), tap **Become a tester** on the [testing page](https://play.google.com/apps/testing/app.phoneinput), then install it from the link on that page. Use the same Google account for all three. [Steps and help](README.md#get-it-from-google-play-early-access).
   - **From GitHub:** download and open `PhoneInput-<version>.apk` from [Releases](https://github.com/Dr-At0mic/Phone-Input/releases/latest).

   When the app opens for the first time it shows you the download link for the computer app. Tap **Send link** to send it to your computer.
3. **Open PhoneInput on both.**

## 2. Connect

Pick one way to connect:

| Way | What to do |
|---|---|
| **Wi-Fi** (easiest) | Phone and computer on the same network. The computer appears in the phone's list; tap it. |
| **QR code** | Not in the list? Tap **Scan the QR code** on the phone and scan the code shown on the computer. |
| **USB** (steadiest) | Turn on *USB debugging* on the phone (Settings › About phone › tap *Build number* 7 times › Developer options). Plug in the cable, then on the phone tap **USB › Connect over USB**. |
| **Bluetooth** | Pair the phone with the computer in the system settings first, then pick the computer under **Bluetooth**. |

**No app on the phone?** On the computer open **Show QR code › No app (browser)** and scan the code with the phone's camera, on the same Wi-Fi. The browser warns that the connection isn't private, because your computer made its own certificate: tap **Advanced › Proceed** (iPhone: **Show Details › visit this website**). Then tap **Start the mic** and allow the microphone. Keep the page open with the screen on. This is for the microphone only; the mouse, keyboard and speaker need the app. **iPhone support is beta.**

Once connected, the phone shows **Overview**, your control hub: switches for the microphone and speaker, buttons for the mouse, keyboard and game controller, quick shortcuts, and **Disconnect**.

## 3. Microphone

- Turn the mic on or off on **Overview**. On the **Mic** screen, the big button mutes and unmutes.
- In your call or recording app (Zoom, Teams, Discord, OBS…), pick this microphone:
  - **Windows:** *CABLE Output (VB-Audio Virtual Cable)*
  - **Linux:** *PhoneInput Microphone*
- Choose which of the phone's microphones to use and how much background noise to remove in **Settings › Audio**. **Audio quality** there has Standard, High and Uncompressed.
- Still noisy? Turn on **Noise removal on this computer** in the computer app, with the phone's noise suppression set to Off or Light.
- Sound breaks up? On the computer, set **Audio buffer** to **Stable**. For the shortest delay on a good connection, choose **Low delay**.
- If the phone says battery saving may stop PhoneInput, tap **Allow** so the mic keeps working with the screen off.

## 4. Speaker

Turn on **Speaker** to hear the computer's sound on the phone. If you also use the phone's microphone, wear headphones or turn on **Echo cancellation** in Settings, so the call doesn't hear itself.

## 5. Mouse

The first time you open **Mouse** or **Keyboard**, the computer asks whether this phone may control it. Click **Allow** on the computer. It remembers the phone next time.

**Linux only:** the first time, the computer app shows **Enable**. Click it and enter your password, so PhoneInput can create its virtual mouse and keyboard.

### Touchpad

| Gesture | Does |
|---|---|
| Move one finger | Moves the pointer (faster swipes go further) |
| Tap | Left click |
| Two-finger tap | Right click |
| Three-finger tap | Middle click |
| Two fingers up/down/sideways | Scroll |
| Double-tap, then keep moving | Drag (or turn on **Drag lock**) |
| Three-finger swipe sideways | Switch app |
| Three-finger swipe up / down | Show all windows / show the desktop |

There are also **Left / Middle / Right** buttons below the pad, and a metal scroll wheel in the pad's bottom-right corner. It turns in notches like a real mouse wheel: each notch scrolls one step with a click, and when you let go it settles into the nearest notch. Tap the wheel without turning it for a middle click, like pressing down on a mouse wheel. Drag the wheel to scroll, flick it to keep it spinning, or hold your finger near its top or bottom to keep scrolling without lifting (the closer to the end, the faster). A flick with two fingers on the pad glides on too; touch again to stop it.

**Full screen:** tap the full screen icon next to the keyboard icon at the top of the Mouse tab. The touchpad then fills the whole screen. **Buttons** (top left) shows or hides Left / Middle / Right and Drag lock, **Keyboard** (top right) opens the keyboard, and the wheel sits in the bottom-right corner. Use your phone's Back gesture to leave full screen. Change **Pointer speed**, **Scroll speed**, **Natural scrolling** and **Tap to click** in **Settings › Mouse**.

### Air mouse

Point the top of the phone at the screen, **hold the circle** and turn the phone to move the pointer. Let go to stop. Adjust **Sensitivity** with the slider. (Only shown on phones with a gyroscope.)

### Presenter

Big **Next / Previous** buttons for slides, **Start show** (F5) / **End show** (Esc), **Black screen**, a timer, and media keys (play/pause, tracks, volume). **Hold for laser** turns on PowerPoint's laser pointer (Ctrl+L) and moves it with the phone.

## 6. Keyboard

- Type with your phone's own keyboard.
  - **Live:** each key goes to the computer as you type, including Backspace and autocorrect.
  - **On Enter:** write a line, then press Enter to send it all at once.
  - Tap the **Live / On Enter** button at the top to switch.
- The **key bar** has Esc, Tab, arrows, Home, End, Page Up/Down, Delete, Backspace, Enter, and **Fn** for F1–F12.
- **Ctrl, Alt, Win and Shift** stay pressed for the next key. For example, tap **Ctrl**, then type **c** for Ctrl+C.
- **Shortcuts:** Copy, Paste, Undo, Switch app, Show desktop, Lock, Play/Pause and volume, one tap each.
- There's a small touchpad on the Keyboard screen too, when there's room.

### Vibration

The phone gives short vibrations so you can feel what happened without looking:

| You feel | When |
|---|---|
| A light tick for each step | Scrolling, with two fingers or the scroll strip, like the notches of a mouse wheel |
| One tap | A click, a PC key, a switch or a new mode / mic choice |
| A quick double tick | A drag starts, or **Drag lock** turns on |
| A firm pulse / a lighter one | Mute / unmute |
| A confirm buzz / a different "lost" buzz | The phone connects / the connection drops |
| A small bump | A slider reaches its end |

Turn them off in **Settings**: **Vibrate on click and scroll** (Mouse), **Vibrate on PC keys** (Keyboard) and **Vibrate on actions** (While streaming).

The **scroll wheel** (the ridged strip beside the touchpad) also clicks softly for each notch. Turn that off with **Scroll wheel sound** in **Settings › Mouse**, for example during a call, since your mic may pick it up.

## 7. Game controller

> **Before you play online:** the computer sees a virtual controller, and some online games treat that as cheating. They may not start, kick you out, or ban your account. No game publisher has approved PhoneInput. Don't use it in Battlefield 6, EA SPORTS FC, F1, EA SPORTS WRC, Call of Duty, Warzone, VALORANT, ARC Raiders or on FACEIT, and keep it offline in any other game with anti-cheat. The full list, with sources: [Game controller, online games and anti-cheat](GAMES.md).

The phone shows this once before the controller connects, and again under **Online games and anti-cheat** in its menu. The computer shows it beside the driver button and while a phone is playing.

Open **Game controller** on **Overview** and turn the phone sideways. Games see it as an Xbox 360 controller. The first time, click **Allow** on the computer.

- **Windows:** the first time, the computer app offers **Install driver** (ViGEmBus, free and open source). Click it and confirm the setup. The controller connects by itself afterwards. Don't want a driver? Use **Keyboard and mouse mode**.
- **Linux:** nothing to install.

For the shortest delay use a **USB cable**. The small bar on top shows your player number and the delay; tap it, or go Back, for the menu.

| In the menu | Does |
|---|---|
| **Layouts** | Standard (Xbox), PlayStation style, Switch style, Shooter, Action, Sports, Arcade fighting, Racing, Tilt racing, Flight, Drone, Retro and Classic 16-bit, and your own. **New layout** starts from any of them or empty. |
| **Edit layout** | Drag a control to move it. Tap it to change its label, what it sends, its size and visibility. |
| **Share / Scan a layout** | Gives a layout to another phone by QR code or link. |
| **Move the phone to** | **Aim** by turning the phone (all the time, or only while LT is held) or **Steer** by tilting it. |
| **Keyboard and mouse mode** | Sends keys and mouse moves, for games without controller support. |
| **Game vibration / Button vibration** | The game's rumble on the phone, and a tick when you press a button. |

In the editor, a button can **hold**, **toggle** (tap on, tap off) or **turbo** (press repeatedly), or run a **combo** of up to 8 buttons in order. Sticks have a dead zone, a response curve and **Center where I touch**, which puts the stick where your thumb lands. **Undo** takes back each step; nothing is saved until **Done**.

**More players:** up to four phones can play on one computer at the same time.

1. Install PhoneInput on every phone and open it on the computer. The Windows driver is needed only once.
2. Connect the first phone, for example with the QR code or over USB. Leave it connected.
3. Connect the next phone the same way. All phones show up under **Phones** on the computer. Wi-Fi and USB can be mixed.
4. On each phone open **Game controller**. The first time, click **Allow** on the computer for each one.
5. The bar on top of each phone shows its player number. Then choose local or split-screen play in the game.

Numbers are given in the order the phones open **Game controller**. The game must support several controllers on one computer. **Active mic** and **Standby** only concern the microphone: every phone plays, whatever it says there.

## 8. Troubleshooting

| Problem | Try |
|---|---|
| The computer doesn't appear on Wi-Fi | Same network? Allow UDP ports **5823** and **5824** in the computer's firewall, or use **Scan the QR code** or USB. |
| The browser mic page doesn't open | Same Wi-Fi? Allow TCP port **5827** in the computer's firewall. |
| "Update PhoneInput on the computer" | The computer app is older than the phone app. Install the latest from Releases. |
| "Waiting for …" on Mouse / Keyboard | Click **Allow** in the PhoneInput window on the computer. |
| "Not allowed" | You clicked *Don't allow*. Tap **Ask again** on the phone and click **Allow** on the computer. |
| Mouse doesn't work in some windows (Windows) | Windows doesn't let apps control windows opened *as administrator*, or the sign-in screen. |
| Odd characters when typing (Linux) | Linux text is typed with a US keyboard layout; characters without a key are skipped. |
| Pointer feels jumpy, or the controller lags | Use USB, or 5 GHz Wi-Fi close to the router. |
| The game doesn't see the controller | Open **Game controller** on the phone before starting the game. In Steam, check **Settings › Controller**. On Windows, check that the driver is installed. |
| A game kicks you out or ignores the controller | Its anti-cheat blocks virtual controllers. Stop using it there; see [the list](GAMES.md). If the game doesn't start even without a phone, uninstall **ViGEmBus** in Windows Settings › Apps. |
| Others can't hear me | In the call app, choose the PhoneInput microphone (see section 3). Check you're not muted. |

To stop a phone from controlling the computer, click **Stop** on its control card in the computer's PhoneInput window.

Found a bug? [Open an issue](https://github.com/Dr-At0mic/Phone-Input/issues).
