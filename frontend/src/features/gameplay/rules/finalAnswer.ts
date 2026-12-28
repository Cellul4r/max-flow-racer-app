import type { FinalAnswerReplyResponseFailure, FinalAnswerRequest, Graph, MoveRequest } from '@/api/generated/models'
import { checkMove } from './moves'
import { residualEdges, startingSnapshot, withEdits } from './residual'
import type { Snapshot } from './residual'

export type FinalAnswer = Pick<FinalAnswerRequest, 'flow' | 'sourceSide' | 'cutEdges'>

/** The first part that is wrong. It never says which move, node or edge (FR-075). */
export type FinalAnswerProblem = { part: FinalAnswerReplyResponseFailure; message: string }

/** Marks the moves, then the flow, then the cut, like the backend's FinalAnswerChecker. Null when all are right. */
export function checkFinalAnswer(graph: Graph, moves: MoveRequest[], answer: FinalAnswer): FinalAnswerProblem | null {
  let snapshot = startingSnapshot(graph)
  for (const move of moves) {
    if (checkMove(graph, 'GUIDED', snapshot, move)) return { part: 'MOVES', message: 'One of your moves is incorrect.' }
    snapshot = withEdits(snapshot, move.edits)
  }

  // Every number is right here, so the flow is maximum exactly when no path to T is left.
  const sent = moves.reduce((total, move) => total + move.bottleneck, 0)
  if (answer.flow !== sent || reachableFromSource(graph, snapshot).has(graph.sink)) {
    return { part: 'FLOW', message: 'The flow is not maximum.' }
  }
  return isMinimumCut(graph, answer) ? null : { part: 'CUT', message: 'The cut is not a minimum cut.' }
}

function reachableFromSource(graph: Graph, snapshot: Snapshot): Set<number> {
  const reached = new Set([graph.source])
  const edges = residualEdges(graph)
  // A set also visits what is added to it during the loop.
  for (const node of reached) {
    for (const edge of edges) if (edge.from === node && snapshot[edge.key] > 0) reached.add(edge.to)
  }
  return reached
}

/** Any cut whose capacity equals the maximum flow is a minimum cut, not only the one next to S. */
function isMinimumCut(graph: Graph, { flow, sourceSide, cutEdges }: FinalAnswer): boolean {
  const side = new Set(sourceSide)
  if (!side.has(graph.source) || side.has(graph.sink)) return false
  const leaving = graph.edges.filter(edge => side.has(edge.from) && !side.has(edge.to))
  const chosen = new Set(cutEdges)
  return chosen.size === leaving.length && leaving.every(edge => chosen.has(edge.id))
    && leaving.reduce((total, edge) => total + edge.capacity, 0) === flow
}
