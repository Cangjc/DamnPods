<div align="center">
  <img src="docs/icon.png" width="120" alt="DamnPods icon">
  <h1>DamnPods</h1>
  <p><strong>Brutally forcing AirPods onto HyperOS 4 — so you can ditch Xiaomi earbuds.</strong></p>
  <p>AirPods control and Xiaomi HyperOS integration for rooted Android, built on libxposed API 102.</p>
  <p>
    <a href="./README.md">简体中文</a> ·
    <a href="./README_EN.md">English</a>
  </p>
  <p>
    <img src="https://img.shields.io/badge/version-0.69-FF6B2C?style=flat-square" alt="Version">
    <a href="https://github.com/Cangjc/DamnPods/stargazers"><img src="https://img.shields.io/github/stars/Cangjc/DamnPods?style=flat-square" alt="Stars"></a>
    <a href="https://github.com/Cangjc/DamnPods/issues"><img src="https://img.shields.io/github/issues/Cangjc/DamnPods?style=flat-square" alt="Issues"></a>
    <img src="https://img.shields.io/badge/Android-15%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 15+">
    <img src="https://img.shields.io/badge/libxposed-API%20102-5C6BC0?style=flat-square" alt="libxposed API 102">
    <a href="./LICENSE"><img src="https://img.shields.io/github/license/Cangjc/DamnPods?style=flat-square" alt="AGPL-3.0"></a>
  </p>
  <hr>
</div>

## Introduction

**DamnPods** is an AirPods control module for rooted Android devices, built on **libxposed API 102** and focused on **Xiaomi HyperOS 4**. It brings a fuller system-level experience to AirPods: battery and noise-control features, Wear Detection, fixed spatial audio, and integration with the Control Center and Super Island.

The project is an independent continuation of [P.O.D.S.](https://github.com/HXLH50K/PodsOnDroid) by HXLH50K, with upstream attribution and source notices preserved. DamnPods is not Apple software and does not replace Android's own Bluetooth pairing or A2DP/HFP audio path.

> [!IMPORTANT]
> **0.69** is the first public DamnPods release. The base app and the **Wear Detection** and **fixed spatial audio** features have passed functional acceptance by the maintainer on a Xiaomi **HyperOS 4** phone with **AirPods 5 (wireless charging case, firmware 1.0.0)**. Other devices, ROMs, and AirPods models are unverified.

## Highlights

| Capability | Description |
| --- | --- |
| AirPods control | Left, right, and case battery, noise control, transparency, adaptive audio, equalizer, button and gesture settings |
| Wear Detection | Two strategies: one earbud removed and both earbuds removed; existing Auto Switch to Speaker behavior is preserved |
| Fixed spatial audio | System-level fixed spatial audio with a manual switch; requires root and is not head-tracked spatial audio |
| HyperOS integration | Super Island battery display, Control Center device card, headphone panel, and device card artwork |
| App experience | English and Simplified Chinese, light and dark themes, module self-check, redacted diagnostic export |

## Features

<details>
<summary><b>AirPods controls</b></summary>

- Left, right, and charging-case battery levels, plus low/medium battery reminders (experimental).
- Noise control, transparency, off, adaptive audio, and equalizer controls.
- Conversation awareness, personalized volume, single-ear ANC, and sleep wear pause.
- Press-and-hold cycling, microphone selection, notification tones, swipe actions, and earbud renaming.
- Head gestures (experimental) and other features that depend on model and firmware.

> Available items depend on the AirPods model and firmware.

</details>

<details>
<summary><b>Wear Detection</b></summary>

- The existing **Automatic ear detection** toggle is the only master on/off control. The **Wear detection** dropdown only selects the strategy; there is no separate Off option.
- **One earbud removed (default)**: with both earbuds out of the case, removing one pauses playback and putting it back resumes. The existing in-case exception is preserved.
- **Both earbuds removed**: playback continues while either earbud is worn and pauses only when neither is worn.
- **Auto Switch to Speaker** keeps its original behavior and stays in the same place.
- When Automatic ear detection is off, the dropdown remains visible but disabled and keeps the saved strategy.
- This is an app-side preference only. It does not change AACP, require additional root access, or add Xposed scopes.

</details>

<details>
<summary><b>Fixed spatial audio</b></summary>

- A manual switch appears at the top of the Audio card, above the equalizer, for toggling system-level fixed spatial audio.
- It requires root: the app calls hidden system audio APIs through a short-lived root helper and performs a read-only probe before writing.
- Only the fixed mode is implemented. There is no head tracking and no takeover of MiLink or the system spatial-audio UI.
- It is a global system setting and may affect other devices that use spatial audio. It is never changed automatically at boot, on connection, or when opening the app.
- Enabling requires an active Bluetooth A2DP audio output; disabling does not.

</details>

<details>
<summary><b>HyperOS integration</b></summary>

- The **HyperOS Super Island** briefly shows earbud battery information on connection; it does not stay on screen and does not send a persistent notification.
- Hooks for the Control Center device card, headphone panel, and device card artwork.
- Implemented through the `com.android.bluetooth`, `com.xiaomi.bluetooth`, and `com.android.systemui` scopes.
- These integrations are HyperOS-only; other ROMs do not have these UI adaptations.

</details>

<details>
<summary><b>App and diagnostics</b></summary>

- Built with Jetpack Compose and Miuix, with English and Simplified Chinese support.
- Module self-check to confirm that the framework loaded the module.
- Redacted diagnostic export for sharing troubleshooting information.
- No account, advertising SDK, or automatic log upload.

</details>

## Compatibility

| Item | Status |
| --- | --- |
| Android | Android 15 (API 35) or later |
| OS | Xiaomi HyperOS 4 (tested); other ROMs and vendors unverified |
| Earbuds | AirPods 5 wireless charging case, firmware 1.0.0 (tested); other AirPods models unverified |
| Framework | A module framework supporting libxposed API 102 |
| Root | Required |
| Functional acceptance | Wear Detection and fixed spatial audio passed maintainer functional acceptance on device |

<details>
<summary><b>Known limitations</b></summary>

- Apple ID / iCloud, Find My, UWB, remote case sound, and firmware flashing are not supported.
- Head-tracked spatial audio is not supported, and the system spatial-audio prompt or MiLink UI is not replaced. Fixed spatial audio is a global system switch.
- Super Island, the Control Center device card, and the headphone panel are HyperOS-only and are not guaranteed on other ROMs.
- Multi-headphone management and the first-pairing popup are outside the current scope. Other AirPods models and devices remain unverified.
- Fixed spatial audio changes a system-level setting for all compatible spatial-audio devices. Confirm the current audio output before enabling it.

</details>

## Installation

1. Prepare a rooted Android 15+ device and install a module framework that supports libxposed API 102, such as LSPosed.
2. Download and install the APK from [Releases](https://github.com/Cangjc/DamnPods/releases). If no Release is available yet, use the Artifacts from the latest successful [Actions](https://github.com/Cangjc/DamnPods/actions) run.
3. Enable the module and verify its scopes:
   - Release build: `com.cangjc.damnpods`
   - Debug build: `com.cangjc.damnpods.debug`
   - Target processes: `com.android.bluetooth`, `com.xiaomi.bluetooth`, `com.android.systemui`
   - The module declares static scopes. Select them manually if your framework does not apply them automatically.
4. Pair your AirPods in Android Bluetooth settings. Do not enable another AirPods control module at the same time.
5. If you are upgrading from P.O.D.S., uninstall the old module first. The application IDs differ, so module scopes must be selected again.
6. Open DamnPods and check the module self-check status. Grant root access when using fixed spatial audio.

## Build

Requirements: JDK 22, Android SDK Platform 36, Build-Tools 36, NDK 27, and CMake 3.22.1. The first build needs network access to download dependencies.

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

On Windows PowerShell, run the same command with `.\gradlew.bat`. The debug APK is written to `app/build/outputs/apk/debug/`. You can also run:

```bash
./gradlew :app:lintDebug
bash app/src/test/cpp/run_tests.sh
```

See [docs](./docs/) for development and device testing notes.

## Feedback

Please search existing [Issues](https://github.com/Cangjc/DamnPods/issues) before opening a new one, and include:

- Phone model, OS version / ROM, and module framework version
- AirPods model and firmware version
- Reproduction steps, expected result, and actual result
- Relevant screenshots and module logs (remove personal information first)

## Tech stack

- Kotlin / Java / C++
- Jetpack Compose + Miuix
- libxposed API 102
- Gradle + Android Gradle Plugin + CMake / NDK
- AACP and HyperOS system hooks

## License

DamnPods is licensed under [AGPL-3.0](./LICENSE). Upstream GPL-3.0 / AGPL-3.0 source notices are preserved in the corresponding files. If you distribute a modified version, follow the AGPL-3.0 requirement to make the corresponding source available.

DamnPods is not affiliated with Apple Inc. AirPods is a trademark of Apple Inc.

## Credits

| Role | Member / Project | Contribution |
| --- | --- | --- |
| Maintainer | [Cangjc](https://github.com/Cangjc) | DamnPods development and maintenance |
| Direct upstream | [P.O.D.S.](https://github.com/HXLH50K/PodsOnDroid) · [HXLH50K](https://github.com/HXLH50K) | The original project that DamnPods continues |
| Upstream implementation | [HyperPods](https://github.com/Art-Chen/HyperPods) · [Mo-SeTian/HyperPods](https://github.com/Mo-SeTian/HyperPods) | Hook and equalizer reference; equalizer adapted from [`90064bd`](https://github.com/Mo-SeTian/HyperPods/tree/90064bdc2f18215ecb5e34c5eec791ef14e5e6db) |
| Protocol reference | [LibrePods](https://github.com/librepods-org/librepods) · [OpenPods](https://github.com/adolfintel/OpenPods) | AACP, spatial audio, and related implementation reference; checked against LibrePods [`2e244d3`](https://github.com/librepods-org/librepods/tree/2e244d3fc7a52aa8bf6177480f1efa4f0d3bc415) |

## Star History

[![Star History Chart](https://api.star-history.com/svg?repos=Cangjc/DamnPods&type=Date)](https://star-history.com/#Cangjc/DamnPods&Date)
