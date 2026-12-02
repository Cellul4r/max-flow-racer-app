# Stitch Prompts

## Purpose

This prompt pack generates MaxFlow Racer UI mockups in Google Stitch, one screen at a time, using the [Cobalt & Slate color system](color-system.md). Stitch output is a visual reference for review and collaboration. It is not production code and does not settle gameplay rules, domain transitions, or API contracts.

## Stitch theme settings

Configure these in the Stitch theme panel before generating the first screen:

| Setting | Value |
| --- | --- |
| Color mode | Light (project default; dark mode is a separate pass) |
| Primary / seed color | `#2563EB` (cobalt) |
| Font | Geist if available, otherwise Inter |
| Corner roundness | About 10px (matches `--radius: 0.625rem`) |
| Device | Mobile first for player screens (join, lobby, gameplay), then a desktop adaptation; web/desktop for host screens |

Stitch derives secondary colors from the seed, so the theme panel alone does not reproduce the backward-edge amber or the status colors. Paste the design brief below with the first prompt, and repeat it if later screens drift.

## Design brief

```text
Product: MaxFlow Racer — a live classroom race where students solve maximum-flow
problems (Ford-Fulkerson) on a directed graph. A host projects the session; players
join on laptops or phones with a join code.

Style "Cobalt & Slate": clean, flat, education-first with a light competitive edge.
Neutral surfaces keep the graph as the hero; cobalt is used only for actions and
selection. No gradients, no glassmorphism, no neon, minimal shadows, thin borders,
10px corner radius. Font Geist (fallback Inter); tabular numbers for timers,
capacities and scores.

Colors (light mode):
- Page #F4F6FB; cards and graph canvas #FFFFFF; inset surfaces #F1F5F9
- Text #0F172A; secondary text #475569
- Primary buttons/selection/focus #2563EB (hover #1D4ED8, pressed #1E40AF), white text
- Selected surface #EFF6FF with text #1D4ED8
- Borders and grid #D6DEEB; input borders #64748B
- Graph: forward edges slate #64748B solid; zero-capacity edges #7B879A;
  backward edges amber #B45309, long dashes; selected path edges cobalt, thicker
- Never use the words "arc" or "reverse" in UI text; say "forward edge" and
  "backward edge", written "Edge A->B" in the direction the edge points
- Source node outlined; sink node filled #0F172A with white label; current node cobalt
- Success #15803D on #F0FDF4; warning #92400E on #FFFBEB; error #B91C1C on #FEF2F2
- Gold #A16207 only for rank/award accents, always with an icon or label

Rules: color never carries meaning alone (add a label, icon, or line style).
Visible keyboard focus rings. Host screens must be readable on a projector.
```

## Screen prompts

Generate the player gameplay screen first; it establishes the graph's visual language. Derive the other screens from it so Stitch reuses its styles.

### 1. Player gameplay, Guided Mode

Requirements: FR-050 to FR-057, FR-062, FR-064 to FR-066, FR-071 to FR-075.

Generate this in Stitch's mobile mode first (390px wide), then adapt it to desktop with prompt 1b. The move is entered one step at a time, matching the prototype's `MoveEditor` stages.

```text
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

History sheet (opened from "Moves"): a row of two buttons, "Undo" (arrow-left
icon) and "Redo" (arrow-right icon), above a numbered list: "Start · original
graph", then "1  S → A → C → T · bottleneck 4". Each row is a full-width button
with a visible focus ring and shows the path and bottleneck exactly as entered.
The current move has a cobalt #2563EB left bar and the label "Current". Moves
after the current one (after Undo) use secondary text #475569, a dashed outline
and the label "Undone", never colour alone; they stay tappable. Undo is disabled
at Start; Redo is disabled when nothing is undone. Tapping a row previews it: the
graph shows that move's entered values read-only, a slim banner reads
"Previewing move N · your entered values" with a primary "Continue from here" and
a text button "Back to current", and the move editor is greyed out. "Continue
from here" makes that move current and marks later moves "Undone". When any move
is undone, a small note under the list reads "Recording a new move removes undone
moves."

Flat style: no glow or drop shadows on graph edges, no validity badges before
submission, no algorithm names, no navigation tabs, no rank badge, no
"topology"/"telemetry" jargon. Primary color is exactly #2563EB.
```

Guided Mode validates only after the player submits the complete move (FR-057). Before submission, show only structural feedback such as "enter a whole number" or "the path must reach T". Never pre-fill computed residual values (FR-053, FR-055).

### 1b. Player gameplay, desktop adaptation

```text
Adapt this screen to a 1440px desktop. Graph on the left (about two thirds of the
width, full height). On the right, top to bottom: the same stepper move editor
showing one step at a time; directly under it the outline "Submit solution"
button with the same enabled/disabled rule and hint; then the move history
(Undo, Redo and the numbered list) as a panel instead of a sheet, with the same
preview banner above the graph. Keep the graph, numbers, step frames and rules
identical.
```

"Submit solution" sits with the move editor in both layouts because the player either records another move or finishes; it stays secondary so it never competes with "Check & record move". Clicking it opens the final answer flow (prompt 3) and does not submit anything yet.

### 2. Player gameplay, Challenge Mode

Requirements: FR-058, FR-067, FR-070, FR-075, FR-078.

```text
Variant of this screen in Challenge Mode. Change the badge to "Challenge Mode".
After submitting a move, show only a neutral confirmation "Move saved" with no
correct/incorrect wording, no green or red, no checkmarks on values. Add a small note:
"Correctness is checked when you submit your final answer." Show a counter
"Incorrect final submissions: 1 (−50 pts)". Keep the same move history with
Undo, Redo and preview, and add a "Restart" text button to it (Challenge Mode
only). No move row ever shows a checkmark, cross, green, red, or correctness
wording.
```

Review this screen carefully: Stitch tends to add success checkmarks, which would reveal correctness before final submission (FR-075).

### 3. Final answer flow

Requirements: FR-060, FR-068, FR-069.

```text
After tapping "Submit solution", the move editor is replaced by a "Finish your
attempt" panel (bottom sheet on mobile, right column on desktop) with a flag icon,
a "Back to moves" link and a stepper "1 Maximum flow · 2 Reachable nodes ·
3 Minimum-cut edges". The graph switches to the original network with original
capacities.
Step 1: numeric input "Your maximum-flow value" and the note "Your answer is
checked after all three steps."
Step 2: select every node reachable from S by tapping the graph or a checkbox list;
S is pre-selected and locked ("Source · included"); selected nodes get a cobalt fill.
Step 3: select the minimum-cut edges by tapping edges or a checkbox list
("C → T, capacity 4"); selected cut edges are thicker cobalt.
Final button "Submit final answer" (primary) with a confirmation dialog.
Include a failed-result state with "Retry" and "Restart".
```

### 4. Join screen (mobile)

Requirements: FR-001, FR-002, FR-003, FR-031.

```text
Mobile join screen: large 6-character join code input, nickname input, avatar picker
grid of 8 simple geometric avatars, "Join game" primary button, small "Log in"
link for registered users. Show one validation error state.
```

### 5. Player lobby and countdown

Requirements: FR-033, FR-039.

```text
Player waiting room: "Waiting for host to start", the player's own avatar and
nickname highlighted, a grid of other joined players. Plus a full-screen variant
showing a 3-2-1 countdown before round 1.
```

### 6. Host game configuration list and editor

Requirements: FR-007 to FR-015, FR-017, FR-023, FR-024.

```text
Host dashboard listing saved game configurations as cards (title, rounds, mode,
difficulty) with Edit, Duplicate, Delete and "Launch" actions. Second screen: editor
form with title, description, 1–3 rounds each with time limit in minutes and a small
graph preview thumbnail with a "Regenerate" button, difficulty select, Guided/
Challenge segmented control, penalty toggle (disabled in Guided), spectating toggle.
"Save" is disabled until every round has a validated problem.
```

### 7. Host lobby (projector)

Requirements: FR-030, FR-032, FR-034, FR-035, FR-094, FR-095.

```text
Projector-friendly host lobby: huge join code and join URL at the top, participant
count "37 / 100", live grid of player avatars with connection status dots plus text,
a remove (×) action on hover, and a "Start round 1" primary button.
```

### 8. Host live round dashboard

Requirements: FR-048, FR-096, FR-097, FR-098.

```text
Host live round screen for a projector: round number, large timer, small original-graph
overview, four stat tiles: Solving, Finished, Timed out, Disconnected. Searchable
participant table with score and status. "End round" destructive button with confirm.
```

### 9. Results and leaderboard

Requirements: FR-046, FR-047, FR-099, FR-100.

```text
Presentation results screen: top 3 podium using the gold accent with rank icons,
round statistics (finish rate, fastest time), full ranking list, "Next round"
primary button for the host.
```

## Network skins

A network skin is an optional, cosmetic style a player picks for their own screen, such as servers and routers or a water tower and houses. It is a proposed feature (`NETWORK-SKINS` in [the feature list](../feature_list.json)) with no functional requirement yet. Every player still receives the identical graph (FR-027, FR-040).

| A skin may change | A skin never changes |
| --- | --- |
| The icon badge on each node | The node letters S, A, B, … (always visible) |
| The source and sink icons | The graph, its capacities, and node positions |
| A unit word in the graph legend | Edge styles: forward slate solid, backward amber dashed, selected path thicker cobalt |
| One line of story text | Move editor wording: path, bottleneck, forward edge, backward edge |

| Skin | Source S | Middle nodes | Sink T | Legend unit |
| --- | --- | --- | --- | --- |
| Classic (default) | Letter only | Letter only | Letter only | None |
| Data network | Server | Router | Laptop | Mbps |
| City water | Water tower | Pipe junction | House | L/s |
| Delivery | Factory | Warehouse | Store | trucks/day |
| Power grid | Power plant | Substation | House | MW |
| Road traffic | Entrance | Junction | Destination flag | cars/min |

Icons use the existing slate and cobalt node colors; skins add no new colors. Backward edges keep their abstract amber dashed style in every skin and get no story meaning. Host projector views stay Classic (NFR-044).

### S1. Map style picker on the join screen

Requirements: FR-003 (the picker sits beside the avatar choice); the skin itself has no FR yet.

```text
Edit the mobile join screen. Below the avatar picker add "Pick your map style
(optional)": a horizontal row of 6 small preview cards, each showing a tiny 4-node
graph S → A → B → T drawn in that style, with a name under it: Classic (letters
only, selected by default), Data network (server, router, laptop icons),
City water (water tower, pipe junction, house), Delivery (factory, warehouse,
store), Power grid (power plant, substation, house), Road traffic (entrance,
junction, destination flag). The selected card has a cobalt #2563EB 2px border
and a check icon plus the word "Selected". Icons use the existing slate and
cobalt colors only. "Join game" works without touching the picker. Keep
everything else unchanged.
```

### S2. Gameplay screen with a skin

```text
Show the existing gameplay screen with the "Data network" skin. Each node keeps
its letter (S, A, B, C, D, T) clearly visible in the center, with a small icon
badge: S = server, A–D = router, T = laptop. Node shapes, colors, edges, edge
labels, backward edge dashes and the move editor stay exactly the same. Add
"Units: Mbps" to the graph legend only, not on the edge labels. Add a small
palette icon button "Map style" in the header that opens the same 6 style cards
in a sheet; switching keeps the selected path, typed values and move history.
Show mobile (390px) and desktop.
```

Check S2 at 390px: if the letter and badge do not fit in the node, try the alternative of the icon as the node with a letter tag, and record the choice in the feature list.

## Working with Stitch output

- Iterate with one change per follow-up prompt, such as "make the backward edges dashed amber". Rewriting the whole prompt tends to lose the established style.
- Treat exported HTML/Tailwind as a reference only. Rebuild screens with shadcn/ui, React Flow, and the tokens in `frontend/src/index.css`.
- Flag invented rules as open questions rather than decisions. Examples include hints, streaks, or auto-filled residual values, which conflict with FR-055, FR-062, and FR-075.
- Do the dark-mode pass last: switch Stitch to dark and paste the dark column from the [color system](color-system.md) (page `#0B1120`, primary `#60A5FA`, backward edges `#FBBF24`).
- Review generated screens against the color system and the [functional requirements](../requirements/functional-requirements.md) before implementation.
