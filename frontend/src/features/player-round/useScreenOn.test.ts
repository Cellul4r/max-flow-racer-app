import { act, renderHook } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { useScreenOn } from './useScreenOn'

/** A browser's wake lock: it lets go of the screen by itself when the page is hidden. */
function browser({ refuses = false } = {}) {
  const held = new Set<object>()
  const request = vi.fn(async () => {
    if (refuses) throw new DOMException('Low battery', 'NotAllowedError')
    const lock = { release: async () => { held.delete(lock) } }
    held.add(lock)
    return lock
  })
  vi.stubGlobal('navigator', Object.assign(Object.create(navigator) as Navigator, { wakeLock: { request } }))
  const visibility = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible')
  return {
    held, request,
    show: (state: 'visible' | 'hidden') => act(async () => {
      if (state === 'hidden') held.clear()
      visibility.mockReturnValue(state)
      document.dispatchEvent(new Event('visibilitychange'))
    }),
  }
}

const open = async (on = true) => {
  const hook = renderHook((props: { on: boolean }) => useScreenOn(props.on), { initialProps: { on } })
  await act(async () => {})
  return { ...hook, turn: (next: boolean) => act(async () => hook.rerender({ on: next })) }
}

afterEach(() => {
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('useScreenOn', () => {
  it('keeps the screen on only while it is asked to', async () => {
    const { held } = browser()
    const { turn, unmount } = await open(false)
    expect(held.size).toBe(0)
    await turn(true)
    expect(held.size).toBe(1)
    await turn(false)
    expect(held.size).toBe(0)

    await turn(true)
    unmount()
    await act(async () => {})
    expect(held.size).toBe(0)
  })

  it('asks again when the player comes back to the page', async () => {
    const { held, request, show } = browser()
    await open()
    await show('hidden')
    expect(request).toHaveBeenCalledTimes(1)
    await show('visible')
    expect(held.size).toBe(1)
  })

  it('lets go of a lock that comes after the round is over', async () => {
    const { held } = browser()
    const { unmount } = renderHook(() => useScreenOn(true))
    unmount()
    await act(async () => {})
    expect(held.size).toBe(0)
  })

  it('leaves the screen alone where the browser refuses or has no such thing', async () => {
    browser({ refuses: true })
    await open()
    vi.unstubAllGlobals()
    await open()
  })
})
