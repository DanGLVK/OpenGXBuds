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
- Noise mode is a MutableRemoteInt branched with RemoteAllStatesLayout; tapping
  a tile combines valueChangeAction (local mode + animation pulse state) with
  rememberPendingIntentAction (broadcast to the provider for the real SPP
  command and cache update).
- Battery horseshoe arcs, the glossy twin-buds artwork, and noise icons are
  drawn in RemoteCanvas using remote.component.width/height, with
  animateRemoteFloat for arc sweep and active-tile pulse animation.
- All animateRemoteFloat nodes are created once at the root of
  RemoteComposeEarbudsContent and evaluated by a transparent root-level
  RemoteCanvas before RemoteAllStatesLayout. Without that materialization the
  lazy animation definitions land inside the first captured state branch, so
  switching to Ambient/ANC shows arcs frozen at their initial value.
- Noise icon paths use remotePath in constant 24-unit coordinates under a
  scale(component.width / 24, component.height / 24) transform because
  remotePath arc conversion requires constant values. The Off icon draws a
  background-colored wider slash underneath the glyph to cut a clean gap
  through the Bluetooth rune.
- Twin-buds rendering uses a brighter metallic rim/outline plus a subtle
  dark-theme aura in both the Remote Compose canvas and the Glance fallback
  bitmap so near-black buds stay visible on the dark widget card.
- RemoteAllStatesLayout must remain the single root of the captured content;
  wrapping it in an outer RemoteBox makes fresh documents start on branch 0
  instead of the captured initial mode. Arc animation cache keys are varied by
  a tiny per-branch duration so each branch owns a live animation op, and
  previous percentages seed animateRemoteFloat so unchanged values do not
  replay animations on charging or mode updates.
- The authoritative NoiseControlUpdate listener and status-packet handlers
  persist ncMode/caseClosed to the widget cache and request a refresh. When the
  buds are in the closed case (caseClosed), noise controls are greyed out and
  non-clickable in both the Remote Compose and Glance paths.
- Large 6x3 hosts (>=460x340dp) use a dedicated SIX_BY_THREE spec/layout
  with a large centered buds/name/status header, a large three-arc battery row,
  and compact centered mode buttons in both Remote Compose and Glance fallback
  paths so the artwork/readouts take visual priority.
- Wide 6x2 hosts (>=460x240dp) use a dedicated SIX_BY_TWO spec/layout with
  large buds/name/status on the left, a large three-arc row on the right, and
  compact centered mode buttons at the bottom in both renderers.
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
- Captured state branches are ordered with the current mode as branch 0 and
  tile click actions are remapped to those branch indices, so a fresh document
  never shows a one-frame Off highlight before its initial state is applied.
- Fixed battery-arc rows use RemoteCollapsibleRow (verified in the API-6 widget
  player) so transient width constraints hide trailing arcs instead of
  overflowing; the rest of the layout remains explicit OgxSpec breakpoints.
- Capture keeps the default display density from RemoteCreationDisplayInfo.
  Pulling this phone's framework.jar and decompiling its bundled player showed
  the root cause of the blank RemoteDensity.Host render: the framework's
  CoreDocument.paint() calls loadFloat(27, getDensity()) before assigning
  remoteContext.mRemoteComposeState = this.mRemoteComposeState, so the density
  value is written into the old state and discarded. The alpha26 library source
  fixes that ordering ("Load density after context.mRemoteComposeState is
  replaced..."). With density missing, layout expressions evaluate NaN and
  RemoteComposeCanvas catches the exception silently and draws drawDisable()
  (black screen plus a red warning glyph). The player also does not load
  ID_WINDOW_WIDTH/ID_WINDOW_HEIGHT (5/6) in the inspected canvas/player paths,
  so treat RemoteConfiguration window values as unavailable there too.
  services.jar contains no RemoteCompose classes. Component-local canvas sizing
  via remote.component.width/height remains host-resolved.
- RemoteModifier.clickable in alpha26 (and combinedClickable) always paints its
  own hard-coded ~1s near-white ripple in ClickModifierOperation/2, with no
  color/shape/duration/indication parameter. On large open-app regions this
  produced a full-card white flash. Open-app click targets keep clickable for
  click semantics, but place a matching card-background modifier immediately
  after clickable in the chain so the background overpaints the ripple before
  children draw; the mode buttons keep their own ripple.
- Mode buttons use a strict three-layer RemoteBox stack: dark static slot
  backgrounds on the bottom, one sliding ice-blue pill in the middle, and a
  transparent RemoteRow with foreground icon/label canvases and click targets on
  top. Foreground colors interpolate continuously from the pill's distance to
  each slot (white to charcoal), tied to connectionLevel. The pill slides
  linearly over 260ms from the actual pre-tap mode; widget renders are mutexed
  and disconnected/reconnecting renders freeze the last displayed mode (even if
  the live status cache resets) so the pill fades in place and reconnects
  without sliding, lagging, or overlaying foreground content. Press scale (~96%)
  and ripple sit on the top click targets. RemoteText cannot evaluate animated
  color alpha reliably, so icons/labels/battery readouts are drawn in RemoteCanvas
  (labels use drawAnchoredText with fontFeatureSettings="tnum"). A long-lived
  linear animation clock in the dot/charging canvases keeps the player ticking
  for the breathing dot pulse and travelling charge highlight.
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
  (ordinals: 0=Off, 1=NoiseReduction, 2=AmbientSound).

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
