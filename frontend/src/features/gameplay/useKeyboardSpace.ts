import { useSyncExternalStore } from 'react'

/** A smaller difference than this is the browser's own bar, or a rounding, but no keyboard. */
const SMALLEST_KEYBOARD = 100

/**
 * How much of the page can't be seen while a phone's keyboard is open, in pixels: `below` is behind
 * the keyboard, and `above` is where the browser scrolled the page up to show the field. The page
 * itself keeps its size, in Safari as in Chrome.
 */
export function useKeyboardSpace() {
  const above = useSyncExternalStore(subscribe, () => read().above, () => 0)
  const below = useSyncExternalStore(subscribe, () => read().below, () => 0)
  return { above, below }
}

function read() {
  const view = window.visualViewport
  const hidden = view ? document.documentElement.clientHeight - view.height : 0
  // A page the player zoomed also shows only a part of itself. Some iPhones keep an old offset after the keyboard closes.
  if (!view || view.scale > 1.01 || hidden < SMALLEST_KEYBOARD) return { above: 0, below: 0 }
  const above = Math.round(view.offsetTop)
  return { above, below: Math.max(0, Math.round(hidden) - above) }
}

function subscribe(onChange: () => void) {
  const view = window.visualViewport
  view?.addEventListener('resize', onChange)
  view?.addEventListener('scroll', onChange)
  return () => {
    view?.removeEventListener('resize', onChange)
    view?.removeEventListener('scroll', onChange)
  }
}
