import { Hourglass } from 'lucide-react'
import type { GameSessionResponse } from '@/api/generated/models'
import { formatTimer, remainingSeconds } from '@/lib/serverClock'
import { useNow } from '@/lib/useNow'
import { IDLE_LIMIT_HOURS } from '../format'

const WARNING_SECONDS = 10 * 60

/**
 * Warns the host shortly before the server closes a game in which no round has started for 8 hours.
 * Starting a round is all it takes to keep the game. Only for a host whose page is connected: the
 * connection banner has its own closing time.
 */
export function IdleClosingNotice({ session, clockOffsetMs }: { session: GameSessionResponse; clockOffsetMs: number }) {
  const secondsLeft = remainingSeconds(session.openUntil, clockOffsetMs, useNow())
  const closesAt = session.openUntil && secondsLeft <= WARNING_SECONDS
    ? new Date(Date.parse(session.openUntil) - clockOffsetMs).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' })
    : null
  const reason = `No round has started for almost ${IDLE_LIMIT_HOURS} hours.`

  return (
    <>
      {/* Always on the page and without the countdown, as in ConnectionBanner. */}
      <p role="status" className="sr-only">{closesAt ? `${reason} This game closes at ${closesAt}.` : null}</p>
      {closesAt ? (
        <div
          aria-hidden="true"
          data-testid="idle-closing-notice"
          className="sticky top-14 z-10 flex items-center justify-center gap-2 border-b bg-(--warning-surface) px-4 py-2.5 text-center text-sm font-medium text-(--warning) tabular-nums sm:top-16 sm:text-base"
        >
          <Hourglass className="size-4 shrink-0" />
          <p>
            {reason} <span className="inline-block">This game closes in {formatTimer(secondsLeft)}.</span>
          </p>
        </div>
      ) : null}
    </>
  )
}
