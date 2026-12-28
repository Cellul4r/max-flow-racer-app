import { snapshotAt, visibleHistory } from '../rules/attempt'
import type { Attempt } from '../rules/attempt'
import { movePath } from '../rules/path'
import type { ResidualEdge, Snapshot } from '../rules/residual'

/** A move as the player made it: nothing here says whether it was right. */
export type ReplayMove = {
  path: ResidualEdge[]
  bottleneck: number
  before: Snapshot
  after: Snapshot
  /** The edges that have another number after it. */
  changed: string[]
  /** What this move and the ones before it sent, added up from the bottlenecks the player typed. */
  total: number
}

/** One picture of a replay. */
export type Frame = {
  /** Its place in the list of moves, or null for the end, when the whole flow shows. */
  move: number | null
  /** How many edges of its path are lit so far. */
  lit: number
  /** The network has the numbers after the move. */
  saved: boolean
  /** How long the picture stays. The end stays for good. */
  ms: number | null
}

// A move takes 2 seconds: the path lights up, a moment to look at it, and then the new numbers.
const PATH_MS = 800
const LOOK_MS = 400
const NUMBERS_MS = 800

/** The moves that count, in order. Undone ones are left out. */
export function replayMoves(attempt: Attempt): ReplayMove[] {
  let total = 0
  let before = snapshotAt(attempt, null)
  return visibleHistory(attempt).filter(({ undone }) => !undone).map(({ step, move }) => {
    const after = snapshotAt(attempt, step)
    total += move.bottleneck
    const from = before
    before = after
    const changed = Object.keys(after).filter(key => after[key] !== from[key])
    return { path: movePath(attempt.graph, move), bottleneck: move.bottleneck, before: from, after, changed, total }
  })
}

/** All pictures in order. `still` leaves only the last one of each move, for players who want less motion. */
export function framesOf(moves: ReplayMove[], still = false): Frame[] {
  const pictures = moves.flatMap(({ path }, move): Frame[] => {
    const lit = path.length
    if (still) return [{ move, lit, saved: true, ms: PATH_MS + LOOK_MS + NUMBERS_MS }]
    return [
      ...path.map((_, index) => ({ move, lit: index, saved: false, ms: PATH_MS / lit })),
      { move, lit, saved: false, ms: LOOK_MS },
      { move, lit, saved: true, ms: NUMBERS_MS },
    ]
  })
  return [...pictures, { move: null, lit: 0, saved: true, ms: null }]
}
