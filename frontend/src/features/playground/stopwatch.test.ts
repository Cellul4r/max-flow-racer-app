import { expect, it } from 'vitest'
import { elapsed, isUsed, started, stopped, unused } from './stopwatch'

const NOON = Date.parse('2026-12-25T12:00:00Z')

it('counts from its start to the moment it is asked', () => {
  const running = started(unused, NOON)
  expect(elapsed(running, NOON)).toBe(0)
  expect(elapsed(running, NOON + 65_000)).toBe(65_000)
})

it('keeps its time while it is stopped, and goes on from there', () => {
  const paused = stopped(started(unused, NOON), NOON + 10_000)
  expect(elapsed(paused, NOON + 60_000)).toBe(10_000)
  expect(elapsed(started(paused, NOON + 60_000), NOON + 65_000)).toBe(15_000)
})

it('is not changed by starting or stopping it twice', () => {
  const running = started(unused, NOON)
  expect(started(running, NOON + 5_000)).toEqual(running)
  const paused = stopped(running, NOON + 5_000)
  expect(stopped(paused, NOON + 9_000)).toEqual(paused)
})

it('knows whether the player has used it', () => {
  expect(isUsed(unused)).toBe(false)
  expect(isUsed(started(unused, NOON))).toBe(true)
  expect(isUsed(stopped(started(unused, NOON), NOON + 1_000))).toBe(true)
})

it('never goes below its time when the clock of the device is set back', () => {
  const running = started(stopped(started(unused, NOON), NOON + 10_000), NOON + 20_000)
  expect(elapsed(running, NOON - 3_600_000)).toBe(10_000)
})
