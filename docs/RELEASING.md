# Releasing Beacon

Both editions come from the `beacon` branch. The GitHub APK uses `ca.saboor.beacon`.
The [Play edition](PLAY_STORE_RELEASES.md) uses `ca.saboor.beacon.play` and separate storage.

## Before signing

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`. Update `CHANGELOG.md`.
   For Play, add notes for that code in both Fastlane locales.
2. Use JDK 21, Android SDK platform 37.0 and the SDK command-line tools. In a clean checkout, run

   ```sh
   ./gradlew --no-daemon :app:testGithubDebugUnitTest :app:testPlayDebugUnitTest :app:build :app:lint :app:lintPlayDebug :app:bundlePlayRelease
   ./scripts/build-helper.sh
   ./scripts/check-distributions.sh
   ```

   Check the lint reports for each flavor and review both merged manifests. A successful unsigned
   build verifies packaging. It cannot establish whether a signed app will update an existing install.
3. Configure the intended signing identity. Copy `scripts/signing.local.env.example` to the
   ignored `scripts/signing.local.env` or point `HILIGHT_SIGNING_CONFIG` at a private file outside
   the repository. Set the keystore location, alias and expected certificate SHA-256. Provide
   `HILIGHT_STORE_PASSWORD` and `HILIGHT_KEY_PASSWORD` via the environment or the configured
   macOS Keychain accounts. Keep passwords, key files and artifacts out of Git and logs.
   Gradle also accepts the ignored `key.properties`, whose values take precedence over the environment.

## GitHub APK

Run `./scripts/build-signed-release.sh` from the checkout being released. It disables the Gradle
configuration cache for signing, verifies the package and certificate, and prints the artifact’s
SHA-256. The verified APK goes to `app/release/v<version>/` unless `HILIGHT_RELEASE_OUTPUT_DIR`
overrides the output root. A file ending in `-unsigned.apk` is never an update artifact.

Confirm an in-place upgrade from the previous direct build with its original signing identity on
authorized hardware. Check that rules, presets, brightness and access survive. Test each available
connection method, an alert handoff, a privacy rule and cleanup. Record the device, OS and results.
If installation reports a signing mismatch, stop and identify the original key. Uninstalling clears
app data.

When publishing a prerelease, tag the verified commit `v<version>-experimental`. Attach the direct
APK and its digest, disclose any untested paths and describe the experimental hardware requirements.
Keep the Play upload bundle out of the GitHub release.
