import { act, renderHook } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { easyGraph } from '@/test/networks'
import { startAttempt } from '../rules/attempt'
import type { Attempt, Problem } from '../rules/attempt'
import type { FinalAnswer } from '../rules/finalAnswer'
import { useFinalAnswer } from './useFinalAnswer'

const [S, two, three, T] = [1, 2, 3, 5]
const FLOW_RANGE = 'The maximum flow must be a whole number from 0 to 9,999.'

/** A final answer that somebody else checks: `problem` is what they reply, null when it is right. */
function answerWith(problem: Problem | null = null, attempt: Attempt = startAttempt(easyGraph, 'GUIDED')) {
  const submit = vi.fn(async (sent: FinalAnswer) => { void sent; return problem })
  const { result } = renderHook(() => useFinalAnswer(attempt, submit))
  const does = (action: (answer: ReturnType<typeof useFinalAnswer>) => void) => act(() => action(result.current))
  const type = (text: string) => does(answer => answer.form.setValue('flow', text, { shouldDirty: true }))
  return {
    answer: () => result.current,
    submit, does, type,
    /** Opens it and fills in the first two parts. */
    toTheCut: (flow = '9', nodes = [two]) => {
      does(answer => answer.open())
      type(flow)
      does(answer => answer.next())
      for (const node of nodes) does(answer => answer.tapNode(node))
      does(answer => answer.next())
    },
    /** From the last part: opens the summary and agrees. */
    send: async () => {
      does(answer => answer.next())
      await act(() => result.current.submit())
    },
  }
}

describe('the three parts', () => {
  it('starts with only S chosen, and nothing typed', () => {
    const { answer, does } = answerWith()
    expect(answer().stage).toBeNull()

    does(each => each.open())

    expect(answer().stage).toBe('flow')
    expect(answer().form.getValues()).toEqual({ flow: '' })
    expect([answer().nodes, answer().edges]).toEqual([[S], []])
    expect(answer().started).toBe(false)
  })

  it('goes from the flow to the nodes to the cut, and back', () => {
    const { answer, does, toTheCut } = answerWith()
    toTheCut()
    expect(answer().stage).toBe('cut')

    does(each => each.back())
    expect(answer().stage).toBe('reachable')
    does(each => each.back())
    expect(answer().stage).toBe('flow')
  })

  it.each(['', '-1', '1.5', '10000', 'eleven'])('does not go on from the flow "%s"', text => {
    const { answer, does, type } = answerWith()
    does(each => each.open())
    type(text)

    does(each => each.next())
    expect(answer().stage).toBe('flow')
    expect(answer().problem).toEqual({ message: FLOW_RANGE })

    type('0')
    does(each => each.next())
    expect(answer().stage).toBe('reachable')
    expect(answer().problem).toBeNull()
  })

  it('chooses nodes only in their step, and never lets go of S', () => {
    const { answer, does, type } = answerWith()
    does(each => each.open())
    does(each => each.tapNode(two))
    expect(answer().nodes).toEqual([S])

    type('9')
    does(each => each.next())
    for (const node of [two, T, two, S]) does(each => each.tapNode(node))
    does(each => each.tapEdge(1))

    expect(answer().nodes).toEqual([S, T])
    expect(answer().edges).toEqual([])
  })

  it('chooses edges only in their step', () => {
    const { answer, does, toTheCut } = answerWith()
    toTheCut()
    for (const edge of [2, 5, 2]) does(each => each.tapEdge(edge))
    does(each => each.tapNode(three))

    expect(answer().edges).toEqual([5])
    expect(answer().nodes).toEqual([S, two])
  })

  it('keeps everything while the player goes back to their moves, until it is reset', () => {
    const { answer, does, toTheCut } = answerWith()
    toTheCut()
    does(each => each.tapEdge(5))

    does(each => each.close())
    expect(answer().stage).toBeNull()
    does(each => each.open())
    expect(answer().stage).toBe('flow')
    expect(answer().form.getValues()).toEqual({ flow: '9' })
    expect([answer().nodes, answer().edges]).toEqual([[S, two], [5]])
    expect(answer().started).toBe(true)

    does(each => each.reset())
    expect(answer().stage).toBeNull()
    expect(answer().form.getValues()).toEqual({ flow: '' })
    expect([answer().nodes, answer().edges]).toEqual([[S], []])
    expect(answer().started).toBe(false)
  })
})

describe('submitting', () => {
  it('sends nothing before the player agrees to the summary', async () => {
    const { answer, does, submit, toTheCut } = answerWith()
    toTheCut('011')
    does(each => each.tapEdge(5))

    does(each => each.next())
    expect(answer().asking).toBe(true)
    does(each => each.keepEditing())
    expect(answer().asking).toBe(false)
    expect(answer().stage).toBe('cut')
    expect(submit).not.toHaveBeenCalled()

    does(each => each.next())
    await act(() => answer().submit())
    expect(submit).toHaveBeenCalledExactlyOnceWith({ flow: 11, sourceSide: [S, two], cutEdges: [5] })
    expect(answer().asking).toBe(false)
  })

  it('closes after a right answer, and keeps it for the result', async () => {
    const { answer, does, send, toTheCut } = answerWith(null)
    toTheCut()
    does(each => each.tapEdge(5))
    await send()

    expect(answer().stage).toBeNull()
    expect(answer().problem).toBeNull()
    expect([answer().nodes, answer().edges]).toEqual([[S, two], [5]])
  })

  it.each([
    ['FLOW', 'The flow is not maximum.', 'flow'],
    ['CUT', 'The cut is not a minimum cut.', 'reachable'],
    ['MOVES', 'One of your moves is incorrect.', 'flow'],
  ] as const)('keeps everything after a wrong answer (%s), and "Edit answer" leads to the part to fix', async (part, message, stage) => {
    const { answer, does, send, toTheCut } = answerWith({ part, message })
    toTheCut()
    does(each => each.tapEdge(5))
    await send()
    expect(answer().stage).toBe('cut')
    expect(answer().problem).toEqual({ part, message })

    does(each => each.edit())
    expect(answer().stage).toBe(stage)
    expect(answer().problem).toBeNull()
    expect(answer().form.getValues()).toEqual({ flow: '9' })
    expect([answer().nodes, answer().edges]).toEqual([[S, two], [5]])
  })

  it('forgets the verdict once the player changes an edge, or goes back to their moves', async () => {
    const { answer, does, send, toTheCut } = answerWith({ part: 'CUT', message: 'The cut is not a minimum cut.' })
    toTheCut()
    await send()
    does(each => each.tapEdge(5))
    expect(answer().problem).toBeNull()
    expect(answer().stage).toBe('cut')

    await send()
    expect(answer().problem).not.toBeNull()
    does(each => each.close())
    does(each => each.open())
    expect(answer().problem).toBeNull()
  })

  it('changes nothing once the attempt is over', () => {
    const { answer, does } = answerWith(null, { ...startAttempt(easyGraph, 'GUIDED'), status: 'TIMEOUT' })
    does(each => each.open())
    expect(answer().stage).toBeNull()
  })
})
