# Browser tests

Run `npm run test:e2e` from `frontend/`. It uses one worker (`workers: 1` in `playwright.config.ts`) so Chromium and Firefox never run side by side; pass `--workers=2` only on a machine with room for both.
Playwright starts Vite and runs the Chromium and Firefox projects.

`playground.spec.ts` covers:

- Node and exact-arc selection, including reverse cancellation arcs.
- Manual bottleneck entry and independent residual fields.
- Guided rejection and Challenge draft storage without correctness hints.
- Exact Undo snapshots and an explicit final flow/minimum-cut check.
- Keyboard activation, node unselection, backtracking, next-arc highlighting, and mode-switch confirmation.
- Arrowhead clearance, separate forward/reverse label hit targets, and red error links.
- Typed input preservation, confirmation before discarded edits, final-answer checks, and complete attempt reset.
- 320px and 390px phones, a 768px tablet, and a 1440px desktop without page overflow.
- A complete touch-emulated move in Chromium, one-finger panning from the canvas and labels, pinch limits, native scrolling outside the graph, and touch mode enabled after page load. Touch-specific cases are explicitly skipped in Firefox, whose mobile emulation is not used.

`final-submission.spec.ts` covers the three-step answer panel, fixed S/selectable T, original-capacity edge selection, exact residual-view restoration, dotted candidates, path-arrow alignment, and responsive light/dark layouts.

`theme.spec.ts` checks both palettes at the same four widths, rendered text/graph contrast, SVG marker fills, primary hover/pressed states, red validation, keyboard focus, modal surfaces, restrained hover feedback, and live theme changes without losing Challenge entries or final answers. Chromium captures representative light/dark phone and desktop screenshots in its test output directories.

These tests exercise deterministic local data, not a production backend or real multiplayer. Screenshots and traces are written under ignored test-artifact directories. Add further journeys alongside new behavior and use separate browser contexts for future host/player scenarios.
