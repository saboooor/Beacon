# Beacon privacy policy

This document covers Beacon for GitHub (`ca.saboor.beacon`) and Google Play
(`ca.saboor.beacon.play`). Beacon evaluates lighting rules on your device. It has no
developer-operated account, advertising, analytics or remote crash-reporting service.

## What Beacon uses

- **Notification access** lets Android deliver notifications across apps. Beacon checks the posting
  app, notification type, title, sender, conversation name or ID and message text to match rules.
  It uses message content locally for keyword checks and to distinguish updates. It can recognise
  call notifications and changes to Do Not Disturb. The notification inspector shows recent
  metadata and decisions in memory. Message bodies stay out of that list and saved history.
- **Media lighting** uses notification access to read active media sessions and media notifications.
  Album colours, track progress and the simulated sample need no audio access.
- **Music visualizer** is off by default. For live levels, Android requires the permission labelled
  Microphone (`RECORD_AUDIO`) and audio settings access (`MODIFY_AUDIO_SETTINGS`). Android
  Visualizer supplies frequency data from the output mix, which may include other sounds during
  playback. If this fails, an optional Shizuku process can analyse short blocks of media playback
  in memory and return eight band levels. This requires both the audio grant and Shizuku approval.
  Neither path opens the microphone, records the screen, saves audio or sends it off the device.
  While driving the LEDs, the visualizer shares Beacon’s foreground service. Its status
  notification contains no track information.
  Select **Off** in the visualizer or revoke the audio permission to stop live analysis.
- **Usage access** tells a foreground rule which app is open. Face-down conditions use the phone’s
  position sensors. Android can display an ongoing foreground service notification while those
  features need to monitor changes.
- **Camera and microphone rules** use activity information from Android’s AppOps through the
  privileged renderer. Beacon receives no recordings and does not open either sensor.
- **App and contact selection** uses Android’s package manager and optional contact picker. The
  GitHub build requests broad package visibility. The Play build queries launcher activities and
  packages Android can resolve from local notifications. Picking a contact gives Beacon the selected
  display name without requesting access to the entire address book.
- **Posting notifications** is a separate permission for items such as a test alert and optional
  Shizuku recovery notices. Charging and low-battery signals use Android’s battery status.

## Settings and local storage

Beacon keeps preferences, presets, rules, app package names, keyword filters, remembered chat
names and identifiers, and recent match times on the phone. A notification or app may contain
private names in titles or conversation metadata. You can clear remembered conversations in
Settings. Remove named rules separately if you also want to erase their match criteria.

The two editions have separate data. Cloud backup and device-to-device transfer are disabled.
Clearing an edition’s storage or uninstalling it removes its local settings. Files you exported
elsewhere remain at the destination you chose.

## Privileged connections

You choose Shizuku, an ADB helper or an existing root manager to control the LEDs. Shizuku
uses a local Binder connection. ADB and root exchange renderer state and status in the app’s
external files directory. State can include lighting settings and the package names of enabled
camera and microphone rules. During visualization the file connection overwrites one small packet
of LED brightness values, a session ID and timestamps. Beacon removes it on normal stop. An
interruption can leave the last packet behind. Only grant privileged access to software and
computers you trust.

## Network and sharing

- The GitHub edition requests the public Beacon release list when you check for an update.
  This request does not include your rules, media or notification contents.
- The Play edition uses Google Play for app updates, purchase availability and optional supporter
  payments. Google Play processes the transaction. Beacon keeps local supporter flags and prompt
  history so it can show the right badge and avoid repeated requests. All lighting features are free.
- Exporting rules or presets writes a file where you choose. It can contain package names,
  conversation identifiers, contacts and keywords. Review it before sharing. You control the
  destination of any diagnostics, inspector summary or setup instructions you copy or send.
- Opening a link takes you to the selected site or application, which has its own privacy practices.

## Your choices

Revoke notification or usage access in Android settings, stop a connection using the selected
access method, or disable individual rules in Beacon. Switch off continuous charging and media
lighting separately if you want all output to stop.

For general questions, use the [Beacon issue tracker](https://github.com/saboooor/Beacon/issues).
Keep private information out of public reports. See [security reporting](SECURITY.md) for sensitive
issues. This policy is versioned with the source so changes can be reviewed alongside the app.
