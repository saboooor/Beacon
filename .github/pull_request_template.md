## Summary

<!-- Describe the user-visible change and why it belongs here. -->

## Verification

- [ ] `./gradlew --no-daemon :app:testGithubDebugUnitTest :app:testPlayDebugUnitTest :app:build :app:lint :app:lintPlayDebug :app:bundlePlayRelease`
- [ ] `./scripts/build-helper.sh` and `./scripts/check-distributions.sh`
- [ ] Tested on a supported Pixel device, if renderer, transport, or timing changed
- [ ] No notification contents or other personal data are included
