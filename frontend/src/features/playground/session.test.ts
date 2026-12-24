import { describe, expect, it } from 'vitest'
import type { MoveRequest } from '@/api/generated/models'
import { currentSnapshot, visibleHistory } from '@/features/gameplay/attempt'
import { residualEdges, startingSnapshot } from '@/features/gameplay/residual'
import { easyGraph } from '@/test/networks'
import { network } from './network'
import { newSession, recordMove, undoMove } from './session'

const F = (edge: number) => ({ edge, direction: 'FORWARD' as const })
const B = (edge: number) => ({ edge, direction: 'BACKWARD' as const })
// S -> A -> C -> T on the playground's network, which can carry 4.
const right: MoveRequest = {
  path: [F(1), F(4), F(7)], bottleneck: 4,
  edits: [{ ...F(1), capacity: 4 }, { ...B(1), capacity: 4 }, { ...F(4), capacity: 1 }, { ...B(4), capacity: 4 }, { ...F(7), capacity: 0 }, { ...B(7), capacity: 4 }],
}
const picked = residualEdges(network).filter(edge => ['1:FORWARD', '4:FORWARD', '7:FORWARD'].includes(edge.key))
const withPath = (mode: 'GUIDED' | 'CHALLENGE') => ({ ...newSession(network, mode), started: true, path: picked })

describe('a practice session', () => {
  it('starts on the network it is given', () => {
    const { attempt } = newSession(easyGraph)

    expect(attempt).toMatchObject({ graph: easyGraph, mode: 'GUIDED' })
    expect(currentSnapshot(attempt)).toEqual(startingSnapshot(easyGraph))
  })

  it('records a move, says so, and is ready for the next path', () => {
    const session = recordMove(withPath('GUIDED'), right)

    expect(visibleHistory(session.attempt)).toHaveLength(1)
    expect(session).toMatchObject({ path: [], started: false, notice: { kind: 'success' } })
  })

  it('keeps the path after a wrong Guided move and points at the field to fix', () => {
    const wrong = recordMove(withPath('GUIDED'), { ...right, bottleneck: 5 })
    const unedited = recordMove(withPath('GUIDED'), { ...right, edits: right.edits.slice(1) })

    expect(wrong).toMatchObject({ path: picked, started: true, notice: { kind: 'error', text: 'Bottleneck 5 is more than Edge C->T can carry.', field: 'bottleneck' } })
    expect(unedited.notice).toEqual({ kind: 'error', text: 'Edge S->A is on the path: subtract the bottleneck (4) from its capacity.', field: '1:FORWARD' })
    expect(wrong.attempt.steps).toHaveLength(0)
  })

  it('answers a right and a wrong Challenge move with the same words', () => {
    const wrong = recordMove(withPath('CHALLENGE'), { ...right, bottleneck: 99 })

    expect(wrong.notice).toEqual(recordMove(withPath('CHALLENGE'), right).notice)
    expect(wrong.notice?.kind).toBe('info')
    expect(wrong.attempt.steps).toHaveLength(1)
  })

  it('undoes a move and drops the path being picked', () => {
    const recorded = recordMove(withPath('GUIDED'), right)
    const undone = undoMove({ ...recorded, started: true, path: picked.slice(0, 1) })

    expect(currentSnapshot(undone.attempt)).toEqual(currentSnapshot(newSession(network, 'GUIDED').attempt))
    expect(undone).toMatchObject({ path: [], started: false, notice: { kind: 'info' } })
  })
})
