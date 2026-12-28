import { describe, expect, it } from 'vitest'
import { checkMove, typedNumber } from './moves'
import { startingSnapshot, withEdits } from './residual'
import { ruleExamples } from './ruleExamples'

const { graph, moves, moveExamples } = ruleExamples

describe('checking a move', () => {
  it.each(moveExamples)('$mode: $name', ({ mode, after, move, problem }) => {
    const before = after.reduce((snapshot, name) => withEdits(snapshot, moves[name].edits), startingSnapshot(graph))

    const found = checkMove(graph, mode, before, move)

    if (!problem) expect(found).toBeNull()
    else {
      const { step, edge, message } = problem
      expect(found).toEqual(edge ? { step, edge, message } : { step, message })
    }
  })

  it('refuses a number that is not whole', () => {
    expect(checkMove(graph, 'CHALLENGE', startingSnapshot(graph), { ...moves['S-2-T'], bottleneck: 1.5 }))
      .toEqual({ step: 'BOTTLENECK', message: 'The bottleneck must be a whole number from 1 to 9,999.' })
  })
})

describe('reading a typed number', () => {
  it('takes plain digits only, so anything else fails the range checks', () => {
    expect(typedNumber('007')).toBe(7)
    for (const text of ['', ' ', '-1', '1.5', '1e3', '0x10', 'four']) expect(typedNumber(text)).toBeNaN()
  })
})
