import { useEffect, useEffectEvent, useState } from 'react'

/** Long enough to see the ranking change and read who was fastest. */
const SECONDS = 10

/**
 * Counts down to the next round and starts it once, at 0 (owner, 2026-12-23). The seconds stand
 * still while `running` is false.
 */
export function useAutoStart(running: boolean, start: () => void): number {
  const [secondsLeft, setSecondsLeft] = useState(SECONDS)
  const startRound = useEffectEvent(start)

  useEffect(() => {
    if (!running || secondsLeft === 0) return
    const timer = window.setTimeout(() => {
      setSecondsLeft(secondsLeft - 1)
      if (secondsLeft === 1) startRound()
    }, 1_000)
    return () => window.clearTimeout(timer)
  }, [running, secondsLeft])

  return secondsLeft
}
