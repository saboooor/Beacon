# Google Play edition

The Play flavor is a separate install of Beacon. It has its own package (`ca.saboor.beacon.play`),
permissions, rules and signing history. Existing direct installations continue to use the GitHub
APK. A rules or preset export can move those items between editions. It does not transfer
preferences, app permissions or purchase state. Only enable one renderer at a time.

## What changes in Play

- Google Play handles flexible updates and optional support payments. All lighting features remain
  available for free. The direct GitHub updater and broad package visibility are excluded.
- The picker uses launcher activities and remembered packages Android can resolve. Both editions
  exclude settings and remembered conversations from system backup and device transfer.
- Play code, translations and tests live in `app/src/play` and `app/src/testPlay`. The direct
  updater lives in `app/src/github`. Keep lighting, account-free setup and rule behavior shared.

## Prepare an artifact

1. Follow [the shared release checks](RELEASING.md#before-signing). Configure the upload key
   for Beacon’s own Play listing. Use a separate `HILIGHT_SIGNING_CONFIG` when keys differ.
2. Run `./scripts/build-signed-play-release.sh`. It verifies the Play APK, the App Bundle signature,
   the expected certificate and the release permissions and entry points. It prints SHA-256 digests
   and writes to `app/release/play/v<version>-code<code>/` or `HILIGHT_PLAY_OUTPUT_DIR`.
3. Use the signed AAB for Play. Retain the APK for inspection. Play’s app signing certificate may
   differ from the local upload certificate.
4. Follow the [Console checklist](PLAY_CONSOLE_SUBMISSION.md) and verify the Play-delivered app on
   an internal track first. Confirm billing, update cancellation, restart, rule import, notification
   access and renderer recovery before expanding availability.

The optional [Fastlane commands](../fastlane/README.md) require explicit credentials and release
inputs. Building the app and opening a pull request never submit a release.
