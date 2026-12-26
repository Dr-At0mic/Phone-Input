# Game controller, online games and anti-cheat

Last checked: **December 2026**. The short version of this list is in both apps; its source is [PadGames.kt](composeApp/src/commonMain/kotlin/app/phoneinput/gamepad/PadGames.kt).

## Read this first

PhoneInput's game controller is a **virtual controller**. On Windows it uses the [ViGEmBus](https://github.com/nefarius/ViGEmBus) driver, on Linux the kernel's uinput. It doesn't touch the game, but an anti-cheat can see that the controller isn't real hardware, and cheating tools use the same kind of driver.

- **No game publisher has approved PhoneInput.** We know of no online game that officially allows it.
- **"No clear rule" doesn't mean allowed.** We found nothing either way, and that can change with any update.
- **We haven't tested the games below.** This page is based on what the publishers and the press have written.
- Playing online with it is at your own risk, including the risk of losing your account.

## Don't use it in these

| Game | Why | Basis |
|---|---|---|
| **Battlefield 6** | EA prohibits software that emulates input devices through virtual devices to get past its anti-cheat checks. The game doesn't start while DS4Windows, a tool with the same driver, is running. | [EA, Aug 2026](https://www.ea.com/games/battlefield/battlefield-6/news/battlefield-6-anticheat-update-season-4), [TweakTown](https://www.tweaktown.com/news/106847/battlefield-6-beta-wont-open-if-ds4windows-is-running-in-the-background/index.html) |
| **EA SPORTS FC, F1, EA SPORTS WRC** | They use EA's anti-cheat too, and replies on EA's forum say input emulators don't work in any game that has it. | EA forum: [Battlefield](https://forums.ea.com/discussions/battlefield-franchise-discussion-en/ds4windows-detected-as-cheat/12318804), [F1 24](https://forums.ea.com/discussions/f1-24-technical-issues-en/f1-24-not-allowing-ds4-and-virtual-controllers-in-general/8458822), [WRC](https://forums.ea.com/discussions/wrc-technical-issues-en/why-is-ds4windows-suddenly-being-flagged-by-anticheat/8368284) |
| **Call of Duty, Warzone** | The rules list "input mapping software" and "unapproved input modification devices". Penalties go up to permanent and hardware bans. PhoneInput isn't named. | [Activision's policy](https://support.activision.com/articles/call-of-duty-security-and-enforcement-policy) |
| **VALORANT** | No controller support on PC, and Riot Vanguard blocks drivers it doesn't accept. ViGEmBus isn't named. | [Riot](https://support.riotgames.com/valorant/performance/what-is-vanguard) |
| **ARC Raiders** | Players were banned over accessibility controllers, and at least one account was later restored. | [GamesRadar](https://www.gamesradar.com/games/third-person-shooter/arc-raiders-is-banning-people-for-using-accessibility-peripherals-so-embark-is-working-hard-to-resolve-the-issue-as-soon-as-possible/) |
| **FACEIT** (Counter-Strike and others) | Its anti-cheat blocks some drivers. Third-party guides say virtual input drivers can be among them; we couldn't confirm that with FACEIT. | [FACEIT](https://support.faceit.com/hc/en-us/articles/360014237259--Forbidden-driver-error-message-and-blocked-drivers) |

## No clear rule: don't use it online

| Game | What we found |
|---|---|
| **Fortnite** | Epic bans devices that give a competitive advantage and names Cronus. Nothing about virtual controllers. ([Epic](https://www.fortnite.com/news/fortnite-anti-cheat-update-february-27-2025?lang=en-US)) |
| **Forza Horizon 6** | Blocks "prohibited software" without listing it; warnings and bans started in December 2026. ([Forza](https://forza.net/news/forza-horizon-6-anti-cheat-update)) |
| **Destiny 2** | Bans autofire and automation. Accessibility aids are fine only if you couldn't play otherwise. ([Bungie](https://safety.bungie.net/hc/articles/42308518654100)) |
| **Marvel Rivals** | Bans adapters that turn a keyboard and mouse into a controller, and scripts. ([NetEase](https://marvelrivals.com/guide/20250226/41348_1214569.html)) |
| **Rainbow Six Siege** | Acts against devices that disguise a mouse and keyboard as a controller. ([Ubisoft](https://www.ubisoft.com/en-us/game/rainbow-six/siege/news-updates/23HvPOVDBapE7jokNWIa1E/player-protection-y9s4-update)) |
| **Rocket League, Apex Legends, GTA Online, Genshin Impact** | All have anti-cheat. We found no statement from their publishers. |

A game that isn't on this page isn't automatically fine. If it's online and has anti-cheat, treat it as "no clear rule".

## Where it's meant to be used

- Offline and single-player games without anti-cheat
- Emulators
- Several players on one computer
- Games and simulators you make yourself

## Good to know

- **Turbo buttons and combos** can count as cheating online, even with a real controller.
- **Keyboard and mouse mode** needs no driver, but it still sends generated input. The same caution applies.
- **The driver stays installed.** An anti-cheat may object to ViGEmBus while no phone is connected. If a game stops starting, uninstall it in **Windows Settings › Apps**; PhoneInput offers it again when you need it.

Know something newer, ideally with a link to the publisher? [Open an issue](https://github.com/Dr-At0mic/Phone-Input/issues).
