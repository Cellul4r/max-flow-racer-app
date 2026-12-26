import type { Graph, MoveRequest, PlayerAttemptResponseMode } from '@/api/generated/models'
import { edgeKey, edgeName, nodeName, oppositeEdge, residualEdges, withEdits } from './residual'
import type { ResidualEdgeId, Snapshot } from './residual'

// The backend's move rules (gameplay/domain/validation) in the same order and words. Change a rule
// in both places and in rule-examples.json, which the tests of both read.

export type Mode = PlayerAttemptResponseMode
/** The names players see. */
export const MODES: Record<Mode, string> = { GUIDED: 'Guided', CHALLENGE: 'Challenge' }

/** Why a move is refused, and the step (and edge) to fix. */
export type MoveProblem = { step: 'PATH' | 'BOTTLENECK' | 'RESIDUALS'; edge?: ResidualEdgeId; message: string }

export const MAX_ENTERED_VALUE = 9_999
export const BOTTLENECK_RANGE = 'The bottleneck must be a whole number from 1 to 9,999.'

/** A typed number, or NaN for anything but digits: Number('') would be 0. */
export function typedNumber(text: string): number {
  return /^\d+$/.test(text) ? Number(text) : NaN
}

export function isBottleneck(value: number): boolean {
  return Number.isInteger(value) && value >= 1 && value <= MAX_ENTERED_VALUE
}

export function isCapacity(value: number): boolean {
  return Number.isInteger(value) && value >= 0 && value <= MAX_ENTERED_VALUE
}

export function capacityRange(graph: Graph, id: ResidualEdgeId): string {
  return `${edgeName(graph, id)} must be a whole number from 0 to 9,999.`
}

/** The first thing wrong with a move, or null. Challenge Mode checks only its form, so it never hints at the numbers (FR-075). */
export function checkMove(graph: Graph, mode: Mode, before: Snapshot, move: MoveRequest): MoveProblem | null {
  return checkForm(graph, move) ?? (mode === 'GUIDED' ? checkNumbers(graph, before, move) : null)
}

function checkForm(graph: Graph, move: MoveRequest): MoveProblem | null {
  const pathProblem = checkPathForm(graph, move)
  if (pathProblem) return { step: 'PATH', message: pathProblem }
  if (!isBottleneck(move.bottleneck)) return { step: 'BOTTLENECK', message: BOTTLENECK_RANGE }

  const outOfRange = move.edits.find(edit => !isCapacity(edit.capacity))
  if (outOfRange) return { step: 'RESIDUALS', message: capacityRange(graph, outOfRange) }
  const keys = move.edits.map(edgeKey)
  const repeated = move.edits.find((edit, index) => keys.indexOf(edgeKey(edit)) < index)
  if (repeated) return { step: 'RESIDUALS', message: `${edgeName(graph, repeated)} is edited more than once.` }
  return null
}

function checkPathForm(graph: Graph, move: MoveRequest): string | null {
  if (move.path.length === 0) return 'Select a path from S to T.'
  const edges = new Map(residualEdges(graph).map(edge => [edge.key, edge]))
  if ([...move.path, ...move.edits].some(id => !edges.has(edgeKey(id)))) {
    return 'The move uses an edge that is not part of this problem.'
  }

  const visited = [graph.source]
  for (const id of move.path) {
    const { from, to } = edges.get(edgeKey(id))!
    const current = visited.at(-1)!
    if (from !== current) {
      return visited.length === 1
        ? 'The path must start at S.'
        : `${edgeName(graph, id)} does not continue from ${nodeName(graph, current)}.`
    }
    if (visited.includes(to)) return `The path visits ${nodeName(graph, to)} more than once.`
    visited.push(to)
  }
  return visited.at(-1) === graph.sink ? null : 'The path must end at T.'
}

function checkNumbers(graph: Graph, before: Snapshot, move: MoveRequest): MoveProblem | null {
  return checkPathCapacity(graph, before, move) ?? checkBottleneck(graph, before, move) ?? checkEdits(graph, before, move)
}

function checkPathCapacity(graph: Graph, before: Snapshot, move: MoveRequest): MoveProblem | null {
  const empty = move.path.find(id => before[edgeKey(id)] <= 0)
  return empty
    ? { step: 'PATH', edge: empty, message: `${edgeName(graph, empty)} has no capacity left, so it cannot be on the path.` }
    : null
}

function checkBottleneck(graph: Graph, before: Snapshot, { path, bottleneck }: MoveRequest): MoveProblem | null {
  const tooSmallForIt = path.find(id => before[edgeKey(id)] < bottleneck)
  if (tooSmallForIt) {
    return { step: 'BOTTLENECK', edge: tooSmallForIt, message: `Bottleneck ${bottleneck} is more than ${edgeName(graph, tooSmallForIt)} can carry.` }
  }
  return bottleneck < Math.min(...path.map(id => before[edgeKey(id)]))
    ? { step: 'BOTTLENECK', message: `Bottleneck ${bottleneck} is less than the smallest capacity on the path.` }
    : null
}

function checkEdits(graph: Graph, before: Snapshot, { path, bottleneck, edits }: MoveRequest): MoveProblem | null {
  const after = withEdits(before, edits)
  const wrong = (edge: ResidualEdgeId, message: string): MoveProblem =>
    ({ step: 'RESIDUALS', edge, message: `${edgeName(graph, edge)} ${message}` })

  for (const id of path) {
    const opposite = oppositeEdge(id)
    if (after[edgeKey(id)] !== before[edgeKey(id)] - bottleneck) {
      return wrong(id, `is on the path: subtract the bottleneck (${bottleneck}) from its capacity.`)
    }
    if (after[edgeKey(opposite)] !== before[edgeKey(opposite)] + bottleneck) {
      return wrong(opposite, `is the ${opposite.direction.toLowerCase()} edge of a path edge: add the bottleneck (${bottleneck}) to its capacity.`)
    }
  }

  const onPath = new Set(path.map(id => id.edge))
  const changedOffPath = residualEdges(graph).find(({ edge, key }) => !onPath.has(edge) && after[key] !== before[key])
  return changedOffPath
    ? wrong({ edge: changedOffPath.edge, direction: changedOffPath.direction }, 'is not on the path: keep its capacity unchanged.')
    : null
}
