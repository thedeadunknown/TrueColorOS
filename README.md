# TrueColorOS

![License](https://img.shields.io/badge/license-Apache--2.0-blue)
![Platform](https://img.shields.io/badge/Android-10%2B-3ddc84?logo=android&logoColor=white)
![Stack](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7f52ff?logo=kotlin&logoColor=white)
[![Release](https://img.shields.io/github/v/release/thedeadunknown/TrueColorOS?color=success)](https://github.com/thedeadunknown/TrueColorOS/releases/latest)

**Flagship ColorOS features, unlocked on every OPlus device.**

Real Gaussian blur, panoramic always-on display, stacked system animations — on ColorOS these are not hardware-locked, they are switched off behind a handful of hidden keys that the framework reads at boot. TrueColorOS flips those keys from an ordinary app, through **Shizuku**, its own built-in **Wireless ADB** pairing, or **root**: no ROM port, no TWRP, no Magisk modules, no bootloader unlock.

## Screenshots

| AOD | Animations | Tweaks | Settings |
| :--: | :--: | :--: | :--: |
| <img src="docs/aod-1.3.0.jpg" width="230" alt="Always on Display tab with AOD keys verified"> | <img src="docs/anims-1.3.0.jpg" width="230" alt="Blur and Anims tab showing Level 1 Flagship"> | <img src="docs/tweaks-1.3.0.jpg" width="230" alt="Tweaks tab with blur toggles, wallpaper blur, and smallest width DPI slider"> | <img src="docs/settings-1.3.0.jpg" width="230" alt="Settings tab"> |

---

## Why

Mid-range and older OnePlus/Oppo phones often ship with the same SurfaceFlinger and SystemUI that flagship models use. What differs is the configuration: OEMs gate the heavy blur pipeline and the panoramic AOD surface behind build-tier flags so the budget SKUs stay smooth and cool. If your device can render it, you can enable it — that is the whole idea.


## Features

### Always on Display

* Turns AOD on and off by writing the seven secure settings that actually drive it, then **reads them back and verifies all seven** — the header only says "Working" when the platform really agreed.
* **Full screen** (panoramic lock screen) or **Partial** mode.
* **All-day panoramic** toggle, independent of the master switch.
* Per-key breakdown on the Home tab, so nothing is a mystery.

### Animations

* Set the Oplus animation & blur tier (`persist.sys.oplus.anim_level`):
  * `1` — **Flagship**: full real-time Gaussian blur, flagship system animations
  * `2` — **Midrange**: balanced transitions, lighter blur layers
  * `3` — **Low end**: minimal animations, opaque surfaces
* Optional apply-on-tap, otherwise you confirm and reboot.
* Reboot row with a confirmation dialog — the tier is fully applied after boot.

### Access

* **Built-in ADB pairing** — pair straight from the app with **Wireless debugging**, exactly like a computer would. No Shizuku, no PC, no root.
* The pairing code is entered in a **notification**, so the system "pair with code" dialog never has to close; an optional accessibility helper can also read the code for you.
* Shizuku and root stay supported; **Auto** mode uses whichever access is already available.
* The ADB identity is a normal adb keypair stored in the app's private storage, so a paired device reconnects on its own.

### Tweaks

* **Control center glass blur and animations** — real glass behind the quick settings panel. Needs **ColorOS 17 or newer**; older builds ignore the key, so the toggle stays locked and says why.
* **Live blur in control center** — sets `system_material_blur_enable`, `animationBlurrySwitch` and `debug.systemui.gaussblur_level` together for live blur behind the shade.
* **Contour glow** — sets `system_material_stroke_enable` for the glow outline around surfaces.
* **Live alert blur** — notification and live-alert surfaces render with blur.
* **Wallpaper blur** — sets `animationBlurrySwitch` (`1` on, `0` off); might not work on some devices.
* **Smallest width (DPI)** — slider (`300–600 dp`) and quick presets (**Default · 360**, **Compact · 420**, **Dense · 480**) using `wm density` so you don't have to reopen Developer options after every reboot.
* Each toggle **restores the exact previous value** when switched off (including "unset"), never a guess.
* **Restart SystemUI** button applies blur changes instantly, without a reboot — root kills the process, while Wireless ADB and Shizuku crash it through the activity manager so it restarts on its own.
* Every action tells you when it is session-only, and an inline dialog offers the grant flow if access is missing.

### Updates

* The app checks the project's GitHub releases once a day and shows a **notification** when a newer build exists.
* Tapping it opens an **in-app update sheet** with the release notes, a progress bar and a one-tap download; the APK is verified to belong to TrueColorOS before the system installer opens.
* Settings → **App updates** lets you check manually at any time.

## What it changes

| Feature | Key | Value | Survives reboot |
| --- | --- | --- | --- |
| Control center glass blur | `debug.systemui.gaussblur_level` | `1` | No — restored manually or by reboot |
| Live alert blur | `debug.systemui.anim_level` | `1` | No |
| Animation & blur tier | `persist.sys.oplus.anim_level` | `1` / `2` / `3` | Yes |
| AOD master switch | `Setting_AodState` | `2` full, `1` partial, `0` off | Yes |
| AOD local state | `Setting_AodState_Local` | `1` on, `0` off | Yes |
| AOD energy saving | `Setting_AodUserEnergySavingSet` | `0` clears the block | Yes |
| Panoramic AOD | `panoramic_aod_enable` | `1` on, `0` off | Yes |
| Panoramic support | `oplus_keyguard_panoramic_aod_support` | `1` on, `0` off | Yes |
| All-day panoramic | `oplus_keyguard_panoramic_aod_all_day_support` | `1` all day, `0` off | Yes |
| Workshop AOD support | `oplus_keyguard_workshop_aod_support` | `1` on, `0` off | Yes |

The two `debug.systemui.*` keys are read by SystemUI when it starts, which is why a SystemUI restart (or reboot) is needed before you see the effect.

## Requirements

* A OnePlus / OPPO / Realme device running **ColorOS or OxygenOS** (developed and tested on ColorOS 17 / Android 17).
* **Android 10+** (`minSdk 29`).
* **One** of these to perform the writes:
  * the app's own **Wireless ADB pairing** (Android 11+, no extra app, no root), or
  * **Shizuku** (no root needed), or
  * **root** (Magisk, KernelSU, APatch).
* The app itself needs no special permissions to change settings; it only uses the network to check for and download updates from GitHub.

## Install

1. Download the latest APK from [**Releases**](https://github.com/thedeadunknown/TrueColorOS/releases/latest) and install it (allow installs from your browser or file manager).
   * *If Google Play Protect blocks the install:* temporarily turn off **Scan apps with Play Protect** (Play Store → Profile → Play Protect → Settings), install the APK, and turn it back on afterward (or install via `adb install`). Play Protect's Enhanced Fraud Protection blocks sideloaded APKs that declare an Accessibility Service (used by the optional auto-pairing helper to read the 6-digit Wireless debugging code) and `REQUEST_INSTALL_PACKAGES` (used by the in-app GitHub updater).
2. Open the app and give it shell access — tapping **Grant Shizuku, ADB, or root** on the Home tab opens the pairing sheet. Pick whichever suits you:
   * *Wireless ADB (no extra app):* open **Settings → Wireless ADB** in the app and tap **Pair manually via notification**. It opens Developer options and posts a notification with a code field; on the phone open **Developer options → Wireless debugging → Pair device with pairing code**, then type the 6-digit code into the notification — the system dialog stays open while you do. Done — the app keeps its own adb key.
   * *No typing at all:* enable the TrueColorOS accessibility helper once (Settings → Accessibility → TrueColorOS), then use **Pair automatically**; it opens the dialog and reads the code by itself.
   * *Shizuku:* install [Shizuku](https://shizuku.rikka.app/), start it via Wireless debugging or ADB, then approve the permission prompt.
   * *Root:* grant the superuser prompt when it appears.
3. Flip a toggle — or open **Tweaks** / **Animations** for the rest.
4. Restart SystemUI (or reboot) when the app tells you to, so the new values are picked up.

## Notes and caveats

* Blur toggles are **intentionally temporary**: the ROM rewrites those keys at boot, so the app re-reads them on launch instead of pretending they stick.
* Turning a toggle off restores the value that was captured *before* it was enabled — including leaving the key unset if that is how it started.
* The animation tier is persistent; changes look their best after a reboot.
* `debug.*` properties are unofficial, so some builds may ignore them. The app reports what it actually read back rather than assuming success.

## Build from source

Requires **JDK 17** and **Android SDK Platform 37** (`compileSdk 37`, `targetSdk 36`, `minSdk 29`).

```bash
git clone https://github.com/thedeadunknown/TrueColorOS.git
cd TrueColorOS
./gradlew assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`. Release builds are currently signed with the debug keystore, which is fine for sideloading; supply your own keystore before distributing widely.

## Project layout

```
app/src/main/java/com/truecoloros/app/
├── AodViewModel.kt          state, shell access, prop backups and restores
├── access/ShellAccess.kt    Shizuku + root backends behind one interface
├── access/AdbAccess.kt      built-in ADB client and Wireless debugging pairing
├── access/AdbPairingService.kt  foreground pairing notification with the code field
├── access/PairAutoService.kt    accessibility helper that reads the code for you
├── data/                    AOD keys, on-device spec detection, prefs
├── update/                  GitHub release check, update notification, APK download
├── model/                   UI state and access rules
└── ui/                      Compose screens, liquid-glass bottom bar, theme
```

## Troubleshooting

| Symptom | Fix |
| --- | --- |
| Play Protect says "App blocked to protect your device" | Play Protect blocks sideloaded apps declaring `BIND_ACCESSIBILITY_SERVICE` (auto-pairing helper) and `REQUEST_INSTALL_PACKAGES` (in-app updater). Temporarily disable **Scan apps with Play Protect** in Play Store → Play Protect → Settings, install the APK, then re-enable it (or install via `adb install`) |
| Toggles do nothing / "No shell access" | Pair Wireless ADB, or grant Shizuku / root, from Settings |
| Typing the code manually fails | Enter the code in the **notification**, not in the app: Android cancels the pairing dialog as soon as another app comes to the front, so the app's own window cannot reach it |
| Pairing notification is silent or missing from the status bar | The pairing notification uses a high-importance channel so it stays out of the silent section. If it is still hidden, allow notifications and status bar icons for TrueColorOS in Settings → Notifications |
| ADB pairing fails or disconnects | Keep **Wireless debugging** on — the port changes when it is toggled, so re-pair from Settings |
| Blur set but nothing changed | Tap **Restart SystemUI** on the Tweaks tab |
| Animations unchanged | Reboot once so the tier applies system-wide |
| AOD says "Partially active" | Some keys are still `0`; reopen the app to re-verify |

## Credits

### Contributors

* [**@lemiion**](https://github.com/lemiion) — UI design and refinement

### Built with

* [Miuix](https://github.com/compose-miuix-ui/miuix) — Compose design system
* [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) — liquid glass backdrop
* [Shizuku](https://github.com/RikkaApps/Shizuku) — ADB-level shell without root
* [Kadb](https://github.com/flyfishxu/Kadb) — pure-Kotlin ADB client and pairing used by the built-in access mode

## License

Apache License 2.0 — see [LICENSE](LICENSE) and [NOTICE](NOTICE). Trademarks and brand names belong to their owners.

```
Copyright 2026 thedeadunknown
```

**Disclaimer:** not affiliated with OPPO, OnePlus, or ColorOS. These are unofficial tweaks; flashing nothing and installing nothing system-level, but use your own judgement.
