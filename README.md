# OpenGXBuds

**A free and open-source (FOSS) Galaxy Buds manager for Android.**

OpenGXBuds lets you use your Galaxy Buds without the Galaxy Wearable app. It
connects to the earbuds directly over Bluetooth, so there is no Samsung account
to sign into and no internet connection involved — everything stays on your
phone.

> This is a hobby project, not a product, and it was developed primarily using
> AI. Updates are not guaranteed, and it has only been tested on **Galaxy Buds
> FE (SM-R400)**. The other models listed below should work, but nobody has
> confirmed that.
>
> Not affiliated with, endorsed by, or supported by Samsung Electronics.

## What you can do

- **Control noise** — switch between noise cancelling, ambient sound and off,
  including using a single earbud and adjusting how much outside sound gets in.
- **Adjust the sound** — pick an equalizer preset, and turn on 360 audio on
  models that support it.
- **Change the touch controls** — decide what a tap, double tap or touch and
  hold does on each earbud, and set your own custom actions.
- **Hear your notifications** — have incoming notifications read out through the
  earbuds.
- **Find your earbuds** — make either one beep when it has slipped under the
  sofa.
- **Run a fit test** — check that each earbud is sealed properly.
- **Accessibility options** — adjust the left/right balance and hearing
  assistance.
- **See the details** — model, serial numbers, firmware, hardware revision,
  battery level and temperature for each earbud.
- **Read the manual** — Samsung's own tips and the full user guide for your
  model, right inside the app.
- **Search** any setting instead of hunting through menus.
- **English and Brazilian Portuguese**, following your phone's language.

## Supported earbuds

| Model | Model number |
| --- | --- |
| Galaxy Buds | SM-R170 |
| Galaxy Buds+ | SM-R175 |
| Galaxy Buds Live | SM-R180 |
| Galaxy Buds Pro | SM-R190 |
| Galaxy Buds2 | SM-R177 |
| Galaxy Buds Core | SM-R410 |
| Galaxy Buds2 Pro | SM-R510 |
| Galaxy Buds FE | SM-R400 |
| Galaxy Buds3 | SM-R530 |
| Galaxy Buds3 Pro | SM-R630 |
| Galaxy Buds3 FE | SM-R420 |
| Galaxy Buds4 | SM-R540 |
| Galaxy Buds4 Pro | SM-R640 |

Older models simply have fewer features. The app only shows what your earbuds
can actually do, so you will not find noise cancelling on a pair that does not
have it.

## Installing

There are no ready-made downloads yet, so you need to build the app yourself.
It takes one command once the tools below are installed.

You will need:

- **JDK 21** — the build fails on older versions.
- **Android SDK 37** — install it through Android Studio or the command line
  tools.

```bash
JAVA_HOME=/usr/lib/jvm/java-21-temurin-jdk ./gradlew assembleStandaloneRelease
```

The finished APK is at `app/build/outputs/apk/standalone/release/`. Copy it to
your phone and open it, or install it over USB with
`adb install -r <path-to-apk>`.

The tips and user manual are optional and need a little extra setup; see
[Tips and user manual](#tips-and-user-manual-optional) at the end.

## Privacy

The app has no internet permission at all. Pairing, controls, battery readings
and reading notifications aloud all happen on your phone over Bluetooth. Nothing
is uploaded, and there are no ads, trackers, analytics or accounts.

## For developers

The app is written in Kotlin with Jetpack Compose.

The Bluetooth protocol is not original to this project. It was reverse-engineered
by [Tim Schneeberger](https://github.com/timschneeb/GalaxyBudsClient) and the
GalaxyBudsClient contributors, and OpenGXBuds talks to the earbuds with that
protocol — the same messages, frame layout and commands, quirks included.

The interface was written from scratch, using Samsung's own apps only as a
visual reference.

The code is organised by job: `protocol/` builds and parses the messages the
earbuds understand, `service/` keeps the Bluetooth connection alive, `state/`
holds the app's data, `ui/` is the Compose interface, and `tools/` generates the
help content.

### Keeping Compose aligned when updating

The project uses `compose-bom-alpha`, not the stable BOM. The stable one stops at
Compose 1.13.0 while `activity-compose` 1.14 pulls UI 1.14.0-alpha01, and a
mixed stack crashes on the first touch with `NoSuchFieldError` or
`NoClassDefFoundError` on `ComposeUiFlags` — in the minified build only, so a
debug build proves nothing.

The alpha BOM pins the whole stack together (ui, foundation, animation, runtime,
material3). After a dependency bump, confirm they still agree:

```bash
./gradlew :app:dependencyInsight --configuration standaloneReleaseRuntimeClasspath \
    --dependency androidx.compose.foundation:foundation
./gradlew :app:dependencyInsight --configuration standaloneReleaseRuntimeClasspath \
    --dependency androidx.compose.ui:ui
```

### Tips and user manual (optional)

The tips and the user guides are Samsung's own text, so they are not included in
this repository — whoever builds the app downloads them from Samsung instead.
That is why a plain build has no manual: the app hides the entry rather than
showing an empty page.

This step needs **Python 3** and **poppler** (`pdftohtml`, `pdftotext`) in
addition to the tools above. To include the guides:

```bash
./tools/make_assets.sh                       # user guides
./tools/make_assets.sh --apk ~/Buds.apk      # guides + tips
```

Or let the build do it:

```bash
./gradlew assembleStandaloneRelease -PfetchManuals=true
```

The tips are copied from the Galaxy Wearable app, so that step needs a copy of
its APK. More about how this works is in
[`tools/manual/README.md`](tools/manual/README.md).

## Credits

Thanks to Tim Schneeberger and everyone who worked on GalaxyBudsClient — none of
this would exist without their protocol documentation.

The tips and user guides are reproduced from the material Samsung publishes for
each model. They remain Samsung's copyright and are generated locally rather
than distributed with the source.

## License

OpenGXBuds is released under the [GNU General Public License v3.0](LICENSE),
the same licence as the GalaxyBudsClient project it builds on.
