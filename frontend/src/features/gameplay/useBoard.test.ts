import { act, renderHook } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { startAttempt, submitMove } from './rules/attempt'
import type { Attempt } from './rules/attempt'
import { ruleExamples } from './rules/ruleExamples'
import { useBoard } from './useBoard'
import type { Outcome } from './useBoard'

const { graph, moves } = ruleExamples
const [S, two] = [1, 2]

function played(...names: string[]): Attempt {
  return names.reduce((attempt, name) => {
    const result = submitMove(attempt, moves[name])
    if ('problem' in result) throw new Error(result.problem.message)
    return result.attempt
  }, startAttempt(graph, 'CHALLENGE'))
}

/** A board whose answers come when the test says so, like the ones of a server. */
function open({ said }: { said?: string } = {}) {
  let answer: (outcome: Outcome) => void = () => {}
  const slowly = () => new Promise<Outcome>(resolve => { answer = resolve })
  const actions = {
    saveMove: vi.fn(slowly), undo: vi.fn(slowly), redo: vi.fn(slowly), continueFrom: vi.fn(slowly), restart: vi.fn(slowly), submitAnswer: vi.fn(slowly),
  }
  const { result } = renderHook(() => useBoard(played('S-2-T', 'S-3-T'), actions, said))
  return {
    actions,
    board: () => result.current,
    does: (action: (board: ReturnType<typeof useBoard>) => void) => act(() => action(result.current)),
    answers: (outcome: Outcome) => act(async () => answer(outcome)),
  }
}

beforeEach(() => { vi.useFakeTimers() })
afterEach(() => { vi.useRealTimers() })

describe('an answer that takes time', () => {
  it('goes on only after the answer', async () => {
    const { board, does, answers } = open()
    does(({ lookAt }) => lookAt(1))
    does(({ continueHere }) => continueHere())
    expect(board().viewed).toEqual({ step: 1 })
    expect(board().move.message).toBeNull()

    await answers(null)
    expect(board().viewed).toBeNull()
    expect(board().move.message).toEqual({ kind: 'done', text: "You're now at move 1." })
  })

  it('takes one action at a time, and no tap in between', async () => {
    const { actions, board, does, answers } = open()
    does(({ undo }) => undo())
    does(({ undo, redo, move, answer }) => {
      undo()
      redo()
      move.tapNode(S)
      void answer.submit()
    })
    expect(actions.undo).toHaveBeenCalledTimes(1)
    expect(actions.redo).not.toHaveBeenCalled()
    expect(actions.submitAnswer).not.toHaveBeenCalled()
    expect(board().move.path).toBeNull()

    await answers(null)
    does(({ move }) => move.tapNode(S))
    expect(board().move.path).toEqual([])
  })

  it('says so only when it takes more than a second', async () => {
    const { board, does, answers } = open()
    does(({ undo }) => undo())
    act(() => { vi.advanceTimersByTime(900) })
    expect(board().saving).toBe(false)
    act(() => { vi.advanceTimersByTime(200) })
    expect(board().saving).toBe(true)

    await answers(null)
    expect(board().saving).toBe(false)
  })

  it('tells the player why an action was refused, and keeps everything else', async () => {
    const { board, does, answers } = open()
    does(({ undo }) => undo())
    await answers({ message: 'This round has ended.' })

    expect(board().move.message).toEqual({ kind: 'problem', text: 'This round has ended.' })
    does(({ move }) => move.tapNode(S))
    expect(board().move.message).toBeNull()
  })
})

describe('Restart', () => {
  it('asks once, and then forgets everything that was entered', async () => {
    const { actions, board, does, answers } = open()
    does(({ answer }) => answer.open())
    does(({ answer }) => answer.form.setValue('flow', '4', { shouldDirty: true }))
    does(({ move }) => { move.tapNode(S) })
    does(({ move }) => { move.tapNode(two) })
    does(({ move }) => move.form.setValue('bottleneck', '2', { shouldDirty: true }))
    does(({ setMovesOpen }) => setMovesOpen(true))
    does(({ askToRestart }) => askToRestart())
    expect(board()).toMatchObject({ asksToRestart: true, movesOpen: false })
    does(({ keepMoves }) => keepMoves())
    expect(board().asksToRestart).toBe(false)
    expect(actions.restart).not.toHaveBeenCalled()

    does(({ askToRestart }) => askToRestart())
    does(({ restart }) => restart())
    expect(board()).toMatchObject({ asksToRestart: false, move: { asking: false } })
    await answers(null)

    expect(actions.restart).toHaveBeenCalledTimes(1)
    expect(board()).toMatchObject({ answer: { started: false, stage: null }, move: { path: null, message: { kind: 'done', text: "You're now at the start." } } })
  })
})

it('can begin with something to say', () => {
  const { board, does } = open({ said: 'This is your latest position.' })

  expect(board().move.message).toEqual({ kind: 'hint', text: 'This is your latest position.' })
  does(({ move }) => move.tapNode(S))
  expect(board().move.message).toBeNull()
})
