<p align="center">
  <img src="docs/media/beacon-logo.png" width="96" alt="Beacon logo">
</p>

# Beacon

Give messages, calls, music and charging their own light patterns on the eight HiLight LEDs
around the rear flash of a **Pixel 11 Pro, Pixel 11 Pro XL or Pixel 11 Pro Fold** on Android 17.

[![Android checks](https://github.com/saboooor/Beacon/actions/workflows/android.yml/badge.svg)](https://github.com/saboooor/Beacon/actions/workflows/android.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-2f81f7.svg)](LICENSE)

Beacon is experimental. The on-screen preview works without special access. To light the hardware,
choose Shizuku, an ADB helper or an existing root manager. The standard Pixel 11 lacks this array.
Beacon is an independent fork of [HiLight Studio](https://github.com/DhananjayBhosale/hilight-studio).
See [what the projects share and where they differ](docs/UPSTREAM.md).

## What you can do

- **Apps** gives an app, a chat, a sender or a keyword a distinct look. Set a rule for the
  foreground app or for microphone and camera activity. The notification inspector explains why
  an alert lit or stayed dark and lets you start a rule for an unmatched app.
- **Style** previews solid colours, gradients and animated patterns. Set each LED, fade between
  positions, save a preset or [animate the album colours to music](#music-visualizer).
- **Device signals** in Style can show charge level, animate charging and calls, flash three
  times at 15% battery or signal Do Not Disturb. Use an automatic battery colour or a custom
  eight-colour gauge. The continuous gauge can pulse its leading LED.
- **Settings** controls access, quiet hours, Battery Saver, screen and face-down conditions,
  diagnostics and updates. Add the Quick Settings tile for quick access to the main switch.

<p align="center">
  <img src="docs/media/screen-style1.JPEG" width="23%" alt="Style controls and presets">
  <img src="docs/media/screen-style2.JPEG" width="23%" alt="Album artwork and charging colours">
  <img src="docs/media/screen-apps.JPEG" width="23%" alt="Application rules">
  <img src="docs/media/screen-settings.JPEG" width="23%" alt="Access and timing settings">
</p>

## Install or update

| Edition | Application ID | Updates and permissions |
| --- | --- | --- |
| GitHub | `ca.saboor.beacon` | Signed APKs, manual GitHub update check, broad app visibility, no billing |
| Play | `ca.saboor.beacon.play` | Play updates, narrower app visibility, optional supporter purchases |

Check [Beacon releases](https://github.com/saboooor/Beacon/releases) for a signed APK or
[build from source](#build-from-source). A Play build in the repository does not imply a published
store listing. All lighting features are free in both editions.

To keep settings, install an update of the **same package signed by the same key** with a compatible
version code. A local debug build normally has a different key. If Android reports a certificate
mismatch, keep the installed copy and find the matching build. Uninstalling or clearing storage
deletes local data.

The editions have separate storage and permissions. Use **Apps → Export rules** for app rules and the
preset export in **Style** for looks. These files can contain private names and matching text.
Imports keep saved rules and report conflicts. They do not transfer general preferences or grants.
Only run one renderer at a time.

## Connect the LEDs

Open Beacon once. Select one connection method in Settings.

### Shizuku

Start [Shizuku](https://shizuku.rikka.app/guide/setup/) using wireless debugging or a computer.
Choose Shizuku in Beacon, grant the request and wait for the connection indicator. Restart Shizuku
after a reboot. If the connection is stale after an update, reopen Beacon and follow the recovery
action shown in Settings.

### ADB

Enable USB debugging and authorize your computer. Choose ADB in Beacon and copy the command
for your shell. Run the complete command from **that installation**. It uses the correct package,
bridge directory and renderer identity. Repeat after restarting the phone or updating the app.

For the GitHub package, `./scripts/start-helper.sh` is also available on a computer with Bash and
Android platform tools. The helper is already in the APK. You do not need to push a DEX file.

### Root

On an already rooted phone, turn on the main switch and approve the request in your root manager.
If the request fails, retry in Settings or choose another connection. Beacon does not root the phone.

## Try a light

1. In Style, test a short effect. Leave **Off** as the main style for alerts alone.
2. Enable the main switch. In Apps, add a notification rule, grant notification access when
   prompted, choose a colour and pattern, and save.
3. Test the rule. To check the notification path, add a rule for Beacon and send the test
   notification from Settings. Use the inspector if it stays dark.

### Music visualizer

Open **Style → Now playing media**. Choose a visualizer and tap **Preview sample** to try it
with simulated levels. The sample is silent and needs no audio access.

- **Meter** fills the ring clockwise as the music gets louder.
- **Bands** lets you tap each light and choose a range from Deep bass to Treble. LED 1 is at
  the top and the rest follow clockwise. Multiple LEDs can follow the same band.
- **Bass** pulses all eight LEDs together with the low end.
- **BPM** flashes the ring on each beat once the rhythm settles. The silent sample runs at 120 BPM.
- **Off** restores the usual album colours and your saved track progress setting.

In **Bands**, tap a light on the ring to change its colour. In the other active styles,
open **LED colours** first. Tap one of the eight swatches to follow that album-art position
as tracks change. Tap the rainbow to choose a fixed colour or enter a hex value. Colours
carry across visualizer styles. You can reset colours and bands separately.

All active styles fade faster on fast tracks and more slowly on slow tracks. Beacon shows the
estimated tempo when it detects a steady beat. Otherwise it keeps the usual fade.

For live music, enable **Show while playing** and allow notification access so Beacon can
detect playback. Android calls its audio permission **Microphone**. Beacon reads the device
output through [Android Visualizer](https://developer.android.com/reference/android/media/audiofx/Visualizer).
If that fails or starts silent, Beacon can try media playback through Shizuku with your approval.
You can turn that fallback off separately. Neither path opens the microphone or records the screen.
Some players or output devices may provide no signal. The card shows the active source or a retry.

While the visualizer drives the rear LEDs, Beacon uses a foreground service to keep the lights
in sync with the screen off. Android may show a quiet **Music visualizer** notification. Pausing
playback or choosing **Off** ends this work. Your existing safety limits still apply.

### Persistent notifications

Enable **Stay on until dismissed** to let pending notifications take turns. The rotation hands
one pattern directly to the next. A blink can still go dark as part of its own pattern. Select
the unlock option to clear a rule’s pending alerts when the phone unlocks.

**Notification brightness boost** in Apps defaults to 0%. At 100%, the brightest LED of each
lit frame reaches the rule’s selected brightness before dimming and safety controls. Dark LEDs
stay dark. A lower boost preserves more of the original fades.

## Timing and cleanup

With the default limits, the main style stops after 30 seconds and can be extended up to five
minutes. **Light again** starts another window. A single timed notification lasts up to one minute.
After ten seconds of continuous light the renderer gradually reduces brightness. The lights rest
after five minutes of use in a ten-minute window. **Disable safety limits** removes those general
caps, taper and rest periods. Camera and microphone rules still end after one minute of continuous
use. Keep the defaults while testing. Continuous operation can increase heat and battery use.

The continuous charging gauge and media lighting can run with the main switch off. Stop them
separately to turn off all Beacon output. If a light stays on, allow cleanup to finish and try
**Retry LED cleanup** in Settings. A successful Android response cannot confirm the physical LEDs
are dark. Include **Copy LED diagnostics** and what you observed in a
[bug report](https://github.com/saboooor/Beacon/issues). Remove any personal information first.

## Privacy

Rules are evaluated locally. Beacon uses notification access for matching alerts, calls and active
media. Usage access supports foreground rules. Camera and microphone rules observe Android activity
signals without recording content. Review the [privacy policy](PRIVACY.md) before granting access
or sharing exports. The direct edition contacts GitHub when you check for updates. Google Play
handles updates and optional support payments in the Play edition.

## Build from source

Use JDK 21, Android SDK platform 37.0, SDK build tools and the SDK command-line tools. Set
`ANDROID_HOME` to the SDK directory. From the repository root run

```sh
./gradlew :app:assembleGithubDebug
./gradlew :app:assemblePlayDebug
```

Debug APKs appear under `app/build/outputs/apk/github/debug/` and
`app/build/outputs/apk/play/debug/`. For both test suites, optimized builds, lint and package checks run

```sh
./gradlew --no-daemon :app:testGithubDebugUnitTest :app:testPlayDebugUnitTest :app:build :app:lint :app:lintPlayDebug :app:bundlePlayRelease
./scripts/build-helper.sh
./scripts/check-distributions.sh
```

See [contributing](CONTRIBUTING.md), [release instructions](docs/RELEASING.md),
[Play packaging](docs/PLAY_STORE_RELEASES.md), [renderer details](docs/TECHNICAL.md) and
[the changelog](CHANGELOG.md). Report security issues [privately](SECURITY.md).

## Website

Run the [website and interactive LED preview](site/README.md) locally with Node 26 and pnpm 11.
The preview runs in the browser without a connected phone.

## License

[MIT](LICENSE). Beacon builds on HiLight Studio by Dhananjay Bhosale and its contributors.
Beacon is independent of Google.
