import { lazy, Suspense } from 'react'
import type { ComponentProps } from 'react'
import type { RoundProgressResponse } from '@/api/generated/models'
import { CenteredMessage } from '@/components/session/CenteredMessage'
import { PlayerAvatar } from '@/components/session/PlayerAvatar'
import { PlayerPage } from '@/components/session/PlayerPage'
import { loadPlayerRound } from '@/features/player-round/load'
import { OpeningNetwork } from '@/features/player-round/OpeningNetwork'
import type PlayerRoundPage from '@/features/player-round/PlayerRound'
import { useScreenOn } from '@/features/player-round/useScreenOn'
import { roundPhase, roundSecondsLeft } from '@/lib/serverClock'
import { useClock } from '@/lib/useNow'

const PlayerRound = lazy(loadPlayerRound)

/** The countdown (FR-039), then the running round. */
export function RoundView(props: ComponentProps<typeof PlayerRoundPage>) {
  const { lobby, round, notices, clockOffsetMs } = props
  const countsDown = useClock(nowMs => roundPhase(round, clockOffsetMs, nowMs) === 'COUNTDOWN')
  if (countsDown) {
    return (
      <PlayerPage title={lobby.title} notices={notices}>
        <Countdown round={round} avatar={lobby.me.avatar} clockOffsetMs={clockOffsetMs} />
      </PlayerPage>
    )
  }
  return (
    <Suspense fallback={<PlayerPage title={lobby.title} notices={notices}><OpeningNetwork /></PlayerPage>}>
      <PlayerRound {...props} />
    </Suspense>
  )
}

function Countdown({ round, avatar, clockOffsetMs }: {
  round: RoundProgressResponse
  avatar: ComponentProps<typeof PlayerAvatar>['avatar']
  clockOffsetMs: number
}) {
  const seconds = useClock(nowMs => roundSecondsLeft(round, clockOffsetMs, nowMs))
  useScreenOn(true)
  return (
    <CenteredMessage>
      <PlayerAvatar avatar={avatar} className="size-20 rounded-2xl" />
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
