# Beacon web design

The [website](site/README.md) uses Qwik, Tailwind and Luminescent UI. See
[the Android design guide](design-system/MASTER.md) for the app.

## Layout and type

- Pair the headline with the rear camera bar on wide screens. Stack them on phones and keep the
  controls next to the ring. Mobile navigation stays within thumb reach.
- Use the existing app screenshots and the eight visible emitters. Keep patterns, durations,
  support instructions and model names available as text.
- Use local Figtree, short sentence-case headings and comfortable line lengths. The neutral
  background and cyan accent come from the theme in [global.css](site/src/global.css).

## Components and motion

Use Luminescent navigation, grouped buttons, range controls and surface utilities.
Keep page-specific layout in Tailwind utilities. Reuse existing components before adding CSS.
Pair icons with labels, keep keyboard focus visible, and expose selection with
`aria-pressed`. Start with a static preview when reduced motion is requested. Pause outside
the viewport and provide an explicit Play or Pause control.
