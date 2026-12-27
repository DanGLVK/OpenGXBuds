# Experimental Remote Compose home-screen widget

For a portable version of these alpha26 findings intended for agents in other
Android projects, see `docs/remote-compose-agent-guide.md`.

The single registered widget provider (EarbudsControlWidgetReceiver, a standard
mobile AppWidgetProvider) tries to render a Jetpack Remote Compose document in
a RemoteViews.DrawInstructions wrapper. If the host or capture is incompatible
it falls back to the classic Glance 1.2.0 RemoteViews rendering path.

## Dependencies

Verified against Google Maven on 2026-12-26; both artifacts use the dynamic
version latest.release, which currently resolves to 1.0.0-alpha26:

- androidx.compose.remote:remote-creation-compose:latest.release
- androidx.compose.remote:remote-core:latest.release

Dynamic version metadata caching is disabled for configurations so each build
checks for the latest release. The Gradle wrapper is 9.9.4, AGP is
9.7.0-alpha01, Kotlin plugins are 2.5.20-Beta1, and KSP is 2.3.16. Other app
dependencies were refreshed to their latest published versions on 2026-12-26.
No Wear OS widget library or Wear widget classes are used.

## Compatibility isolation

| Check | Android 16 result | Failure handling |
| --- | --- | --- |
| Build.VERSION.SDK_INT >= 36 (BAKLAVA) | 36 | API 28-35 are isolated to the Glance fallback before any DrawInstructions class is touched. |
| RemoteViews.DrawInstructions.getSupportedVersion() | 6 (framework CoreDocument.DOCUMENT_API_LEVEL) | Requires >= 6 (the API-6 widget document profile). Any lower or throwing value is logged with "isolated to Glance fallback". |
| RcPlatformProfiles.WIDGETS_V6 / WIDGETS_V7 | Not used | alpha26's factory lambdas drop the RemoteWriterEvents callback, so rememberPendingIntentAction throws "Could not store the pendingIntent, a RemoteWriterEvents is required". The widget uses RemoteProfile(apiLevel = 6, profileFlags = PROFILE_WIDGETS) instead; Operations.getOperations(6, PROFILE_WIDGETS) supports 124 operations and the AndroidX writer preserves the callback while encoding launcher-widget id actions. |
| RemoteViews(DrawInstructions).getPackage() | Null at root | Samsung HoneySpace launcher throws NullPointerException on getPackage(); mApplication is not parceled with root DrawInstructions RemoteViews. The DrawInstructions child (with its FIRST_ACTION_ID pending intents) is nested in a package-backed FrameLayout RemoteViews container. Other host failures fall back to Glance. |
| Capture/build exceptions | Fallback | Empty documents, unsupported operations under the API-6 profile, and any exception during capture or build are caught and routed to GlanceEarbudsWidget. |

## Remote Compose authoring

- UI is authored only with @RemoteComposable, RemoteBox/RemoteRow/RemoteColumn,
  RemoteText (RemoteString), RemoteCanvas, and RemoteModifier.
- Noise mode uses one captured layout tree (no RemoteAllStatesLayout branches);
  tapping a tile fires rememberPendingIntentAction, and the receiver updates
  the cache and captures a fresh document seeded from the previously displayed
  mode so the selection animation plays on the new document.
- Battery horseshoe arcs, the glossy twin-buds artwork, and noise icons are
  drawn in RemoteCanvas using remote.component.width/height, with
  animateRemoteFloat for arc sweep and active-tile pulse animation.
- animateRemoteFloat values are created in the fresh document and seeded from
  the previous render snapshot; mode taps intentionally re-capture instead of
  switching local document branches because branch animation ops start at
  document creation and would snap completed by the time the user taps.
- Noise icon paths use remotePath in constant 24-unit coordinates under a
  scale(component.width / 24, component.height / 24) transform because
  remotePath arc conversion requires constant values. The Off icon draws the
  upper-right and lower-left Bluetooth rune halves with clean breaks around the
  diagonal slash (no background-colored cutout) so it stays crisp across both
  light/dark cards and animated pill transitions.
- Twin-buds rendering lifts the dark-theme graphite shell slightly above the
  card background with a thin, tight silhouette rim and internal studio sheen
  (no outer aura halo) in both the Remote Compose canvas and the Glance fallback
  bitmap so black buds stay crisp and separated from the dark widget card.
- The captured content is a single tree with the current mode baked in; there
  are no unreachable state branches. Previous percentages/connection/mode seed
  animateRemoteFloat so unchanged values do not replay animations on charging
  or mode updates.
- The authoritative NoiseControlUpdate listener and status-packet handlers
  persist ncMode/caseClosed to the widget cache and request a refresh. When the
  buds are in the closed case (caseClosed), noise controls are greyed out and
  non-clickable in both the Remote Compose and Glance paths.
- Resize bounds are constrained in `earbuds_widget_info.xml` to
  `184x84dp`–`540x360dp`. `pickSpec()` routes tall/near-square hosts (3x3, 4x3,
  4x4, and 6x3: `widthDp >= 270 && heightDp >= 225`, excluding wide 6x2 banners)
  to the stacked centered `SIX_BY_THREE` hero (`OgxSpec(380, 300, 28)`),
  standard 3x2/4x2 landscape cards to `HERO_4X2`, narrower tall cards
  (`widthDp < 270`) to `SQUARE_2X2`, and single-row strips across `245dp`/`340dp`
  breakpoints (`COMPACT_2X1`, `STRIP_3X1`, `BAR_4X1`).
- Wide 6x2 banners (`widthDp >= 440`, `heightDp in 220..289dp`) use `SIX_BY_TWO`
  with large buds/name/status on the left, a large three-arc row on the right,
  and compact centered mode buttons at the bottom in both renderers.
- Tall stacked cards (`SIX_BY_THREE`) render a large centered buds/name/status
  header, a generous three-arc battery row filling the middle, and clamped
  centered mode buttons at the bottom (`useShort` below `330dp` wide) in both
  Remote Compose and Glance fallback paths.
- `fitScale()` is clamped to `0.65..1.25`, `modeButtonHeightDp()` keeps mode
  buttons inside `44–58dp` (bounded by host height), `modeTrackWidthDp()` caps
  wide-card mode tracks at `380dp`, and single-row right-side controls use
  flex weight (`weight(1f)` / `defaultWeight()`) instead of rigid exact-sum
  widths so buttons never balloon or clip.
- EarbudsWidgetUpdater debounces noise-mode-only updates by 400ms so brief
  one-ear ANC/placement transitions while removing earbuds do not flicker the
  widget; direct widget taps and battery/connection updates remain immediate.
- Every completed widget render records its exact live snapshot into
  EarbudsWidgetUpdater. Manual taps render directly through the receiver and
  previously bypassed the updater's lastKey/lastSnapshot, so a later hardware
  mode change back to an earlier key was skipped and the widget stayed stuck on
  the manually selected mode without animating. Recording from the renderer
  keeps deduplication in sync and also suppresses duplicate renders after taps.
- Resize updates are debounced by 350ms in EarbudsControlWidgetReceiver: Samsung's
  OneUI launcher sends options changes while its resize animation is still moving
  the host view, and rendering immediately created the RemoteCompose player at an
  intermediate width that stayed slightly narrow until the first button update.
- Because the current mode is rendered directly and taps only broadcast, a
  fresh document never shows a one-frame Off highlight or an unreachable branch.
- Fixed battery-arc rows use RemoteCollapsibleRow (verified in the API-6 widget
  player) so transient width constraints hide trailing arcs instead of
  overflowing; the rest of the layout remains explicit OgxSpec breakpoints.
- Keep the default capture density from RemoteCreationDisplayInfo. Android 16's
  API-6 DrawInstructions player loads ID_DENSITY (27) into the old
  RemoteComposeState before swapping in the document state, so host-density
  expressions evaluate NaN and the canvas falls into drawDisable (black screen
  plus a red warning glyph). ID_WINDOW_WIDTH/ID_WINDOW_HEIGHT (5/6) are not loaded
  there either; avoid RemoteDensity.Host and RemoteConfiguration window values
  in this widget until the host framework is verified fixed. Component-local
  remote.component.width/height remains host-resolved.
- RemoteModifier.clickable in alpha26 (and combinedClickable) always paints its
  own hard-coded ~1s near-white ripple in ClickModifierOperation/2, with no
  color/shape/duration/indication parameter. On large open-app regions this
  produced a full-card white flash. Open-app click targets keep clickable for
  click semantics, but place a matching card-background modifier immediately
  after clickable in the chain so the background overpaints the ripple before
  children draw; the mode buttons keep their own ripple.
- Mode buttons use a recessed pill-shaped segmented track container with a
  concentric inner radius: the outer track holds one sliding ice-blue pill
  inset inside a 3–4dp border, with clipped rounded touch targets and
  optically centered icon/label canvases on top. Foreground colors interpolate
  continuously from the pill's distance to each slot (no binary color snap),
  tied to connectionLevel. The pill slides with a decelerating ease-out curve
  over 280ms from the actual pre-tap mode; widget renders are mutexed and
  disconnected/reconnecting renders freeze the last displayed mode (even if
  the live status cache resets) so the pill fades in place and reconnects
  without sliding, lagging, or overlaying foreground content. Press scale
  (~95%) and clipped ripple sit on the top click targets. RemoteText cannot evaluate animated
  color alpha reliably, so icons/labels/battery readouts are drawn in RemoteCanvas
  (labels use drawAnchoredText with fontFeatureSettings="tnum"). Canvas labels
  apply a clamped capture-time system fontScale (dense labels capped at
  1.08-1.15) and expand their label box height; RemoteText uses the clamped
  fontScale passed in RemoteCreationDisplayInfo. A short finite
  linear animation clock in the dot/charging canvases keeps the player ticking
  for the breathing dot pulse and travelling charge highlight while avoiding
  float precision loss and idle redraws.
- Connected/disconnected changes use one 300ms ease-out connection float
  driving every surface: battery arcs bind normalized animated levels times the
  connection float to their sweep angles (radial fill/drain), canvas battery
  labels crossfade numeric percentages toward hyphens with tabular figures,
  the status dot fades with a slow connected pulse, and the mode highlight dims
  with it. Charging arcs also carry a gentle travelling highlight. Debug builds
  support a simulation broadcast to test this without disconnecting:
  adb shell am broadcast -a com.galaxybuds.client.widget.ACTION_SIMULATE_CONNECTION
  --ez simulated_connected false -n com.galaxybuds.client/.widget.EarbudsControlWidgetReceiver
  (use true to restore the live connection). Debug builds also simulate a
  device-side noise-mode change (cache update + EarbudsWidgetUpdater refresh):
  adb shell am broadcast -a com.galaxybuds.client.widget.ACTION_SIMULATE_EXTERNAL_NOISE_MODE
  --ei noise_mode_ordinal 0 -n com.galaxybuds.client/.widget.EarbudsControlWidgetReceiver
  (ordinals: 0=Off, 1=NoiseReduction, 2=AmbientSound). Simulate the closed case
  to test control dimming:
  adb shell am broadcast -a com.galaxybuds.client.widget.ACTION_SIMULATE_IN_CASE
  --ez simulated_in_case true -n com.galaxybuds.client/.widget.EarbudsControlWidgetReceiver
  (use false to restore).

## A brief note on how much fun alpha26 has been

Remote Compose 1.0.0-alpha26 has been an absolute delight, assuming your
definition of delight includes:

- a root RemoteViews(DrawInstructions) whose getPackage() is null, so Samsung's
  launcher treats it like a fun little crash piñata;
- widget profile factories that quietly forget to deliver the writer callback
  your pending intents need;
- RemoteText refusing to animate color alpha, pushing every animated label into
  RemoteCanvas manual typography land;
- plain time expressions that politely stop advancing the player frame clock
  unless you tie them to a long-lived animation op;
- and a launcher resize that can leave the player measuring a document at a
  width that only existed for a few milliseconds, until a button tap forces a
  new document out of it.

So the widget is currently held together with a package-backed FrameLayout
wrapper, a custom profile, a 3.6-second linear animation clock, a 350ms resize
debounce, and a Mutex. On the bright side, all of those hacks now have comments
and tests, which is how you know a framework is stable.
