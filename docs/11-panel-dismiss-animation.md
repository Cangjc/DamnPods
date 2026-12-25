# Control-panel dismissal animation implementation

Version: 1.0, 2026-12-25

## Implementation status

This document is the detailed design and implementation record for the floating headphone control panel's enter/dismiss animation added to the **0.2.3-beta working tree**. The workspace was subsequently replaced with the **0.2.5-beta** snapshot, which does not currently contain `requestClose()`, the exit animator or the blur interpolation described below. All source line references in this document refer to the 0.2.3-beta implementation of `HeadphonePanelActivity.kt` (351 lines), not to the 160-line 0.2.5-beta file.

When porting the animation to 0.2.5-beta, keep the 0.2.5-beta callbacks and layout code and re-apply the changes marked "0.2.3-beta reference" below. Physical visual acceptance on the HyperOS 4 test device is still pending.

## 1. Scope and files

The complete panel lifetime was implemented in one Activity:

- `app/src/main/java/moe/chenxy/hyperpods/HeadphonePanelActivity.kt` (0.2.3-beta reference, 351 lines)
  - `onCreate` (lines 47-77): window setup, content composition, enter animation scheduling and back handling.
  - `applyGlass` (lines 79-97): background drawable, target blur and target dim values.
  - `setWindowParams` (lines 99-121): applies alpha, dim, background blur and window-behind blur to the real window.
  - `playEnter` (lines 123-168): shared enter animation baseline.
  - `requestClose` (lines 170-213): the dismissal state machine and exit animation.
  - `openMain` (lines 215-224): closes the panel and opens the main app.
  - `finishNow` (lines 226-232): final `finish()` with no platform transition.
  - `onTouchEvent` (lines 234-247): outside-tap handling.
  - `onStop` (lines 249-252): fallback termination when the Activity leaves the foreground.
  - `onDestroy` (lines 254-263): cancellation and blur-listener cleanup.
  - Protocol constants (lines 265-268): `ENTER_DURATION_MS = 220L`, `EXIT_DURATION_MS = 180L`.
  - Compose callbacks (lines 348-349): `onMore = activity::openMain`, `onClose = activity::requestClose`.

Related manifest declaration: `app/src/main/AndroidManifest.xml` lines 33-43 define `HeadphonePanelActivity` as a separate task (`taskAffinity="${applicationId}.headphone_panel"`), `singleTop`, excluded from recents, with the exported intent action `com.cangjc.damnpods.action.show_headphone_panel`. The SystemUI device-card click opens this Activity through that action.

The Activity is not a full-screen page. It is a centered, wrap-height, rounded, translucent floating window. Its window is deliberately responsible for the background blur and dimming behind the panel, so the dismissal transition must animate both the Activity content and the **window-level** appearance.

## 2. Desired dismissal behavior

The panel dismissal is one synchronized transition with four visual changes:

1. the decor view scales down from its current scale to `0.94` on both axes;
2. the window alpha fades from its current value to `0`;
3. the window-behind dim value fades from its current value to `0`;
4. both Android window blur radii fade from their current values to `0`.

The transition duration is `180 ms` with `DecelerateInterpolator(1.8f)`. Scale, alpha, dim and both blur radii use the same start timestamp and the same animation progress, so they converge together instead of leaving a full-strength blur visible until `finish()`.

The Activity calls `super.finish()` only after the transition completes. The platform Activity transition is suppressed with `overridePendingTransition(0, 0)`, because the visible transition is already implemented by the window and decor properties. This also prevents a second cross-fade or slide after the custom animation.

The exact exit values are:

| Property | Exit start | Exit end | Driver |
| --- | --- | --- | --- |
| Decor scale X/Y | current decor scale at close request | `0.94f` | `ViewPropertyAnimator` |
| Window alpha | `currentAlpha` | `0f` | `ValueAnimator` |
| Window dim | `currentDim` | `0f` | `ValueAnimator` |
| Background drawable blur radius | `currentBackgroundBlur` | `0 px` | `ValueAnimator` → `Window.setBackgroundBlurRadius` |
| Window-behind blur radius | `currentBlurBehind` | `0 px` | `ValueAnimator` → `LayoutParams.blurBehindRadius` |

## 3. Window setup before any animation

`onCreate` establishes all prerequisites before the panel is shown:

1. `setFinishOnTouchOutside(false)` disables the framework's default "tap outside finishes immediately" behavior. Dismissal must go through `requestClose()` so the same animation always runs.
2. The panel size is computed from `windowManager.currentWindowMetrics` minus system-bar and display-cutout insets, then passed to `HeadphonePanelLayout.size(...)`. The window is centered and has `WRAP_CONTENT` height (lines 50-58).
3. `window.decorView.clipToOutline = true` keeps the rounded shape when the decor is scaled.
4. The window flags are configured as follows (lines 60-63):

   ```kotlin
   window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND or
       WindowManager.LayoutParams.FLAG_DIM_BEHIND or
       WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
   window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
   ```

   `FLAG_WATCH_OUTSIDE_TOUCH` is required for `ACTION_OUTSIDE` delivery. Clearing `FLAG_NOT_TOUCH_MODAL` makes the floating window modal for outside touches while the panel is open. `FLAG_DIM_BEHIND` reserves the dim layer controlled by `WindowManager.LayoutParams.dimAmount`; `FLAG_BLUR_BEHIND` is retained for the legacy window-behind blur path. The modern radius is still written explicitly with `blurBehindRadius` in `setWindowParams`.

5. A cross-window blur enabled listener is registered on the main executor (`windowManager.addCrossWindowBlurEnabledListener`). Its callback calls `applyGlass(enabled)`. `applyGlass(windowManager.isCrossWindowBlurEnabled)` is also called immediately so the initial window state is valid before the first frame.
6. `setContent { AppTheme(colorMode = 2) { Panel(this, size.maxHeightDp) } }` creates the panel UI.
7. `window.decorView.post { ... playEnter() }` starts the enter animation only after the decor has been attached and laid out.
8. A `OnBackPressedCallback` is registered and calls `requestClose()` (lines 72-76).

## 4. Glass parameters and target values

`applyGlass(enabled)` (lines 79-97) owns the enabled/disabled appearance policy:

- Rounded background: `GradientDrawable` with `40 * density` corner radius.
- Background color:
  - blur enabled: `Color.argb(105, 112, 112, 120)`;
  - blur unavailable: `Color.rgb(66, 66, 72)`.
- Border: `1 dp` (minimum `1 px`) `Color.argb(66, 255, 255, 255)`.
- Target background blur: `72 dp` when blur is enabled, otherwise `0`.
- Target behind-window blur: `24 dp` when blur is enabled, otherwise `0`.
- Target dim: `0.22f` when blur is enabled, otherwise `0.48f`.

The larger dim in the fallback mode makes the panel readable against an unblurred background.

The method has two time-dependent branches:

```kotlin
if (!enterStarted) {
    setWindowParams(0f, 0f, 0, 0)
} else if (!animatingWindow) {
    setWindowParams(1f, targetDim, targetBackgroundBlur, targetBlurBehind)
}
```

Therefore:

- before the enter animation starts, changing the blur policy updates the targets and keeps the window hidden (alpha/dim/blur zero);
- after entry and while no animation is running, changing the blur policy applies the new targets immediately;
- while an animation is in flight, only the target fields change, and the running animation continues using its own start/current values;
- once `closing` is true, `applyGlass` returns immediately without modifying the window.

The listener is removed in `onDestroy` to avoid leaking this Activity through the `WindowManager` callback.

## 5. Shared window parameter writer

All animated window values go through `setWindowParams(alpha, dim, backgroundBlur, behindBlur)` (lines 99-121):

```kotlin
val nextAlpha = alpha.coerceIn(0f, 1f)
val nextDim = dim.coerceIn(0f, 1f)
val nextBackgroundBlur = backgroundBlur.coerceAtLeast(0)
val nextBehindBlur = behindBlur.coerceAtLeast(0)
runCatching {
    window.setBackgroundBlurRadius(nextBackgroundBlur)
    val attrs = window.attributes
    attrs.alpha = nextAlpha
    attrs.dimAmount = nextDim
    attrs.blurBehindRadius = nextBehindBlur
    val decor = window.decorView
    if (decor.isAttachedToWindow) {
        windowManager.updateViewLayout(decor, attrs)
    } else {
        window.attributes = attrs
    }
    currentAlpha = nextAlpha
    currentDim = nextDim
    currentBackgroundBlur = nextBackgroundBlur
    currentBlurBehind = nextBehindBlur
}.onFailure { Log.w("PODS-Panel", "Unable to update panel window appearance", it) }
```

Key implementation details:

- The values are clamped before they reach the platform API. Alpha and dim are limited to `0..1`, and both blur radii are kept non-negative with `coerceAtLeast(0)` as a defensive boundary even though the current interpolation formula never produces a negative value.
- `window.setBackgroundBlurRadius(...)` belongs to the window background drawable. It is not stored in `WindowManager.LayoutParams`, so it must be called separately from the attribute update.
- `attrs.blurBehindRadius` is the blur applied to content behind the window. `dimAmount` and `alpha` are also window attributes.
- When the decor is attached, `WindowManager.updateViewLayout(decor, attrs)` is used to push the mutated attributes to the window manager. Before attachment, assigning `window.attributes` is the safe fallback.
- The method updates the `current*` fields only after the platform calls complete. These fields are the source of truth when a later animation starts, so a close request in the middle of the enter animation starts the exit from the visually current values rather than from the final targets.
- Any platform failure is caught and logged under tag `PODS-Panel`. The Activity must not crash because a window attribute update was rejected by a ROM.

There is no separate animation of a blur-layer alpha. Both blur capabilities are animated by writing their radius values on every frame. This is the central change that prevents the full-screen blur from remaining at full strength until the final `finish()`.

## 6. Enter animation baseline

The exit behavior depends on the same fields, so the enter animation is documented here as the paired baseline.

`playEnter()` (lines 123-168):

- Guards: returns if `closing`, `enterStarted`, `isFinishing` or `isDestroyed`.
- Sets `enterStarted = true` and `animatingWindow = true`.
- Calls `setWindowParams(0f, 0f, 0, 0)` to start with a fully transparent, undimmed, unblurred window.
- Sets decor scale to `0.92f` on both axes.
- Starts a `ViewPropertyAnimator` to scale to `1f` over `220 ms` using `DecelerateInterpolator(1.6f)`.
- Starts a `ValueAnimator` from `0f` to `1f` with the same duration and interpolator. On each frame:

  ```kotlin
  setWindowParams(
      t,
      targetDim * t,
      (targetBackgroundBlur * t).toInt(),
      (targetBlurBehind * t).toInt(),
  )
  ```

- The listener has a `cancelled` flag set by `onAnimationCancel`. When the animation ends, it clears `enterAnimator` if it is still the current instance, clears `animatingWindow`, and, only if the animation was not cancelled and the Activity is still alive and not closing, snaps to the exact targets:

  ```kotlin
  setWindowParams(1f, targetDim, targetBackgroundBlur, targetBlurBehind)
  ```

  The exact end snap is important because integer truncation of blur radii can leave the last frame a fraction below the target.

The enter animation uses `0.92f` scale whereas the exit animation ends at `0.94f`. The asymmetry is intentional: the panel anticipates the close animation with a slightly larger shrink target, while the exit itself ends at the same compact size used to release the window.

## 7. Dismissal state machine

Relevant state fields (lines 33-45):

```kotlin
private var blurListener: Consumer<Boolean>? = null
private var enterAnimator: ValueAnimator? = null
private var exitAnimator: ValueAnimator? = null
private var closing = false
private var enterStarted = false
private var animatingWindow = false
private var currentAlpha = 0f
private var currentDim = 0f
private var currentBackgroundBlur = 0
private var currentBlurBehind = 0
private var targetDim = 0.22f
private var targetBackgroundBlur = 0
private var targetBlurBehind = 0
```

States and transitions:

| State | Indicators | Allowed dismissal | Notes |
| --- | --- | --- | --- |
| Created, enter not posted | `enterStarted = false`, `closing = false` | yes | `requestClose` starts from whatever `current*` values exist (normally zero). The posted enter runnable checks `closing` and skips. |
| Entering | `enterStarted = true`, `enterAnimator != null`, `animatingWindow = true` | yes | `requestClose` cancels the enter animator, snapshots the current per-frame values, and starts the exit from those values. |
| Entered / idle | `enterStarted = true`, no animators, `closing = false` | yes | Dismissal starts from the fully applied targets. |
| Closing | `closing = true`, `exitAnimator != null` | no (idempotent return) | Any additional close/back/outside event is ignored. |
| Finishing | `isFinishing = true` | no | `finishNow` has already called `super.finish()`; later callbacks return. |
| Destroyed | `isDestroyed = true` | no | Animators and blur listener are cleaned in `onDestroy`. |

`requestClose()` begins with:

```kotlin
if (closing || isFinishing || isDestroyed) return
closing = true
```

Setting `closing` before starting any animator is deliberate. A broadcast or touch event from another callback during the same frame cannot start a second exit or restart the enter animation. `closing` also stops `applyGlass` from changing the window while the exit is in progress.

It then cancels a running enter animation and immediately captures the visible start state from the per-frame `current*` fields:

```kotlin
enterAnimator?.cancel()
enterAnimator = null
exitAnimator?.cancel()
val startAlpha = currentAlpha
val startDim = currentDim
val startBackgroundBlur = currentBackgroundBlur
val startBlurBehind = currentBlurBehind
```

Why snapshot instead of using `target*` values: when the user taps outside during the enter transition, the window is only partially faded and blurred. Starting the exit from `target*` would cause a visible jump to full blur/alpha. Starting from `current*` keeps the visual position continuous. Because `current*` is updated after each frame's window call, the snapshot is the actual last applied appearance. Cancelling the enter animator does not invalidate that snapshot: its listener marks the animation as cancelled, and its `onAnimationEnd` callback intentionally skips the final target snap when the animation was cancelled. Cancellation also does not run another update listener, so the `current*` fields still hold the last frame that was actually pushed to the window.

## 8. Exit animation implementation

`requestClose()` (lines 170-213) starts two animations in the same frame.

### 8.1 Decor scale animation

```kotlin
animatingWindow = true
target.animate()
    .scaleX(0.94f)
    .scaleY(0.94f)
    .setDuration(EXIT_DURATION_MS)
    .setInterpolator(DecelerateInterpolator(1.8f))
    .withEndAction { finishNow() }
    .start()
```

- `target` is `window.decorView`.
- The animation starts from the decor's current scale. On a normal dismissal this is `1f`; on a close during entry it may be anywhere between `0.92f` and `1f`.
- `setDuration(180L)` and `DecelerateInterpolator(1.8f)` match the window-value animation, so the last scale and last fade frame arrive together.
- `withEndAction { finishNow() }` is the primary finish trigger.

### 8.2 Window appearance animation

```kotlin
val fade = ValueAnimator.ofFloat(0f, 1f).apply {
    duration = EXIT_DURATION_MS
    interpolator = DecelerateInterpolator(1.8f)
    addUpdateListener { animation ->
        if (isFinishing || isDestroyed) return@addUpdateListener
        val t = animation.animatedValue as Float
        val remaining = 1f - t
        setWindowParams(
            startAlpha * remaining,
            startDim * remaining,
            (startBackgroundBlur * remaining).toInt(),
            (startBlurBehind * remaining).toInt(),
        )
    }
    addListener(object : AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: Animator) {
            if (exitAnimator === animation) exitAnimator = null
            animatingWindow = false
            if (!isFinishing && !isDestroyed) finishNow()
        }
    })
}
exitAnimator = fade
fade.start()
```

Frame math in detail:

- `ValueAnimator` runs from `0f` to `1f` over `180 ms`, with the same `DecelerateInterpolator(1.8f)`.
- `t` is the interpolated progress, not linear time.
- `remaining = 1f - t` is the fraction of the original value that remains.
- Each frame writes:

  | Value | Formula | At start (`t=0`) | At end (`t=1`) |
  | --- | --- | --- | --- |
  | alpha | `startAlpha * remaining` | `startAlpha` | `0f` |
  | dim | `startDim * remaining` | `startDim` | `0f` |
  | background blur | `(startBackgroundBlur * remaining).toInt()` | `startBackgroundBlur` | `0` |
  | behind blur | `(startBlurBehind * remaining).toInt()` | `startBlurBehind` | `0` |

- The subtraction form is used rather than `start * t` because the visual property is being removed. Using `1 - t` guarantees monotonic decrease toward zero and keeps the four properties mathematically grouped.
- The integer blur conversion truncates toward zero; because `remaining` decreases monotonically, the radius only decreases. If every interpolated frame is delivered, the final frame writes bitmap radius `0` for each blur surface. Regardless of frame delivery, the independent end callback calls `finishNow()` and tears down the window, so no full-strength blur can remain after the transition.
- The update listener checks `isFinishing || isDestroyed` before touching the window. If the Activity was already finished by `onStop`, or torn down by the system, late animation callbacks are harmless no-ops.
- `onAnimationEnd` clears `exitAnimator` only when the callback still belongs to the currently referenced animator. It then clears `animatingWindow` and calls `finishNow()` if the Activity is still alive. This is a safety net in addition to the scale animator's `withEndAction`.
- Both animation end paths are idempotent because `finishNow()` checks `isFinishing || isDestroyed` and begins with `closing = true`.

The layout scale and window appearance are started back-to-back, not through a sequential animation chain. On the first frame the decor scale animation is still at its starting value while the window value animator may already deliver `t = 0`; both then share the same clock and duration. No fixed `Handler.postDelayed` is used for the visual transition.

## 9. Final finish behavior

`finishNow()` (lines 226-232):

```kotlin
private fun finishNow() {
    closing = true
    if (isFinishing || isDestroyed) return
    super.finish()
    @Suppress("DEPRECATION")
    overridePendingTransition(0, 0)
}
```

- `closing = true` again protects against a late touch/broadcast between the end of the animation and the actual finish call.
- `super.finish()` is used instead of an animated Activity transition. The visible portion of the dismissal has already been implemented by the window animations.
- `overridePendingTransition(0, 0)` removes the default enter/exit animation between Activities. Without it, Android could immediately show a second transition after the custom 180 ms fade, making the panel appear to jerk or linger.
- The method is intentionally private; all external paths call `requestClose()` so they get the same animation.
- `withEndAction` from the scale animation and `onAnimationEnd` from the value animator can both reach this method. The early `if (isFinishing || isDestroyed) return` makes the second call harmless.

## 10. All dismissal entry points

The panel can be dismissed in several ways. All normal user paths converge on `requestClose()`:

### 10.1 Close button in the panel UI

`HeadphonePanelActivity.kt:349` passes:

```kotlin
onClose = activity::requestClose
```

`HeadphonePanelContent` invokes this callback from its close control. It does not call `finish()` directly.

### 10.2 Back button or back gesture

`onCreate` registers:

```kotlin
onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
    override fun handleOnBackPressed() {
        requestClose()
    }
})
```

The Activity's manifest uses `android:enableOnBackInvokedCallback="true"` at the application level in this project; the Activity-level callback routes the modern back dispatcher through the animated close path instead of the platform's default finish.

### 10.3 Tap outside the panel

Two mechanisms are active:

1. `FLAG_WATCH_OUTSIDE_TOUCH` causes the framework to send `MotionEvent.ACTION_OUTSIDE` to `onTouchEvent`. The handler calls `requestClose()` for that action.
2. `onTouchEvent` additionally checks every `ACTION_DOWN` against the decor bounds:

   ```kotlin
   if (event.x < 0 || event.y < 0 || event.x >= decor.width || event.y >= decor.height) {
       requestClose()
       return true
   }
   ```

The second check is a fallback for devices or gesture paths where `ACTION_OUTSIDE` does not include reliable coordinates or is not delivered with the expected action. Both paths return `true` for recognized outside gestures so the event is not re-dispatched.

`setFinishOnTouchOutside(false)` in `onCreate` is important here: without it, the framework could call its own `finish()` before `requestClose()` and the custom animation would be skipped.

### 10.4 AirPods disconnect broadcast

The Compose `Panel` receiver (lines 281-322) listens for `HyperPodsAction.ACTION_PODS_DISCONNECTED` and calls:

```kotlin
HyperPodsAction.ACTION_PODS_DISCONNECTED -> activity.requestClose()
```

This means disconnecting the headset while the panel is open uses the same exit animation, and a second disconnect broadcast during the close is ignored by the `closing` guard.

### 10.5 "More" button in the panel

`onMore = activity::openMain` (line 348). `openMain()` (lines 215-224) does:

1. return if already `closing`, finishing or destroyed;
2. call `requestClose()`;
3. `Handler(Looper.getMainLooper()).postDelayed(..., 240L)` launches `MainActivity` from `applicationContext` with `FLAG_ACTIVITY_NEW_TASK or FLAG_ACTIVITY_CLEAR_TOP`.

The `240 ms` delay is intentionally longer than the `180 ms` exit animation. It gives the floating window time to finish fading and calling `finish()` before the main settings Activity comes to the foreground. The launch is wrapped in `runCatching` and logs `"Unable to open main settings"` under `PODS-Panel` if the target Activity cannot be started.

### 10.6 Activity leaving the foreground

`onStop()` (lines 249-252):

```kotlin
override fun onStop() {
    super.onStop()
    if (!isChangingConfigurations) finishNow()
}
```

This is a fallback, not the normal dismissal path. If a Home press, another app launch, lock screen, or system transition puts the panel Activity into the stopped state without going through `requestClose()`, the Activity is finished immediately rather than leaving a stale floating window. Configuration changes are excluded so the normal recreation path is not swallowed by this fallback; the custom animation is not expected to run while the Activity is being recreated by a configuration change.

### 10.7 Destruction cleanup

`onDestroy()` (lines 254-263):

```kotlin
enterAnimator?.cancel()
enterAnimator = null
exitAnimator?.cancel()
exitAnimator = null
animatingWindow = false
blurListener?.let(windowManager::removeCrossWindowBlurEnabledListener)
blurListener = null
super.onDestroy()
```

Cancelling animators and nulling their references prevents callbacks from retaining the destroyed Activity. Removing `blurListener` prevents the global cross-window blur listener from calling `applyGlass` on a dead window. `super.onDestroy()` runs last.

## 11. Why the previous blur disappeared on the last frame

Before this implementation, the panel used a window with blur radii configured when the panel appeared, but the dismissal path did not animate those radii frame by frame. The visible decor scale and/or window alpha could animate while the blur stayed at its full target value, and the blur was removed only when the window was torn down. On a real device that produces a visible "pop": the whole panel surface fades/scales, but the large blurred backdrop remains at 100% until the final frame and then vanishes instantly.

This implementation fixes that class of artifact by making the blur radii part of the same interpolation as alpha, dim and scale. The important details are:

- Both blur surfaces are animated:
  - `window.setBackgroundBlurRadius(...)` for the panel's own rounded background drawable blur;
  - `WindowManager.LayoutParams.blurBehindRadius` for the blur of the content behind the window.
  Animating only one of them still leaves the other with the pop.
- The start values come from `currentBackgroundBlur` and `currentBlurBehind`, not from `target*`. This also prevents a jump when the user closes during entry or when cross-window blur availability changed while the panel was open.
- The blur values and alpha/dim use one `remaining` factor and one shared `ValueAnimator` clock. They cannot finish on different frames except for integer rounding of the final blur pixels.
- `windowManager.updateViewLayout` is called for `alpha`, `dimAmount` and `blurBehindRadius`, while `setBackgroundBlurRadius` is called separately. Updating only the `WindowManager.LayoutParams` object would leave the background drawable blur untouched until the window is removed.

The logs that help confirm this path on device are:

- `PODS-Panel: Native window blur enabled`
- `PODS-Panel: Cross-window blur unavailable; using readable opaque panel`
- `PODS-Panel: Unable to update panel window appearance`

Example filtered log command:

```text
adb logcat -s PODS-Panel
```

## 12. Interaction with cross-window blur availability changes

The listener registered in `onCreate` may call `applyGlass` at any point:

- While the panel is entering: `targetBackgroundBlur`, `targetBlurBehind` and `targetDim` are replaced. The enter animation's per-frame update reads these target fields at each frame, so subsequent frames smoothly move toward the new policy. The window does not jump because the target is only used as the multiplier.
- While the panel is idle: `animatingWindow` is false and `enterStarted` is true, so `applyGlass` immediately applies the new targets through `setWindowParams`. This updates the background drawable color and the radius values without a separate add/remove of the window.
- While the panel is closing: `closing` is true, so `applyGlass` returns immediately. The exit animation must keep using the captured start values to finish monotonically at zero; changing the glass policy mid-exit is ignored.

If blur is disabled by the system, the target radii are zero and the panel switches to a more opaque background with a higher dim value. The same exit animation still works: it fades alpha, dim and zero blur values to zero, so the fallback path does not have a separate dismissal implementation.

## 13. Acceleration and motion-scale behavior

The implementation uses standard Android `ValueAnimator` and `ViewPropertyAnimator` on the main thread. It does not read or overwrite system animation-scale settings. Durations are constants (`220L` enter, `180L` exit) in `HeadphonePanelActivity`. If the platform scales animator durations or ends an animation immediately because the user has disabled animations, the `current*` fields still reflect the last applied frame, and `finishNow()` is still invoked by the animator end callback or by the fallback in `onStop()`. The code does not assume a fixed number of frames.

## 14. Verification checklist and known boundaries

The current implementation was compiled and packaged, but visual/runtime acceptance on the HyperOS 4 device is still a manual step. Recommended focused checks:

1. Open the panel from the SystemUI device card, then close it with the in-panel close button; verify scale, alpha, dim, background blur and behind-window blur all disappear together, with no full-strength blur flash on the final frame.
2. Close with Back and with a tap outside the panel; both should use the same 180 ms transition and finish without the platform Activity transition.
3. Open the panel and close it again during the 220 ms enter animation; verify there is no jump from a partially faded/blurred state and no second animation restart.
4. Disconnect the AirPods while the panel is open; verify the disconnect broadcast closes it through the same path.
5. Tap "More" and verify the panel finishes before the main settings Activity appears, with no lingering floating window.
6. Toggle cross-window blur availability while the panel is open (if the ROM provides a test path); verify the panel falls back to the opaque background and the exit still converges to zero.
7. Press Home / switch apps while the panel is open; verify the `onStop()` fallback does not leave an orphan window.
8. Inspect `PODS-Panel` logs for `"Unable to update panel window appearance"` during rapid close/reopen cycles.

Known boundaries of this implementation:

- The animation is a local Activity/window effect; it does not control the SystemUI device-card appearance or the cross-window blur state owned by the system.
- `window.setBackgroundBlurRadius` and `WindowManager.LayoutParams.blurBehindRadius` are platform APIs available on the project's supported Android 15+ baseline. On devices where cross-window blur is disabled, the radius targets are zero by design; the custom fade still runs, but there is no blur to observe.
- The start values for blur are pixels computed from `density`; `72 dp` and `24 dp` are converted with `(value * density).toInt()` and animated down as integers. Fine sub-pixel steps are intentionally not used.
- The panel's `finishNow()` is reachable only through the Activity's own callbacks; external modules should not call `finish()` on this Activity directly.
- The exit scale target (`0.94f`) is intentionally different from the enter start scale (`0.92f`); changing one without the other changes the visual rhythm of successive open/close cycles.

## 15. Maintenance pointers

When editing the dismissal path:

- Keep the `closing` guard at the top of `requestClose()` and make any new dismissal entry point call `requestClose()` rather than `finishNow()`.
- If a new window property participates in the exit, add it to `setWindowParams`, snapshot its current value in `requestClose()`, and include it in the same `remaining = 1f - t` calculation.
- Keep the shared `180L` duration on both the decor scale animator and the window value animator.
- Keep `overridePendingTransition(0, 0)` in `finishNow()`; otherwise Android's built-in Activity transition will visually compete with the custom window animation.
- Keep blur updates synchronized between `setBackgroundBlurRadius` and `LayoutParams.blurBehindRadius`; animating only one produces a partial pop.
- Keep `applyGlass`'s `closing` early-return so availability callbacks cannot fight the exit animation.
- Smoke tests should compile `:app:compileDebugKotlin` and package `:app:assembleDebug`. The existing debug APK path in the 0.2.3-beta workspace was `dist/PodsOnDroid-0.2.3-beta-debug.apk`; it must be rebuilt after porting the implementation to 0.2.5-beta.
