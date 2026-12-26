import { useEffect, useState, useSyncExternalStore } from 'react'

const TICK_MS = 250

/** The current time in ms, updated four times a second, for countdowns and timers. */
export function useNow(): number {
  const [nowMs, setNowMs] = useState(() => Date.now())
  useEffect(() => {
    const timer = window.setInterval(() => setNowMs(Date.now()), TICK_MS)
    return () => window.clearInterval(timer)
  }, [])
  return nowMs
}

/**
 * Something read off the clock, such as the whole seconds left. The component renders again only when
 * that changes, which matters where a whole network is drawn.
 */
export function useClock<T extends number | string | boolean>(read: (nowMs: number) => T): T {
  return useSyncExternalStore(everyTick, () => read(Date.now()))
}

function everyTick(tick: () => void) {
  const timer = window.setInterval(tick, TICK_MS)
  return () => window.clearInterval(timer)
}
