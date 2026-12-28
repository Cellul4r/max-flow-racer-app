import type { GameSessionResponse } from '@/api/generated/models'
import { formatTimer, remainingSeconds } from '@/lib/serverClock'
import { useNow } from '@/lib/useNow'
import { HOST_AWAY_LIMIT_MINUTES } from '../format'

/**
 * When the server closes the game if this host stays away (FR-109). For the connection banner only:
 * a host whose page is connected isn't away.
 */
export function HostClosingNotice({ session, clockOffsetMs, lostAt }: {
  session: GameSessionResponse
  clockOffsetMs: number
  lostAt: number | null
}) {
  const nowMs = useNow()
  const closesAtMs = closingTimeMs(session.closesAt, clockOffsetMs, lostAt)
  if (closesAtMs === null) return null

  const secondsLeft = Math.max(0, Math.ceil((closesAtMs - nowMs) / 1000))
  // The server never closes a game while a round is running.
  const roundRuns = session.rounds.some(round =>
    (round.state === 'COUNTDOWN' || round.state === 'ACTIVE') && remainingSeconds(round.deadlineAt, clockOffsetMs, nowMs) > 0)
  if (secondsLeft === 0 && !roundRuns) return 'The game may have closed.'
  return `${roundRuns ? 'The round keeps going. ' : ''}The game closes ${
    secondsLeft === 0 ? 'when it ends' : `in ${formatTimer(secondsLeft)}`} if the connection doesn't come back.`
}

/**
 * On this computer's clock. Without a connection the server often can't be asked, so the time is
 * worked out from the drop. The server notices a drop then or a little later, so an earlier
 * `closesAt` belongs to an absence that is over.
 */
function closingTimeMs(closesAt: string | undefined, clockOffsetMs: number, lostAt: number | null): number | null {
  const fromServer = closesAt ? Date.parse(closesAt) - clockOffsetMs : null
  if (lostAt === null) return fromServer
  return Math.max(lostAt + HOST_AWAY_LIMIT_MINUTES * 60_000, fromServer ?? 0)
}
