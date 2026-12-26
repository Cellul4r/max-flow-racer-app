import type { RoundProgressResponse } from '@/api/generated/models'
import { formatTimer, roundSecondsLeft } from '@/lib/serverClock'
import { useClock } from '@/lib/useNow'
import { cn } from '@/lib/utils'

/** The big screen's time changes its color then too. */
const LAST_MINUTE = 60
const LAST_SECONDS = 10

/** The time left in the round, on the server's clock (FR-042). */
export function RoundTimer({ round, clockOffsetMs }: { round: RoundProgressResponse; clockOffsetMs: number }) {
  const seconds = useClock(nowMs => roundSecondsLeft(round, clockOffsetMs, nowMs))
  return (
    <span role="timer" className={cn(seconds <= LAST_SECONDS ? 'text-destructive' : seconds <= LAST_MINUTE ? 'text-(--warning)' : null)}>
      {formatTimer(seconds)}
    </span>
  )
}
