import type { PlayerLobbyResponse, RoundProgressResponse } from '@/api/generated/models'
import { CenteredMessage } from '@/components/session/CenteredMessage'
import { PlayerAvatar } from '@/components/session/PlayerAvatar'
import { formatTimer, roundSecondsLeft } from '@/lib/serverClock'
import { useClock } from '@/lib/useNow'
import { focusTitle } from './focusTitle'

/** After the right answer, until the round ends. The network is gone, so that nobody can copy it. */
export function RoundFinished({ round, finishedAt, me, clockOffsetMs }: {
  round: RoundProgressResponse
  /** From the server, a moment after the answer. */
  finishedAt: string | undefined
  me: PlayerLobbyResponse['me']
  clockOffsetMs: number
}) {
  const secondsLeft = useClock(nowMs => roundSecondsLeft(round, clockOffsetMs, nowMs))
  return (
    <CenteredMessage>
      <PlayerAvatar avatar={me.avatar} className="size-24 rounded-2xl" />
      <h1 ref={focusTitle} tabIndex={-1} className="text-3xl font-semibold tracking-tight outline-none">You finished!</h1>
      <p>
        {/* Its line is kept until the time is there, so nothing jumps. */}
        <strong className="block h-24 text-8xl leading-none font-bold tracking-tight text-primary tabular-nums">
          {finishedAt ? (
            <span className="inline-block motion-safe:animate-tile-pop">
              {formatTimer((Date.parse(finishedAt) - Date.parse(round.startedAt!)) / 1000)}
            </span>
          ) : null}
        </strong>
        <span className="mt-1 block text-base text-muted-foreground">Your time</span>
      </p>
      <p className="text-base text-muted-foreground tabular-nums">Round ends in {formatTimer(secondsLeft)}</p>
    </CenteredMessage>
  )
}
