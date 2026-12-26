import { describe, expect, it } from 'vitest'
import { roundSecondsLeft } from './serverClock'

describe('roundSecondsLeft', () => {
  const round = {
    state: 'COUNTDOWN' as const,
    timeLimitMinutes: 10,
    countdownStartedAt: '2026-12-22T09:00:00Z',
    startedAt: '2026-12-22T09:00:05Z',
    deadlineAt: '2026-12-22T09:10:05Z',
  }
  const at = (time: string) => roundSecondsLeft(round, 0, Date.parse(time))

  it('counts down to the start, then to the deadline', () => {
    expect(at('2026-12-22T09:00:00Z')).toBe(5)
    expect(at('2026-12-22T09:00:04.500Z')).toBe(1)
    expect(at('2026-12-22T09:00:05Z')).toBe(600)
    expect(at('2026-12-22T09:10:04.500Z')).toBe(1)
    expect(at('2026-12-22T09:11:00Z')).toBe(0)
  })

  it('never shows more than the whole countdown or time limit while the page is a moment behind', () => {
    expect(at('2026-12-22T08:59:59.800Z')).toBe(5)
    expect(roundSecondsLeft({ ...round, state: 'ACTIVE' }, 0, Date.parse('2026-12-22T09:00:04.800Z'))).toBe(600)
  })
})
