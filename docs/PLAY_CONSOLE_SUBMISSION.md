# Beacon Play Console checklist

This is a preparation guide for `ca.saboor.beacon.play`. Beacon has its own listing and products.
The upstream project’s release record and approvals belong to HiLight Studio.

## Listing and access

- Review the [English](../fastlane/metadata/android/en-US/full_description.txt) and
  [Japanese](../fastlane/metadata/android/ja-JP/full_description.txt) drafts. Use current Beacon
  branding and Play screenshots with synthetic examples. Keep real notification content, account
  names and personal records out of screenshots and review videos.
- Confirm compatibility with Pixel 11 Pro, Pro XL and Pro Fold running Android 17. The API 37
  requirement alone cannot establish whether a device has the eight rear LEDs.
- Provide a public HTTPS privacy policy based on the [current app behavior](../PRIVACY.md) and
  a monitored support address. Review SDK behavior, network traffic and permissions before
  completing the app content and data safety forms.
- Configure the one-time product `supporter_badge_lifetime` and subscription `supporter_monthly`
  with base plan `monthly`. Exercise pending, canceled, restored and confirmed purchases using
  test accounts. Confirm that declining leaves every light available.

## Suggested reviewer walkthrough

1. Open Style to see the preview and presets. No Beacon account is required.
2. On supported hardware, connect through Shizuku, the ADB helper or an existing root manager.
   The user grants this access. Beacon cannot drive the physical LEDs without it.
3. Open Apps, add a notification rule and demonstrate both choices on the notification access
   disclosure. After consent, send a synthetic test alert from Settings. Explain that access
   also enables local media-session and call signals.
4. Show a foreground-app rule with Usage access or enable the face-down condition. Demonstrate the
   visible `specialUse` foreground service notification, the rule reacting and the service stopping
   after the conditions that need it are disabled. A delayed background job would miss changes of
   app or orientation. Record this flow on an authorized device for the service declaration.
5. In Style, try the silent visualizer sample with audio access denied. Show the playback
   disclosure and grant Android’s Microphone permission for live levels. With a renderer connected,
   show the shared service notification, the lights following playback with the screen off and the
   service stopping on pause. Verify that turning the visualizer off stops analysis.
   Review the optional Shizuku fallback and both audio permissions
   alongside the privacy and data safety disclosures.
6. Confirm local deletion of remembered chats, rule export and import, and stop the lights.
   Check continuous charging and media separately because they can remain active with the main switch off.

Verify a signed internal release before any wider rollout. Review every Console warning and keep
the resulting version code, digest, track and approval state in the release record.
