import type { Graph, PlayerAttemptResponse, ResidualCapacityResponse } from '@/api/generated/models'
import { currentSnapshot, moveToStep, redo, restart, startAttempt, submitFinalAnswer, submitMove, undo, visibleHistory } from '@/features/gameplay/rules/attempt'
import type { Attempt, AttemptResult, Problem } from '@/features/gameplay/rules/attempt'
import type { Mode } from '@/features/gameplay/rules/moves'
import type { Snapshot } from '@/features/gameplay/rules/residual'

type Reply = { status: number; body: object }
type Sent = { clientActionId: string; expectedRevision: number; expectedHead?: number | null } & Record<string, unknown>

/**
 * Answers like the backend's endpoints for a player's attempt (LS-5), for unit and browser tests.
 * Simulated: it checks with the browser's own copy of the rules, and keeps everything in memory.
 */
export function roundServer({ graph, mode = 'GUIDED', penalties = false }: { graph: Graph; mode?: Mode; penalties?: boolean }) {
  let attempt = startAttempt(graph, mode)
  let wrongAnswers = 0
  let finishedAt: string | null = null
  const receipts = new Map<string, { sent: string; body: object }>()

  const view = () => ({
    revision: attempt.revision, status: attempt.status, mode, graph,
    head: attempt.head, snapshot: capacities(currentSnapshot(attempt)), history: visibleHistory(attempt),
    incorrectFinalSubmissions: wrongAnswers, finishedAt, penaltiesEnabled: penalties,
    // The server writes null where the generated type says that a field may be missing.
  }) as unknown as PlayerAttemptResponse

  /** `action` is the last part of the endpoint's path, such as 'moves' or 'undo'. */
  function post(action: string, sent: Sent): Reply {
    const text = JSON.stringify([action, sent])
    const receipt = receipts.get(sent.clientActionId)
    if (receipt) return receipt.sent === text ? { status: 200, body: receipt.body } : refused(409, 'Something went wrong. Reload to continue.')
    if (attempt.status !== 'SOLVING') return refused(409, 'This attempt is finished.')
    const stale = sent.expectedRevision !== attempt.revision
      || ((action === 'moves' || action === 'final-answer') && (sent.expectedHead ?? null) !== attempt.head)
    if (stale) return refused(409, 'Your game has changed. Reload to continue.')

    const body = action === 'final-answer' ? mark(sent) : change(run(attempt, action, sent))
    if ('status' in body && typeof body.status === 'number') return body as Reply
    receipts.set(sent.clientActionId, { sent: text, body })
    return { status: 200, body }
  }

  function change(result: AttemptResult): object {
    if ('problem' in result) return refusal(result.problem)
    attempt = result.attempt
    return { revision: attempt.revision, head: attempt.head, snapshot: capacities(currentSnapshot(attempt)) }
  }

  function mark(sent: Sent): object {
    const { flow, sourceSide, cutEdges } = sent as unknown as { flow: number; sourceSide: number[]; cutEdges: number[] }
    const result = submitFinalAnswer(attempt, { flow, sourceSide, cutEdges })
    if ('attempt' in result) {
      attempt = result.attempt
      finishedAt = new Date().toISOString()
      return { revision: attempt.revision, status: attempt.status, failure: null, message: null }
    }
    attempt = { ...attempt, revision: attempt.revision + 1 }
    wrongAnswers += 1
    return { revision: attempt.revision, status: attempt.status, failure: result.problem.part, message: result.problem.message }
  }

  return {
    view, post,
    /** Plays an action as another tab of the same player would. */
    elsewhere: (action: string, sent: object = {}) =>
      post(action, { clientActionId: crypto.randomUUID(), expectedRevision: attempt.revision, expectedHead: attempt.head, ...sent }),
  }
}

function run(attempt: Attempt, action: string, sent: Sent): AttemptResult {
  switch (action) {
    case 'moves': return submitMove(attempt, sent.move as Parameters<typeof submitMove>[1])
    case 'undo': return undo(attempt)
    case 'redo': return redo(attempt)
    case 'restart': return restart(attempt)
    case 'move-to-step': return moveToStep(attempt, (sent.target as number | undefined) ?? null)
    default: throw new Error(`No such action: ${action}`)
  }
}

const FIELDS = { PATH: 'move.path', BOTTLENECK: 'move.bottleneck', RESIDUALS: 'move.edits' }

/** 400 with the editor's step for a wrong move, 409 for a history action that isn't possible. */
function refusal({ step, message }: Problem): Reply {
  return step ? { status: 400, body: { message, errors: [{ field: FIELDS[step], message }] } } : refused(409, message)
}

function refused(status: number, message: string): Reply {
  return { status, body: { message } }
}

function capacities(snapshot: Snapshot): ResidualCapacityResponse[] {
  return Object.entries(snapshot).map(([key, capacity]) => {
    const [edge, direction] = key.split(':')
    return { edge: Number(edge), direction: direction as 'FORWARD' | 'BACKWARD', capacity }
  })
}
