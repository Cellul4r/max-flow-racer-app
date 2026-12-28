# The board: how a network is drawn

The board draws every network that the game can make, from Easy to Hard, on a phone and on a computer. It uses [React Flow](https://reactflow.dev), but works out all places itself.

On this page: [Where things go](#where-things-go) · [Edges and numbers](#edges-and-numbers) · [Tapping](#tapping) · [Moving around](#moving-around) · [In the code](#in-the-code)

## Where things go

- A board narrower than 640px runs from S at the top to T at the bottom. A wider one runs from left to right.
- It is the same drawing, turned a quarter, and the same one as on the big screen. So a player finds the network of the big screen again on their phone.
- The whole network fits its frame.

## Edges and numbers

| Edge | How it looks |
| --- | --- |
| Forward, in the direction of the original edge | Gray line |
| Backward, to take back flow that was already sent | Amber, with long dashes, pointing the other way |
| Capacity 0 | Hidden. The player can show them: thin, with an empty arrowhead and a gray 0. |
| On the path | Thicker. Forward edges turn blue. |
| Can come next | Dotted |

Every kind has its own line or arrowhead too, so nobody needs to tell the colors apart. The legend explains them. On a phone it is behind **Edges**, together with the choice to show capacity 0.

- An edge with one direction runs along the middle. Once both directions have capacity, they run side by side, each with its own number, and nothing else moves.
- No number ever covers a node or another number.
- While every edge shows one direction, no line runs through another edge's number. When a Hard network shows both directions of everything, this can't always be avoided.

## Tapping

A finger is much wider than a number, so the board helps:

- Each node has at least 44px to tap on phones from 320 x 658. On a lower screen, such as an iPhone SE, the nodes of a Hard network are a little smaller, and the player can zoom in.
- When the player chooses edges for the [final answer](playing.md#the-final-answer), a tap up to 22px beside a number chooses the closest edge. It counts where the finger came down, because Chrome moves the click that follows.
- A mouse chooses exactly the line under it.

## Moving around

- One finger or the mouse drags the network, and two fingers zoom. Swiping down never reloads the page.
- **Fit** shows the whole network again. The buttons + and − are only on boards from 640px.
- A whole move works with the keyboard alone. A node or number that gets the focus outside the view moves into it.

## In the code

Paths start in `frontend/`.

| File | What it does |
| --- | --- |
| `src/features/gameplay/board/FlowCanvas.tsx` | The board, and what a tap means |
| `src/features/gameplay/board/boardLayout.ts` | The places of nodes, lines and numbers on it |
| `src/features/gameplay/board/placeNumbers.ts` | Keeps numbers off nodes, and off each other |
| `src/features/gameplay/board/BoardNode.tsx`, `BoardEdge.tsx`, `EdgeLegend.tsx` | One node, one edge, and the legend |
| `src/features/gameplay/board/useTouchViewport.ts` | Dragging and zooming with fingers |
| `src/components/network/layout.ts` | The drawing that the big screen and the board share |

`boardLayout.test.ts` checks the rules of this page on many networks. After a change, also run `e2e/board.spec.ts`, which measures them in a real browser. The exact colors are in the [color system](../design/color-system.md).
