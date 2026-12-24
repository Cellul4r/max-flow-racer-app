# Browser tests

Run `npm run test:e2e` from `frontend/`. It uses one worker (`workers: 1` in `playwright.config.ts`) so Chromium and Firefox never run side by side; pass `--workers=2` only on a machine with room for both.
Playwright starts Vite and runs the Chromium and Firefox projects.

`playground.spec.ts` covers:

- Selecting nodes and exact edges, including backward edges.
- Manual bottleneck entry and independent residual fields.
- Guided rejection and Challenge draft storage without correctness hints.
- Exact Undo snapshots and an explicit final flow/minimum-cut check.
- Keyboard activation, node unselection, backtracking, highlighting of the edges that can come next, and mode-switch confirmation.
- Arrowhead clearance, separate forward/backward label hit targets, and red error links.
- Typed input preservation, confirmation before discarded edits, final-answer checks, and complete attempt reset.
- 320px and 390px phones, a 768px tablet, and a 1440px desktop without page overflow.
- A complete touch-emulated move in Chromium, one-finger panning from the canvas and labels, pinch limits, native scrolling outside the graph, and touch mode enabled after page load. Touch-specific cases are explicitly skipped in Firefox, whose mobile emulation is not used.

`board.spec.ts` covers the board's drawing, on the playground's own network and an Easy, a Medium, and a Hard example (`/playground?network=hard`, development only), at 320px, 390px, 768px, and 1440px:

- S at the top and T at the bottom on phones, left and right on wider screens, with at least 44px to tap on every node.
- With every edge showing, no node or number is covered or cut off, and no line runs under the board's buttons.
- After a move both directions of an edge show side by side and nothing else moves.
- Dragging, zooming, pinching, "Fit", and moving a node into view when it gets the keyboard focus.
- Line styles that differ by more than color.

`final-submission.spec.ts` covers the three-step answer panel, fixed S/selectable T, original-capacity edge selection, exact residual-view restoration, dotted candidates, path-arrow alignment, and responsive light/dark layouts.

`theme.spec.ts` checks both palettes at the same four widths, rendered text/graph contrast, arrowhead fills, primary hover/pressed states, red validation, keyboard focus, modal surfaces, restrained hover feedback, and live theme changes without losing Challenge entries or final answers. Chromium captures representative light/dark phone and desktop screenshots in its test output directories.

These tests exercise deterministic local data, not a production backend or real multiplayer. Screenshots and traces are written under ignored test-artifact directories. Add further journeys alongside new behavior and use separate browser contexts for future host/player scenarios.
