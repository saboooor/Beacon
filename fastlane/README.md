# Beacon Play release commands

These commands act on `ca.saboor.beacon.play` only. Start with the
[release checklist](../docs/PLAY_STORE_RELEASES.md). Fastlane is optional for local builds.

Set `BEACON_PLAY_JSON_KEY` to a private Play credentials file outside the repository, or use
`GOOGLE_APPLICATION_CREDENTIALS` with application default credentials. Do not commit either file.
Run Fastlane from the repository root with the appropriate account.

To read version codes for a track, run `fastlane android status track:internal`.

## Open testing

The following command sends the signed bundle and localized release notes to the beta track
for review. Use it only when intentionally submitting a reviewed release. Supply the SHA-256 printed
by the Play build script, the exact version code and the release name.

```sh
fastlane android open_testing aab:"$BUNDLE" sha256:"$SHA256" version_code:"$CODE" version_name:"$VERSION"
```

The lane requires nonempty `changelogs/<code>.txt` files in both locales and checks the bundle digest
before submitting. It leaves the store title, descriptions, images and screenshots alone.
Review those separately in the Console. There is no production submission lane.
