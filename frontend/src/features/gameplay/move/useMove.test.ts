import { act, renderHook } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import type { Graph, MoveRequest } from '@/api/generated/models'
import { easyGraph, graphFrom } from '@/test/networks'
import { startAttempt, submitMove } from '../rules/attempt'
import type { Attempt, Problem } from '../rules/attempt'
import type { Mode } from '../rules/moves'
import { useMove } from './useMove'

// S -> 2 -> 4 -> T carries 9, 7 and 9, so its bottleneck is 7.
const [S, two, three, four, T] = [1, 2, 3, 4, 5]
const right = { '1:FORWARD': '2', '1:BACKWARD': '7', '5:FORWARD': '0', '5:BACKWARD': '7', '4:FORWARD': '2', '4:BACKWARD': '7' }

/** Enters moves into an attempt that is checked in the browser, like the playground's. */
function enterMoves({ graph = easyGraph, mode = 'GUIDED' as Mode, attempt = startAttempt(graph, mode) } = {}) {
  const box = { attempt }
  const submit = vi.fn((move: MoveRequest): Problem | null => {
    const result = submitMove(box.attempt, move)
    if ('problem' in result) return result.problem
    box.attempt = result.attempt
    return null
  })
  const { result, rerender } = renderHook(() => useMove(box.attempt, submit))
  const tap = (...nodes: number[]) => nodes.forEach(node => act(() => result.current.tapNode(node)))
  const type = (bottleneck: string, capacities: Record<string, string> = {}) => act(() => {
    result.current.form.setValue('bottleneck', bottleneck, { shouldDirty: true })
    for (const [key, text] of Object.entries(capacities)) result.current.form.setValue(`capacities.${key}`, text, { shouldDirty: true })
  })
  return {
    move: () => result.current,
    path: () => result.current.path?.map(edge => edge.key) ?? null,
    typed: () => result.current.form.getValues(),
    submit, tap, type,
    next: () => act(() => result.current.next()),
    save: async () => { await act(() => result.current.save()); rerender() },
  }
}

describe('picking a path', () => {
  it('grows by a node or by the number on an edge, and starts at S', () => {
    const { move, path, tap } = enterMoves()
    expect(path()).toBeNull()

    tap(S, two)
    act(() => move().tapEdge('5:FORWARD'))

    expect(path()).toEqual(['1:FORWARD', '5:FORWARD'])
    expect(move().reachesSink).toBe(false)
    tap(T)
    expect(move().reachesSink).toBe(true)
  })

  it.each<[string, number[], number | string, string]>([
    ['a node before S', [], two, 'Every path starts at S.'],
    ['an edge before S', [], '1:FORWARD', 'Every path starts at S.'],
    ['a node no edge leads to', [S], T, 'No edge with capacity left goes from S to T.'],
    ['an edge that starts elsewhere', [S], '4:FORWARD', 'Choose an edge that starts at S and has capacity left.'],
    ['a node after T', [S, two, four, T], three, 'Your path already reaches T.'],
    ['an edge after T', [S, two, four, T], '2:FORWARD', 'Your path already reaches T.'],
  ])('explains %s, and keeps the path', (_, nodes, target, text) => {
    const { move, path, tap } = enterMoves()
    tap(...nodes)
    const before = path()

    act(() => typeof target === 'number' ? move().tapNode(target) : move().tapEdge(target))

    expect(path()).toEqual(before)
    expect(move().message).toEqual({ kind: 'problem', text })
  })

  it('drops a hint with the next good tap', () => {
    const { move, tap } = enterMoves()
    tap(two, S)

    expect(move().message).toBeNull()
  })

  it('takes a tapped node and everything after it off the path', () => {
    const { path, tap } = enterMoves()
    tap(S, two, four, T, four)
    expect(path()).toEqual(['1:FORWARD'])

    tap(S)
    expect(path()).toBeNull()
  })

  it('says so where the path cannot go on', () => {
    // S -> 2 leads nowhere, S -> 3 -> T does.
    const { move, tap } = enterMoves({ graph: graphFrom(4, [[1, 2, 1], [1, 3, 1], [3, 4, 1]]) })
    tap(S, two)

    expect(move().message).toEqual({ kind: 'hint', text: "You can't go on from 2. Tap 2 to take it back." })
  })

  it('asks for the number when two edges lead to the same node', () => {
    // 2 -> 3 and 3 -> 2: once something flows back, both lead from 2 to 3.
    const graph: Graph = graphFrom(4, [[1, 2, 5], [2, 3, 5], [3, 2, 5], [3, 4, 5]])
    const attempt: Attempt = {
      ...startAttempt(graph, 'CHALLENGE'), head: 1, tail: 1, revision: 1,
      steps: [{ number: 1, parent: null, move: { path: [], bottleneck: 1, edits: [] }, snapshot: { '1:FORWARD': 5, '2:FORWARD': 5, '3:BACKWARD': 2, '4:FORWARD': 5 } }],
    }
    const { move, path, tap } = enterMoves({ graph, attempt })
    tap(1, 2, 3)

    expect(path()).toEqual(['1:FORWARD'])
    expect(move().message).toEqual({ kind: 'problem', text: 'Two edges go from 2 to 3. Tap the number of the one you want.' })
  })

  it('stops once the attempt is over', () => {
    const { path, tap } = enterMoves({ attempt: { ...startAttempt(easyGraph, 'GUIDED'), status: 'VERIFIED_FINISHED' } })
    tap(S)

    expect(path()).toBeNull()
  })
})

describe('the steps of a move', () => {
  it('opens the bottleneck at T, and the residuals after an allowed bottleneck', () => {
    const { move, tap, type, next, typed } = enterMoves()
    tap(S, two, four)
    next()
    expect(move().step).toBe('path')

    tap(T)
    next()
    expect(move().step).toBe('bottleneck')
    next()
    expect(move()).toMatchObject({ step: 'bottleneck', message: { kind: 'problem', text: 'The bottleneck must be a whole number from 1 to 9,999.', field: 'bottleneck' } })

    type('7')
    next()
    expect(move()).toMatchObject({ step: 'residuals', message: null })
    // They start at the current capacities; the bottleneck changes none of them (FR-053).
    expect(typed().capacities).toEqual({ '1:FORWARD': '9', '1:BACKWARD': '0', '5:FORWARD': '7', '5:BACKWARD': '0', '4:FORWARD': '9', '4:BACKWARD': '0' })
  })

  it('keeps typed numbers on the way back and forth', () => {
    const { move, tap, type, next, typed } = enterMoves()
    tap(S, two, four, T)
    next()
    type('7')
    next()
    type('7', { '1:FORWARD': '2' })

    act(() => move().back())
    act(() => move().back())
    expect(move().step).toBe('path')
    next()
    next()

    expect(typed()).toMatchObject({ bottleneck: '7', capacities: { '1:FORWARD': '2', '5:FORWARD': '7' } })
  })

  it('asks before a new path clears typed numbers', () => {
    const { move, path, tap, type, next, typed } = enterMoves()
    tap(S, two, four, T)
    next()
    type('7')

    tap(four)
    expect(move().asking).toBe(true)
    expect(path()).toHaveLength(3)
    act(() => move().keepNumbers())
    expect(move()).toMatchObject({ asking: false, step: 'bottleneck' })
    expect(typed().bottleneck).toBe('7')

    tap(four)
    act(() => move().clearNumbers())
    expect(path()).toEqual(['1:FORWARD'])
    expect(move()).toMatchObject({ asking: false, step: 'path' })
    expect(typed().bottleneck).toBe('')
  })

  it('changes the path at once when nothing was typed', () => {
    const { move, path, tap, next } = enterMoves()
    tap(S, two, four, T)
    next()
    tap(four)

    expect(move()).toMatchObject({ asking: false, step: 'path' })
    expect(path()).toEqual(['1:FORWARD'])
  })
})

describe('saving a move', () => {
  function entered(mode: Mode, bottleneck: string, capacities: Record<string, string>) {
    const entry = enterMoves({ mode })
    entry.tap(S, two, four, T)
    entry.next()
    entry.type(bottleneck)
    entry.next()
    entry.type(bottleneck, capacities)
    return entry
  }

  it('sends the path, the bottleneck and only the changed capacities, then starts over', async () => {
    const { move, path, save, submit } = entered('GUIDED', '7', right)
    await save()

    expect(submit).toHaveBeenCalledExactlyOnceWith({
      path: [{ edge: 1, direction: 'FORWARD' }, { edge: 5, direction: 'FORWARD' }, { edge: 4, direction: 'FORWARD' }],
      bottleneck: 7,
      edits: [
        { edge: 1, direction: 'FORWARD', capacity: 2 }, { edge: 1, direction: 'BACKWARD', capacity: 7 },
        { edge: 5, direction: 'FORWARD', capacity: 0 }, { edge: 5, direction: 'BACKWARD', capacity: 7 },
        { edge: 4, direction: 'FORWARD', capacity: 2 }, { edge: 4, direction: 'BACKWARD', capacity: 7 },
      ],
    })
    expect(path()).toBeNull()
    expect(move()).toMatchObject({ step: 'path', message: { kind: 'done', text: 'Correct! Move 1 is saved.' } })
  })

  it('leads a wrong Guided move to the step to fix, with everything typed (FR-066)', async () => {
    const { move, path, save, typed } = entered('GUIDED', '8', { ...right, '1:FORWARD': '1' })
    await save()

    expect(move()).toMatchObject({ step: 'bottleneck', message: { kind: 'problem', text: 'Bottleneck 8 is more than Edge 2->4 can carry.', field: 'bottleneck' } })
    expect(path()).toHaveLength(3)
    expect(typed()).toEqual({ bottleneck: '8', capacities: { ...right, '1:FORWARD': '1' } })
  })

  it('names the wrong capacity', async () => {
    const { move, save } = entered('GUIDED', '7', { ...right, '5:BACKWARD': '6' })
    await save()

    expect(move()).toMatchObject({ step: 'residuals', message: { kind: 'problem', field: '5:BACKWARD' } })
  })

  it('refuses a number that is not allowed without sending it, the first one along the path', async () => {
    const { move, save, submit } = entered('CHALLENGE', '7', { ...right, '4:FORWARD': '', '5:BACKWARD': '10000' })
    await save()

    expect(submit).not.toHaveBeenCalled()
    expect(move()).toMatchObject({ step: 'residuals', message: { kind: 'problem', text: 'Edge 4->2 must be a whole number from 0 to 9,999.', field: '5:BACKWARD' } })
  })

  it('says the same about a right and a wrong Challenge move (FR-075)', async () => {
    const good = entered('CHALLENGE', '7', right)
    const wrong = entered('CHALLENGE', '99', { '1:FORWARD': '99' })
    await good.save()
    await wrong.save()

    expect(good.move().message).toEqual({ kind: 'done', text: 'Move saved. It will be checked with your final answer.' })
    expect(wrong.move().message).toEqual(good.move().message)
    expect(wrong.path()).toBeNull()
  })
})
