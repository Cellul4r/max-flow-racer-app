import { describe, expect, it } from 'vitest'
import { activeMoves, currentSnapshot, moveToStep, redo, restart, snapshotAt, startAttempt, submitFinalAnswer, submitMove, undo, visibleHistory } from './attempt'
import type { Attempt, AttemptResult } from './attempt'
import { edgeKey, startingSnapshot } from './residual'
import { ruleExamples } from './ruleExamples'
import type { HistoryAction } from './ruleExamples'

const { graph, moves, histories } = ruleExamples

function perform(attempt: Attempt, action: HistoryAction): AttemptResult {
  if (action === 'undo') return undo(attempt)
  if (action === 'redo') return redo(attempt)
  if (action === 'restart') return restart(attempt)
  return 'submit' in action ? submitMove(attempt, moves[action.submit]) : moveToStep(attempt, action.goTo)
}

function accepted(result: AttemptResult): Attempt {
  if ('problem' in result) throw new Error(result.problem.message)
  return result.attempt
}

const play = (mode: Attempt['mode'], ...actions: HistoryAction[]) =>
  actions.reduce((attempt, action) => accepted(perform(attempt, action)), startAttempt(graph, mode))

describe('the move history', () => {
  it.each(histories)('$name', ({ mode, actions, refused, head, line, capacities = [] }) => {
    const before = play(mode, ...actions.slice(0, -1))
    const result = perform(before, actions.at(-1)!)

    const after = refused === null ? accepted(result) : before
    if (refused !== null) expect(result).toEqual({ problem: { message: refused } })
    expect(after.head).toBe(head)
    expect(visibleHistory(after).map(entry => entry.step)).toEqual(line)
    for (const id of capacities) expect(currentSnapshot(after)[edgeKey(id)]).toBe(id.capacity)
  })

  it('lists the moves as the player typed them, with the current and the undone ones', () => {
    const attempt = play('GUIDED', { submit: 'S-2-T' }, { submit: 'S-3-T' }, 'undo', { submit: 'S-3-T' }, 'undo')

    expect(visibleHistory(attempt)).toEqual([
      { number: 1, step: 1, move: moves['S-2-T'], current: true, undone: false },
      { number: 2, step: 3, move: moves['S-3-T'], current: false, undone: true },
    ])
    expect(activeMoves(attempt)).toEqual([moves['S-2-T']])
  })

  it('gives the network at any listed move, for looking back', () => {
    const attempt = play('CHALLENGE', { submit: 'S-2-T with a wrong number' }, { submit: 'S-3-T' })

    expect(snapshotAt(attempt, null)).toEqual(startingSnapshot(graph))
    expect(snapshotAt(attempt, 1)).toEqual({ ...startingSnapshot(graph), '1:FORWARD': 9, '1:BACKWARD': 2, '4:FORWARD': 0, '4:BACKWARD': 2 })
  })

  it('never changes an attempt in place, and counts every accepted action', () => {
    const first = play('GUIDED', { submit: 'S-2-T' })
    const copy = structuredClone(first)

    expect(accepted(undo(first)).revision).toBe(2)
    expect(first).toEqual(copy)
  })
})

describe('submitting a move', () => {
  it('refuses a wrong Guided move with the step to fix', () => {
    expect(submitMove(startAttempt(graph, 'GUIDED'), { ...moves['S-2-T'], bottleneck: 1 })).toEqual({
      problem: { step: 'BOTTLENECK', message: 'Bottleneck 1 is less than the smallest capacity on the path.' },
    })
  })

  it('checks against the numbers the player sees after earlier moves', () => {
    const attempt = play('GUIDED', { submit: 'S-2-T' })

    expect(submitMove(attempt, moves['S-2-T'])).toMatchObject({ problem: { step: 'PATH', message: 'Edge 2->T has no capacity left, so it cannot be on the path.' } })
  })
})

describe('submitting the final answer', () => {
  const answer = { flow: 5, sourceSide: [1], cutEdges: [1, 2] }
  const solved = () => play('GUIDED', { submit: 'S-2-T' }, { submit: 'S-3-T' }, { submit: 'S-2-3-T last' })

  it('finishes the attempt when it is right, and then nothing can change', () => {
    const finished = accepted(submitFinalAnswer(solved(), answer))

    expect(finished.status).toBe('VERIFIED_FINISHED')
    const refused = { problem: { message: 'This attempt is finished.' } }
    for (const action of ['undo', 'redo', 'restart', { goTo: 1 }, { submit: 'S-2-T' }] as HistoryAction[]) {
      expect(perform(finished, action)).toEqual(refused)
    }
    expect(submitFinalAnswer(finished, answer)).toEqual(refused)
  })

  it('names the part that is wrong and keeps the attempt open', () => {
    const attempt = solved()

    expect(submitFinalAnswer(attempt, { ...answer, cutEdges: [1] })).toEqual({ problem: { part: 'CUT', message: 'The cut is not a minimum cut.' } })
    expect(attempt.status).toBe('SOLVING')
  })

  it('leaves out the undone moves', () => {
    expect(submitFinalAnswer(accepted(undo(solved())), answer)).toMatchObject({ problem: { part: 'FLOW' } })
  })
})
