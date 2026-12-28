import { describe, expect, it } from 'vitest'
import type { FinalAnswerReplyResponse, MoveRequest, PlayerAttemptResponse } from '@/api/generated/models'
import { currentSnapshot, snapshotAt, visibleHistory } from '@/features/gameplay/rules/attempt'
import { ruleExamples } from '@/features/gameplay/rules/ruleExamples'
import { roundServer } from '@/test/roundServer'
import { afterAnswer, afterHistoryAction, afterMove, attemptFrom, moveProblem } from './roundAttempt'

const { graph, moves } = ruleExamples
const [first, second, third, wrong] = [moves['S-2-T'], moves['S-3-T'], moves['S-2-3-T last'], moves['S-2-T with a wrong number']]

/** A server where these actions were played: a move, or an endpoint's name with what it needs. */
function played(mode: 'GUIDED' | 'CHALLENGE', ...actions: (MoveRequest | string | [string, object])[]) {
  const server = roundServer({ graph, mode })
  for (const action of actions) {
    const [name, sent] = typeof action === 'string' ? [action, {}] : Array.isArray(action) ? action : ['moves', { move: action }]
    const reply = server.elsewhere(name, sent)
    if (reply.status !== 200) throw new Error(`${name}: ${JSON.stringify(reply.body)}`)
  }
  return server
}

/** The server's snapshot in the board's shape. */
const capacities = ({ snapshot }: PlayerAttemptResponse) =>
  Object.fromEntries(snapshot.map(({ edge, direction, capacity }) => [`${edge}:${direction}`, capacity]))

describe('attemptFrom', () => {
  it('starts with the original network before the first move', () => {
    const attempt = attemptFrom(played('GUIDED').view())

    expect(attempt).toMatchObject({ graph, mode: 'GUIDED', status: 'SOLVING', revision: 0, head: null, tail: null, steps: [] })
    expect(currentSnapshot(attempt)).toEqual({
      '1:FORWARD': 3, '1:BACKWARD': 0, '2:FORWARD': 2, '2:BACKWARD': 0, '3:FORWARD': 1, '3:BACKWARD': 0,
      '4:FORWARD': 2, '4:BACKWARD': 0, '5:FORWARD': 3, '5:BACKWARD': 0,
    })
  })

  it('brings back every listed move with its exact numbers, also the undone ones', () => {
    const view = played('GUIDED', first, second, third, 'undo', 'undo').view()
    const attempt = attemptFrom(view)

    expect(visibleHistory(attempt)).toEqual(view.history)
    expect(visibleHistory(attempt).map(({ step, current, undone }) => [step, current, undone])).toEqual([[1, true, false], [2, false, true], [3, false, true]])
    expect(currentSnapshot(attempt)).toEqual(capacities(view))
    expect(snapshotAt(attempt, 3)).toEqual(capacities(played('GUIDED', first, second, third).view()))
  })

  // The server keeps the removed moves, so the numbers of the listed ones have gaps.
  it('works with moves that were removed by a new one after Undo', () => {
    const view = played('GUIDED', first, second, 'undo', 'undo', second, first).view()
    const attempt = attemptFrom(view)

    expect(visibleHistory(attempt).map(({ number, step }) => [number, step])).toEqual([[1, 3], [2, 4]])
    expect(currentSnapshot(attempt)).toEqual(capacities(view))
    expect(snapshotAt(attempt, 3)).toMatchObject({ '2:FORWARD': 0, '1:FORWARD': 3 })
  })

  it('keeps a wrong Challenge number as the player typed it (FR-055)', () => {
    const attempt = attemptFrom(played('CHALLENGE', wrong).view())

    expect(currentSnapshot(attempt)['1:FORWARD']).toBe(9)
  })
})

describe('what a reply leads to', () => {
  /** The view after a reply has to be the one a reload would bring. */
  it.each<[string, Parameters<typeof played>[1][], string, object, 'GUIDED' | 'CHALLENGE']>([
    ['the first move', [], 'moves', { move: first }, 'GUIDED'],
    ['another move', [first], 'moves', { move: second }, 'GUIDED'],
    ['a wrong Challenge move', [second], 'moves', { move: wrong }, 'CHALLENGE'],
    ['a move that removes the undone ones', [first, second, 'undo', 'undo'], 'moves', { move: second }, 'GUIDED'],
    ['Undo', [first, second], 'undo', {}, 'GUIDED'],
    ['Undo of the first move', [first], 'undo', {}, 'GUIDED'],
    ['Redo', [first, second, 'undo', 'undo'], 'redo', {}, 'GUIDED'],
    ['going on from an earlier move', [first, second, third], 'move-to-step', { target: 1 }, 'GUIDED'],
    ['going on from the start', [first, second], 'move-to-step', { target: undefined }, 'GUIDED'],
    ['Restart', [first, second], 'restart', {}, 'CHALLENGE'],
  ])('shows %s like a reload would', (_, before, action, sent, mode) => {
    const server = played(mode, ...before)
    const known = server.view()
    const { body } = server.elsewhere(action, sent)

    const next = action === 'moves'
      ? afterMove(known, (sent as { move: MoveRequest }).move, body as never)
      : afterHistoryAction(known, body as never, action === 'restart')

    expect(next).toEqual(server.view())
  })

  it('counts a wrong final answer, and changes nothing else', () => {
    const server = played('CHALLENGE', first)
    const known = server.view()
    const { body } = server.elsewhere('final-answer', { flow: 1, sourceSide: [1], cutEdges: [] })

    expect(body).toMatchObject({ failure: 'FLOW', message: 'The flow is not maximum.' })
    expect(afterAnswer(known, body as FinalAnswerReplyResponse)).toEqual(server.view())
    expect(server.view()).toMatchObject({ incorrectFinalSubmissions: 1, status: 'SOLVING' })
  })

  it('is over after a right one, while only a reload brings the finish time', () => {
    const server = played('GUIDED', first, second, third)
    const known = server.view()
    const { body } = server.elsewhere('final-answer', { flow: 5, sourceSide: [1], cutEdges: [1, 2] })

    expect(afterAnswer(known, body as FinalAnswerReplyResponse)).toEqual({ ...server.view(), finishedAt: null })
    expect(server.view().finishedAt).toEqual(expect.any(String))
  })
})

describe('moveProblem', () => {
  const refusal = (mode: 'GUIDED' | 'CHALLENGE', move: MoveRequest) => {
    const server = played(mode)
    return moveProblem(attemptFrom(server.view()), move, server.elsewhere('moves', { move }).body as never)
  }

  it('leads to the field that is wrong in a Guided move', () => {
    expect(refusal('GUIDED', wrong)).toEqual({
      step: 'RESIDUALS', edge: { edge: 1, direction: 'FORWARD' }, message: 'Edge S->2 is on the path: subtract the bottleneck (2) from its capacity.',
    })
    expect(refusal('GUIDED', { ...first, bottleneck: 1 })).toEqual({
      step: 'BOTTLENECK', message: 'Bottleneck 1 is less than the smallest capacity on the path.',
    })
  })

  it('goes by the step and the sentence of the server when the browser has another idea', () => {
    const attempt = attemptFrom(played('GUIDED').view())
    const message = 'Edge 2->T is wrong.'

    expect(moveProblem(attempt, wrong, { message, errors: [{ field: 'move.edits', message }] })).toEqual({ step: 'RESIDUALS', message })
    expect(moveProblem(attempt, first, { message, errors: [{ field: 'move.path', message }] })).toEqual({ step: 'PATH', message })
  })

  // Only the server's own words, so nothing here could hint at the numbers (FR-075).
  it('never looks at the numbers of a Challenge move', () => {
    const attempt = attemptFrom(played('CHALLENGE').view())
    const message = 'Edge S->2 is on the path: subtract the bottleneck (2) from its capacity.'

    expect(moveProblem(attempt, wrong, { message })).toEqual({ message })
  })
})
