import type {
  ApiErrorResponse, AttemptReplyResponse, FinalAnswerReplyResponse, HistoryEntryResponse, MoveRequest, PlayerAttemptResponse,
} from '@/api/generated/models'
import { currentSnapshot } from '@/features/gameplay/rules/attempt'
import type { Attempt, Problem } from '@/features/gameplay/rules/attempt'
import { checkMove } from '@/features/gameplay/rules/moves'
import { startingSnapshot, withEdits } from '@/features/gameplay/rules/residual'

/** The board's attempt from the server's. The numbers after every listed move come from what the player typed (FR-055, FR-110). */
export function attemptFrom({ graph, mode, status, revision, head, history }: PlayerAttemptResponse): Attempt {
  const steps: Attempt['steps'] = []
  let snapshot = startingSnapshot(graph)
  for (const { step, move } of history) {
    snapshot = withEdits(snapshot, move.edits)
    steps.push({ number: step, parent: steps.at(-1)?.number ?? null, move, snapshot })
  }
  return { graph, mode, status, revision, steps, head: head ?? null, tail: steps.at(-1)?.number ?? null }
}

// What the server's reply to an action leads to. It is what reading the attempt again would bring, without another request.

/** Undone moves leave the list for good when a new move is saved (FR-073). */
export function afterMove(known: PlayerAttemptResponse, move: MoveRequest, reply: AttemptReplyResponse): PlayerAttemptResponse {
  const kept = known.history.filter(entry => !entry.undone)
  return { ...known, ...reply, history: at(reply.head, [...kept, { number: kept.length + 1, step: reply.head!, move, current: true, undone: false }]) }
}

/** After Undo, Redo and going on from another move. A restart empties the list. */
export function afterHistoryAction(known: PlayerAttemptResponse, reply: AttemptReplyResponse, restart = false): PlayerAttemptResponse {
  return { ...known, ...reply, history: restart ? [] : at(reply.head, known.history) }
}

/** The finish time is not in the reply, so after a right answer the attempt has to be read again. */
export function afterAnswer(known: PlayerAttemptResponse, { revision, status, failure }: FinalAnswerReplyResponse): PlayerAttemptResponse {
  return { ...known, revision, status, incorrectFinalSubmissions: known.incorrectFinalSubmissions + (failure ? 1 : 0) }
}

/** The same moves with another current one; everything after it is undone. */
function at(head: number | null | undefined, history: HistoryEntryResponse[]): HistoryEntryResponse[] {
  const current = history.findIndex(entry => entry.step === head)
  return history.map((entry, index) => ({ ...entry, current: index === current, undone: index > current }))
}

const STEPS: Record<string, Problem['step']> = { 'move.path': 'PATH', 'move.bottleneck': 'BOTTLENECK', 'move.edits': 'RESIDUALS' }

/**
 * Why the server refused a move, and where to fix it. The server names only the step, so in Guided Mode
 * the browser's copy of the rules finds the field, and only if it says exactly what the server says.
 */
export function moveProblem(attempt: Attempt, move: MoveRequest, { message, errors }: ApiErrorResponse): Problem {
  const step = errors?.map(({ field }) => STEPS[field]).find(Boolean)
  if (!step) return { message }
  const found = attempt.mode === 'GUIDED' ? checkMove(attempt.graph, attempt.mode, currentSnapshot(attempt), move) : null
  return found?.message === message ? found : { step, message }
}
