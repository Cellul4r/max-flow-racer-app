import type { MoveRequest } from '@/api/generated/models'
import { startAttempt, submitMove, undo } from '@/features/gameplay/attempt'
import type { Attempt, Problem } from '@/features/gameplay/attempt'
import type { Mode } from '@/features/gameplay/moves'
import { edgeKey } from '@/features/gameplay/residual'
import type { ResidualEdge } from '@/features/gameplay/residual'
import { network } from './network'

export type Stage = 0 | 1 | 2
export type Notice = { kind: 'info' | 'success' | 'error'; text: string; field?: string }

/** The attempt, plus what is on screen but not recorded yet: the path being picked and the last message. */
export type Session = {
  attempt: Attempt
  path: ResidualEdge[]
  started: boolean
  notice: Notice | null
}

export function newSession(mode: Mode = 'GUIDED'): Session {
  return { attempt: startAttempt(network, mode), path: [], started: false, notice: null }
}

export function isFinished(session: Session): boolean {
  return session.attempt.status !== 'SOLVING'
}

export function recordMove(session: Session, move: MoveRequest): Session {
  const result = submitMove(session.attempt, move)
  if ('problem' in result) return { ...session, notice: errorNotice(result.problem) }
  return {
    attempt: result.attempt, path: [], started: false,
    notice: session.attempt.mode === 'GUIDED'
      ? { kind: 'success', text: 'Move checked and recorded locally. Your entered residual network is now displayed.' }
      : { kind: 'info', text: 'Draft recorded locally. Your moves will be checked with your final answer.' },
  }
}

export function undoMove(session: Session): Session {
  const result = undo(session.attempt)
  if ('problem' in result) return { ...session, notice: errorNotice(result.problem) }
  return { attempt: result.attempt, path: [], started: false,
    notice: { kind: 'info', text: 'Last move undone. The exact previous entered snapshot has been restored.' } }
}

/** A problem as a message, with the editor field it is about (a path has none). */
function errorNotice({ message, step, edge }: Problem): Notice {
  if (step === 'BOTTLENECK') return { kind: 'error', text: message, field: 'bottleneck' }
  return step === 'RESIDUALS' && edge ? { kind: 'error', text: message, field: edgeKey(edge) } : { kind: 'error', text: message }
}
