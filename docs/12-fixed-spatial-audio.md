# 12 Fixed spatial audio

**Version:** 1.3
**Date:** 2026-12-25
**Status:** Implemented — functionally accepted by the maintainer on 2026-12-25; publication pending

Revision 1.1 adds the autostart, reboot, and Xposed-hook independence
clarification. The feature scope and inline placement decision are unchanged.
Revision 1.2 records implementation and local verification; device acceptance
is still pending.
Revision 1.3 records maintainer functional acceptance on the current HyperOS 4
test device; publication is pending.

This document specifies an optional, root-only **fixed spatial audio** switch
for AirPods audio. It records the intended architecture, the exact scope, and
the bug review behind the implementation. The implementation follows this
design. The maintainer reported functional acceptance passed on 2026-12-25; this
document does not substitute for that device report.

The design derives from a comparison with LibrePods 1.0.10-RC3, which contains
a working fixed-mode Spatializer path and a larger head-tracked path. Only the
fixed-mode subset is in scope here. Any code copied or adapted from LibrePods
must first have its license, attribution, and provenance checked against the
existing project policy; do not import its Git ancestry.

## 1. Decision requested

1. Approve **system fixed spatial audio** as an optional feature of DamnPods
2. Keep it **root-only** and under explicit user control.
3. Limit phase 1 to a manual global switch in the app, placed inline at the top
   of the headphone **Audio** card above the equalizer. Do not add a separate
   settings destination/page, head tracking, MiLink/Xiaomi Interconnectivity UI,
   automatic per-device management, or a new Xposed scope.
4. Before any enable/disable code is written, run a **read-only root probe** on
   the test device to prove which hidden `IAudioService` methods and mode values
   exist on this ROM.

The existing product text excludes system *head-tracked* spatial audio
(`docs/02-product.md:106`) and requires a recorded decision plus separate
acceptance for future additions (`docs/02-product.md:115`). Fixed system
spatial audio is adjacent to that exclusion and changes global audio behavior,
so it still needs the decision above; it must not appear as an accepted product
feature merely because this design exists.

## 2. Scope

### Goals

- Enable or disable the Android system Spatializer in its **fixed** mode:
  spatializer enabled, head tracking disabled.
- Make the state clear, the effect reversible, and failures visible.
- Reuse the app's existing root, settings, and localization patterns without
  adding a root manager, background service, or new system-process hook.
- Make the feature safe to leave untouched: no automatic changes on app start,
  leaving the Audio card, connection changes, or boot.

### Non-goals

- A separate settings destination, page, or Tools entry for this control.
- Head-tracked spatial audio, UHID head tracking, or the
  `librepods-headtracker` helper.
- MiLink headphone UI, `com.milink.service` hooks, or changes to the current
  Xposed scope (`com.android.bluetooth`, `com.xiaomi.bluetooth`,
  `com.android.systemui`).
- Dolby, HRTF, equalizer, or per-app audio-session processing.
- Any change to AACP packets, ear detection, head gestures, or the
  `HeadTrackingStream` ownership model.
- Automatic "turn on when AirPods connect" or "turn off when they disconnect".
  A persistent app-side service or host-originated broadcast would be required,
  and that is a separate design and acceptance problem.
- Rootless support, a root manager UI, or an Xposed fallback.

## 3. Evidence and constraints

### What the reference implementation does

The fixed-mode path in LibrePods calls the hidden audio service through a short
root process rather than through the Bluetooth hook or the app UI process. On
the inspected version the sequence is:

- Enable fixed: set the Spatializer enabled, then set the desired head-tracking
  mode to its disabled marker (`-1`).
- Disable: clear the desired head-tracking mode to the disabled marker, then
  disable the Spatializer.
- Query: read the enabled flag, desired head-tracking mode, and actual
  head-tracking mode for verification.
- Only the head-tracked mode also checks for and runs the UHID helper. Fixed
  mode does not need that helper.

Those ordering details and numeric values came from the reference
implementation, not from a HyperOS 4 probe. Treat them as hypotheses to verify,
not as a stable public API.

### PodsOnDroid constraints

- Application ID `com.cangjc.damnpods`, retained namespace
  `moe.chenxy.hyperpods`, minimum Android 15. The test target is `houji` on
  HyperOS 4 (`OS4.0.0.14.XNCCNXM`); the AirPods target is the AirPods 5
  wireless-charging variant. Physical listening acceptance needs the user and
  the AirPods.
- The app is an API-102-only libxposed module. It has no rootless path and no
  legacy Xposed fallback. Root is already accepted for narrowly scoped actions.
- `app/src/main/AndroidManifest.xml:1-52` declares no app-side service. Its
  only extra permissions are `VIBRATE` and `MODIFY_AUDIO_SETTINGS`; there is no
  `BLUETOOTH_CONNECT`.
- `app/src/main/java/moe/chenxy/hyperpods/utils/ScopeRestart.kt:380-462`
  already shows the preferred short-lived root pattern: `su -c`, a bounded
  timeout, bounded output, upfront validation, and a policy-generated command
  rather than arbitrary user text. Its `ScopeRestart.Command` allowlist is for
  scope restarts, not for this feature; do not overload it.
- `docs/03-architecture.md` establishes app-side root management, an explicit
  policy for root actions, and isolation from OEM hooks. A root command must
  not be exposed through a broadcast or the app preferences provider.
- The project has JVM unit-test dependencies (`junit`, `mockito`, and
  `org.json`) and Android instrumentation dependencies. Release builds enable
  minification. Both facts matter below.

### Why not a public audio API?

The public `Spatializer` API is scoped to an application's own audio session.
It cannot change the global system Spatializer setting used for a Bluetooth
A2DP route. The global setting lives behind `IAudioService`, which is not a
public API. Root is therefore required for this specific feature, and its
signatures and permission checks are ROM-version risks.

## 4. User experience

### Entry point

Place the control at the top of the **Audio** card on the headphone detail
("More") page, immediately above the equalizer link. The card is rendered by
`app/src/main/java/moe/chenxy/hyperpods/ui/PodDetailPage.kt:344-440`, and the
equalizer link starts at line 350; insert the spatial-audio control ahead of
that link without a model or equalizer-capability condition. Do not add a
settings destination, a new page, a Tools entry, an icon, or a settings-page
dispatch.

Do not put this control in
`app/src/main/java/moe/chenxy/hyperpods/ui/components/HeadTrackingPage.kt`.
That page owns a transient AACP preview session: its lifecycle starts and
stops the preview stream and ends when the page leaves the foreground.
Coupling a global system switch to it would make leaving a debug page disable
audio, or make preview cleanup race with a spatializer command. The inline
control must not acquire `HeadTrackingStream`.

A compact `FixedSpatialAudioControl` composable renders one controlled switch
(`SuperSwitch`-style row) with a status summary. The summary must state the
confirmed state and include the system-wide/root warning while the control is
Off or On. Keep user-facing text in English and Simplified Chinese resources,
for example new `spatial_audio_strings.xml` files in both `values` and
`values-zh-rCN`.

### Inline behavior

The control is a view of a process-scoped, single-flight spatial-audio
controller, not a page. The controller, not a composable's `remember`, owns
the last probe, the busy flag, and the last error; scrolling, recomposing, or
navigating away must not create a second controller or lose an in-flight
mutation.

- Probe once when the Audio card first becomes actually visible after the
  headphone detail page becomes active. The page already retains a
  `LazyListState`; use its visible-item information rather than a composition
  side effect, because the card can be below the fold and LazyColumn may
  compose an item before it is visible. Do not probe merely because the page
  opened, on every scroll step, or from background polling.
- Probe again when the app returns to the foreground while the Audio card is
  visible, after every completed mutation, after a timeout/cancellation, and
  when the user chooses the compact Retry/Refresh action. Do not re-run the
  probe for ordinary recomposition.
- The switch reflects only confirmed probe results. Tapping it requests one
  enable or disable intent; while the controller is busy the switch is
  disabled. A command being sent is not success.
- After every mutation, probe the actual state before updating the switch. If
  the state changed meanwhile or the write is partial, show the mismatch state
  and preserve the actual system state.
- Allow disabling a confirmed fixed state even when the A2DP route guard is
  ambiguous. Do not allow enabling without the guard.
- Show a compact Retry/Refresh row for `Other mode`, `Unavailable`, and a
  failed initial probe; the switch alone must not be the only recovery action.
  Retry only runs a read-only probe unless the user subsequently taps the
  switch.
- Keep state across page navigation and app backgrounding because it belongs
  to the process-scoped controller. Leaving the Audio card, the page, or the
  app must not disable the system setting. No service is used; after process
  death the next probe rediscovers the state.
- Show root-denied, cancelled, timeout, unsupported-API, and route-guard
  messages in the status summary without an optimistic switch change. Do not
  silently reopen a root prompt.
- Do not automatically disable on leaving the page, app backgrounding, or
  AirPods disconnect. The system setting remains visible and reversible in the
  Audio card, which is the expected behavior of a global switch.

### State presentation

| State | Meaning | Inline action |
|---|---|---|
| Unknown | No probe has succeeded for the current activation | Wait for the visibility-triggered probe; Retry if it failed |
| Off | Probe reports Spatializer disabled | Tap switch to enable fixed |
| On — fixed | Probe reports enabled with the fixed/disabled-tracking mode | Tap switch to disable |
| Other mode | Probe reports enabled, but not the expected fixed state (for example, another head-tracking mode) | No write; explain that another mode owns it; offer Retry |
| Unavailable | Root denied, service unavailable, unsupported API, timeout, or unparseable output | Retry |
| Busy | A query or mutation is in progress | Wait; no second command |

`Unknown` and `Unavailable` are not `Off`. A failed refresh must never make the
switch look off.

### Enabling preconditions

Before sending an enable request, the app should verify that at least one
Bluetooth A2DP output is currently present through the public
`AudioManager` device list. If none is present, do not enable and show a
message asking the user to connect Bluetooth audio first. This guard reduces
accidental changes when only the phone speaker is active; it does **not** prove
that the output is an AirPods device. The control must still describe the effect
as global.

The guard's permission behavior, its result during calls/HFP, and whether it is
reliable on HyperOS 4 are open questions. A failed or ambiguous route query
must fail closed for enabling; disabling a confirmed fixed state remains
available so the user is never trapped in the on state.

## 5. Architecture

### Components

1. **Root entry class in the app APK.** A minimal Java or Kotlin entry class
   with a static `main(String[])`, invoked by `/system/bin/app_process` with the
   app APK on `CLASSPATH`. It has no Context, no Compose/AndroidX dependency,
   and no native library. It performs reflection against the audio service and
   handles only three fixed commands:
   - `probe`
   - `enable-fixed`
   - `disable-fixed`
2. **App-side controller.** Validates arguments, builds the root invocation,
   serializes commands, applies timeouts, parses the fixed output, and maps
   failures to UI states. It runs on a background dispatcher.
3. **Inline control and controller state holder.** The process-scoped
   controller owns the state table, visibility/lifecycle trigger, and
   single-flight queue; the compact Audio-card composable only renders it and
   sends user intent. There is no standalone page.
4. **Resources and tests.** Strings and accessibility text in both locales;
   JVM unit tests for pure policy, quoting, parsing, and state decisions.

Nothing is added to `hyperpods.cpp`, the native CMake target, the Xposed hooks,
or the exported providers/receivers.

### Root command contract

Commands and arguments are fixed. The only interpolated value is the app's
current base APK path, obtained from the package manager at invocation time so
an app update cannot leave a stale path.

- **Invocation:** a root shell runs the app_process entry from the app APK,
  for example `CLASSPATH=<apk> /system/bin/app_process /system/bin
  <entry-class> <command>`. The exact entry class and argument layout are an
  implementation detail, but must be fixed and covered by tests.
- **Quoting:** POSIX single-quote the APK path and every argument. Reject NUL
  and newline characters. Do not pass user text, a package name, or a mode
  number from the UI. The APK path is package-manager data, not context input,
  but it is still shell-interpolated and must be quoted.
- **Preconditions inside the helper:** `enable-fixed` must verify that the
  current state is disabled before changing anything. `disable-fixed` must
  verify that the current state is the expected fixed state before changing
  anything. If the current state changed after the app's probe, the helper
  returns a mismatch and performs no write. This closes the ordinary
  check-then-act gap without pretending to be atomic across processes.
- **Output protocol:** machine-readable `key=value` lines with a fixed key
  set, for example `ok`, `enabled`, `desired`, `actual`, and a fixed error
  token. Validate exit status, every key, duplicate keys, integer range, and
  output length. Never parse localized log text as protocol. Limit captured
  output (a few kilobytes is enough) and never log unbounded vendor messages.
- **Known hidden API hazards:** `ServiceManager.getService("audio")`,
  `IAudioService$Stub.asInterface`, and the mode constants are hidden symbols.
  Reflect only after checking the method and constant exist. A
  `SecurityException`, `NoSuchMethodException`, `ClassNotFoundException`,
  `InvocationTargetException`, binder crash, or an unexpected return type must
  stop before a second mutation and be reported as an unavailable/unsupported
  state. The exact method overloads and disabled-mode value must be verified
  on the test ROM.
- **Bounds:** a root-side hard timeout kills a hung helper, and a longer
  app-side timeout bounds the root permission prompt. Initial values should be
  chosen from the existing root pattern and measured on the device (the
  existing runner uses an 8-second budget; the root prompt may need a longer
  app-side allowance). On an app-side timeout or cancellation, kill the
  client and re-probe on the next attempt; do not assume a partial write did
  or did not happen.
- **Mutation lifetime:** once a mutation has started, do not abort it merely
  because the Audio card, detail page, or Activity was closed/backgrounded.
  The helper is short-lived and bounded; a later probe rediscovers the system
  state. Cancel the client before starting if the user cancels the prompt. A
  root-side kill can happen between
  the two Binder calls, so the helper must make a best-effort rollback on a
  failed enable (attempt to disable again) and always report the final probed
  state. The app then reports a mismatch rather than success.
- **Serialization:** use one single-flight controller (mutex/actor with an
  operation generation). Queries and mutations must not overlap. A stale
  result from an earlier operation must not overwrite a later confirmed state.
  If a user taps rapidly, coalesce or queue at most one pending intent and
  ensure the final confirmed state corresponds to the last accepted intent.

### Persistence and ownership

The **system** owns the Spatializer state. Do not add a "spatial audio enabled"
flag to `AppPreferences`, do not mirror it to the Bluetooth host, and do not
reapply it on app start. A persisted shadow copy would immediately drift after
a reboot, a system UI change, another app, or an uninstall.

The app owns only transient UI state (last probe, in-flight operation, last
error) and may keep diagnostic timestamps locally. It must display the
authoritative probe after every operation, when the Audio card becomes
visible, and when the app resumes while the card is visible.
No cross-process IPC is introduced. In particular, do not add a command to
`AppPreferencesProvider`, which serves fixed app-policy fields to the
Bluetooth UID, and do not use the existing broadcast helpers for a privileged
audio action.

### Autostart, reboot, and hook independence

This feature does not add an automatic startup path. There is no boot receiver,
no foreground or background service, and no startup hook for it. The root helper
is a short-lived `app_process` call made only by an explicit user action. The
Pods application therefore does not need to autostart or remain running after a
toggle, and the fixed state is not re-applied when the phone boots.

The fixed state is a system-level Spatializer setting. The platform's
[spatial-audio implementation guidance](https://source.android.com/docs/core/audio/implement-spatial-audio)
states that the user-selected enabled/disabled state and head-tracking
selection persist across phone reboot and headset unpair/repair. The app relies
on that system persistence instead of keeping a shadow copy. HyperOS 4 is not
assumed to match this contract until the device check confirms it. If it resets
or behaves differently, the app reports the observed system state rather than
silently re-enabling.

Xposed hook loading is independent of this feature and of launching the Pods
UI. LSPosed loads the module's hook entry in each scoped host process
(Bluetooth, Xiaomi Bluetooth, SystemUI) when that process starts. This change
adds no scope and no hook. After a reboot those hooks continue to be loaded by
the framework without the user opening the Pods application. The
fixed-spatial-audio feature does not depend on those hooks, and those hooks do
not depend on this feature's root call.

Uninstalling the module and app removes the UI and code but does not undo a
global system setting that was already changed. The limitation already recorded
in B15 remains; a later installation or probe displays the actual state.

### Packaging requirements

- The root entry class and its static `main` must survive release shrinking and
  obfuscation. Add an explicit keep rule in `app/proguard-rules.pro` and test
  the release APK (not only debug): verify the class/method is present in DEX
  and that the root invocation loads it. A renamed or removed class is a
  release-only failure.
- The class must load without initializing an Activity, Application, or AndroidX
  component. Keep it free of resource lookups, Context calls, and new native
  dependencies.
- No manifest permission is added for root itself. If any later route check
  needs a new Android permission, that is a separate review; do not silently
  add `BLUETOOTH_CONNECT`.

## 6. Pre-implementation bug review

This is a risk checklist, not a claim that the feature is bug-free. Each row
needs either a prevention rule in the implementation or an explicit device
test before acceptance.

| ID | Possible bug / failure | Why it can happen | Prevention or test |
|---|---|---|---|
| B01 | Switch shows on after a denied root request | Optimistic UI updates before confirmation | Only confirmed probe results drive the switch; root denial maps to Unavailable |
| B02 | UI freezes or ANRs during `su` | `su`/permission prompt blocks the main thread | Run every command off the main thread; bounded app timeout and cancel path |
| B03 | Last command wins the wrong way | Two rapid taps produce overlapping root processes | Single-flight controller, generation check, one pending intent, final probe |
| B04 | Shell injection through paths or arguments | APK path inserted into a root shell string | Fixed commands/arguments, strict quoting, reject NUL/newline, unit tests |
| B05 | Release build cannot find the helper class | R8 renames, shrinks, or strips `main` | Keep rule; inspect release DEX; run the actual invocation on a release artifact |
| B06 | Probe/enable fails on HyperOS 4 | Hidden method signatures, mode constants, or binder permissions differ | Read-only probe first; preflight reflection; fail closed with a mapped error |
| B07 | Partial transition leaves an unexpected mode | Enable succeeds but setting disabled tracking fails, or the reverse | Helper rollback on failed enable; re-probe; never report success without verified final state |
| B08 | Success is reported before the audio service applies it | Vendor service updates state asynchronously or caches actual mode | Bounded re-probe after mutation; classify mismatches; avoid an infinite retry loop |
| B09 | A pre-existing head-tracked mode is overwritten | Global state has no ownership marker | Probe before writes; refuse enable in Other mode; do not auto-disable someone else's mode |
| B10 | Enable happens with no usable audio route | Only speaker is active, or a call moved audio to HFP | A2DP route precondition; fail closed on ambiguous route; test during a call; disabling remains possible |
| B11 | API state says on, but AirPods sound unchanged | Spatializer may not apply to this A2DP device/OEM stack | Treat audible result as a separate acceptance gate; do not call API readback proof |
| B12 | UI goes stale after external changes | System settings, another app, or the system toggles the state | Refresh on foreground/page resume, when the Audio card becomes visible, and on Retry; never persist/enforce a desired copy |
| B13 | Leaving the app disables audio unexpectedly | Feature tied to Activity/page/composition lifecycle | Inline view of a process-scoped controller; no auto enable/disable on dispose/background; no service |
| B14 | App update breaks the root command | Cached APK path is stale after update | Obtain `sourceDir` at each invocation; test across an app update |
| B15 | Reboot/uninstall leaves the global state on | System owns the setting; no app cleanup hook | Document the limitation and show the actual state next time; do not promise automatic reset |
| B16 | Root prompt is cancelled and the inline control sticks in Busy | Timeout/kill handling misses the waiting `su` process | Explicit cancel/timeout path, kill client, restore UI, re-probe |
| B17 | Preview cleanup or call gestures interfere | Reusing `HeadTrackingStream` or `HeadTrackingPage` | No stream acquisition, no AACP changes; rerun pose/gesture and call tests |
| B18 | Feature escapes the app boundary | A root command or state setter is exposed by broadcast/provider | App-process-only controller; no exported command; no new Xposed scope |
| B19 | Localization or accessibility regression | Hardcoded strings, color-only status, missing zh-CN keys | Resource keys in both locales; textual state and semantics; both locales reviewed |
| B20 | Failed probe appears as off | Defaulting to false or retaining a stale cached state | Distinct Unknown/Unavailable states; no stale current-state display |
| B21 | Mystery failure from vendor output | Parsing localized logs or unbounded output | Fixed output protocol, length cap, strict validation, mapped errors |
| B22 | License/provenance defect | Direct copying from the reference implementation | Review license and attribution before adapting code; record provenance in project docs |
| B23 | Inline control disappears or launches duplicate commands while the list scrolls | The control is owned by a LazyColumn item or starts work from composition | Process-scoped single-flight controller; visibility latch and operation generation; scroll/navigation tests |
| B24 | A root prompt appears before the feature is on screen | Probe tied to detail-page entry instead of card visibility | Visibility-gated once-per-activation probe; verify opening the page off-screen does not prompt; no per-scroll probe |
| B25 | Placement shifts or disappears with model/EQ support | Inserting the control after the conditional equalizer link or gating it on equalizer support | Insert first in the Audio card, unconditionally; layout test above the equalizer link |

The most important unknown is **B06**: until a read-only probe succeeds on the
target device, the existence of the API path is an assumption. The most
important product unknown is **B11**: the hidden API state is not evidence that
the AirPods actually sound spatialized.

## 7. Test and acceptance plan

### JVM unit tests (no device)

- Quote/escape the APK path with spaces, single quotes, and unusual characters;
  verify NUL/newline rejection.
- Parse valid, missing, duplicate, malformed, and oversized protocol output.
- State classifier: disabled, fixed, other mode, unknown, error.
- Precondition policy: enable only from Off with A2DP present; disable only
  from fixed; no writes from Other/Unknown.
- Serialization: two intents in flight, stale result arrival, timeout and
  cancellation, final state equals the last accepted intent.
- Error mapping and no optimistic success.

### Read-only device probe (first implementation gate)

On the real HyperOS 4 test device with root:

1. Confirm `su` is available and the helper loads from the installed APK.
2. Confirm the hidden audio service/interface and required methods exist.
3. Record baseline `enabled`, `desired`, and `actual` values with no mutation.
4. Inspect permission/SELinux failures without retrying with broader
   privileges.
5. Only after this passes should enable/disable code be merged or installed.

No enable should be attempted during the probe stage.

### Hardware acceptance (user operates the phone and AirPods)

- Baseline off: opening the page and scrolling the Audio card into view shows
  Off; leaving the page or app changes nothing.
- Placement: the control is at the top of the Audio card, immediately above the
  equalizer link, for models with and without equalizer support; no Tools entry
  or separate page exists.
- Visibility/lifecycle: opening the page while the Audio card is below the fold
  does not invoke `su`; scrolling it into view probes exactly once; scrolling
  out and back, recomposition, navigation, and foreground/background do not
  create overlapping operations or repeat probes per scroll.
- With AirPods connected over A2DP: explicit enable, re-probe confirms fixed,
  user listens to a known spatial-audio source and reports the audible result.
- Explicit disable: re-probe confirms off and normal stereo returns.
- Repeat rapidly; the final confirmed state matches the last accepted intent.
- Start/end a phone call; check HFP behavior and that the app did not force a
  state during the call.
- Disconnect/reconnect AirPods and change to another Bluetooth/spatial-capable
  output; verify the global warning is accurate and the state remains
  observable.
- Deny root, cancel the root prompt, and simulate timeout; the control recovers
  with no write, no false On, and no stuck Busy state; Retry is usable.
- Reboot without launching Pods; reopen the Audio card and display the actual
  system state without automatic reapplication. Confirm the Bluetooth, Xiaomi
  Bluetooth, and SystemUI Xposed hooks load in their scoped processes after the
  reboot without the Pods UI starting.
- Check the existing pose/gesture preview, head-tracking preview lifecycle,
  and call gestures still behave unchanged.
- Check release artifact with minification enabled, both locales, accessibility,
  and no new exported control.

### Acceptance criteria

1. The read-only probe either proves the API path on the target ROM or fails
   safely with a clear error; no speculative enable path ships without it.
2. Every state change is user-initiated, serialized, bounded, and confirmed by
   a post-write probe. No automatic application on launch, leaving the
   card/page, connect, disconnect, or boot.
3. Root denial, cancellation, timeout, partial failure, unsupported API, and
   malformed output never crash the app or leave a false success state.
4. There is no new standalone settings destination/page, app service, exported
   command, cross-process preference, Xposed scope, AACP change, or native
   helper.
5. The feature is clearly described as global and root-only; both supported
   locales and the accessibility path are verified.
6. The existing head-tracking and call-gesture behavior is regression-tested.
7. Physical audible behavior with AirPods 5 is accepted by the user; API
   readback alone is not acceptance.

## 8. Implemented file and documentation changes

The implementation uses these files:

- `app/src/main/java/moe/chenxy/hyperpods/utils/FixedSpatialAudio.kt` — pure
  state/precondition/parser policy (name is illustrative).
- `app/src/main/java/moe/chenxy/hyperpods/utils/FixedSpatialAudioController.kt`
  — root invocation, timeouts, serialization, error mapping.
- `app/src/main/java/moe/chenxy/hyperpods/SpatializerRootCommand.java` — the
  app_process entry with a static `main`; no Context or UI dependencies.
- `app/src/main/java/moe/chenxy/hyperpods/ui/components/FixedSpatialAudioControl.kt`
  — compact inline control, status summary, and Retry action.
- `app/src/main/java/moe/chenxy/hyperpods/ui/PodDetailPage.kt` — insert the
  control first in the Audio card (`more_audio`), above the equalizer link;
  wire the visibility/activation probe trigger.
- `app/src/main/res/values/spatial_audio_strings.xml` and
  `app/src/main/res/values-zh-rCN/spatial_audio_strings.xml` — all user-facing
  strings.
- `app/proguard-rules.pro` — keep rule for the root entry class.
- `app/src/test/java/moe/chenxy/hyperpods/utils/FixedSpatialAudioTest.kt` —
  JVM policy, quoting, parsing, and timeout/serialization tests, with
  `FixedSpatialAudioControllerTest.kt` covering controller behavior.
- When the feature is accepted, update `docs/02-product.md` scope/exclusions,
  `docs/04-delivery-plan.md` milestone/acceptance records, and the root
  management section of `docs/03-architecture.md` as appropriate.

No changes were made to `hyperpods.cpp`, CMake, hook entry/scope files,
`HeadTrackingPage`, `HeadTrackingStream`, `HyperPodsBroadcasts`,
`AppPreferencesProvider`, or MiLink integration.

## 9. Open questions and gate records

Revision 1.2 recorded passing debug builds and unit tests. The maintainer
reported functional acceptance passed on 2026-12-25; the gate notes below remain
regression references.

1. **Read-only probe result:** which hidden methods/constants exist, and what
   are the baseline enabled/desired/actual values on `houji` HyperOS 4?
2. **Fixed predicate:** does the system report actual head tracking as the
   disabled marker while fixed spatialization is active, and do those values
   vary by route, call state, or system UI?
3. **Audible effect:** does enabling the global Spatializer change playback
   through AirPods 5 over A2DP on this ROM, and is the effect acceptable?
4. **Route guard:** is the AudioManager A2DP check reliable without new
   permissions, and what should happen during HFP calls or while the phone is
   playing to the speaker?
5. **Product exposure and placement:** confirm the control is always at the top
   of the Audio card for every connected headphone page (even models without
   an equalizer), and that a compact summary plus Retry row is sufficient
   without a dedicated explanatory page. Any opt-in gate must not hide an
   already enabled system setting with no way to turn it off.
6. **Persistence and cleanup:** the platform contract says Spatializer and
   head-tracking user selections survive reboot and unpairing. Verify the fixed
   state and reported actual mode after reboot, app uninstall, and external
   system toggles on `houji` HyperOS 4, and decide how prominently the uninstall
   limitation is disclosed.
7. **Provenance:** if code is adapted from LibrePods, what attribution and
   license notice is required by the project and the upstream license?
8. **Future automation:** if automatic connect/disconnect behavior is ever
   wanted, design the lifecycle and ownership separately; do not bolt it onto
   this phase.
9. **Inline probe timing:** confirm that a visibility-gated probe (with the
   root prompt when the Audio card is scrolled into view) is preferable to a
   manual "Check status" tap, and that the Retry/Refresh row is acceptable
   inside the Audio card.
