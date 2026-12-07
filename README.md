# TrueColorOS

Android utility for OnePlus devices (ColorOS / OxygenOS) built with Jetpack Compose, [Miuix](https://github.com/compose-miuix-ui/miuix), and [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass).

## Features

- **Always on Display** — toggles and verifies the six AOD secure settings (`Setting_AodState`, `Setting_AodState_Local`, `Setting_AodUserEnergySavingSet`, `panoramic_aod_enable`, `oplus_keyguard_panoramic_aod_support`, `oplus_keyguard_panoramic_aod_all_day_support`) with Full screen (`2`) and Partial (`1`) modes via **Shizuku** or **Root**; while none is granted the Home toggle becomes a **Grant Shizuku or root** action that asks Shizuku first and then root, without sending you to a download page.
- **Animations (`persist.sys.oplus.anim_level`)** — read and configure the Oplus animation & blur tier via Shizuku or Root, plus a system reboot with a confirmation dialog (the new level fully applies after reboot):
  - `1` — Flagship (full real-time Gaussian blur & animations)
  - `2` — Midrange (balanced transitions & lighter blur)
  - `3` — Low end (minimal animations, opaque surfaces)
- **Blurs** — Control center glass blur and animations (`debug.systemui.gaussblur_level`) and live alert blur (`debug.systemui.anim_level`), each restoring its original value on turn-off, plus a **Restart SystemUI** action. When no access is granted, a dialog offers to grant it; otherwise it explains that the change lasts until the next reboot.
- **Device** (`Settings › Device`) — model, OS build, security patch, active tweaks, and specs read from the device itself (memory, storage, display, chipset, battery).
- **Miuix UI & Reflective Liquid Glass** — floating bottom navigation bar powered by `io.github.kyant0:backdrop` (`drawBackdrop`, `vibrancy`, `blur`, `lens` with chromatic aberration, specular `Highlight.Default`, and `DampedDragAnimation`), plus dedicated `Settings › Theme` controls (`Follow system / Light / Dark`, Monet, Blur with a 2–20 dp intensity slider, Liquid glass); the floating bottom bar is always on.

## Build

Requires Android SDK Platform 37.2 (`compileSdk 37.2`, `minSdk 29`, `targetSdk 36`) and JDK 17+.

```bash
./gradlew assembleRelease
```

The built APK is output to `app/build/outputs/apk/release/`.

## License

Apache License 2.0 — see [LICENSE](LICENSE) and [NOTICE](NOTICE).

```
Copyright 2026 thedeadunknown
```
