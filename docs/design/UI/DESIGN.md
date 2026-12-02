---
name: Cobalt & Slate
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
  page-bg: '#F4F6FB'
  surface-card: '#FFFFFF'
  surface-inset: '#F1F5F9'
  border-grid: '#D6DEEB'
  border-input: '#64748B'
  cobalt-hover: '#1D4ED8'
  cobalt-pressed: '#1E40AF'
  selected-surface: '#EFF6FF'
  selected-text: '#1D4ED8'
  graph-arc: '#64748B'
  graph-zero-arc: '#7B879A'
  graph-sink: '#0F172A'
  success-text: '#15803D'
  success-surface: '#F0FDF4'
  warning-text: '#92400E'
  warning-surface: '#FFFBEB'
  error-text: '#B91C1C'
  error-surface: '#FEF2F2'
  award-gold: '#A16207'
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
spacing:
  gutter: 1rem
  gutter-lg: 1.5rem
  margin: 1rem
  margin-md: 1.5rem
  margin-lg: 2.5rem
  space-xs: 0.25rem
  space-sm: 0.5rem
  space-md: 1rem
  space-lg: 1.5rem
  space-xl: 2rem
---

## Brand & Style

This design system delivers an education-first, competitive algorithmic gaming interface built for computer science classrooms and high-visibility projector environments. The aesthetic pairs the analytical clarity of developer tools with the immediacy of a real-time multiplayer race.

### Tone & Personality
- **Focused & Academic:** Neutral backgrounds prioritize topological graphs, network flows, and numerical metrics without visual noise.
- **Crisp & Deliberate:** Clear, flat surfaces, razor-sharp 1px dividers, and distinct tabular numerical readouts emphasize precision.
- **Accessible & High-Legibility:** Color never carries meaning alone; arcs, statuses, and network paths combine hue, stroke pattern, weight, and textual cues to remain readable under washed-out projector lighting.

### Aesthetic Paradigm
- **Modern Flat Structuralism:** Flat planes with crisp borders (`#D6DEEB`), controlled contrast ratios, restrained tactile feedback, and no glassmorphic or neon effects.
- **Hero Canvas Focus:** Background levels (`#F4F6FB`) step up onto clean white graph canvases (`#FFFFFF`) and inset metrics wells (`#F1F5F9`), maintaining strict hierarchical restraint.

## Colors

The palette relies on a disciplined light scheme engineered for projection contrast and split-second legibility.

### Palette Assignment
- **Primary (`#2563EB`):** Cobalt blue reserved for forward paths, active selections, primary interactions, and active focus boundaries.
- **Secondary (`#475569`):** Slate for metadata labels, secondary hierarchy text, and standard graph edge paths.
- **Tertiary (`#B45309`):** Amber for residual back-edges in network flow tracking, always paired with dashed rendering.
- **Neutral (`#0F172A`):** Deep charcoal navy for dominant typography, high-contrast sink nodes, and structural grounding.

### Surface Hierarchy & Contrast Rules
- **Base Canvas:** Canvas background is `#F4F6FB`; main interactive cards and directed graph viewports sit on elevated `#FFFFFF`.
- **Inset Wells:** Metrics racks, capacity tables, and player telemetry wells use `#F1F5F9`.
- **Color Independence Rule:** Hue must never serve as the sole differentiator. Graph edges use line weight and stroke dashing (e.g., solid for standard flow, dashed for residual capacity), and statuses pair colored badges with semantic text labels or icons.

## Typography

The typography system uses Geist (with Inter as fallback) across all layers, leaning heavily into its monospaced numeric features for competitive scoring and graph capacity tracking.

### Tabular Numerical Directives
- Apply `font-feature-settings: "tnum" 1` to all timers, capacity fractions (`flow/capacity`), scoreboard points, and session countdowns. This prevents visual jitter during rapid real-time state changes.
- Pin room join codes (`label-code`) with generous letter spacing to maximize legibility from across a lecture hall or classroom projection.

### Hierarchy Guidelines
- **Projector Readability:** Host screen metrics and graph vertex labels must use weights of `600` or higher to resist ambient light bleed.
- **Micro-Copy:** Tooltips, edge flow counters, and residual indications utilize `body-sm` or `label-md` with strict high contrast against their background tags.

## Layout & Spacing

MaxFlow Racer relies on an adaptable fluid grid tailored to two distinct operational profiles: the classroom host display (wide, high-density projector) and student player clients (compact laptops or mobile devices).

### Grid Framework
- **Desktop / Host Display (1024px+):** 12-column layout with 24px (`1.5rem`) gutters and 40px (`2.5rem`) canvas margins. The main graph viewport commands 8 or 9 columns, with player leaderboards, residual flow inspection panels, and step history occupying the remaining columns.
- **Tablet / Split View (768px - 1023px):** 8-column layout with 16px (`1rem`) gutters and 24px (`1.5rem`) margins. Leaderboard collates into a collapsible bottom drawer or drawer rail.
- **Mobile Handset (320px - 767px):** 4-column layout with 16px (`1rem`) margins. The directed graph canvas occupies the top half with touch-panning enabled, and player action panels (capacity sliders, path augment buttons) sit anchored in the bottom section.

### Layout Rhythms
- Keep inset telemetry blocks spaced with `space-md` gaps.
- Node layout within the SVG/Canvas graph maintains minimum bounding margins of `space-xl` from canvas boundaries to avoid edge-label clipping.

## Elevation & Depth

This system avoids expressive blur layers and heavy dropshadows in favor of flat structural division, using surface hierarchy and 1px crisp borders to define elevation.

### Structural Levels
- **Base Level (Canvas):** `#F4F6FB` serves as the canvas substrate.
- **Level 1 (Panels & Cards):** `#FFFFFF` bounded by a 1px solid `#D6DEEB` stroke. Zero drop shadows in normal resting state to keep rendering performance instant and projection clear.
- **Level 2 (Insects & Sub-panels):** `#F1F5F9` nested directly within Level 1 cards to house capacity tables, telemetry, and inactive queues.
- **Level 3 (Modal Dialogs & Active Overlays):** `#FFFFFF` paired with an ultra-subtle ambient shadow (`0 4px 16px -2px rgba(15, 23, 42, 0.08)`) and bounded by a 1px `#D6DEEB` border.

### Focus & Active State Elevation
- Selected elements do not gain pseudo-3D elevation; they elevate strictly through chromatic border engagement (`#2563EB`) and background fills (`#EFF6FF`).

## Shapes

The design system maintains a consistent rounded geometry calibrated to a default 10px corner radius across standard UI surfaces.

### Corner Radius System
- **Core Elements (Cards, Buttons, Inputs, Panels):** 10px corner radius (`roundedness: 2` scale) provides a balanced, friendly geometric appearance without looking bulbous.
- **Graph Nodes:** Perfect circles (`border-radius: 9999px`) for network vertices to distinguish data nodes from surrounding structural UI frames.
- **Badges & Small Indicators:** 4px to 6px radii for compact status indicators, ensuring text remains centered without squishing.

## Components

### Buttons
- **Primary:** Background `#2563EB`, text `#FFFFFF`, 10px radius, 0px border. Hover `#1D4ED8`, active/pressed `#1E40AF`.
- **Secondary:** Background `#FFFFFF`, text `#0F172A`, 1px solid border `#D6DEEB`. Hover background `#F1F5F9`.
- **Disabled:** Background `#F1F5F9`, text `#7B879A`, border 1px solid `#D6DEEB`, non-interactive.

### Input Fields & Join Code Entry
- **Text Inputs:** Background `#FFFFFF`, border 1px solid `#64748B`, 10px radius, padding 8px 12px. Text `#0F172A`.
- **Focus State:** 2px ring `#2563EB` with a 1px offset. Always visible on keyboard navigation.
- **Join Code Inputs:** Centered tabular text, character cells with 10px radius, border `#64748B` transitioning to `#2563EB` on input.

### Graph Vertices (Nodes) & Arcs (Edges)
- **Source Node ($s$):** Outlined circle with 2.5px solid `#2563EB` border, `#FFFFFF` interior, `#0F172A` bold label.
- **Sink Node ($t$):** Filled circle with `#0F172A`, `#FFFFFF` bold label.
- **Intermediate Nodes:** `#FFFFFF` fill with 1.5px solid `#64748B` border. Current traversal node fills with `#EFF6FF` and 2px border `#2563EB`.
- **Standard Forward Arcs:** Solid `#64748B` line, width 2px. Arrowhead styled with matching fill.
- **Zero-Capacity Arcs:** Solid `#7B879A`, 1px width with reduced contrast.
- **Reverse Residual Arcs:** `#B45309` stroke, 2px stroke-width, dashed pattern (`dasharray: 6 4`).
- **Selected Flow Path:** `#2563EB` stroke, 3.5px width, fully opaque with high-contrast capacity label overlay.

### Status Indicators & Chips
- **Success Chip:** `#F0FDF4` background, `#15803D` border/text, accompanied by checkmark icon.
- **Warning / Residual Chip:** `#FFFBEB` background, `#92400E` border/text.
- **Error Chip:** `#FEF2F2` background, `#B91C1C` border/text, accompanied by warning icon.
- **Award / Ranking:** Gold `#A16207` used exclusively for podium ranks, always accompanied by numeric position and crown/medal icon.

### Cards & Leaderboards
- **Card Containers:** `#FFFFFF` fill, 10px radius, 1px solid border `#D6DEEB`.
- **Selected / Active Player Card:** `#EFF6FF` fill with 1.5px solid `#2563EB` outline and `#1D4ED8` accent type.
- **Scoreboard Rows:** Alternating rows leverage `#FFFFFF` and `#F8FAFC` for high-density scanability; numbers formatted with tabular figures.