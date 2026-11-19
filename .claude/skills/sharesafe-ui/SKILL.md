---
name: sharesafe-ui
description: >
  ShareSafe's design brief: the visual direction, tokens, the scan-and-stamp signature moment and
  per-screen plan. Load together with android-ui-craft before changing any ShareSafe screen, theme,
  component or animation.
---

# ShareSafe design brief

Applies **android-ui-craft** (its rules, settled rulings, motion budget and review) to ShareSafe.
This file only makes ShareSafe's choices; it never overrides android-ui-craft or CLAUDE.md.

Status: **approved and implemented** (2026-11-19). Exact values live in `ui/theme/Theme.kt`
(palette, `ExtendedColors`, type roles, `AppShape`, `Spacing`) and `ui/theme/Motion.kt`. Brand font:
Schibsted Grotesk variable font, `res/font/schibsted_grotesk.ttf` (176 KB, OFL; licence in
`assets/licenses/`). Shared motion pieces: `ui/components/MotionKit.kt`; illustrations:
`ui/components/Illustrations.kt` (`DocIllustration`: share / scan / stamped).

## Direction

1. **Who and when**: people about to share a screenshot (fee receipt, payment, chat, ID) who want
   private details gone in seconds, often one-handed.
2. **Tone**: *the redaction desk*. A precise, calm instrument with a little newsroom character:
   paper-like surfaces, ink-black masks, one deep "safe" green. Trustworthy, never playful-silly.
3. **The one memorable thing**: you *watch* your private details get found and stamped out.

## Tokens

- **Colour**: fixed scheme; dynamic (wallpaper) colour turned **off**. A privacy tool must look the
  same every time, and category colours must keep their meaning. Brand primary stays in the deep
  green family the app already uses (safe, calm). Light surfaces read as paper (neutral, a touch
  warm), dark surfaces as ink, each with real tonal steps. Masks stay pure black in the Solid black
  style (CLAUDE.md: masks are solid fills). Category colours are re-tuned to one shared tone and
  chroma so none shouts; each always appears with its label.
- **Type**: brand role = a news-press grotesk (candidate: **Schibsted Grotesk**, OFL, made for a
  news publisher, two static weights) for display and headline roles and the hidden-count hero
  number, tabular. Plain role = Roboto.
- **Shape**: buttons full; the Review category chips are a set of options, so 8; grouped sections
  16; the review image frame is the hero at 28 with 8 padding, so the image inside is clipped at
  20; sheets 28.
- **Hero panel** (v2, user feedback "still lacks something"): the Home hero is an ink panel on the
  paper page (`heroPanel` / `onHeroPanel` tokens), the one strong contrast block in the app; its
  action is mint (`heroAction`, the inverse-primary pair, so contrast holds on ink). Elsewhere
  the main action stays primary green.
- **Atmosphere**: one soft glow (the `glow` token, derived from primary) behind the hero's
  document mark, off on the LOW tier. Nothing else.
- **Words** (v2, user feedback "too much text"): say it once. Onboarding carries the privacy
  promise and the full how-to; Home shows no fact pills, a one-line hero body and the share route
  as three pictures with 2-3 words each.

## Signature moment: scan and stamp (Review screen)

Runs once per image, when its analysis finishes for the first time. `ReviewItem` carries a
`stamped` flag owned by the ReviewViewModel, so revisits, page swipes, toggles and Activity
recreation never replay it. Uses the `StampIn` recipe's timeline, clock and haptics from
android-ui-craft motion.md, drawn inside RedactionCanvas's existing draw pass (no second Canvas).

1. **Scanning (status motion)** while the image is copied and analysed: a 2dp line with a soft glow
   sweeps down and back over the **image area**; it always completes one full pass (2 x 800 ms) once the image is shown, even when analysis finishes sooner (user feedback v2: a 0.6 s flash "looked like taking a photo, not scanning") (`rememberSweep` + `Modifier.scanSweep`, read in
   draw). The stage pill ("Reading text…") stays at the bottom, without its spinner. The sweep is a
   small animated draw, so it runs on every tier (performance.md rule 7).
2. **Stamping (signature)** when results arrive: masks land in reading order (top to bottom, then
   left to right): 45ms step, 380ms each, `EaseOutBack` from 1.15 scale, at most 12 slots, so under
   1 second in total. A `SegmentTick` haptic for each of the first 6, `Confirm` at the end (also when
   a tap skips ahead). The header's "N details hidden" counts up as masks land (`RollingNumber` fed
   by `landed`, brand role, tabular). Taps go through RedactionCanvas's existing tap handler, which
   snaps the clock to the end before doing anything else.
   It starts two frames after the results are laid out (that frame is the heaviest), so its first
   step is on time. Mask paths are built once per layout, never per frame; box fades share one
   effect. When it ends, Share gives one small pop (`Motion.playful()`): the peak ends on "ready".
3. **Reduced motion**: no sweep; the pill shows a small standard `LinearProgressIndicator` under its
   label; masks appear at once; one `Confirm`.

## Feedback and transitions

- Tapping a mask on or off: the fill fades between solid and outline with `Motion.effects()`,
  `ToggleOn` / `ToggleOff` haptic. Drawing a box keeps the current snapping and preview.
- Press squish on Home's main action, recent thumbnails, and the Save and Share buttons.
- Screens change with the screen-transition recipe, driven by `NavState`; predictive back where
  available.
- Shared element: a recent thumbnail on Home grows into the History detail image.
- Switches in Settings: `ToggleOn` / `ToggleOff` haptics.

## Screens

- **Home**: focal point = the ink hero (headline, document mark, one line, "Choose screenshots").
  Then the model card (only while the model is not ready), recent items as a thumbnail row, and the
  share route as three equal picture tiles (a real sequence, secondary, so equal sizes are right).
- **Review**: focal point = the image (hero frame). Category chips and controls below it, never
  over it. Exactly one filled primary action: Share. Save stays tonal.
- **Settings**: grouped sections on one tonal step, sentence-case section labels, no card per
  toggle. The Developer section stays as it is (the user's decision).
- **History**: designed empty state ("Images you share appear here. Nothing leaves your phone.")
  with an action; thumbnails decoded at display size.
- **Onboarding** (first run): the only place with a staggered entrance; one illustration per step.

## Constraints (from CLAUDE.md)

No new heavy libraries. Masks stay solid fills. Detection stays on `Dispatchers.Default`. Decode
previews at display size and keep within `previewCacheSize`. Judge speed on
`assembleStandardRelease` on the Realme 12x and the 4 GB emulator. After each change:
`./gradlew :core:domain:test`, install, check logcat for crashes.
