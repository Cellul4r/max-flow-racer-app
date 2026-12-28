import { describe, expect, it } from 'vitest'
import { restart, startAttempt, submitMove, undo } from '../rules/attempt'
import type { Attempt, AttemptResult } from '../rules/attempt'
import { framesOf, replayMoves } from './replay'
import { startingSnapshot } from '../rules/residual'
import { ruleExamples } from '../rules/ruleExamples'

const { graph, moves } = ruleExamples

function accepted(result: AttemptResult): Attempt {
  if ('problem' in result) throw new Error(result.problem.message)
  return result.attempt
}

/** Each action is a move's name, 'undo' or 'restart'. */
const play = (mode: Attempt['mode'], ...actions: string[]) => actions.reduce(
  (attempt, action) => accepted(action === 'undo' ? undo(attempt) : action === 'restart' ? restart(attempt) : submitMove(attempt, moves[action])),
  startAttempt(graph, mode),
)

describe('the moves of a replay', () => {
  it('has each move with its path, the network before and after it, and the total so far', () => {
    const [first, second, third, ...more] = replayMoves(play('GUIDED', 'S-2-T', 'S-3-T', 'S-2-3-T last'))

    expect(first.before).toEqual(startingSnapshot(graph))
    expect(first.after).toEqual({ ...first.before, '1:FORWARD': 1, '1:BACKWARD': 2, '4:FORWARD': 0, '4:BACKWARD': 2 })
    expect(first.changed).toEqual(['1:FORWARD', '1:BACKWARD', '4:FORWARD', '4:BACKWARD'])
    expect(second.before).toEqual(first.after)
    expect(third.path.map(edge => edge.key)).toEqual(['1:FORWARD', '3:FORWARD', '5:FORWARD'])
    expect([first, second, third].map(({ bottleneck, total }) => [bottleneck, total])).toEqual([[2, 2], [2, 4], [1, 5]])
    expect(more).toEqual([])
  })

  it('leaves out undone moves, and those that a new one took the place of', () => {
    const attempt = play('GUIDED', 'S-2-T', 'undo', 'S-2-3-T first', 'S-3-2-T through a backward edge', 'undo')
    expect(replayMoves(attempt).map(({ path }) => path.map(edge => edge.key))).toEqual([['1:FORWARD', '3:FORWARD', '5:FORWARD']])
  })

  it('keeps wrong Challenge numbers as the player typed them', () => {
    const [first, second] = replayMoves(play('CHALLENGE', 'S-2-T with a wrong number', 'S-3-T'))
    expect(first.after['1:FORWARD']).toBe(9)
    expect(second.before['1:FORWARD']).toBe(9)
    expect(second.total).toBe(4)
  })

  it('is empty without a move, or once they are all gone', () => {
    expect(replayMoves(startAttempt(graph, 'GUIDED'))).toEqual([])
    expect(replayMoves(play('GUIDED', 'S-2-T', 'undo'))).toEqual([])
    expect(replayMoves(play('CHALLENGE', 'S-2-T', 'restart'))).toEqual([])
  })
})

describe('the pictures of a replay', () => {
  const played = replayMoves(play('CHALLENGE', 'S-2-T', 'S-2-3-T last'))

  it('lights the path up from S to T, then puts the numbers in, and ends without a move', () => {
    const frames = framesOf(played)

    expect(frames.filter(({ move }) => move === 0)).toEqual([
      { move: 0, lit: 0, saved: false, ms: 400 },
      { move: 0, lit: 1, saved: false, ms: 400 },
      { move: 0, lit: 2, saved: false, ms: 400 },
      { move: 0, lit: 2, saved: true, ms: 800 },
    ])
    expect(frames.filter(({ move }) => move === 1).map(({ lit, saved }) => [lit, saved])).toEqual([[0, false], [1, false], [2, false], [3, false], [3, true]])
    expect(frames.at(-1)).toEqual({ move: null, lit: 0, saved: true, ms: null })
  })

  it('takes 2 seconds for a move, however long its path is', () => {
    const frames = framesOf(played)
    for (const move of [0, 1]) {
      const time = frames.filter(frame => frame.move === move).reduce((sum, { ms }) => sum + ms!, 0)
      expect(time).toBeCloseTo(2_000)
    }
  })

  it('has one still picture for each move when the player wants less motion', () => {
    expect(framesOf(played, true)).toEqual([
      { move: 0, lit: 2, saved: true, ms: 2_000 },
      { move: 1, lit: 3, saved: true, ms: 2_000 },
      { move: null, lit: 0, saved: true, ms: null },
    ])
  })
})
