import { act, renderHook } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { ReplayMove } from './replay'
import { useReplay } from './useReplay'

const lessMotion = vi.hoisted(() => ({ wanted: false }))
vi.mock('@/lib/reducedMotion', () => ({ prefersLessMotion: () => lessMotion.wanted }))

const edge = (id: number) => ({ edge: id, direction: 'FORWARD' as const, key: `${id}:FORWARD`, from: id, to: id + 1 })
const move = (length: number): ReplayMove =>
  ({ path: Array.from({ length }, (_, index) => edge(index + 1)), bottleneck: 1, before: {}, after: {}, changed: [], total: 1 })
const three = [move(2), move(3), move(2)]

const open = (moves = three) => {
  const { result } = renderHook(() => useReplay(moves))
  return {
    /** The move, how much of its path is lit, and whether its numbers are in. */
    shows: () => [result.current.frame.move, result.current.frame.lit, result.current.frame.saved],
    replay: () => result.current,
    press: (button: 'playOrPause' | 'previous' | 'next') => act(() => result.current[button]?.()),
  }
}
/** In small steps, because each picture sets the clock for the next one only once it is drawn. */
const after = (ms: number) => {
  for (let step = 0; step < ms / 20; step++) act(() => vi.advanceTimersByTime(20))
}
const THE_END = [null, 0, true]

beforeEach(() => vi.useFakeTimers())
afterEach(() => {
  vi.useRealTimers()
  lessMotion.wanted = false
})

describe('useReplay', () => {
  it('starts by itself, plays every move once and stays at the end', () => {
    const { shows, replay } = open()
    expect(shows()).toEqual([0, 0, false])
    expect(replay().playing).toBe(true)

    after(400)
    expect(shows()).toEqual([0, 1, false])
    after(800)
    expect(shows()).toEqual([0, 2, true])
    after(800)
    expect(shows()).toEqual([1, 0, false])
    after(4_100)
    expect(shows()).toEqual(THE_END)
    expect(replay().playing).toBe(false)
    after(10_000)
    expect(shows()).toEqual(THE_END)
  })

  it('stands still while it is paused, and goes on from there', () => {
    const { shows, replay, press } = open()
    after(400)
    press('playOrPause')
    after(10_000)
    expect(shows()).toEqual([0, 1, false])
    expect(replay().playing).toBe(false)

    press('playOrPause')
    after(400)
    expect(shows()).toEqual([0, 2, false])
  })

  it('stops at the whole next move, or the one before', () => {
    const { shows, replay, press } = open()
    after(400)
    press('next')
    expect(shows()).toEqual([1, 3, true])
    expect(replay().playing).toBe(false)
    after(10_000)
    expect(shows()).toEqual([1, 3, true])
    press('previous')
    expect(shows()).toEqual([0, 2, true])
  })

  it('has nothing before the first move or after the end', () => {
    const { shows, replay, press } = open()
    expect(replay().previous).toBeUndefined()
    for (let times = 0; times < 3; times++) press('next')
    expect(shows()).toEqual(THE_END)
    expect(replay().next).toBeUndefined()
    press('previous')
    expect(shows()).toEqual([2, 2, true])
  })

  it('goes on playing from the move the player stopped at, and from the start after the end', () => {
    const { shows, press } = open()
    press('next')
    press('playOrPause')
    after(800)
    expect(shows()).toEqual([2, 0, false])
    after(2_100)
    expect(shows()).toEqual(THE_END)

    press('playOrPause')
    expect(shows()).toEqual([0, 0, false])
    after(400)
    expect(shows()).toEqual([0, 1, false])
  })

  it('waits at the first move, whole, when the player wants less motion', () => {
    lessMotion.wanted = true
    const { shows, replay, press } = open()
    after(10_000)
    expect(shows()).toEqual([0, 2, true])
    expect(replay().playing).toBe(false)

    press('playOrPause')
    after(2_000)
    expect(shows()).toEqual([1, 3, true])
    press('next')
    expect(shows()).toEqual([2, 2, true])
  })
})
