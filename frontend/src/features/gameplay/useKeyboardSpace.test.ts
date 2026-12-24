import { act, renderHook } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { useKeyboardSpace } from './useKeyboardSpace'

// jsdom lays nothing out and has no visual viewport: the page is 664px high here.
function openPage(view: { height: number; offsetTop?: number; scale?: number }) {
  const viewport = Object.assign(new EventTarget(), { offsetTop: 0, scale: 1, ...view })
  vi.stubGlobal('visualViewport', viewport)
  vi.spyOn(document.documentElement, 'clientHeight', 'get').mockReturnValue(664)
  const { result } = renderHook(() => useKeyboardSpace())
  return { result, change: (next: Partial<typeof viewport>) => act(() => { Object.assign(viewport, next).dispatchEvent(new Event('resize')) }) }
}

describe('useKeyboardSpace', () => {
  afterEach(() => { vi.unstubAllGlobals(); vi.restoreAllMocks() })

  it('follows the keyboard, also when the browser scrolls the page behind it', () => {
    const { result, change } = openPage({ height: 664 })
    expect(result.current).toEqual({ above: 0, below: 0 })

    change({ height: 374 })
    expect(result.current).toEqual({ above: 0, below: 290 })
    change({ offsetTop: 120 })
    expect(result.current).toEqual({ above: 120, below: 170 })
    change({ height: 664 })
    expect(result.current).toEqual({ above: 0, below: 0 })
  })

  it("ignores the browser's own bars and a page the player zoomed", () => {
    expect(openPage({ height: 610, offsetTop: 24 }).result.current).toEqual({ above: 0, below: 0 })
    expect(openPage({ height: 332, scale: 2 }).result.current).toEqual({ above: 0, below: 0 })
  })
})
