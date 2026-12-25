<img src="docs/icon.png" width="160" alt="DamnPods icon" align="right">

# DamnPods

An Android module for AirPods on rooted Android with libxposed API 102. DamnPods is an independent continuation of [P.O.D.S.](https://github.com/HXLH50K/PodsOnDroid) by HXLH50K, focused on AirPods control and Xiaomi HyperOS integration.

**Compatibility:** Android 15 (API 35) or later, root, and a module framework that supports libxposed API 102. The base app has been tested on AirPods 5 with Xiaomi HyperOS 4; the Wear Detection modes and fixed spatial audio pass local unit and build checks but still need on-device validation on that device. Other combinations are unverified. The native battery island and headphone card are HyperOS-only.

## Features

- AirPods battery levels, noise control, transparency, adaptive audio and equalizer controls
- Wear Detection with "One earbud removed" and "Both earbuds removed" pause behavior
- Fixed spatial audio controlled through a short-lived root helper
- HyperOS Super Island battery display, device card hooks and the headphone panel
- English and Simplified Chinese UI

## Install

1. Download and install the signed beta APK from [GitHub Releases](https://github.com/Cangjc/DamnPods/releases).
2. Enable `com.cangjc.damnpods` in your module manager and select the applicable scopes: Android Bluetooth, plus Xiaomi Bluetooth and SystemUI on HyperOS.
3. Pair your AirPods in Android Bluetooth settings. Do not run another AirPods control module alongside DamnPods.

If you are upgrading from P.O.D.S., uninstall the old module first. DamnPods uses the application ID `com.cangjc.damnpods`, so Android treats it as a separate app and module scopes must be selected again.

## Build

Requirements: JDK 22, Android SDK platform 36, build-tools 36, NDK 27 and CMake 3.22.1.

```powershell
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`. Run Android lint with `./gradlew :app:lintDebug` and the native C++ tests with `bash app/src/test/cpp/run_tests.sh`.

## Docs and license

See the [project docs](docs/) for development and device testing.

Licensed under [AGPL-3.0](LICENSE). DamnPods is based on [P.O.D.S.](https://github.com/HXLH50K/PodsOnDroid) and [HyperPods](https://github.com/Art-Chen/HyperPods) and its [Mo-SeTian fork](https://github.com/Mo-SeTian/HyperPods), with references from [LibrePods](https://github.com/librepods-org/librepods) and [OpenPods](https://github.com/adolfintel/OpenPods). The equalizer was adapted from [HyperPods `90064bd`](https://github.com/Mo-SeTian/HyperPods/tree/90064bdc2f18215ecb5e34c5eec791ef14e5e6db) and checked against [LibrePods `2e244d3`](https://github.com/librepods-org/librepods/tree/2e244d3fc7a52aa8bf6177480f1efa4f0d3bc415). Upstream GPL-3.0 and AGPL-3.0 source-file notices are preserved.
