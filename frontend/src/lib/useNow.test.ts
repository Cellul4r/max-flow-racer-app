import { act, renderHook } from '@testing-library/react'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { useClock } from './useNow'

beforeEach(() => { vi.useFakeTimers({ now: 0 }) })
afterEach(() => { vi.useRealTimers() })

it('renders again only when what it reads off the clock changes', () => {
  let renders = 0
  const { result } = renderHook(() => {
    renders += 1
    return useClock(nowMs => Math.floor(nowMs / 1000))
  })
  const before = renders
  act(() => { vi.advanceTimersByTime(750) })
  expect(renders).toBe(before)

  act(() => { vi.advanceTimersByTime(250) })
  expect(result.current).toBe(1)
  expect(renders).toBe(before + 1)
})
