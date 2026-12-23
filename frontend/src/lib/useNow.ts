import { useEffect, useState } from 'react'

/** The current time in ms, updated four times a second, for countdowns and timers. */
export function useNow(): number {
  const [nowMs, setNowMs] = useState(() => Date.now())
  useEffect(() => {
    const timer = window.setInterval(() => setNowMs(Date.now()), 250)
    return () => window.clearInterval(timer)
  }, [])
  return nowMs
}
