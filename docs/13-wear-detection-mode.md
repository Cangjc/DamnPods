# 13 Wear detection mode

**Version:** 1.3  
**Date:** 2026-12-25  
**Status:** Implemented -- functionally accepted by the maintainer on 2026-12-25; publication pending

Revision 1.1 removes the Off selector option. The existing Automatic ear
detection toggle is the only on/off control; the selector offers two modes.
Revision 1.2 records implementation and local verification; device acceptance
is still pending.
Revision 1.3 records maintainer functional acceptance on the current HyperOS 4
test device; publication is pending.

This document proposes a two-position **Wear detection** selector for the
existing Automatic ear detection feature. The selector sits in the existing
Ear Detection card, above Auto Switch to Speaker, and uses the same
`SuperDropdown` form as the press-speed control.

The feature changes phone-side policy only. AirPods continue to report ear
status exactly as they do today: no AACP command, root access, Xposed hook,
new permission, service, or sensor is added. This document specifies the
semantics, state ownership, compatibility rules, failure cases, and tests that
guide the implementation. The maintainer reported functional acceptance passed
on 2026-12-25; this document does not substitute for that device report.

## 1. Decision requested

1. Add a `SuperDropdown`-style selector titled **Wear detection** as the first
   control in the `more_ear_detection` card on the headphone detail ("More")
   page, above Auto Switch to Speaker. It remains visible when Automatic ear
   detection is off, displaying the saved mode in a disabled state.
2. Provide exactly two choices, in this order: **One earbud removed** (the
   default) and **Both earbuds removed**. There is no Off item.
3. Keep the existing Automatic ear detection toggle as the only on/off control.
   Selecting a mode changes only the saved mode; it never turns Automatic ear
   detection on. Turning detection off preserves the selected mode and the
   Auto Switch to Speaker value.
4. Preserve the current in-case exception: an earbud in its charging case is
   unavailable, and the other earbud can still be used for Single-ear playback.
   The new Both earbuds removed mode changes only the case where neither earbud
   is in its case and one earbud is out of ear.
5. Keep Auto Switch to Speaker unchanged. It remains a separate control below
   the selector, hidden while Automatic ear detection is off, and still routes
   audio only when neither earbud is in ear.
6. Store the policy in app preferences only. Do not add a headset setting,
   AACP command, root requirement, app service, exported command, or new Xposed
   scope.
7. After installing a build with this change, let the Bluetooth host load the
   new code once. Once the host is running the new code, a mode change applies
   immediately through the existing settings path; selecting a different mode
   never requires restarting Bluetooth. A host that has not loaded the new
   code ignores the new preference and keeps the current Single-ear behavior.

The product constraint in
[`02-product.md`](02-product.md) is that existing wear-pause, saved choices,
and single-/dual-ear rules are preserved before any policy change. This
proposal explicitly keeps the Single-ear predicate as the default.
Review on 2026-12-25 removed the selector's Off option and accepted the
Single-ear and Both-ear predicates, including the in-case handling, as written
here.

## 2. Scope

### Goals

- Make the two policy modes understandable and reachable from the same card
  that already hosts Auto Switch to Speaker.
- Preserve the current behavior for every existing user on upgrade until the
  user explicitly selects a different choice.
- Keep one authoritative policy: one saved mode, one displayed index, and one
  predicate shared by pause, route, and resume decisions.
- Keep mode selection separate from enabling detection: the existing toggle is
  the only on/off control, and changing the mode never changes it.
- Keep every mode change local, immediate, and free of AACP or network side
  effects.

### Non-goals

- Changing what the AirPods report about skin, fit, or ear status.
- Adding in-ear detection where a model does not report it.
- Adding a new earbud-classification heuristic, a timer, or a last-ear-only
  policy.
- Changing Auto Switch to Speaker timing or letting it switch on a single-ear
  removal.
- Adding an Off item to the selector or making the selector's selection change
  the Automatic ear detection toggle.
- Moving the control to the home Audio overview, the quick-settings panel, or
  a new settings destination.
- Changing the existing master toggle's layout, label, or behavior.

## 3. Current implementation and constraints

### 3.1 UI and state wiring

- The detail card is built in
  `app/src/main/java/moe/chenxy/hyperpods/ui/PodDetailPage.kt:443-461` under
  `more_ear_detection`. It currently contains only the AnimatedVisibility-
  wrapped Auto Switch to Speaker row. The master toggle is the
  `DashboardToggle` at
  `app/src/main/java/moe/chenxy/hyperpods/ui/PodDetailPage.kt:232-233`.
- The press-speed control at
  `app/src/main/java/moe/chenxy/hyperpods/ui/PodDetailPage.kt:312-342` is the
  visual and API reference. It uses `SuperDropdown` from
  `top.yukonga.miuix.kmp.extra.SuperDropdown` with an item list and an
  `onSelectedIndexChange` callback. The new control must not use AACP
  `PodsSettings` pending/readiness feedback; it is a local preference.
- `app/src/main/java/moe/chenxy/hyperpods/ui/MainUI.kt:68-73` keeps the
  effective UI state. `savePolicy` at `MainUI.kt:208-215` persists and
  publishes a snapshot. `setEarDetection` at `MainUI.kt:217-222` saves
  `earDetection` and `switchSpeaker` together. The second parameter is named
  `disconnect` but stores `switchSpeaker`; this naming must not be changed in
  this work. The callbacks at `MainUI.kt:249-257` pass the new values.
- Adding a mode parameter to `PodDetailPage` requires updating the `AppFrame`
  parameter chain and Compose previews; the compiler must catch every caller.

### 3.2 Preferences and IPC boundary

- `app/src/main/java/moe/chenxy/hyperpods/utils/AppPreferences.kt:30-59`
  defines `Snapshot` and its JSON encoder. The current ear fields are
  `earDetection: Boolean = true` and `switchSpeaker: Boolean = true`.
- `AppPreferences.kt:61-109` decodes strictly at the IPC boundary. Missing keys
  that have documented upgrade defaults are accepted; invalid types and invalid
  combinations are rejected by returning `null`. New settings must follow that
  rule set.
- `AppPreferences.kt` saves atomically and publishes the snapshot to the
  Bluetooth host through the existing settings path. Every policy-changing UI
  action must pass through one snapshot save, not two independent key writes.
- `L2CAPController.kt:479-484` applies the
  `ACTION_EAR_DETECTION_SWITCH_CHANGED` extras. `L2CAPController.kt:506-512`
  applies `ACTION_PODS_SETTINGS_CHANGED` for the ear keys. Both paths currently
  read only the two booleans. They must be extended for the new mode, with a
  fallback that keeps the currently applied mode when an older sender omits
  the new extra.
- `L2CAPController.kt:1098-1124` applies a full snapshot through
  `updateFeatureToggle`. It intentionally compares each field before applying
  it so unrelated audio or notification side effects are not replayed. The
  mode must be part of the ear comparison, or a mode-only change will do
  nothing.
- `L2CAPController.kt:1132-1137` assigns the ear policy and calls
  `updateAudioForEarState()`. This is the single place where a new mode or a
  master-toggle change re-evaluates the current wear state.

### 3.3 Wear reports

- `app/src/main/java/moe/chenxy/hyperpods/pods/Packets.kt:82-86` defines the
  AirPods ear status values used by the app: `IN_EAR = 0`,
  `OUT_OF_EAR = 1`, and `IN_CASE = 2`.
- `app/src/main/java/moe/chenxy/hyperpods/pods/L2CAPController.kt:777-827`
  validates wear reports, remaps the primary and secondary positions to left
  and right, ignores invalid values, and updates `earDetectionStateValid`.
  The new policy reads the same validated left/right statuses. It must not
  reinterpret, filter, or extrapolate reports.
- An invalid or not-yet-received report leaves policy evaluation unchanged.
  It is never treated as "both out of ear" or as a reason to pause.

### 3.4 Existing audio policy

- `L2CAPController.kt:860-892`, `updateAudioForEarState()`, currently:
  - clears `pausedAudio` and restores the headphone route when
    `earDetection` is off;
  - ignores the event when the wear state is invalid or there is no audio
    context;
  - computes `inEar = isReadyToPlay()`;
  - pauses only when `!inEar`, music is playing on this headset, and
    `pausedAudio` is not already held;
  - switches to speaker only when `autoSwitchToSpeaker` is on and *both*
    earbuds are not `IN_EAR`;
  - otherwise restores the headphone route and resumes a track this app paused
    when `inEar` is true.
- `L2CAPController.kt:894-902`, `isReadyToPlay()`, is the baseline predicate:
  if either status is `IN_CASE`, the result is whether at least one earbud is
  `IN_EAR`; otherwise the result is whether both earbuds are `IN_EAR`.
- `L2CAPController.kt:904-915`, `resumePausedAudio()`, resumes only when a
  track was paused by this policy, detection is enabled, the wear state is
  valid, the selected route is still this headphone, and `isReadyToPlay()` is
  true. Music that was already active is not sent a new play command.
- `L2CAPController.kt:917-919`, `wantsHeadphoneRoute()`, deliberately uses the
  actual left/right `IN_EAR` values (or detection/auto-switch being off), not
  the ready predicate. It must remain unchanged; a policy mode must not change
  route ownership by itself.

### 3.5 Existing tests and documentation constraints

- Relevant tests already exist:
  `app/src/test/java/moe/chenxy/hyperpods/utils/AppPreferencesTest.kt`,
  `app/src/test/java/moe/chenxy/hyperpods/pods/EarDetectionTest.kt`,
  `L2CAPControllerWearTest.kt`, and `L2CAPControllerSettingsTest.kt`.
  `L2CAPControllerWearTest.kt:264-266` currently mocks the two old broadcast
  extras and must be extended with the mode cases.
- Compose UI tests under
  `app/src/androidTest/java/moe/chenxy/hyperpods/ui/` include the existing
  settings-card layout tests; the new selector needs a placement and state-sync
  test there.
- `docs/02-product.md:194-195` requires preservation of the current wear-pause
  choice and single-/dual-ear rules. `docs/03-architecture.md` treats speaker
  routing as phone-side policy and skin/sensor classification as headphone-side
  data. This design follows both boundaries.

## 4. Semantics

### 4.1 Definitions

- A **worn** earbud is one whose validated status is `IN_EAR`.
- A **removed** earbud is one whose validated status is `OUT_OF_EAR`. It is
  distinct from an earbud **in its case**, which is `IN_CASE`.
- A **valid wear state** means the latest report passed the existing parser and
  left/right remap. Only a valid state can cause a pause, route change, or
  resume.
- **Ready** means the current mode's pause predicate is satisfied. It does not
  mean that the user's skin or fit was classified as worn.

### 4.2 Ready predicate

The Single-ear column is the current `isReadyToPlay()` result and must remain
identical. The Both-ear column is the new predicate.

| Left | Right | Single-ear ready | Both-ear ready |
|---|---|---|---|
| `IN_EAR` | `IN_EAR` | yes | yes |
| `IN_EAR` | `OUT_OF_EAR` | no | yes |
| `IN_EAR` | `IN_CASE` | yes | yes |
| `OUT_OF_EAR` | `IN_EAR` | no | yes |
| `OUT_OF_EAR` | `OUT_OF_EAR` | no | no |
| `OUT_OF_EAR` | `IN_CASE` | no | no |
| `IN_CASE` | `IN_EAR` | yes | yes |
| `IN_CASE` | `OUT_OF_EAR` | no | no |
| `IN_CASE` | `IN_CASE` | no | no |

Both-ear mode is exactly "at least one earbud is `IN_EAR`". Single-ear mode is
the existing rule above, including its `IN_CASE` exception.

### 4.3 What each mode means

- **One earbud removed** preserves the default/current policy. If neither
  earbud is in its case, both earbuds must be `IN_EAR` for playback to be ready.
  If one earbud is in its case, the other earbud can be used singly.
- **Both earbuds removed** keeps playback ready while at least one earbud is
  `IN_EAR`, regardless of whether the other earbud is out of ear or in its
  case. Playback pauses only when no earbud is worn.

The only behavioral difference between One earbud removed and Both earbuds
removed is the state with one earbud `IN_EAR` and the other `OUT_OF_EAR` while
neither is in its case. In Single-ear it is not ready; in Both-ear it is ready.

When Automatic ear detection is off, neither predicate is used for pause,
route, or resume decisions. The selector stays visible, displays the saved
mode, and is disabled. The existing toggle is the only control that changes the
enabled state.

### 4.4 Effective mode and persistence mapping

The stored representation is the existing `earDetection` Boolean plus the new
`earDetectionMode` enum with `SINGLE_EAR` as the default. There is no Off enum
value or selector index; the master Boolean is the only on/off control.

| `earDetection` | `earDetectionMode` | Displayed selector state | Policy |
|---|---|---|---|
| false | `SINGLE_EAR` (or missing key) | One earbud removed, disabled | disabled |
| false | `BOTH_EARS` | Both earbuds removed, disabled | disabled |
| true | `SINGLE_EAR` (or missing key) | One earbud removed, enabled | Single-ear predicate |
| true | `BOTH_EARS` | Both earbuds removed, enabled | Both-ear predicate |

The stored mode survives Automatic ear detection being turned off. Turning it
back on restores the last selected mode. Selecting a mode never changes the
Boolean; the selector cannot turn detection on or off.

Selecting an item builds one new snapshot as follows:

| Selection | New `earDetection` | New `earDetectionMode` | `switchSpeaker` |
|---|---|---|---|
| One earbud removed | unchanged | `SINGLE_EAR` | unchanged |
| Both earbuds removed | unchanged | `BOTH_EARS` | unchanged |

The displayed index is derived from the stored mode, never stored separately:

```kotlin
fun selectedIndex(mode: WearDetectionMode): Int = when (mode) {
    WearDetectionMode.SINGLE_EAR -> 0
    WearDetectionMode.BOTH_EARS -> 1
}
```

A selection updates only the mode from the latest stored snapshot and saves
that snapshot once. It must preserve the Boolean and `switchSpeaker` values.
An index outside 0..1 is rejected.

### 4.5 Auto Switch to Speaker

Auto Switch to Speaker is independent of the selected mode:

- It is shown only while `earDetection` is true and keeps its existing
  `switchSpeaker` value through mode changes and detection-off/on cycles.
- It still transfers audio only when both earbuds are not `IN_EAR`.
- Single-ear mode may pause playback while keeping the headphone route; it does
  not become a speaker-switch trigger.
- Both-ear mode makes the pause predicate earlier/later as defined above, but
  does not change the route trigger.
- Turning Automatic ear detection off hides the switch and does not reset its
  saved value. The mode selector stays visible but disabled with the saved mode.

### 4.6 Event evaluation

Every event below is handled from the same `L2CAPController` state, with the
existing synchronization and session checks:

| Event | Required behavior |
|---|---|
| Initial snapshot applied | Assign detection, auto-switch, and mode; evaluate audio once if any ear field changed. |
| Mode-only snapshot change | Assign the new mode and re-run the audio evaluation. Do not send AACP or notification updates. |
| Automatic ear detection toggled | Assign the Boolean and re-run the audio evaluation; keep the stored mode and auto-switch value. The selector keeps displaying the stored mode and becomes enabled or disabled from the new Boolean. |
| Selector interaction while detection is off | No change; the control is disabled and produces no selection event. |
| Auto Switch to Speaker toggled | Preserve existing behavior; no mode change. |
| Wear report received | Validate and remap first. If invalid, do nothing. Otherwise apply the current mode's ready predicate. |
| One earbud becomes `OUT_OF_EAR` (other `IN_EAR`, neither in case) | In Single-ear, pause if music is active; in Both-ear, keep playing. Do not switch to speaker in either mode. |
| Last worn earbud stops being `IN_EAR` | Pause if music is active; Auto Switch to Speaker may take over only if enabled. |
| Route change while paused | Re-evaluate `resumePausedAudio()` as today; never resume on a non-headphone route. |
| Session disconnected or wear state invalidated | Use the existing cleanup and validity rules. No new mode-specific cleanup. Preferences stay saved. |
| App/host process restart | Read the saved snapshot; missing mode decodes as `SINGLE_EAR`. No remembered pause/resume action survives. |
| Mode change while music is paused by this policy and the new predicate is ready | Resume only through the existing `resumePausedAudio()` rules, including route ownership and valid state. Turning Automatic ear detection off never resumes. |

Changing Single-ear to Both-ear while a track is paused by this policy can make
it immediately eligible for resume through the existing resume rules. Turning
Automatic ear detection off clears the policy's paused ownership and therefore
cannot resume; turning detection back on later does not restore that old pause
opportunity. No mode or toggle path may issue a separate play command.

## 5. Data, IPC, and controller changes

### 5.1 Preference model

- Add `WearDetectionMode` with exactly two stored values:
  `SINGLE_EAR` (`"single"`) and `BOTH_EARS` (`"both"`). The wire parser should
  accept only those tokens; an absent key means `SINGLE_EAR`, and a present
  value with the wrong type or an unknown token is invalid at the IPC boundary.
- Add `val earDetectionMode: WearDetectionMode = WearDetectionMode.SINGLE_EAR`
  to `AppPreferences.Snapshot` at the end of the data class to avoid changing
  the meaning of existing positional constructor arguments. `encode()` writes
  the new key. `decode()` reads it as optional for upgrade compatibility but
  rejects invalid values. `fromLegacy()` and `recoverStored()` must default a
  missing value to `SINGLE_EAR` without resetting any other field.
- Add the corresponding preference key, for example
  `EAR_DETECTION_MODE = "ear_detection_mode"`, beside `EAR_DETECTION`. Keep
  `"ear_detection"` and `"ear_detection_switch_speaker"` unchanged.
- The `Snapshot` equality and all copy/serialization tests must include the new
  field. No schema-version bump is needed; the field is additive.

### 5.2 MainUI and the detail card

- `MainUI.kt` obtains the initial mode from the snapshot, stores it as local UI
  state beside `earDetectionEnable` and `autoSwitchToSpeaker`, and passes the
  displayed index, the selector's enabled state, and a selection callback
  through `AppFrame` to `PodDetailPage`. Update previews at the same time.
- The selection callback performs one read-copy-save through the existing
  preferences path, changes only `earDetectionMode`, and uses the latest saved
  snapshot. It must not change `earDetection` or `switchSpeaker`. It updates all
  local ear states from the saved result and must not read a stale local
  Boolean to build the snapshot.
- A failed save leaves the previous selection and snapshots intact, as with
  other app settings.
- The master toggle keeps its existing `setEarDetection` path and changes only
  the Boolean and Auto Switch value. The dropdown changes only the mode. The
  selector's enabled state follows `earDetectionEnable`: turning the master
  toggle off disables the selector without changing its displayed saved mode;
  turning it on re-enables the selector with the same saved mode.

### 5.3 L2CAPController

- Add a `wearDetectionMode` field initialized to `SINGLE_EAR`.
- Extend `updateFeatureToggle()` at `L2CAPController.kt:1098-1124` so the ear
  condition compares `earDetection`, `switchSpeaker`, and the mode. Pass all
  three into `updateEarDetectionSettings`.
- Extend `updateEarDetectionSettings()` at `L2CAPController.kt:1132-1137` with
  the mode parameter. Assign all three fields, reset the existing retry state,
  and call `updateAudioForEarState()`. Do not send AACP or reset unrelated
  settings here.
- Parameterize the ready predicate by the current mode, or read the current
  field consistently in both `updateAudioForEarState()` and
  `resumePausedAudio()`. Both paths must use the same function. The
  `wantsHeadphoneRoute()` predicate at `L2CAPController.kt:917-919` stays
  `IN_EAR`-based and must not call the mode predicate.
- Update both broadcast paths at `L2CAPController.kt:479-484` and
  `L2CAPController.kt:506-512`. Add the new key to the settings-key condition;
  accept an optional mode extra; if an older sender omits it, keep the current
  mode rather than resetting it to Single-ear. Update any sender of those extras
  and the mocks at `L2CAPControllerWearTest.kt:264-266`.
- `applyInitialPolicy()` at `L2CAPController.kt:1092-1095` continues to call
  `updateFeatureToggle()`; no separate mode initialization path is needed.
- Do not add this mode to `PodsSettings`, `pendingSettings`, `failedSettings`,
  `unfinished`, or AACP notification requests. It is not a headset setting.

### 5.4 Host compatibility

The existing settings snapshot is consumed by the Bluetooth host. A host that
has not loaded the new code will not know the new key, so it will continue with
Single-ear while the new app UI shows Both-ear. The project already requires
the module/host process to load matching code after a module update; release
and test instructions must include that reload before claiming Both-ear works.
This reload is a one-time deployment step after installing a build that contains
this change. Once the matching host code is running, mode changes use the
existing snapshot path and take effect without restarting Bluetooth; each mode
switch does not require another reload.
Do not add a version handshake solely for this preference.

## 6. UI specification

### 6.1 Placement and component

Insert a `SuperDropdown` as the first child of the Ear Detection card's content
in `PodDetailPage.kt:443-461`, before the AnimatedVisibility that contains Auto
Switch to Speaker. Do not replace the existing card title or Auto Switch row.
The selector remains visible while Automatic ear detection is off, displays the
saved mode, and is disabled. The master toggle is the only on/off control.

Use the existing press-speed `SuperDropdown` form: `title`, `items`,
`selectedIndex`, `showValue = true`, `summary`, and `onSelectedIndexChange`.
The selector is a local preference, so its enabled state is not tied to
`PodsSettings.supports()` or AACP pending feedback. It is enabled only when
Automatic ear detection is on and the page can save preferences; it is disabled
when detection is off. No spinner is needed for the synchronous app preference
save. The current app save error path is the failure feedback.

### 6.2 Labels

Use resource strings in both `values` and `values-zh-rCN`; these names and
labels are proposed, pending copy review:

| Resource | English | Simplified Chinese |
|---|---|---|
| `wear_detection_title` | Wear detection | 佩戴检测 |
| `wear_detection_summary` | Choose when removing earbuds pauses playback | 选择取下耳机时何时暂停播放 |
| `wear_detection_single` | One earbud removed | 单耳摘下 |
| `wear_detection_both` | Both earbuds removed | 双耳摘下 |

The item order is One earbud removed, Both earbuds removed. `showValue`
displays the selected item. The summary must not claim that the app controls
earbud-side sensors.

### 6.3 Synchronization and accessibility

- The dropdown's selected index is computed from
  `selectedIndex(earDetectionMode)` at `PodDetailPage.kt`; it is never a
  separate mutable selection.
- Turning the master toggle off keeps the displayed index at the stored mode
  but disables the selector; it does not change the stored mode or the Auto
  Switch value. Turning it on re-enables the selector with the same mode.
- Selecting a dropdown item changes only the mode through the single snapshot
  save; the master toggle stays on. On save failure, the selector remains at
  its previous value.
- The dropdown must expose its title, selected item, and the full item set to
  accessibility services through the existing Miuix component. Verify both
  locales and a long English label layout.
- No new fast path, tile, notification action, or home-card control is added.

## 7. Failure and edge-case review

| ID | Possible bug or failure | Why it can happen | Prevention or test |
|---|---|---|---|
| W01 | Selector, master toggle, and stored mode disagree | Selector index, enabled state, and mode updated independently | Derive the index only from stored mode, enabled state only from the master Boolean, and save each change as one snapshot |
| W02 | Mode-only change does nothing | `updateFeatureToggle` compares only the two old booleans | Include mode in the comparison; unit test a mode-only snapshot |
| W03 | Old host ignores Both-ear | New field is unknown to a host that has not reloaded | Document and test the module/host reload requirement; default host behavior remains Single-ear |
| W04 | Current Single-ear policy regresses | Ready predicate is rewritten instead of extended | Keep the existing predicate as Single-ear; run the existing wear tests unchanged |
| W05 | In-case single-ear playback breaks | `IN_CASE` is treated as `OUT_OF_EAR` | Preserve the `IN_CASE` exception in both predicates; truth-table and device tests |
| W06 | A mode change switches to speaker unexpectedly | Speaker route is tied to the ready predicate | Keep Auto Switch trigger based only on both-not-`IN_EAR`; do not route on one-ear state |
| W07 | Turning Automatic ear detection off leaves Auto Switch visible or active | Visibility and policy use different state | Visibility and policy use `earDetection` only; turning detection off disables the policy; test with saved switch true |
| W08 | Turning detection off resets Auto Switch or stored mode | Writing defaults instead of preserving the snapshot fields | Change only the master Boolean; preserve mode and `switchSpeaker`; test off/on round trip |
| W09 | Turning detection off auto-resumes or starts playback | Treating a policy change as a new readiness event | Turning detection off clears paused ownership without sending play; test while paused |
| W10 | Mode change resumes when it should not | Calling a second play path instead of the existing resume rules | Only `resumePausedAudio()` may resume; enforce paused ownership, route, and validity checks |
| W11 | Paused state is lost or stolen | A mode change while detection stays on clears `pausedAudio` or takes over another route | Do not clear on mode changes; never take over a route not owned by this policy |
| W12 | Old preference files fail to decode | New key is required in strict decoding | Missing key defaults to `SINGLE_EAR`; invalid present value rejected; migration tests |
| W13 | A stale or partial snapshot flips another feature | Reusing a stale copy or mutating fields independently | Read-copy-save the latest snapshot in one action; full round-trip equality tests |
| W14 | Broadcast path resets mode to Single-ear | Old two-extra sender omits the mode | Fallback to current mode; test both with and without the extra; update senders |
| W15 | Invalid wear report causes pause or resume | Defaulting a missing/invalid status to a worn state | Existing validity gate runs before policy; no action on invalid status |
| W16 | Mode change during pending route work causes a wrong route | Delayed transfer and policy change interleave | Reuse existing route ownership/retry checks; evaluate mode from current state at execution time |
| W17 | Head-tracking preview or gesture behavior changes | Refactoring shared wear/connection code | Do not touch head-tracking code; run preview/gesture regression checks |
| W18 | App process death loses the selected mode | Mode kept only in Compose memory | Persist in the same snapshot; rehydrate on process start; test cold start |
| W19 | UI save failure leaves an impossible selection | Optimistic state update before save | Update local state only from the saved snapshot; test failed save |
| W20 | Localization or accessibility regression | Hardcoded labels or missing zh-CN, long label clipping | Resources in both locales; UI test for items and selected value; layout review |
| W21 | AACP settings show a pending state for this mode | Adding the mode to `PodsSettings` pending logic | Keep mode app-only; no `pendingSettings` entries; regression test AACP settings |
| W22 | Process receives repeated updates and re-evaluates unnecessarily | Mode compared incorrectly or snapshot replay | Compare all three ear fields and guard unchanged snapshots; verify no replay of AACP writes |
| W23 | Selector is enabled while detection is off | Enabled state derived from the wrong field or not passed down | Pass enabled state from `earDetectionEnable`; disabled control; UI test with saved switch true |
| W24 | A third position appears or an out-of-range index is mapped | Dispatch accepts invalid values | Two-item list; reject indices outside 0..1; unit test mapping |
| W25 | Turning detection back on resumes a track paused before it was disabled | Old `pausedAudio` survives the disable | Clear policy paused ownership when detection turns off; test off/on with a paused track |

Turning **Automatic ear detection off** discards the policy's pending
auto-resume opportunity, matching the current master-switch behavior:
`updateAudioForEarState()` clears `pausedAudio` and restores the headphone route
without sending play. Turning it back on therefore does not resume a track that
was paused before detection was turned off. This is intentional and must be
covered by a test.

## 8. Test and acceptance plan

### 8.1 JVM unit tests

- Extend `AppPreferencesTest.kt` for: encode/decode round trip with both modes;
  missing mode defaults to `SINGLE_EAR`; invalid type/token returns `null`;
  legacy-file migration does not reset other fields; `Snapshot` equality and
  copy behaviour.
- Extend `EarDetectionTest.kt` and pure wear-policy tests with all nine rows of
  the truth table, for both modes, including valid/invalid state handling.
- Extend `L2CAPControllerWearTest.kt` and `L2CAPControllerSettingsTest.kt`:
  - mode-only snapshot change re-evaluates the policy;
  - mode change does not send an AACP command or alter unrelated settings;
  - Single-ear with one `OUT_OF_EAR` pauses while Both-ear continues;
  - Both-ear with one earbud `IN_CASE` and the other `IN_EAR` continues;
  - no earbud `IN_EAR` pauses in both modes;
  - Auto Switch still triggers only when both are not `IN_EAR`;
  - turning detection off does not resume, clears the policy's paused ownership,
    and hides the switch while preserving the mode and switch value;
  - turning detection back on keeps the saved mode and switch and does not
    resume a track paused before detection was turned off;
  - route-ownership, manual pause, resume, and invalid-report regressions;
  - the two legacy broadcast extras remain accepted and do not reset the mode.
- Add a small pure test for `selectedIndex` and the selection-to-snapshot
  mapping, including rejection of an out-of-range index.

### 8.2 Compose UI tests

- The Wear detection dropdown appears before Auto Switch to Speaker in the
  Ear Detection card, contains only the two modes, and displays the expected
  selected item in both locales.
- Selecting each item updates only the mode and leaves Automatic ear detection
  on.
- With Automatic ear detection off, the selector stays visible but disabled and
  displays the saved mode; toggling detection off and on shows the same mode
  again with the selector re-enabled.
- With Automatic ear detection off, Auto Switch to Speaker remains hidden and
  its saved checked value still appears after re-enabling.
- A failed preference save leaves the previous selection and the previous
  master-toggle state visible.
- A long translated "Both earbuds removed" label does not clip or overlap the
  dropdown value.

### 8.3 Device acceptance (user operates the phone and AirPods Pro 3)

- Upgrade from the current build with no saved mode: the selector shows
  One earbud removed and all existing Single-ear cases behave as before.
- Single-ear: remove one earbud while the other stays in ear and neither is in
  its case; playback pauses. Reinsert it and confirm resume. Put one earbud in
  its case and keep the other in ear; confirm single-ear playback continues.
- Both-ear: remove one earbud while the other stays in ear; playback continues.
  Remove the second earbud; playback pauses and, with Auto Switch to Speaker
  on, the existing route behaviour runs. Reinsert one earbud and confirm the
  existing resume path.
- Auto Switch to Speaker does not activate from a one-ear removal in either
  mode; switch it off and verify pause/resume still works without a speaker
  transfer.
- Turn Automatic ear detection off with the master toggle; confirm the selector
  becomes disabled and still shows the saved mode, Auto Switch is hidden, and
  no pending resume is performed. Turn it back on; confirm the same mode and
  Auto Switch value return and the selector is enabled.
- Switch between Single-ear and Both-ear while one earbud is out of ear and
  the other is in ear; confirm the policy and playback state follow the table
  immediately.
- Restart the app's process and the Bluetooth host; confirm the mode survives
  and the reloaded host applies it. Confirm the same after phone reboot.
- Verify no new root prompt, AACP pending indicator, service, or Xposed scope
  appears; exercise head-tracking preview and gesture tests once for
  regression.

### 8.4 Acceptance criteria

1. The selector appears at the top of the Ear Detection card, immediately above
   Auto Switch to Speaker, with exactly One earbud removed and Both earbuds
   removed in both supported locales.
2. One earbud removed is the default and matches the current truth table,
   including the in-case single-ear exception, in every existing test and
   device case.
3. Both earbuds removed is ready with one earbud `IN_EAR` and pauses only when
   neither earbud is `IN_EAR`.
4. Turning Automatic ear detection off disables the selector while keeping the
   saved mode displayed, hides Auto Switch to Speaker, preserves the saved mode
   and switch value, and never resumes playback.
5. The selector, master toggle, and stored mode stay consistent; every change is
   saved in one snapshot and the Bluetooth host applies a mode-only change.
6. No root path, AACP setting, app service, exported command, new permission,
   or Xposed scope is added, and no feature outside ear detection regresses.
7. The user has accepted the physical behavior on AirPods Pro 3; code and screenshots
   alone are not acceptance.

## 9. Planned files and documentation updates

Only after review and hardware acceptance:

- `app/src/main/java/moe/chenxy/hyperpods/utils/WearDetectionMode.kt` (or the
  existing preferences module) -- two-value wire enum and parser.
- `app/src/main/java/moe/chenxy/hyperpods/utils/AppPreferences.kt` --
  `Snapshot` field, JSON encode/decode/legacy/recovery rules.
- `app/src/main/java/moe/chenxy/hyperpods/utils/data/HyperPodsPrefsKey.kt` --
  new preference key.
- `app/src/main/java/moe/chenxy/hyperpods/ui/PodDetailPage.kt` -- selector and
  placement in `more_ear_detection`.
- `app/src/main/java/moe/chenxy/hyperpods/ui/MainUI.kt` -- local state,
  callbacks, and parameter threading to the detail page.
- `app/src/main/java/moe/chenxy/hyperpods/pods/L2CAPController.kt` -- policy
  mode field, snapshot comparison, broadcast extras, and ready predicate.
- `app/src/main/res/values/` and `values-zh-rCN/` -- the four new resources
  listed above.
- Tests: `AppPreferencesTest.kt`, `EarDetectionTest.kt`,
  `L2CAPControllerWearTest.kt`, `L2CAPControllerSettingsTest.kt`, and a Compose
  UI test for this card.
- After acceptance, record the product decision in `docs/02-product.md` and the
  implemented behavior in the delivery/test documentation; this design document
  remains the rationale and edge-case reference.

## 10. Settled decisions and remaining items

Version 1.1 settles the previous open questions:

- There is no Off item. Automatic ear detection is the only on/off control;
  the two-option selector stays visible, shows the stored mode, and is disabled
  while detection is off.
- One earbud removed preserves the existing in-case exception. Both earbuds
  removed pauses only when no earbud is `IN_EAR`.
- Auto Switch to Speaker stays independent, appears only while detection is on,
  and still triggers only when both earbuds are not `IN_EAR`.
- Switching from Single-ear to Both-ear may make a policy-paused track eligible
  for the existing resume path. Turning detection off clears that opportunity
  and does not resume.
- Installing a build with the new host code requires one host reload; after
  that, mode changes are delivered by the existing settings path without
  restarting Bluetooth.

Maintainer-reported functional acceptance was passed on 2026-12-25. The device
checks above remain the regression baseline; the one-time host reload note
remains part of the release notes.
