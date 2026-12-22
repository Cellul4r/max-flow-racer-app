import { useEffect, useState } from 'react'
import type { PlayerLobbyResponse, RoundProgressResponse } from '@/api/generated/models'
import { PlayerAvatar } from '@/components/session/PlayerAvatar'
import { formatTimer, remainingSeconds, roundPhase } from '@/lib/serverClock'
import { CenteredMessage } from './CenteredMessage'

/** The countdown (FR-039), then the running round. WEB-7 replaces the running part with the game. */
export function RoundView({ round, me, clockOffsetMs }: {
  round: RoundProgressResponse
  me: PlayerLobbyResponse['me']
  clockOffsetMs: number
}) {
  const [nowMs, setNowMs] = useState(() => Date.now())
  useEffect(() => {
    const timer = window.setInterval(() => setNowMs(Date.now()), 250)
    return () => window.clearInterval(timer)
  }, [])

  if (roundPhase(round, clockOffsetMs, nowMs) === 'COUNTDOWN') {
    const seconds = remainingSeconds(round.startedAt, clockOffsetMs, nowMs)
    return (
      <CenteredMessage>
        <PlayerAvatar avatar={me.avatar} className="size-20 rounded-2xl" />
        <h1 className="text-xl font-medium text-muted-foreground">Round {round.roundNumber} starts in</h1>
        <p
          key={seconds}
          role="timer"
          data-testid="round-countdown"
          className="text-[9rem] leading-none font-bold text-primary tabular-nums motion-safe:animate-tile-pop"
        >
          {seconds}
        </p>
      </CenteredMessage>
    )
  }
  return (
    <CenteredMessage>
      <h1 className="text-3xl font-semibold tracking-tight">Round {round.roundNumber} is running</h1>
      <p role="timer" className="text-7xl leading-none font-bold tabular-nums">
        {formatTimer(remainingSeconds(round.deadlineAt, clockOffsetMs, nowMs))}
      </p>
      <p className="text-base text-pretty text-muted-foreground">Playing the round on this page is coming soon.</p>
    </CenteredMessage>
  )
}
