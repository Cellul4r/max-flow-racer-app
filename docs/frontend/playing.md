# Playing on a network

The playground and a real round use the same screen, the same steps for a move, and the same final answer. This page describes them. What only a real round has is in [playing a real round](rounds.md), and how the network is drawn is in [the board](board.md).

On this page: [The screen](#the-screen) · [Enter a move](#enter-a-move) · [When a move is wrong](#when-a-move-is-wrong) · [The final answer](#the-final-answer) · [Your moves](#your-moves) · [Only in the playground](#only-in-the-playground) · [The rules](#the-rules) · [In the code](#in-the-code)

## The screen

The page fills the window and never scrolls.

- **On a phone** it has a slim bar, the network, and a sheet at the bottom with the move editor. The sheet is two lines high while the player picks a path. For the numbers it grows over the network, and the network stays where it is.
- **From 768px on** the editor is a column on the right.

The bar has a place for the time: the stopwatch in the playground, or the time left in a real round. Where the bar is too narrow for both, the time takes the place of the page's name.

## Enter a move

| Step | What the player does |
| --- | --- |
| **Path** | Taps S, and then connected nodes up to T. A tap on a capacity chooses exactly that edge. A tap on a node of the path takes it off, with everything after it. |
| **Bottleneck** | Types how much the path can carry. The step shows the path with its capacities, because a phone's keyboard covers the network. |
| **Residuals** | Types the new capacities. Each field starts at its current value. |

- The edges that can come next are dotted. They follow from the capacities that the player sees, right or wrong.
- Nothing is calculated or corrected for the player.
- Enter goes to the next field, and in the last one it checks the move.
- **Back** and **Next** keep what was typed. A new path asks before it clears it.

## When a move is wrong

- **Guided Mode** checks a move before it saves it. A wrong move opens the step to fix, with the reason on top and the cursor in the field. Both shake once.
- **Challenge Mode** saves the exact numbers, right or wrong. It looks and reads the same for both, so that nobody learns anything before the final answer. Only a number that isn't allowed shakes, such as one above 9,999.

Nothing shakes when the player asked their device for less motion.

## The final answer

**Submit solution** opens three more steps in the editor's place. The current move must be saved or cleared first.

1. Type the maximum flow.
2. Tap the nodes that S can still reach. S is always chosen. T can be chosen too, although that is wrong.
3. Tap the original edges of a minimum cut. Any minimum cut is right, not only the one next to S.

Nothing is suggested or added up. The answers stay while the player makes more moves, uses Undo, or looks back.

**Submit final answer** shows a summary first, and only **Submit** there has it checked: first the moves, then the flow, then the cut. A wrong answer names only the first part that is wrong, and leads to it. Everything typed stays.

## Your moves

The list has the original network and every saved move. It is under the editor on a computer, and behind **Moves** on a phone.

- **Undo** and **Redo** go one move back or on, with the exact numbers that the player typed.
- Undone moves stay in the list, marked **Undone**, until a new move is saved.
- A tap on a move shows the network as it was after it, and changes nothing. The editor waits with everything typed in it.
- **Continue from here** makes that move the current one. It asks first when typed numbers would be lost.
- After the end, the moves can still be opened, but not changed.

## Only in the playground

Everything is checked in the browser, and no move is sent to the server. There are no points and no other players.

- **New network** asks for a level and gets the network from the server, so it needs the backend. The current one stays until the new one is here, and also when none comes. The mode stays the same. A network that arrives after the window was closed is dropped.
- **The stopwatch** is optional. It remembers when it started, and not how far it is, so a refresh or a sleeping phone can't make it wrong. The right answer stops it, and every new try sets it back to 0:00. **Reset timer** does only that, and keeps the moves.
- **Start again** and changing the mode ask first when there is a move or an answer to lose. A time alone doesn't count.
- **After the right answer** the page shows the maximum flow, the number of moves, and the time, with the player's flow moving through the network. The player can try the same network again, get a new one, or [watch the replay](rounds.md#the-replay).

The network, moves, stopwatch and result are kept in the browser tab (`sessionStorage`), so they survive a refresh. A path, numbers or an answer still being typed do not. Zod checks what was kept, and a damaged practice starts over.

## The rules

What counts as a right move is written twice: in the backend, which decides in a real round, and in the browser, which decides in the playground. Both give the same answers in the same words.

The tests of both sides read the same examples, in `backend/src/test/resources/gameplay/rule-examples.json`. So change a rule or its sentence in both places and in that file. A change on one side only fails a test.

## In the code

In `frontend/src/features/gameplay/`, for both:

| File | What it does |
| --- | --- |
| `GameBoard.tsx`, `useBoard.ts` | The whole screen, and what the player is doing on it |
| `BoardFrame.tsx` | The bar, the sheet and the column |
| `move/`: `MoveEditor.tsx`, `useMove.ts` | The three steps of a move |
| `final-answer/`: `FinalAnswerEditor.tsx`, `useFinalAnswer.ts` | The three steps of the final answer |
| `move/`: `MoveList.tsx`, `MovePreview.tsx` | Your moves, and looking back. `EditorPlace` keeps the editor waiting meanwhile. |
| `rules/`: `moves.ts`, `finalAnswer.ts`, `attempt.ts` | The rules, as plain functions without React |
| `useKeyboardSpace.ts` | Keeps the sheet above a phone's keyboard |

Its other two folders have pages of their own: `board/` in [the board](board.md), and `replay/` in [the replay](rounds.md#the-replay).

`useMove` and `useFinalAnswer` don't know who checks what was typed. The page gives them a function for that: the playground's checks in the browser, and a real round's asks the server.

In `frontend/src/features/playground/`, only for the playground: `NewNetwork.tsx`, `stopwatch.ts`, `savedPractice.ts`, `PracticeResult.tsx`, and `network.ts` with the network that it opens with, which is also the start page's.
