# 14. First-release polish: case battery retention, neutral dark palette, home battery card, and island text

Version: 1.3
Date: 2026-12-25
Status: Implemented, locally verified, and functionally accepted by the maintainer — publication pending

Revision history:

- 1.0 (2026-12-25): Initial proposal and open decisions.
- 1.1 (2026-12-25): Record the resolved accent scope, session-only cache without timestamps,
  always-visible case slot, floating-panel glass retint, release version `0.69`, and release
  signing storage.
- 1.2 (2026-12-25): Remove user-facing cached labels from retained case-battery presentation
  after the approved clarification; retained values render as ordinary percentages with no
  cached wording or timestamp.
- 1.3 (2026-12-25): Record implementation and local verification of the signed 0.69 release
  APK; device acceptance, key backup, release notes, and publication remain pending.
- 1.4 (2026-12-25): Record maintainer functional acceptance and release-notes preparation;
  offline key backup and publication remain pending.

## 1. Purpose

This document defines the polish and release identity agreed for the first DamnPods release:

1. Keep the last valid charging-case battery level visible after the case link drops during
   a connected earbud session, in both the home battery card and the floating headphone panel.
   Keep the case slot visible even when neither a fresh nor a cached reading exists.
2. Use the requested `#FF4078EF` accent in both light and dark themes while keeping the
   approved light background and panels. Make the dark surfaces, glass, bottom navigation,
   and floating-panel glass neutral instead of blue-tinted.
3. Remove the green backdrop behind the large home-page earbud image and present the left,
   right, and case batteries in one card.
4. Change the high-band Super Island battery text from green to white.
5. Ship the first public DamnPods release as version `0.69` with an independent release key
   stored outside the source repository.

The user approved this design before coding. This document is the contract for the work and
the release signing key described in section 10 has already been generated.

Related documents:

- [Battery notification specification](10-battery-notification-spec.md)
- [Product scope](02-product.md)
- [Release IPC compatibility](06-signing-and-maintenance.md#release-ipc-compatibility)
- [Verification](08-verification.md)

## 2. Decision summary

| ID | Decision | Observable result |
| --- | --- | --- |
| P1 | The Bluetooth host keeps one session-scoped, last-valid case level and sends it through the optional `case_cached_battery` battery-broadcast extra. The home card always renders the case cell; the panel already always renders its case row. | The home battery card and floating headphone panel show a fresh, retained, or unknown case value after the case link drops. A retained value looks like an ordinary percentage, with no cached label or timestamp. The cache is cleared at full session teardown only. |
| P2 | Use the requested accent blue for `primary` and `primaryVariant` in both themes, keep the light background/panels, use neutral dark surface tokens, and retint the floating panel's hard-coded blue-grey glass. | Light mode keeps its light-grey background and white panels. Both themes use the requested accent. Dark mode uses black, `#FF242424` panels, neutral glass/navigation, and a neutral floating-panel glass. |
| P3 | Remove the `DashboardHero` background and draw left/right/case in one shared battery card. | The earbud art is no longer backed by a green panel, the case cell is always present, and there are no longer three separate battery-tile backgrounds. |
| P4 | Change only the `Band.HIGH` island text color to white. | Battery levels above the user's Medium threshold use white island text; low and medium colors stay unchanged. |
| P5 | Release identity: versionName `0.69`, versionCode 69, signed with the independent key stored in the workspace `signing/` directory. | The release APK carries the new version and certificate; no signing secret is committed to the repository. |

Resolved decisions and implementation details are recorded in section 11.

## 3. Scope, non-goals, and terms

### 3.1 In scope

- The app UI surfaces that show the charging-case battery: the home dashboard and the
  floating headphone panel.
- The Bluetooth-host state machine that already owns battery reports and sends
  `ACTION_PODS_BATTERY_CHANGED`.
- Theme tokens used by the app and the tint constants in the dark glass shader.
- The home header/battery layout in `ui/components/PodsDashboard.kt`.
- The battery text-color mapping in `utils/BatteryNotificationSettings.kt`.
- The floating headphone panel's hard-coded blue-grey glass and window colors in
  `HeadphonePanelActivity.kt` and `ui/components/HeadphonePanelContent.kt`.
- The first-release identity: version `0.69`, versionCode 69, and release signing from
  the workspace `signing/` key through external secrets only.

### 3.2 Non-goals

- No persistent cache across a full earbud/Bluetooth session disconnect or an app/host restart,
  and no stored or displayed cache timestamp.
- No cached battery data in system notifications, the Super Island, low-battery reminders,
  diagnostics freshness fields, widgets, or any SystemUI rendering.
- No change to the protocol packet definitions or battery capture/parsing.
- No redesign of the floating headphone panel's geometry, blur, border, drag behavior, or
  height; its blue-grey glass and window colors are retinted. No toolbar layout, app
  information architecture, or launcher-icon changes.
- No new permission, service, boot receiver, root command, or Xposed scope.
- No change to low, medium, or unknown band thresholds or colors.
- No change to the green charging bolt in the headphone panel or the home battery glyph unless
  called out below.

### 3.3 Terms

- **Fresh case reading**: a report accepted in this session that passes the same conditions
  that `StatusFreshness.battery()` treats as `REPORTED`
  (`utils/StatusFreshness.kt:10-14`): the case is connected, its percentage is in `0..100`,
  the report is not `NEED_AGAIN`, and the connection has not failed.
- **Cached (retained) case reading**: the last fresh case level. It has no timestamp and is
  not a current measurement. The app UI shows this value without any cached label or marker.
- **Unknown**: there is neither a fresh nor a cached case reading; the case slot is still shown
  with its unknown placeholder.
- **Session**: the connected earbud control session owned by `L2CAPController`. The session
  ends at `resetControlState()` or `disconnectedPod()`; see section 4.4.
- **App UI**: `MainUI`/`PodDetailPage` and `HeadphonePanelActivity`.
- **System presentation**: notifications, island content, reminders, and diagnostic summaries.

## 4. Last-known case battery

### 4.1 Current behavior and gap

The home battery card currently renders the case column only when
`params.case?.isConnected == true && params.case.battery in 0..100`
(`ui/components/PodsDashboard.kt:104-121`). When the case component disconnects while the
earbuds remain connected, the column disappears. The floating panel keeps the case row, but
`PanelBattery` renders `—` once the case is unavailable
(`ui/components/HeadphonePanelContent.kt:125-149`). The notification packet model may retain a
level internally, but that value is not carried to the app UI as a labeled last-known reading.

This is a case-link drop, not necessarily the end of the earbud session. Dropping the cached
value at the same moment defeats the requested behavior.
The target UI keeps the case slot present and switches its content from fresh to cached to
unknown instead of hiding it.

### 4.2 Ownership and lifetime

The cache belongs to `L2CAPController` in the Bluetooth host process, not to
`MainUI`, `HeadphonePanelActivity`, or the Compose layer.

Reasons:

- The host already owns the canonical battery report and the session teardown points.
- `MainUI` and `HeadphonePanelActivity` are separate activities with separate lifetimes, and
  both listen for `ACTION_PODS_BATTERY_CHANGED`. A UI-only cache would be duplicated and would
  disappear when an activity is recreated.
- `ACTION_PODS_UI_INIT` can re-send the current battery state to a newly opened UI, so a host
  cache can be rehydrated without a new message type.

The cache is **not persisted to disk** and stores no timestamp. It lasts no longer than the
host-side earbud session. After a full disconnect, a new session starts with no cache.

### 4.3 Retained value model and update rules

The cache snapshot contains only:

| Field | Type | Meaning |
| --- | --- | --- |
| `level` | `Int` in `0..100` | The last fresh case percentage |

Do not cache `isCharging`, a timestamp, connection state, device identity, or model from the
old report into the cached state. A cached level says nothing about the current charging
state; the cached view must therefore never show a charging glyph unless a fresh connected
report says it is charging.

Update rules, in priority order:

1. On a battery report, if the case observation is **fresh** (section 3.3), replace the
   snapshot with the case level.
2. On any report where the case is disconnected, unknown, `NEED_AGAIN`, failed, or
   out-of-range, leave the last snapshot unchanged.
3. Never clear the snapshot merely because a case component is absent or because another
   component's report arrives.
4. Clear the snapshot only at both full-session teardown points listed in section 4.4.
5. A fresh case reading always takes precedence over a cached one in the UI; the cache is a
   fallback, not a second visible line.
6. The snapshot is a level only; no timestamp is recorded for display, logging, or transport.

The implementation should use one small pure helper for the snapshot validation and freshness
decision, and reuse the existing `StatusFreshness` predicate or a shared predicate with the
same semantics. Duplicating a slightly different rule in the host and the UI would be a bug.

### 4.4 Session teardown

`L2CAPController` invalidates battery state in exactly two places today:

| Location | Existing work | Cache action |
| --- | --- | --- |
| `resetControlState()` (`pods/L2CAPController.kt:1639-1667`) | sets `batteryStateValid = false`, resets `BatteryNotification`, clears `currentBatteryParams` | clear the snapshot |
| `disconnectedPod()` (`pods/L2CAPController.kt:1670-1723`) | sets `batteryStateValid = false`, resets `BatteryNotification` | clear the snapshot |

Do **not** clear the snapshot on `ACTION_PODS_CONNECTED`. `sendConnectedStatus()` also emits that
action during `ACTION_PODS_UI_INIT` (`pods/L2CAPController.kt:419-436,541-542`); it is not a
session-start signal. Clearing there would make a newly opened or recreated UI lose a valid
cached value.

Any future code path that ends the earbud session must clear the cache together with
`batteryStateValid`. A comment at the teardown helper should make that obligation explicit.

### 4.5 Host-to-UI broadcast contract

Extend `ACTION_PODS_BATTERY_CHANGED` with one optional extra, attached by the central
`changeUIBatteryStatus()` helper (`pods/L2CAPController.kt:377-384`):

| Extra | Type | Presence rule |
| --- | --- | --- |
| `case_cached_battery` | `Int` in `0..100` | Present when a snapshot exists |

Rules:

- Attach the extra only when a snapshot exists. Do not use `0` as a missing sentinel: a valid
  cached level can be `0`, and consumers must check for the extra explicitly.
- A consumer must reject an out-of-range or non-integer value and treat the cache as absent.
- Attach the extra on every battery broadcast while a snapshot exists, including the
  re-send from `ACTION_PODS_UI_INIT`. This is why all senders should keep using
  `changeUIBatteryStatus()` instead of building the intent independently.
- Do not add fields to `BatteryParams` or `PodBatteryParams`. Those classes are Parcelable
  cross-process values; changing their field layout would require a release-IPC change.
  An optional primitive extra is additive and keeps the existing release IPC contract.
- Do not add a cache timestamp extra or derive a relative time from this value.

Compatibility:

- A new host with an old UI: the old UI ignores the unknown extra and keeps its current
  behavior.
- An old host with a new UI: the extra is missing, so the UI shows no cached case. It must
  not infer a cache from `PodBatteryParams.battery` alone, because that field can still hold
  an unavailable value.
- Using the new UI with an old host requires a host-process reload (restart the Bluetooth
  process) to see fresh broadcast behavior.

### 4.6 Presentation

The per-surface fallback order is:

1. A fresh case reading (`isConnected == true` and `battery in 0..100`).
2. A valid cached snapshot.
3. Unknown.

Use a retained value only while the fresh reading is unavailable. Present the retained value
as an ordinary percentage with no cached label, marker, or timestamp. No new cached strings
are required.

Both surfaces always reserve the case slot: the home card renders the case cell and the
floating panel renders the case row. If neither a fresh nor a cached reading exists, show the
unknown placeholder instead of hiding the slot.

#### Home battery card

- For a fresh case, preserve the existing charging/connected status and available-style
  battery glyph behavior.
- For a retained case value, show the percentage from `level` with the non-available/neutral
  battery glyph style, hide the charging glyph, and show no cached label, marker, timestamp,
  or normal status line. Present it as an ordinary battery percentage.
- Do not reuse `freshness_retained` for this state because that diagnostics string formats a
  timestamp and adds cached wording.
- Do not show "Unavailable" alongside a retained percentage; the retained percentage replaces
  the normal status for that state.
- Left and right columns keep their current rules, including their existing retained-wear and
  retained-battery labels. This change does not extend those rules to a new data source.

#### Floating headphone panel

- Keep the existing always-present case row
  (`ui/components/HeadphonePanelContent.kt:125-131`).
- For a retained case value, show the percentage and hide the charging bolt, with no cached
  marker, label, or timestamp. Do not add a cached marker to the row's content description.
- Do not add a second line that changes the panel's measured height. The panel uses a drag/
  dismiss surface and its layout is height-sensitive.

### 4.7 Excluded consumers

These paths must continue to use fresh data only and must not read the new extra:

- `BatteryNotification`/stale notification content and any `BatteryIslandRenderer` path.
- `NativeBatteryIslandPayload`, `NativeBatteryIslandSchema`,
  `BatteryIslandVisibilityHook`.
- `LowBatteryReminder` and its threshold reminder policy.
- `PodsIslandData` and diagnostics freshness/time fields.
- `HeadphonePanelActivity`'s protocol/session state, any settings, and any Bluetooth-side
  translation layer.

The battery notification specification explicitly says that unknown, cached, or invalid
values cannot be presented as new current measurements. That rule applies to system
notification/island presentation; these two in-app percentages intentionally omit a cached
label, so do not reuse them as fresh system data.

### 4.8 Lifecycle and failure matrix

| Event | Cache | Visible result |
| --- | --- | --- |
| Fresh case report accepted | Replace snapshot | Fresh case value with normal status |
| Case reports `NEED_AGAIN` or invalid data | Keep snapshot | Retained case percentage in both app UI surfaces |
| Case component link drops while earbuds stay connected | Keep snapshot | Retained case percentage in both app UI surfaces |
| Case reconnects with a fresh report | Replace snapshot | Fresh case replaces the retained display |
| Case reconnects without a valid level | Keep snapshot | Retained case percentage remains |
| Neither fresh nor cached case data exists | Empty cache | Case slot stays visible with the unknown placeholder |
| UI process or activity is recreated while the session lives | Host cache survives | `UI_INIT` re-sends battery plus the cached extra |
| `MainUI`/panel leaves the foreground | Keep snapshot | No persistent UI is shown; next open rehydrates |
| `resetControlState()` or `disconnectedPod()` | Clear snapshot | Next session starts with no case cache |
| Bluetooth host process dies | Lost with process | Next host session starts with no case cache |
| New earbud device connects after teardown | Empty cache | No leak from the previous device |
| Broadcast is missing the cache extra or has a malformed value | Ignore the extra | UI falls back to fresh/unknown |
| A valid fresh report and a valid cache coexist for the same broadcast | Cache still retained, not shown | Fresh display wins |

## 5. Neutral dark palette

### 5.1 Decisions and constraints

- Light mode keeps its light-grey page background and white panels.
- Both themes use the requested accent `#FF4078EF` for `primary` and `primaryVariant`.
- Dark mode uses a black page background and `#FF242424` panels; supporting text, bottom
  navigation, and glass are neutral.
- The floating headphone panel's hard-coded blue-grey glass and window background are
  retinted neutral as well. Its geometry, blur, stroke, height, and behavior stay unchanged.
  It forces dark mode, so inspect token-driven Miuix elements in it after the theme change.

### 5.2 Resolved tokens

Current values are in `ui/Theme.kt:16-32`. All tokens not listed keep their current value or
the Miuix 0.6.1 default.

| Token | Light target | Dark target | Notes |
| --- | --- | --- | --- |
| `background` | `#FFF3F5F9` (unchanged) | `#FF000000` (unchanged) | The page background the user approved / requested |
| `surface` | `#FFFFFFFF` (unchanged) | `#FF242424` | Main panel color |
| `surfaceVariant` | `#FFE9EEF7` (unchanged) | `#FF242424` | Neutral replacement for the current blue `#303E55` |
| `onBackgroundVariant` | `#FF66717E` (unchanged) | `#FFB3B3B3` | Removes the blue cast from supporting labels |
| `onSurfaceVariantSummary` | `#FF66717E` (unchanged) | `#FFB3B3B3` | Same neutral secondary-label treatment |
| `dividerLine` | `#FFECEEF1` (unchanged) | `#FF393939` | Neutral divider |
| `primary` | `#FF4078EF` | `#FF4078EF` | User-selected accent in both themes; buttons, selected accents, primary icons |
| `primaryVariant` | `#FF4078EF` | `#FF4078EF` | User-selected accent in both themes; switch tracks, selected segmented-control backgrounds |
| `onPrimary` | `#FFFFFFFF` | `#FFFFFFFF` | White content color on the requested blue |
| `onPrimaryVariant` | `#FFFFFFFF` (unchanged) | `#FFFFFFFF` (unchanged) | |

`onBackground`, `onSurface`, and `surfaceContainerHighest` are not overridden today; their
Miuix defaults are already neutral. Do not add overrides for them unless a visual check finds
a concrete problem.

The accent applies to both themes. The light background and panel colors stay unchanged.

Token consumers to account for:

- Miuix primary buttons use `primary` for their fill (`ButtonDefaults.buttonColorsPrimary()`;
  the Miuix `ButtonColors` API exposes only color/disabled color, not a separate content-color
  role).
- `SuperSwitch` tracks and selected tab backgrounds use `primaryVariant` in the dashboard
  (`ui/components/PodsDashboard.kt` selected-tab and switch call sites).
- Selected navigation icons/labels use `primary`.
- Dark text-on-background variants currently come from the blue-tinted overrides, so both
  supporting-label tokens should be set to `#FFB3B3B3`.

Contrast check: white on `#FF4078EF` measures 4.08:1 and `#FF4078EF` on `#FF242424` measures
3.81:1, both below the 4.5:1 small-text accessibility target. The fill is the user's
explicitly requested value and must not be changed silently. Keep white `onPrimary`/
`onPrimaryVariant` content and record the known accessibility limitation in the release
notes; a text-specific accent would require separate approval. Do not introduce a second
unapproved palette.

### 5.3 Bottom navigation and glass

The bottom navigation already derives its fallback surface from `colorScheme.surface`:

- `ui/LiquidGlass.kt:83-113` paints the navigation surface from
  `colors.surface` and the screen backdrop.
- `ui/AppFrame.kt:39` supplies the page `background`.
- The dark glass shader still bakes in blue-tinted constants at
  `utils/GlassOptics.kt:57,62,67-69`. Neutralize only the dark branches, preserving their
  luminance relationships and leaving the light branch unchanged.

Target shader direction:

- Replace the dark branch of the veil tint (`0.075, 0.10, 0.15`) with an equal-R/G/B value
  around its current luminance.
- Replace the dark lens-veil color (`0.10, 0.14, 0.21`) with an equal-R/G/B value around its
  current luminance.
- Keep the specular/rim terms neutral and unchanged in behavior.

Do not change refraction, blur, border, press, or animation behavior. The goal is to remove
the blue cast, not to redesign the glass. After the shader change, the bottom navigation must
visually separate from the black page background using the neutral surface and existing
glass/border treatment.

### 5.4 Hard-coded color audit and floating-panel retint

These locations contain colors outside the main theme-token change:

- `ui/components/PodsDashboard.kt:86-93` — the green home hero; removed in section 6.
- `ui/components/PodsDashboard.kt:177-183` — home battery glyph tint `#147F66`; unchanged.
- `ui/components/HeadphonePanelContent.kt:146-147` — panel charging bolt `#86E983`;
  unchanged. This is not the island battery text.
- `HeadphonePanelActivity.kt:68,77-84` — the panel forces dark mode and paints its own
  window background. Retint the blue-grey window background to neutral grey:
  `Color.argb(105, 112, 112, 112)` with blur and `Color.rgb(66, 66, 66)` without blur.
  Keep the white stroke and the rounded corners.
- `ui/components/HeadphonePanelContent.kt:47-48,162,265` — `PanelSecondary` and
  `PanelControl` are already neutral white/black alpha and stay. Retint the selected-control
  foreground from `Color(0xFF414147)` to `Color(0xFF414141)` and the active slider track from
  `Color(0xFF55555A)` to `Color(0xFF555555)`.
- `utils/BatteryNotificationSettings.kt:33-38` — only the high-band text color changes; see
  section 7.

No new "grey theme" variant or user-selectable palette is introduced.

## 6. Home hero and merged battery card

### 6.1 Remove the green hero backdrop

`DashboardHero` currently picks `#1C3933` in dark mode and `#E3F0EC` in light mode when
`ready` is true, and wraps its content in a clipped rounded background
(`ui/components/PodsDashboard.kt:86-93`). It is called from `PodDetailPage`
(`ui/PodDetailPage.kt:221-238`) around the device title, connection status, and
`DashboardBattery`.

Target:

- Remove the background/clip and the green/`surface` color decision from the home header.
- Keep the content layout and padding, including the centered large AirPods image area.
- Remove the now-unused `ready` parameter or replace the wrapper with a plain padded
  `Column`, whichever produces the smaller, clearer call site. Update the single call site.
- The image itself, including the generic fallback icon, does not change.

The home page then has no green backdrop anywhere except the intentional small battery
glyph tint noted in section 5.4.

### 6.2 Merge the three battery tiles

Current behavior:

- `DashboardBattery` draws the image and then a `FlowRow` of three `BatteryColumn` cells
  (`ui/components/PodsDashboard.kt:104-122`).
- Each cell paints its own `onSurface.copy(alpha = 0.055f)` rounded-20dp background
  (`ui/components/PodsDashboard.kt:127-130`).
- The case cell is conditionally omitted unless it is connected with a valid percentage or
  the preview-only `showUnknownCase` flag is set.

Target:

- One outer card using the theme `surface` token (same panel color as other dashboard cards),
  with rounded corners consistent with the dashboard.
- Inside it, three cells with no individual backgrounds. Left and right are always present;
  the charging case is always present as a third cell, showing its cached/unknown state
  according to section 4.6.
- At the current normal font scale, show a single three-column row with equal widths and
  subtle 1dp vertical dividers from `dividerLine`.
- At large font scale (`LocalDensity.current.fontScale > 1.3f`, matching the current
  threshold), use two rows: left/right on the first row and the case cell full-width on the
  second row, with a horizontal divider. Do not leave a half-width dangling third cell.
- Keep the image area height and cell text hierarchy unchanged unless needed to avoid text
  clipping. Do not reduce text size to force one row at large font scale.
- Remove the `showUnknownCase` parameter and its call-site use. The case cell is no longer
  conditional in any surface.

The old per-cell background was `onSurface.copy(alpha = .055f)`, which is not the requested
panel color; only the outer card should use the `surface` token.

### 6.3 Retained-case rendering

The merged card invokes `BatteryColumn` for the case with the effective value selected per
section 4.6:

- Fresh: existing "connected/charging" presentation and the fresh battery glyph.
- Retained: retained percentage, neutral/non-available glyph, no charging glyph, no cached
  label or timestamp, and no normal status line.
- Unknown: the existing `—` and "Unavailable" state.

The retained state must not add the old separate freshness line as well. Avoid showing
"Unavailable" beside a retained percentage in the same cell.

### 6.4 Tests and previews

- Keep the existing `DashboardBattery` call sites compiling; the retained level is optional
  and defaults to no retained value. Add assertions for the retained case surface where
  the existing test harness allows it.
- Add UI tests for: three cells always present; retained case percentage with no cached label
  or timestamp; no cached wording while fresh or in a placeholder; large-font two-row
  layout; no "Unavailable" beside a retained percentage.

## 7. High-band Super Island battery text

### 7.1 Current behavior and gap

`BatteryNotificationSettings.color()` maps the current band to the island text color
(`utils/BatteryNotificationSettings.kt:33-38`):

- unknown: `0xffb0b4bd`
- low: `0xffff625b`
- medium: `0xffffd45a`
- high: green `0xff5cdb91`

The only current consumer is
`hook/BatteryIslandVisibilityHook.kt:173,175`, which applies the selected color to the
island battery text. High band means `level > mediumThreshold`; at the defaults this is
`51..100` (`BatteryNotificationSettings.band()` leaves `level == mediumThreshold` in the
Medium band).

### 7.2 Target

- Change only the high-band result to white: `0xffffffff`.
- Keep low, medium, unknown, thresholds, and charging behavior unchanged.
- The island's earbud artwork and the home/panel battery icons are not retinted.
- This is not a change to the floating panel's charging bolt (`#86E983` at
  `HeadphonePanelContent.kt:146-147`); that bolt is not the island battery percentage.

Because the band follows the user's thresholds, custom thresholds continue to determine
which levels use white. Charging does not change the text band.

### 7.3 Specification and tests

- Update `docs/10-battery-notification-spec.md:52` (BN-03), `:103`, and `:113` to say white
  above Medium. Remove the old green-above-Medium requirement rather than leaving two
  contradictory specifications.
- Extend `BatteryNotificationSettingsTest.kt` with a color test covering all four bands,
  especially the boundary just above `mediumThreshold` and the medium boundary itself.
  There is currently no test asserting the numeric color values.
- No native island payload/schema change is required: the app already supplies the text
  color through the existing settings.

## 8. Implementation map and local verification

### 8.1 Planned file changes

| Area | File(s) | Expected change |
| --- | --- | --- |
| Retained battery model | New pure helper under `utils/` (name selected during implementation) | Level-only snapshot validation, freshness predicate, shared extra name/key, no timestamp |
| Host cache | `pods/L2CAPController.kt` | Session-scoped field, update/clear at teardown, attach the optional cached extra in `changeUIBatteryStatus()` |
| Host lifecycle guard | `pods/L2CAPController.kt` | Comment/test coverage tying cache clearing to both teardown paths |
| UI state | `ui/MainUI.kt`, `HeadphonePanelActivity.kt` | Parse the optional cached extra, keep activity-local state, pass it to both render surfaces |
| Home rendering | `ui/PodDetailPage.kt`, `ui/components/PodsDashboard.kt` | Pass the cached case level, remove the hero background, render the merged battery card with the case cell always present |
| Panel rendering | `ui/components/HeadphonePanelContent.kt` | Retained case percentage rendered as an ordinary battery value with no cached label or marker, no charging glyph for the retained state, neutral hard-coded glass colors |
| Glass | `utils/GlassOptics.kt` | Neutralize only dark-branch blue tint values |
| Island color | `utils/BatteryNotificationSettings.kt` | High band to white |
| Theme | `ui/Theme.kt`, `HeadphonePanelActivity.kt` | Accent `#FF4078EF` in both themes, neutral dark tokens, neutral floating-panel window tint |
| Resources | Existing string resources only | Do not add cached-label strings; keep the existing retained-wear/retained-battery strings for their current non-case states |
| Release identity and signing | `app/build.gradle.kts`, `docs/06-signing-and-maintenance.md` | Version 0.69 / versionCode 69; release signing from external workspace secrets; no committed key |
| Tests | Existing JVM/Android tests plus new cache/color/UI tests | See section 8.2 |
| Specs | `docs/10-battery-notification-spec.md` | Update the high-band requirement |

No manifest, permission, service, receiver, AACP packet, or libxposed hook entry changes are
planned.

### 8.2 Test plan

Unit/JVM tests:

- Cache eligibility: fresh connected case updates; invalid level, out-of-range level,
  `NEED_AGAIN`, failed connection, or disconnected case do not overwrite.
- Teardown: both `resetControlState()` and `disconnectedPod()` clear the snapshot; neither
  fresh battery updates nor `UI_INIT` clear it.
- `UI_INIT`: the re-sent battery broadcast carries the cached extra while the session is
  alive.
- Broadcast validation: the extra is accepted only when present as an `Int` in `0..100`;
  `0` is valid. Missing, wrong-type, negative, and out-of-range values are ignored and
  degrade gracefully. There is no timestamp field.
- Session isolation: after teardown, a new session starts without the previous cache.
- Color mapping: high is `0xffffffff`; low/medium/unknown and boundary behaviour unchanged.

UI/instrumentation tests:

- Home: three cells are always rendered; case cell uses fresh > cached > unknown ordering.
- Retained case shows an ordinary percentage with no cached label/timestamp and no charging
  glyph; no duplicate "Unavailable" line.
- Large font scale uses the 2+1 layout without a dangling half-width cell.
- Panel: case row is always present; retained case has no cached marker; fresh case state
  still shows the existing charging glyph.
- Existing notification/island/reminder tests remain unchanged and pass.

Build checks:

- Run the JVM test suite and debug assemble after implementation.
- Check for compile errors in Android tests/previews from the `DashboardBattery` signature
  change.
- Build the APK with the project's normal release/debug pipeline and verify the packaged
  output before publishing.

These checks verify code and packaging only; they do not prove earbud behavior. Device
acceptance is in section 9.2.

## 9. Device acceptance and release gates

### 9.1 Assumptions

The current test device is the user's rooted HyperOS 4 phone with AirPods 5 (wireless
charging variant). The user operates the phone and earbuds. On 2026-12-25 the maintainer
reported functional acceptance passed for the release-polish changes and the existing
wear-detection and fixed-spatial-audio features. Other devices, ROMs, and AirPods models
remain unverified.

### 9.2 Acceptance checks

One agreed test round should check:

1. Connect earbuds, open the case and obtain a fresh case percentage on the home card and
   panel.
2. Close the case/lid until the case link drops while the earbud session remains. Both app
   surfaces keep the case percentage with no cached label or timestamp, no charging glyph,
   and no misleading "current" status.
3. Reopen the case and obtain a fresh report; the fresh value replaces the retained display.
4. Fully disconnect/reconnect the earbuds; the new session starts with no stale case cache.
5. Confirm the Super Island, notifications, and low-battery reminders show only fresh data.
6. Inspect dark mode: black background, `#FF242424` panels, neutral bottom navigation and
   glass with no blue cast; inspect light mode: unchanged light-grey background and white
   panels. Open the floating headphone panel: its window and hard-coded glass are neutral
   grey, the selected-control foreground and active slider track have no blue cast, and
   geometry/blur/height/behavior are unchanged.
7. Inspect the home hero: no green backdrop, one merged battery card, three cells, and the
   large-font layout.
8. Inspect the Super Island: high-band text is white; low/medium bands and edited thresholds
   remain unchanged.
9. Run a brief regression pass of the existing wear-detection and fixed-spatial-audio UI.

Record the phone OS build, AirPods model/firmware, and any failed item. Do not substitute
simulator or unit-test results for these checks.

The maintainer reported functional acceptance passed on 2026-12-25. Keep this checklist as
the regression baseline for later releases.

### 9.3 First-release blockers

Before the first public GitHub release, all of the following must be resolved. Local status
as of 2026-12-25:

- Completed locally and on device: implementation of P1-P5, release identity/signing changes,
  JVM tests (72 suites, 642 tests), debug build and AndroidTest compilation, verification
  of the signed 0.69 release APK (package/version, v2 signature, signer certificate, and
  16 KB alignment), and maintainer functional acceptance on 2026-12-25.
- Pending: an offline encrypted backup of the release keystore, certificate, and password,
  with a tested recovery path; the DPAPI password file alone is not portable to another
  Windows account or machine.
- Completed locally: release notes prepared alongside the 0.69 release artifacts, including
  the app-identity change and the need to uninstall the old P.O.D.S. build/reconfigure module
  scopes where applicable, plus the separate-app-ID and certificate-change upgrade cautions.
- Completed locally: documentation sync for `docs/10-battery-notification-spec.md` and the
  README version badges to `0.69`.
- Pending: publication of tag `v0.69` and the GitHub Release.

## 10. Release identity, signing, and execution outline

### 10.1 Version and package identity

- First public release: `versionName "0.69"`, `versionCode 69`, tag `v0.69`.
- Release application ID `com.cangjc.damnpods`; debug keeps the `.debug` suffix.
- Release artifact names: `DamnPods-0.69-release.apk` and a matching `.sha256` file.
- Update the README version badge to `0.69` only when the signed artifact is ready.

### 10.2 Signing material and custody

- An independent release key was generated on 2026-12-25: PKCS12, alias `damnpods-release`,
  RSA 4096, `SHA256withRSA`, validity 10000 days. Certificate SHA-256:
  `9D:85:17:4E:BC:6D:49:CE:F2:45:13:74:94:59:CE:D0:2F:90:5D:AD:48:B0:E2:15:D4:4B:5E:50:FA:23:34:85`.
- The key, certificate, and password live in the workspace-level `signing/` directory,
  outside the repository. Never commit them, print the password, or store it in CI.
- The password is DPAPI-encrypted for the current Windows user. `signing/Show-Password.ps1`
  unlocks it locally. Before release, create an offline encrypted backup of the keystore,
  certificate, and password and test recovery; DPAPI ciphertext alone does not move to a
  different Windows account or machine.
- Release signing inputs are read from environment/Gradle secrets outside the repository:
  `DAMNPODS_RELEASE_STORE_FILE`, `DAMNPODS_RELEASE_STORE_PASSWORD`,
  `DAMNPODS_RELEASE_KEY_ALIAS`, and `DAMNPODS_RELEASE_KEY_PASSWORD`. A release build with
  missing inputs must fail rather than emit an unsigned or debug-signed APK.
- CI continues to run tests/debug builds only; signing is local, consistent with
  `docs/06-signing-and-maintenance.md`. Verify with `apksigner verify --print-certs` against
  the certificate above and confirm `aapt2 dump badging` reports versionName 0.69,
  versionCode 69, package `com.cangjc.damnpods` (or `.debug`), and label "DamnPods".
- The older record in `docs/06-signing-and-maintenance.md` with certificate
  `EB479AF1...AB09FC2` belongs to a different signing identity. Builds signed with that
  identity cannot update in place to a 0.69 APK signed with the new key; uninstall and
  reconfigure scopes where applicable.

### 10.3 Execution outline

This outline is a plan, not authorization to tag or publish:

1. Implement P1-P5 and the release identity/signing changes with their tests; keep this
   release-polish change separate from unrelated features.
2. Run JVM tests, Android-test compilation, and the debug build; resolve compile/test
   failures.
3. Perform the user-operated device checks from section 9.2.
4. Update `docs/10-battery-notification-spec.md` BN-03 to white; the 2026-12-25
   DamnPods release-key record is already in `docs/06-signing-and-maintenance.md`.
5. Build and verify the signed 0.69 release APK, produce its checksum, update the README
   version badge and release notes, and only then publish tag `v0.69` with the APK.

## 11. Resolved decisions and remaining implementation details

| ID | Decision | Resolution |
| --- | --- | --- |
| R1 | Does `#FF4078EF` apply to both light and dark accents, or dark mode only? | Apply to both themes; light background/panel colors stay unchanged. |
| R2 | Is a session-scoped host cache sufficient, or must the case level survive a full earbud disconnect/app restart? | Session-scoped; no disk persistence and no timestamp in this release. |
| R3 | Should the floating headphone panel's hard-coded glass colors also be retinted? | Yes; retint its window and blue-gray glass colors to neutral, keeping geometry, blur, stroke, height, and behavior unchanged. |
| R4 | What release version and signing key/secret path will be used for the first public release? | Version 0.69 / versionCode 69; independent workspace `signing/` key, alias `damnpods-release`, certificate SHA-256 `9D85...3485`, signing only from external secrets. |
| R5 | Should the cached level be shown only when fresh data is missing, and should the case cell remain visible? | Show fresh first, then the retained level as an ordinary percentage with no cached label, marker, or timestamp, then unknown; keep the case cell/row always present. The home card and control-center headphone panel both show the retained case level. |

No policy decisions remain open. Implementation details such as the helper file name, exact
neutral shader constants, test-file organization, and the private signing build wiring may
be chosen to satisfy sections 4-7 and 10 without revisiting the decisions above.
