import { useEffect, useState } from 'react'
import { prefersLessMotion } from '@/lib/reducedMotion'

const STEP_DELAYS: Record<number, number[]> = {
  1: [1_400],
  2: [1_500, 4_000],
  3: [1_500, 4_200, 7_200],
}

export function podiumSeenKey(sessionId: number): string {
  return `mfr-podium-seen-${sessionId}`
}

export function hasSeenPodium(sessionId: number): boolean {
  try {
    return sessionStorage.getItem(podiumSeenKey(sessionId)) === '1'
  } catch {
    return false
  }
}

export function markPodiumSeen(sessionId: number) {
  try {
    sessionStorage.setItem(podiumSeenKey(sessionId), '1')
  } catch {
    // Storage may be blocked.
  }
}

/**
 * Reveals the podium's steps one by one (3rd, 2nd, 1st) within ~8 seconds. A refresh or reduced
 * motion skips straight to the finished podium.
 */
export function usePodiumReveal(sessionId: number, stepCount: number, ready: boolean): {
  revealedCount: number
  done: boolean
  wasSkipped: boolean
} {
  const [skipInitially] = useState(() => prefersLessMotion() || hasSeenPodium(sessionId))
  const [revealed, setRevealed] = useState(0)

  const skip = skipInitially || stepCount === 0
  const effectiveCount = !ready ? 0 : skip ? stepCount : Math.min(revealed, stepCount)
  const done = ready && effectiveCount >= stepCount

  useEffect(() => {
    if (!ready || skip || stepCount === 0) return
    const schedule = STEP_DELAYS[stepCount] ?? Array.from({ length: stepCount }, (_, i) => (i + 1) * 2_400)
    const timers = schedule.map((delay, index) =>
      window.setTimeout(() => {
        const next = index + 1
        setRevealed(next)
        if (next >= stepCount) markPodiumSeen(sessionId)
      }, delay),
    )
    return () => {
      for (const timer of timers) window.clearTimeout(timer)
    }
  }, [ready, sessionId, skip, stepCount])

  useEffect(() => {
    if (ready && skip && stepCount > 0) markPodiumSeen(sessionId)
  }, [ready, sessionId, skip, stepCount])

  return { revealedCount: effectiveCount, done, wasSkipped: skipInitially }
}
