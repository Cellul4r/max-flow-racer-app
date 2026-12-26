import type { RoundProgressResponse } from '@/api/generated/models'

/** Computes `serverTime - clientNow` in ms to align countdowns and timers with the backend clock. */
export function computeClockOffsetMs(serverTimeIso: string, nowMs = Date.now()): number {
  const serverMs = Date.parse(serverTimeIso)
  return Number.isNaN(serverMs) ? 0 : serverMs - nowMs
}

/** Whole seconds remaining until `targetIso`, adjusted by `clockOffsetMs`, never below 0. */
export function remainingSeconds(targetIso: string | undefined, clockOffsetMs: number, nowMs = Date.now()): number {
  if (!targetIso) return 0
  const targetMs = Date.parse(targetIso)
  if (Number.isNaN(targetMs)) return 0
  const serverNowMs = nowMs + clockOffsetMs
  return Math.max(0, Math.ceil((targetMs - serverNowMs) / 1000))
}

/** Formats seconds as `m:ss` (e.g. `125` → `'2:05'`). */
export function formatTimer(totalSeconds: number): string {
  const safe = Math.max(0, Math.floor(totalSeconds))
  const minutes = Math.floor(safe / 60)
  const seconds = safe % 60
  return `${minutes}:${String(seconds).padStart(2, '0')}`
}

/**
 * Where a started round is now. The API's state is as old as its response, and no event marks the
 * end of the countdown, so the page works that out from the round's times.
 */
export function roundPhase(
  round: Pick<RoundProgressResponse, 'state' | 'startedAt'>,
  clockOffsetMs: number,
  nowMs = Date.now(),
): RoundProgressResponse['state'] {
  if (round.state !== 'COUNTDOWN') return round.state
  return remainingSeconds(round.startedAt, clockOffsetMs, nowMs) > 0 ? 'COUNTDOWN' : 'ACTIVE'
}

/**
 * The seconds a started round shows: until its start while it counts down, then until its deadline.
 * A page's clock may be a moment behind (useNow), so this is never more than the whole countdown or
 * time limit; otherwise a countdown of 5 would begin with a 6.
 */
export function roundSecondsLeft(
  round: Pick<RoundProgressResponse, 'state' | 'timeLimitMinutes' | 'countdownStartedAt' | 'startedAt' | 'deadlineAt'>,
  clockOffsetMs: number,
  nowMs = Date.now(),
): number {
  if (roundPhase(round, clockOffsetMs, nowMs) !== 'COUNTDOWN') {
    return Math.min(round.timeLimitMinutes * 60, remainingSeconds(round.deadlineAt, clockOffsetMs, nowMs))
  }
  const left = remainingSeconds(round.startedAt, clockOffsetMs, nowMs)
  return round.countdownStartedAt ? Math.min(remainingSeconds(round.startedAt, 0, Date.parse(round.countdownStartedAt)), left) : left
}
