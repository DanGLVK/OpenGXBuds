# Remote Compose widgets on Android 16: field notes for agents

If you are about to build a home-screen widget with
`androidx.compose.remote` (verified here against `1.0.0-alpha26` on Android 16
/ API 36), read this first. Remote Compose is not regular Compose running on a
device. It captures a document on the app side, and a framework player draws it
inside the launcher process. Most Compose instincts are wrong, and alpha26 has
enough rough edges that the workarounds are part of the design.

This guide is portable: copy it into the target project's `docs/` or reference
it from that project's agent instructions. The concrete reference
implementation lives in this repository's `widget/` package and
`docs/remote-compose-widget.md`.

Treat all alpha26 details as version-specific. Re-verify APIs and workarounds
after bumping the library or testing on a different launcher/AOSP build.

## 1. What you are actually building

A Remote Compose widget has two halves:

1. **Capture** in your app process: a `@RemoteComposable` tree is recorded into
   a byte array via `captureSingleRemoteDocument`.
2. **Playback** in the host: a `RemoteViews` created from
   `RemoteViews.DrawInstructions` hands those bytes to the launcher's
   `RemoteComposePlayer` / `RemoteComposeCanvas`.

There is no live Kotlin composition in the launcher. Your app's click lambdas,
coroutines, Compose state, `LaunchedEffect`, and Material components do not
exist there. Interactions must be declarative actions that the player records
as pending intents or value changes, and state changes come from re-rendering a
new document from your app.

Use a standard mobile `AppWidgetProvider`. Do not use Wear widget APIs
(`GlanceWearWidget`, `GlanceWearWidgetService`, `WearWidgetDocument`), and keep
Wear widget libraries out of the dependency list.

## 2. Minimal integration checklist

### Compatibility gate

Put the classic Glance / `RemoteViews` fallback behind an isolated check so
older devices never load `DrawInstructions` classes:

```kotlin
fun isRemoteComposeSupported(context: Context): Boolean = try {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
        RemoteViews.DrawInstructions.getSupportedVersion() >= 6L
} catch (t: Throwable) {
    Log.w(TAG, "Remote Compose isolated to fallback", t)
    false
}
```

- API 36 (`Build.VERSION_CODES.BAKLAVA`) is required.
- The framework protocol version must be at least 6.
- Catch both the version check and any capture/build failure, and route the
  same widget update to the fallback renderer. Never crash the launcher or
  widget provider because the experimental path failed.

### Capture wiring

The important parts of the capture call:

```kotlin
val widthPx = (widthDp * context.resources.displayMetrics.density).roundToInt()
val heightPx = (heightDp * context.resources.displayMetrics.density).roundToInt()
val displayInfo = RemoteCreationDisplayInfo(
    context = context,
    size = IntSize(widthPx, heightPx),
)

// Do NOT use RcPlatformProfiles.WIDGETS_V6 / WIDGETS_V7 in alpha26.
// Their factories drop RemoteWriterEvents, so rememberPendingIntentAction throws.
val widgetProfile = RemoteProfile(
    apiLevel = 6,
    profileFlags = RcProfiles.PROFILE_WIDGETS,
)

val captured = captureSingleRemoteDocument(
    context = context,
    creationDisplayInfo = displayInfo,
    profile = widgetProfile,
) {
    MyRemoteWidgetContent(...)
}
```

Check `captured.bytes.isNotEmpty()`. Log bytes, pending-intent count, and pixel
size while developing; those three numbers catch most capture regressions.

### Draw instructions wrapper

Register pending intents on the `DrawInstructions` view before nesting it, then
wrap it in a normal package-backed `RemoteViews` container:

```kotlin
val instructions = RemoteViews.DrawInstructions.Builder(listOf(captured.bytes)).build()
val drawViews = RemoteViews(instructions)
captured.pendingIntents.forEach { index, pendingIntent ->
    drawViews.setOnClickPendingIntent(
        PendingIntentAction.FIRST_ACTION_ID + index,
        pendingIntent,
    )
}

val container = RemoteViews(context.packageName, R.layout.widget_remote_compose_container)
container.addView(R.id.remote_compose_container, drawViews)
appWidgetManager.updateAppWidget(widgetId, container)
```

`widget_remote_compose_container.xml` is a plain full-size `FrameLayout`:

```xml
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/remote_compose_container"
    android:layout_width="match_parent"
    android:layout_height="match_parent" />
```

Why the wrapper is mandatory on Samsung OneUI: the root
`RemoteViews(DrawInstructions)` has `getPackage() == null` because
`mApplication` is not parceled for it. HoneySpace launcher dereferences
`getPackage()` and crashes. The package-backed `FrameLayout` gives the host a
valid package while the child still drives the player and its action IDs.

## 3. Known alpha26 traps and workarounds

| Symptom | Cause | Workaround |
| --- | --- | --- |
| Launcher crashes with NPE on `getPackage()` | Root `DrawInstructions` `RemoteViews` has null package | Nest it in a package-backed `FrameLayout` `RemoteViews` |
| `rememberPendingIntentAction` throws "a RemoteWriterEvents is required" | `RcPlatformProfiles.WIDGETS_V6` / `WIDGETS_V7` drop the writer callback in alpha26 | Use `RemoteProfile(apiLevel = 6, profileFlags = RcProfiles.PROFILE_WIDGETS)` |
| A remote document renders with the wrong width after resizing the widget | OneUI sends `onAppWidgetOptionsChanged` while its resize animation is still moving the host view; rendering immediately creates the player at an intermediate width | Debounce resize renders (~350ms) and cancel superseded jobs |
| Widget stays blank after tapping a mode button, or jumps in a random direction | Local `RemoteAllStatesLayout` branch switching and action-index remapping | Fire only the pending broadcast, re-render a fresh document, and put the current mode in branch 0 |
| Arcs/labels freeze after switching state branches | Lazy animation definitions land in the first captured branch; branches share animation cache keys | Create/evaluate all `animateRemoteFloat` nodes at the root before `RemoteAllStatesLayout`; give each branch slightly different durations |
| Status dot / charging highlight never move | Plain `RemoteTimeVariables` expressions do not keep the player frame clock alive after one-shot animations settle | Tie the expression to a finite linear animation clock inside a `RemoteCanvas`; keep it short enough for float precision and to stop idle redraws |
| Animated label colors/alpha do not tick | `RemoteText` does not reliably evaluate animated color alpha; modifier/background alpha animations are also unreliable | Draw animated text and paint in `RemoteCanvas` |
| Large white flash/jank on tapping an open-app area | `RemoteModifier.clickable` always paints alpha26's hard-coded near-white ~1s ripple (`ClickModifierOperation`/`ClickModifierOperation2`), with no indication parameter | Keep `clickable` for semantics, but put a matching opaque background modifier immediately after it in the component's modifier chain so it overpaints the ripple before children draw (or avoid `clickable` only on touch paths proven to dispatch pending intents; `onTouchUp` alone did not trigger host pending intents in this API-6 setup) |
| Pill covers icons/labels while sliding | Wrong z-order | Stack: bottom static slot backgrounds, middle sliding pill, top transparent clickable row with foreground canvases |
| `RemotePath` with arcs fails capture | Path arc conversion requires constant values | Author paths in constant 24-unit coordinates under a `scale(width / 24, height / 24)` transform |
| Widget ignores a hardware/external mode change after a manual tap | Manual receiver renders bypass the updater's dedupe state | Record the exact live snapshot on every completed render under a shared lock |

## 4. Authoring rules inside `@RemoteComposable`

- Use `@RemoteComposable`, `RemoteBox`, `RemoteRow`, `RemoteColumn`,
  `RemoteText`, `RemoteCanvas`, and `RemoteModifier` only. Standard Compose
  layout, Material, animation, `LaunchedEffect`, and state APIs are not part of
  the captured document.
- If you use `RemoteAllStatesLayout`, keep it as the single root of captured
  content; an outer `RemoteBox` makes fresh documents start on branch 0 instead
  of the captured initial branch. This widget instead captures one tree and
  re-renders on mode taps so selection animations run on a fresh document.
- No synchronous click lambdas. Use declarative remote actions such as
  `rememberPendingIntentAction`, `valueChangeAction`, and `combinedAction`.
- If using `RemoteAllStatesLayout`, put every `animateRemoteFloat` definition at
  the root before it and make the root evaluate them (for example through a
  transparent full-size `RemoteCanvas`). Otherwise lazy nodes land inside the
  first state branch and switching modes shows frozen values.
- Vary animation duration slightly per branch (for example
  `baseDuration + branchKey * 0.001f`). Alpha26's animation cache keys otherwise
  collapse across branches, so a new branch reuses branch 0's animation op.
- Seed animation initial values from the previous render's saved values (battery
  percentages, connection state, displayed mode). Otherwise unrelated updates
  replay arc sweeps or jump the mode pill.
- Keep the mode action path simple: buttons fire a pending broadcast; the
  receiver updates the cache and captures a fresh document using the previous
  displayed mode as the animation start. Local branch switching through
  `MutableRemoteInt` is possible, but alpha26 can expose blank branches, wrong
  branch ordering, or snapped animations because branch animation clocks start
  at document creation.

### Canvas drawings and text

- Use `remote.component.width` / `remote.component.height` inside
  `RemoteCanvas` and compute a scale from your layout spec; don't hard-code
  screen pixels.
- Animated battery arcs are ordinary `drawArc` calls whose `sweepAngle` is a
  `RemoteFloat` expression, for example
  `level * connectionLevel * 250f.rf`. Use round stroke caps.
- For text that needs animated color, alpha, or reliable scaling, draw with
  `drawAnchoredText` in `RemoteCanvas` instead of `RemoteText`. Set
  `fontFeatureSettings = "tnum"` for tabular numeric labels so percentages
  don't jitter.
- For a continuous animation (breathing status dot, travelling charging
  highlight), create a finite linear animation op in that canvas:
  `animateRemoteFloat(1f.rf, 300f, 4, null, 0f, Float.NaN)` (type `4` is
  linear in this code; type `3` is ease-out). Drive `sin(...)` or a phase
  offset from that clock. Without an active animation op the release player
  stops ticking after the entrance animations settle. Keep the clock short
  (minutes, not days): long arguments lose float precision and keep the player
  redrawing indefinitely.
- Connect everything to the same float when it should move together. A single
  300ms ease-out `connectionLevel` can drive arc sweep, percentage/label
  crossfade, dot alpha, highlight dimming, and mode-pill opacity. This avoids
  surfaces drifting out of sync.
- For sliding mode pills, use three strict layers inside a `RemoteBox`: static
  dark slots at the bottom, a middle opaque pill, and a top transparent row
  containing foreground icon/label canvases plus click targets. Compute
  foreground colors from the pill's distance to each slot so text stays
  readable mid-slide. Press scale (~96%) and ripple belong on the top click
  targets.

## 5. Sizing, resizing, and concurrency

- Derive widget size from `AppWidgetManager.getAppWidgetOptions(widgetId)`
  (`OPTION_APPWIDGET_MIN_WIDTH/HEIGHT`, falling back to max or a default),
  convert dp to px with `displayMetrics.density`, and pass that `IntSize` into
  `RemoteCreationDisplayInfo`.
- The launcher may scale the host view independently (OneUI reports
  `hsResizeRatio=0.8333` and lays out the host larger than the visible cell).
  Measure on-device rather than assuming option dp maps 1:1 to screen pixels.
- Resize callbacks are not settled when they arrive. In the receiver, cancel
  the previous resize job and delay the render (~350ms) before calling
  `updateWidget`. Keep the job in a process-static companion field: Android
  creates fresh `BroadcastReceiver` instances per broadcast, so an instance
  field will not cancel across callbacks. Finish each `goAsync()` result in
  `finally`.
- Serialize renders with a `Mutex` (or equivalent). Multiple broadcasts,
  status updates, and resize callbacks can race and apply documents out of
  order.
- Freeze the last displayed mode across disconnect/reconnect if the live cache
  resets when the link drops. Save the rendered snapshot seed; when reconnecting
  render from the frozen mode so the pill fades in place instead of sliding to
  some stale default.

## 6. Updater dedupe and external state changes

A common widget architecture has one process-wide updater with `lastKey` /
`lastSnapshot` used to skip duplicate renders and debounce noise-mode-only
changes. That state must stay synchronized with *every* render path, not just
the updater's own `refreshIfChanged` path.

If widget taps render directly through the receiver, they bypass the updater.
Then if the device later changes mode back to an old key, `refreshIfChanged()`
sees the old key and returns early: the widget stays stuck on the manually
toggled state, with no transition animation. Fix it by recording the exact live
snapshot used by each completed Remote Compose or Glance render into the updater
under a shared lock. Do this inside the renderer (both success and fallback
paths), and have the updater read/compare under the same lock. Don't overwrite
the recorded snapshot afterwards with an older local copy.

Debounce brief mode-only changes (~400ms) if one-ear transitions produce
transient mode reports, but render direct taps and battery/connection changes
immediately.

## 7. On-device verification

Compiling proves syntax, not that the player received the document or that it
looks right.

- Log capture results: bytes, pending-intent count, pixel size, and
  `DrawInstructions` protocol version.
- Inspect the actual launcher hierarchy with `adb shell dumpsys activity top`
  and identify `AppWidgetHostView`, your container, `RemoteComposePlayer`, and
  `RemoteComposeCanvas` bounds. Compare those view bounds against the drawn
  pixels in a screenshot: a full-width view with a narrower card means the
  document was measured at a stale/intermediate width.
- Take before/after screenshots for taps and resizes. Measure the card/background
  bounding box and key element positions in pixels instead of eyeballing them.
- Record animations with `adb shell screenrecord`, extract frames with
  `ffmpeg -vf fps=25`, and verify the pill/arc positions move monotonically over
  the expected duration. Look for intermediate frames, not just the final state.
- Add debug-only simulation broadcasts guarded by
  `ApplicationInfo.FLAG_DEBUGGABLE`:
  - simulate connected/disconnected to test the connection transition without
    unplugging hardware;
  - simulate an external mode change by updating the same cache field and
    calling the same updater refresh path the hardware listener uses. This
    reproduces stale-key dedupe bugs; calling the direct renderer instead hides
    them.
- Test every widget size breakpoint, dark/light mode, charging indicators,
  in-case disabled controls, resize before first interaction, first tap after
  resize, external state changes, and disconnect/reconnect. If you cannot
  verify a path on hardware, say it is unverified rather than assuming.

## 8. Official docs cross-check

The Android Developers page
`https://developer.android.com/develop/ui/compose/system/remote-compose`
(checked 2026-12-26) confirms the document/player architecture, symbolic remote
state, declarative actions, `RemoteAllStatesLayout` (when using state panes), `RemoteCanvas`, and the
rule that `LaunchedEffect`/CompositionLocal do not drive host UI.

Useful additions from that page:

- Prefer host-resolved values (`remote.component.width` / `.height`,
  `RemoteConfiguration`, `RemoteDensity`) over capture-time `LocalConfiguration`
  / `LocalDensity` when behavior must track the live host surface.
- Adaptive components such as `RemoteFitBox`, `RemoteCollapsibleRow`, and
  `RemoteCollapsibleColumn` can handle varying remote sizes at runtime. They are
  worth evaluating before hard-coding app-side layout breakpoints; this widget
  kept explicit `OgxSpec` breakpoints for design fidelity, so host-side resizing
  still relies on re-rendering and the resize debounce.
- `RemoteCollapsibleRow` works in the API-6 widget player. `RemoteDensity.Host`
  does not: Android 16's bundled `CoreDocument.paint()` loads `ID_DENSITY` (27)
  before swapping in the document's `mRemoteComposeState`, discarding the value.
  Expressions then evaluate NaN and `RemoteComposeCanvas` catches the exception
  and calls `drawDisable` (black + red warning glyph). Window-width/height IDs
  5/6 are also not loaded. Keep the capture display density unless the host
  framework is verified fixed.
- `RemoteMaterialTheme` is documented in the Wear Remote Material 3 library.
  Do not pull Wear widget dependencies into a mobile widget just for theming.

The official page does **not** cover the Android 16 `DrawInstructions` bridge,
the package-backed `RemoteViews` wrapper, the alpha26 `PROFILE_WIDGETS` workaround,
hard-coded click ripple behaviour, or launcher resize/dedupe races; those remain
in the project widget notes.

## 9. If you only remember six things

1. Wrap `DrawInstructions` in a package-backed `FrameLayout` container.
2. Use the custom API-6 `PROFILE_WIDGETS` profile, not `WIDGETS_V6/V7`.
3. Seed animations from the previous render and keep fresh documents for smooth
   mode transitions (vary durations if using state branches).
4. Animate paint/text in `RemoteCanvas`, not `RemoteText` or layout modifiers.
5. Debounce widget resize renders and serialize all widget renders.
6. Record the exact snapshot after every render so updater dedupe never skips an
   external change.

For a concrete implementation of all of the above, see this repo's
`app/src/main/java/com/galaxybuds/client/widget/` package and
`docs/remote-compose-widget.md`.