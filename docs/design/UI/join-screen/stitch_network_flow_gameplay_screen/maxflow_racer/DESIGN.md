---
name: MaxFlow Racer
colors:
  surface: '#faf8ff'
  surface-dim: '#d2d9f4'
  surface-bright: '#faf8ff'
  surface-container-lowest: '#ffffff'
  surface-container-low: '#f2f3ff'
  surface-container: '#eaedff'
  surface-container-high: '#e2e7ff'
  surface-container-highest: '#dae2fd'
  on-surface: '#131b2e'
  on-surface-variant: '#434655'
  inverse-surface: '#283044'
  inverse-on-surface: '#eef0ff'
  outline: '#737686'
  outline-variant: '#c3c6d7'
  surface-tint: '#0053db'
  primary: '#004ac6'
  on-primary: '#ffffff'
  primary-container: '#2563eb'
  on-primary-container: '#eeefff'
  inverse-primary: '#b4c5ff'
  secondary: '#515f74'
  on-secondary: '#ffffff'
  secondary-container: '#d5e3fc'
  on-secondary-container: '#57657a'
  tertiary: '#8c3d00'
  on-tertiary: '#ffffff'
  tertiary-container: '#b15106'
  on-tertiary-container: '#ffece4'
  error: '#ba1a1a'
  on-error: '#ffffff'
  error-container: '#ffdad6'
  on-error-container: '#93000a'
  primary-fixed: '#dbe1ff'
  primary-fixed-dim: '#b4c5ff'
  on-primary-fixed: '#00174b'
  on-primary-fixed-variant: '#003ea8'
  secondary-fixed: '#d5e3fc'
  secondary-fixed-dim: '#b9c7df'
  on-secondary-fixed: '#0d1c2e'
  on-secondary-fixed-variant: '#3a485b'
  tertiary-fixed: '#ffdbca'
  tertiary-fixed-dim: '#ffb68e'
  on-tertiary-fixed: '#331200'
  on-tertiary-fixed-variant: '#763300'
  background: '#faf8ff'
  on-background: '#131b2e'
  surface-variant: '#dae2fd'
typography:
  display:
    fontFamily: Geist
    fontSize: 48px
    fontWeight: '700'
    lineHeight: 56px
    letterSpacing: -0.02em
  headline-lg:
    fontFamily: Geist
    fontSize: 32px
    fontWeight: '600'
    lineHeight: 40px
    letterSpacing: -0.015em
  headline-lg-mobile:
    fontFamily: Geist
    fontSize: 26px
    fontWeight: '600'
    lineHeight: 32px
    letterSpacing: -0.01em
  headline-md:
    fontFamily: Geist
    fontSize: 24px
    fontWeight: '600'
    lineHeight: 32px
    letterSpacing: -0.01em
  headline-sm:
    fontFamily: Geist
    fontSize: 20px
    fontWeight: '600'
    lineHeight: 28px
  title-md:
    fontFamily: Geist
    fontSize: 16px
    fontWeight: '600'
    lineHeight: 24px
  body-lg:
    fontFamily: Geist
    fontSize: 16px
    fontWeight: '400'
    lineHeight: 24px
  body-md:
    fontFamily: Geist
    fontSize: 14px
    fontWeight: '400'
    lineHeight: 20px
  body-sm:
    fontFamily: Geist
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 16px
  numeric-timer:
    fontFamily: Geist
    fontSize: 36px
    fontWeight: '700'
    lineHeight: 44px
    letterSpacing: 0.02em
  numeric-metric:
    fontFamily: Geist
    fontSize: 20px
    fontWeight: '600'
    lineHeight: 24px
  label-md:
    fontFamily: Geist
    fontSize: 12px
    fontWeight: '600'
    lineHeight: 16px
    letterSpacing: 0.04em
  label-code:
    fontFamily: Geist
    fontSize: 28px
    fontWeight: '700'
    lineHeight: 36px
    letterSpacing: 0.15em
rounded:
  sm: 0.25rem
  DEFAULT: 0.5rem
  md: 0.75rem
  lg: 1rem
  xl: 1.5rem
  full: 9999px
---

Mobile-first gameplay screen for a player, 390px wide. Use exactly this graph
(residual network after one recorded move, current flow 4):
nodes S (source, left), A, B, C, D, T (sink, right).
Forward edges: S→A 4, S→B 5, A→B 3, A→C 1, B→D 6, C→D 3, D→T 7,
C→T 0 (zero, solid light grey #7B879A).
Backward edges (amber, long dashes): A→S 4, C→A 4, T→C 4.
Every edge label is a single residual number on an opaque pill.

Layout, top to bottom:
1) Compact sticky bar: "Round 1 of 3", timer "01:42", "Guided" badge,
   "Moves (1)" button that opens the history sheet.
2) Graph canvas taking about 55% of the screen height, pinch-zoom, "Fit" button.
   The path being built (S→B→D→T) is thicker cobalt, no glow.
3) Bottom sheet move editor showing ONE step at a time, with a stepper header
   "1 Path · 2 Bottleneck · 3 Residuals".
   Step 1 "Path": tap nodes on the graph from S; chips S → B → D → T with a
   "Clear" link; "Next" primary button enabled only once the path reaches T.
   Footer of the sheet, below a divider: outline secondary button with a flag
   icon, "Submit solution". It is enabled only while no path is selected; while
   a move is in progress it is disabled with the hint "Record your current move
   or clear its path before checking your final solution."
   Step 2 "Bottleneck": one large numeric input (numeric keypad), "Back" and
   "Next" buttons; the path stays highlighted on the graph above.
   Step 3 "Residuals": for each edge on the path (S→B, B→D, D→T) a forward and
   a backward row "current → [input]", inputs start at the current value
   (5 → [5], 0 → [0]); nothing is pre-calculated. "Back" and
   "Check & record move" (primary).
Show four frames: Step 1 with no path yet ("Submit solution" enabled), Step 1
complete ("Submit solution" disabled with the hint), Step 2 with "6" entered,
and the result
after "Check & record move": an error summary at the top of the sheet,
"Bottleneck 6 exceeds the residual capacity 5 of S → B", with a
"Go to step 2" link; entered values are kept and the graph is unchanged.

History sheet (opened from "Moves"): move 1 "S → A → C → T, bottleneck 4" and
"Undo last move".

Flat style: no glow or drop shadows on graph edges, no validity badges before
submission, no algorithm names, no navigation tabs, no rank badge, no
"topology"/"telemetry" jargon. Primary color is exactly #2563EB.