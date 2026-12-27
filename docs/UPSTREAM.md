# What Beacon takes from HiLight Studio

This integration compares Beacon [`17fc4bb`](https://github.com/saboooor/Beacon/commit/17fc4bb)
with HiLight Studio [`d68bdb8`](https://github.com/DhananjayBhosale/hilight-studio/commit/d68bdb847a7a86e6076b306cad66b7bc7dbaa30f)
from the shared revision `4610ce9`. The upstream range has 44 commits through the 1.0.20 release notes.

## Where the projects overlap

| Area | What each project did | What Beacon keeps |
| --- | --- | --- |
| Notification lifetime | Upstream prevents duplicate replays and stops an active flash when a guard changes. Beacon rotates several pending alerts and remembers unlock dismissals. | Recheck the winning rule and current guards on delivery and reconnect. Skip blocked entries and hand eligible patterns directly to each other. |
| Brightness | Upstream limits sustained output. Beacon can raise dim animation frames and offers an explicit switch for general limits. | Apply boost before quiet dimming and safety controls. Preserve dark frames inside a pattern and the separate one-minute camera and microphone limit. |
| Charging and calls | Both have a charging gauge. Upstream adds 13 selectable styles for charging and calls, automatic charge colours and an optional warning at 15%. Beacon adds a continuous gauge, per-LED palettes and a breathing edge. | Offer both sets of controls. A custom palette takes precedence over the automatic colour. Keep the stored style when switching modes. |
| Rule backups | Both read version 1 of `hilight-rules`. Beacon used to reject a whole merge when one saved rule disagreed. Upstream keeps that rule and reports the conflict. | Import unrelated additions, preserve local choices and check the merged file can be exported again. Retain validation for Beacon flags, timings and preset colours. |
| Renderer recovery | Upstream tracks renderer identity and the original end time through restarts and retries. Beacon adds media and continuous charging that can operate with the main switch off. | Recompute eligible output at delivery. A stale helper cannot extend an expired preview or start a new main-style window. Independent lights do not enable app or privacy rules. |
| Updates | Both compare GitHub prereleases. Beacon handles experimental tag suffixes, malformed versions and long numeric identifiers. Upstream adds a separate Play update and support flow. | Keep Beacon’s direct updater and package. Put Play SDKs and purchases in their own application ID and source set. |

## Shared effects

Upstream credits [@saboooor’s PR #39](https://github.com/DhananjayBhosale/hilight-studio/pull/39)
for Meter, Strobe, Heartbeat, Bounce, Radar, Converge and Glitch in HiLight Studio 1.0.13.
These seven patterns already appear in the
[shared renderer](https://github.com/DhananjayBhosale/hilight-studio/blob/4610ce9/core/src/com/hilight/core/Renderer.java).
Upstream’s renderer file is unchanged across this range. The new charging and call menus reuse
existing effects. Beacon also keeps its smooth gradient and per-LED rotation, album-art palettes,
notification boost and gapless rotation.

## Deliberate integration choices

- Keep Style, Apps and Settings. The main switch, status and **Light again** control cover the
  upstream Live screen’s duties without adding a fourth tab.
- Keep Beacon’s name, app IDs and release history. The upstream project’s signing records,
  [Play submissions](https://github.com/DhananjayBhosale/hilight-studio/tree/d68bdb8/docs/releases)
  and published listings describe another application. Only Beacon’s own release notes go in its
  active Fastlane metadata.
- Use Beacon’s own site, setup guide and privacy page. Upstream ownership files,
  domain settings, press mentions and store URLs would refer visitors to HiLight Studio.
- Retain the original upstream commits in the integration history for attribution and future merges.

For another sync, check `git merge-base HEAD upstream/main` and review the changes since that
commit. In particular, recheck timing, old rule files, package-specific helper paths and the
two optimized APKs using the [release checks](RELEASING.md#before-signing).
