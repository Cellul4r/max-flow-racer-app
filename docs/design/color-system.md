# Color System

## Cobalt & Slate

MaxFlow Racer combines education and competition. Neutral surfaces keep graphs and learning tasks prominent; cobalt identifies actions and selection. Gold marks the time and the winners on the big screen. Flat surfaces, restrained borders, and small accents provide the competitive character. Layout, Geist typography, and gameplay behavior are unchanged.

Light mode is the default. The switch in the bar, or in a phone's menu, turns on dark mode, and the browser remembers it. The system's own setting is not followed. The switch only sets `.dark` on the root `html` element, and CSS variables do the rest, so changing the theme never touches a game or anything typed. `frontend/public/theme-init.js` sets it again before the page is drawn.

## Theme roles

All application colors originate in `frontend/src/index.css`; handwritten components and playground styles consume semantic CSS variables. Standalone favicon artwork and the default browser theme-color metadata carry the cobalt brand value directly.

| Role / token | Light | Dark |
| --- | --- | --- |
| Page / `--background` | `#F4F6FB` | `#0B1120` |
| Main text / `--foreground` | `#0F172A` | `#E8EEF9` |
| Cards and canvas / `--card` | `#FFFFFF` | `#111C2F` |
| Elevated surfaces / `--surface-elevated` | `#FFFFFF` | `#18253B` |
| Inset surfaces / `--muted` | `#F1F5F9` | `#1E293B` |
| Supporting text / `--muted-foreground` | `#475569` | `#A5B4CA` |
| Primary action / `--primary` | `#2563EB` | `#60A5FA` |
| On primary / `--primary-foreground` | `#FFFFFF` | `#0B1120` |
| Primary hover / `--primary-hover` | `#1D4ED8` | `#93C5FD` |
| Primary pressed / `--primary-pressed` | `#1E40AF` | `#3B82F6` |
| Selection surface / `--accent` | `#EFF6FF` | `#172F54` |
| On selection / `--accent-foreground` | `#1D4ED8` | `#BFDBFE` |
| Decorative borders and grid / `--border` | `#D6DEEB` | `#2B3B52` |
| Control boundaries / `--input` | `#64748B` | `#64748B` |
| Forward edges / `--edge-forward` | `#64748B` | `#94A3B8` |
| Zero-capacity arrows / `--edge-zero` | `#7B879A` | `#64748B` |
| Backward edges / `--edge-backward` | `#B45309` | `#FBBF24` |
| Keyboard focus / `--ring` | `#2563EB` | `#93C5FD` |
| Future award accents / `--award` | `#A16207` | `#FACC15` |
| Success text / `--success` | `#15803D` | `#4ADE80` |
| Success surface / `--success-surface` | `#F0FDF4` | `#102A20` |
| Warning text / `--warning` | `#92400E` | `#FCD34D` |
| Warning surface / `--warning-surface` | `#FFFBEB` | `#33270F` |
| Error text / `--destructive` | `#B91C1C` | `#FCA5A5` |
| Error hover / `--destructive-hover` | `#A81B1D` | `#FAADAC` |
| Error pressed / `--destructive-pressed` | `#971B1F` | `#F8B4B4` |
| Error surface / `--destructive-surface` | `#FEF2F2` | `#351820` |
| Error boundary / `--destructive-border` | `#DC2626` | `#F87171` |
| Big screen during a round / `--stage` | `#1E40AF` | `#14264F` |
| Stage bar and HUD / `--stage-chrome` | `#16308A` | `#0D1B3B` |
| Stage elevated cards / `--stage-surface` | `#1B399E` | `#192E5F` |
| Text on the stage / `--stage-foreground` | `#FFFFFF` | `#E8EEF9` |
| Supporting text on the stage / `--stage-muted` | `#DBEAFE` | `#BFDBFE` |
| Lines and button borders on the stage / `--stage-line` | `#7C9CF0` | `#5A78B8` |
| Time and 1st place on the stage / `--stage-gold` | `#FACC15` | `#FACC15` |
| On stage gold / `--stage-gold-foreground` | `#0F172A` | `#0F172A` |
| Right answer row / `--stage-flash-right` | `#15803D` | `#166534` |
| Wrong answer row / `--stage-flash-wrong` | `#B91C1C` | `#991B1B` |
| On answer flash row / `--stage-flash-foreground` | `#FFFFFF` | `#FFFFFF` |
| 2nd place accent / `--rank-silver` | `#64748B` | `#94A3B8` |
| 2nd place badge surface / `--rank-silver-surface` | `#E2E8F0` | `#334155` |
| 2nd place badge text / `--rank-silver-foreground` | `#0F172A` | `#F8FAFC` |
| 3rd place accent / `--rank-bronze` | `#B45309` | `#F59E0B` |
| 3rd place badge surface / `--rank-bronze-surface` | `#FEF3C7` | `#451A03` |
| 3rd place badge text / `--rank-bronze-foreground` | `#92400E` | `#FCD34D` |

Existing shadcn card, popover, secondary, sidebar, and chart roles alias these colors. `--graph-canvas`, `--graph-selected`, and `--graph-grid` alias card, primary, and border respectively. Node halos and the decorative borders of backward edges and success messages mix their semantic color with the card surface. Shadows and modal scrims have separate light/dark tokens; transparency is confined to decorative effects and overlays rather than graph data or text.

## Usage and states

- Primary buttons use opaque hover and pressed colors. White text on light-mode cobalt has 5.17:1 contrast; dark navy text on dark-mode blue has 7.41:1. Dark-mode hover and pressed colors retain the dark foreground.
- Ordinary edges remain slate when another path is selected. Selection changes thickness and label outlines instead of fading the other edges.
- Selected forward edges use cobalt; backward edges with capacity left retain amber, including while selected. Backward edges retain longer dashes when unselected or selected. Edges that can come next, forward or backward, use round dots; their direction remains explicit through arrowheads, labels, and color. Backward capacity labels remain amber on the warning surface.
- Edges with capacity 0 use the explicit zero color, a thin line, an empty arrowhead, and a supporting-text 0 on a plain label, in both directions, so the amber numbers that carry something stand out. Backward ones keep their dashes.
- Source nodes are outlined; sink nodes are filled with the main text color and use the card color for their label. The current node uses the primary/on-primary pair. Available nodes and labels use dashed outlines; selected labels use solid outlines.
- Capacity labels use opaque surfaces. Their text remains readable independently of the arrow color.
- Errors retain linked summaries and inline feedback. Success, warning, and error colors accompany text or icons. In Challenge Mode, feedback restrictions still apply; the palette does not establish mathematical correctness.
- Hover uses restrained background shifts for controls, link underlines, and pointer cursors. It adds no inset boxes, new outlines, or changes to geometry. Hover rules apply only to hover-capable devices and enabled controls. `--interactive-hover` is `#E8EEF7` / `#21324A`; `--interactive-pressed` is `#DCE5F2` / `#2A3E59`; backward-label hover uses `--warning-hover` (`#FFF6DE` / `#3C2D12`). Primary button hover/pressed values retain their documented pairs.
- Keyboard outlines use the focus token with spacing from the control. Disabled controls use muted surfaces and supporting text and retain native disabled semantics.
- The stage is the one full-width cobalt surface (owner, 2026-12-23, WEB-11a). Only the host's big screen uses it, from a round's network until the game ends, so the room changes colour when a round begins; the lobby and every other page keep neutral surfaces. While on the stage, the projector header and scrolled timer HUD use `--stage-chrome`, spotlight panels use `--stage-surface`, and the ranking's rows are solid card-coloured bars on `--stage`. A row turns solid `--stage-flash-right` or `--stage-flash-wrong` with `--stage-flash-foreground` text for a few seconds after a right or wrong answer, always with a check or a cross and a sentence.
- Stage gold marks the countdown to a round, the fastest player's time, the time that is over, the timer's last minute, and the circle around 1st place. `--rank-silver*` and `--rank-bronze*` distinguish 2nd and 3rd place beside their place numbers and left rail accents. All rank accents always accompany text or numbers.
- Award accents belong on card surfaces and must accompany an icon or label. Important award text on other backgrounds uses the warning text role after contrast verification.

## Verification

Normal text must achieve at least 4.5:1 against its rendered background. Meaningful graph objects and control indicators must achieve at least 3:1 against adjacent colors. Decorative panel dividers and grid dots do not carry interaction or graph meaning. See [WCAG text contrast](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html) and [non-text contrast](https://www.w3.org/WAI/WCAG22/Understanding/non-text-contrast.html).

Verify light and dark independently at 320px, 390px, 768px, and 1440px. Check button states, SVG arrowhead fills, selected backward edges, error summaries, inline errors, focus, and modal surfaces. Changing only the root theme class must preserve selected paths, typed fields, recorded history, and final-answer entries.

This frontend remains a local prototype. The palette does not add backend functionality or change the [functional requirements](../requirements/functional-requirements.md) or [non-functional requirements](../requirements/non-functional-requirements.md), including NFR-043 through NFR-045.
