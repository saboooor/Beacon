# Beacon Android design system

The GitHub and Google Play editions share their app name, rule editors and lighting controls.
Put distribution-specific controls in the matching source set.

## Theme and controls

- Use Material 3 dynamic colour when available. `Theme.kt` defines the fallback palettes.
  The light scheme pairs `#FEF7FF` with `#5B3FBF` and the dark scheme pairs `#121116` with `#B69DFF`.
- Use the existing 10, 16, 22, 28 and 36 dp shape scale. Reuse `PixelCard`, `SectionTitle`,
  `Caption`, `PixelSlider`, `ButtonLabel` and existing dialogs.
- Keep the main switch, phone illustration and connection status in the top bar. Use the
  existing Style, Apps and Settings tabs. A timeout and a disconnected renderer need different
  actions. Name the reason a light is off and provide the relevant action.
- Explain sensitive access before sending someone to Android settings. Give a clear way to
  continue without the permission.

## Motion, language and accessibility

Preview the selected pattern with the shared renderer. Pause off-screen previews, respect the
system motion preference and show an informative still frame when animation is disabled.
Keep a text label next to colour and status indicators. Preserve Material touch targets and
test the longest labels with large fonts. Update English and Japanese resources together and
check [the glossary](../docs/i18n/ja-glossary.md).
