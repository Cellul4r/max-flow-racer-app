import type { Graph, HistoryEntryResponse, MoveRequest, PlayerAttemptResponseStatus } from '@/api/generated/models'
import { checkFinalAnswer } from './finalAnswer'
import type { FinalAnswer, FinalAnswerProblem } from './finalAnswer'
import { checkMove } from './moves'
import type { Mode, MoveProblem } from './moves'
import { startingSnapshot, withEdits } from './residual'
import type { Snapshot } from './residual'

/** A recorded move: its number, the move it follows (null is the start) and the numbers after it. */
type Step = { number: number; parent: number | null; move: MoveRequest; snapshot: Snapshot }

/**
 * One player's attempt at a network, with the backend's rules (PlayerAttempt, AttemptHistory).
 * head is the move the player is at, tail the last one listed; the moves between them are undone.
 * An attempt never changes: every action returns a new one.
 */
export type Attempt = {
  graph: Graph
  mode: Mode
  status: PlayerAttemptResponseStatus
  /** In a real round, after a reload, only the listed ones: the server keeps the others to itself. */
  steps: Step[]
  head: number | null
  tail: number | null
  /** Goes up with every accepted action. */
  revision: number
}

/** Why an action is refused: with the step to fix for a move, or the wrong part for a final answer. */
export type Problem = { message: string } & Partial<Omit<MoveProblem, 'message'> & Omit<FinalAnswerProblem, 'message'>>
export type AttemptResult = { attempt: Attempt } | { problem: Problem }

export function startAttempt(graph: Graph, mode: Mode): Attempt {
  return { graph, mode, status: 'SOLVING', steps: [], head: null, tail: null, revision: 0 }
}

/** The numbers after a listed move, exactly as the player typed them; null is the start. */
export function snapshotAt(attempt: Attempt, step: number | null): Snapshot {
  return step === null ? startingSnapshot(attempt.graph) : stepOf(attempt, step).snapshot
}

export function currentSnapshot(attempt: Attempt): Snapshot {
  return snapshotAt(attempt, attempt.head)
}

/** The listed moves from the start to the tail, in the shape the API lists them. */
export function visibleHistory(attempt: Attempt): HistoryEntryResponse[] {
  const steps = line(attempt)
  const current = steps.findIndex(step => step.number === attempt.head)
  return steps.map(({ number: step, move }, index) =>
    ({ number: index + 1, step, move, current: index === current, undone: index > current }))
}

/** The moves that count: the listed ones that are not undone. */
export function activeMoves(attempt: Attempt): MoveRequest[] {
  return visibleHistory(attempt).filter(entry => !entry.undone).map(entry => entry.move)
}

/** Records a move after the current one. Undone moves then leave the list for good (FR-073). */
export function submitMove(attempt: Attempt, move: MoveRequest): AttemptResult {
  return whileSolving(attempt, () => {
    const before = currentSnapshot(attempt)
    const problem = checkMove(attempt.graph, attempt.mode, before, move)
    if (problem) return { problem }
    const number = attempt.steps.length + 1
    const step = { number, parent: attempt.head, move, snapshot: withEdits(before, move.edits) }
    return changed(attempt, { steps: [...attempt.steps, step], head: number, tail: number })
  })
}

export function undo(attempt: Attempt): AttemptResult {
  return whileSolving(attempt, () => attempt.head === null
    ? refused('Nothing to undo.')
    : changed(attempt, { head: stepOf(attempt, attempt.head).parent }))
}

export function redo(attempt: Attempt): AttemptResult {
  return whileSolving(attempt, () => {
    const next = visibleHistory(attempt).find(entry => entry.undone)
    return next ? changed(attempt, { head: next.step }) : refused('Nothing to redo.')
  })
}

/** Continues from a listed move, or from the start (null). The moves after it stay listed as undone. */
export function moveToStep(attempt: Attempt, target: number | null): AttemptResult {
  return whileSolving(attempt, () => {
    if (target === attempt.head) return refused('You are already at that move.')
    if (target !== null && !line(attempt).some(step => step.number === target)) return refused('That move is not in your history.')
    return changed(attempt, { head: target })
  })
}

export function restart(attempt: Attempt): AttemptResult {
  return whileSolving(attempt, () => {
    if (attempt.mode !== 'CHALLENGE') return refused('Restart is only available in Challenge Mode.')
    return attempt.tail === null ? refused('Nothing to restart.') : changed(attempt, { head: null, tail: null })
  })
}

/** Finishes the attempt when the answer is right; otherwise says which part is wrong first. */
export function submitFinalAnswer(attempt: Attempt, answer: FinalAnswer): AttemptResult {
  return whileSolving(attempt, () => {
    const problem = checkFinalAnswer(attempt.graph, activeMoves(attempt), answer)
    return problem ? { problem } : changed(attempt, { status: 'VERIFIED_FINISHED' })
  })
}

function whileSolving(attempt: Attempt, action: () => AttemptResult): AttemptResult {
  return attempt.status === 'SOLVING' ? action() : refused('This attempt is finished.')
}

function changed(attempt: Attempt, change: Partial<Attempt>): AttemptResult {
  return { attempt: { ...attempt, ...change, revision: attempt.revision + 1 } }
}

function refused(message: string): AttemptResult {
  return { problem: { message } }
}

function stepOf(attempt: Attempt, number: number): Step {
  return attempt.steps.find(step => step.number === number)!
}

/** From the start to the tail, following each step back to the one before it. */
function line(attempt: Attempt): Step[] {
  const steps: Step[] = []
  for (let at = attempt.tail; at !== null; at = steps[0].parent) steps.unshift(stepOf(attempt, at))
  return steps
}
