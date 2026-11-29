# Sweet Logo Studio

A root Android app for changing the **Mi logo** (bootloader splash in the `logo` partition) and **OS boot animation** on the Redmi Note 10 Pro / Pro Max (`sweet`, `sweetin`).

## Features

- **Home, Logo & Animation tabs**: View your active bootloader splash and looping boot animation at a glance, or toggle between custom and stock boot animation.
- **Logo & Animation Libraries**: Browse built-in splashes, imported TWRP/OrangeFox splash zips or `logo.img` files, and custom boot animations with long-press multi-select delete.
- **Studio Editor**: Turn any image, GIF, animated WebP, or video into a custom boot logo and/or matching boot animation (1080 × 2400, 24 or 30 fps, loop or hold last frame) with fit, scale, offset, background color, and duration controls.
- **Safe Partition Flashing**: Validates `logo` partition layout, backs up your original logo automatically, verifies readback after flashing, and auto-restores on mismatch.
- **In-Memory Boot Animation**: Applies custom `bootanimation.zip` via bind-mount over `/product/media/bootanimation.zip` at boot without modifying `product`, `system`, or `vbmeta` partitions.
- **Backup & Restore**: One-tap restore of the original logo, partition/backup verification, and reboot controls.
- **Appearance**: Light / Dark / System theme, Liquid Glass, Native Blur, and Solid surface modes.

## Requirements

- Redmi Note 10 Pro / Pro Max (`sweet` / `sweetin`)
- Root access (KernelSU / Magisk)
- Android 13+ (minSdk 33)

## Build

Open `android/` in Android Studio or run:

```bash
cd android
./gradlew :app:assembleDebug :app:testDebugUnitTest
```
