import type { ReactNode } from 'react'
import { RotateCw } from 'lucide-react'
import type { PlayerLobbyResponse, RoundProgressResponse } from '@/api/generated/models'
import { CenteredMessage } from '@/components/session/CenteredMessage'
import { PlayerPage } from '@/components/session/PlayerPage'
import { Button } from '@/components/ui/button'
import { roundSecondsLeft } from '@/lib/serverClock'
import { useClock } from '@/lib/useNow'
import { focusTitle } from './focusTitle'
import { OpeningNetwork } from './OpeningNetwork'
import { RoundBoard } from './RoundBoard'
import { RoundFinished } from './RoundFinished'
import { useRoundAttempt } from './useRoundAttempt'
import { useScreenOn } from './useScreenOn'

/** A round from the end of its countdown until the server says that it is over (FR-040 to FR-045). */
export default function PlayerRound({ lobby, round, connected, notices, clockOffsetMs }: {
  lobby: PlayerLobbyResponse
  round: RoundProgressResponse
  /** The live connection works. */
  connected: boolean
  /** Messages that every page of the game shows under its bar. */
  notices: ReactNode
  clockOffsetMs: number
}) {
  const { view, attempt, failed, readAgain, movedOn, actions } = useRoundAttempt({
    sessionId: lobby.sessionId, roundNumber: round.roundNumber, connected,
  })
  const over = useClock(nowMs => roundSecondsLeft(round, clockOffsetMs, nowMs) === 0)
  const finished = attempt !== undefined && attempt.status !== 'SOLVING'
  useScreenOn(!finished && !over)

  if (view && attempt && !finished && !over) {
    return (
      <RoundBoard
        // Whatever the player was entering here no longer fits after they went on somewhere else.
        key={movedOn}
        said={movedOn > 0 ? 'You played on in another tab. This is your latest position.' : undefined}
        round={round} rounds={lobby.rounds.length} view={view} attempt={attempt} actions={actions} notices={notices} clockOffsetMs={clockOffsetMs}
      />
    )
  }
  return (
    <PlayerPage title={lobby.title} notices={notices}>
      {finished ? <RoundFinished round={round} finishedAt={view!.finishedAt} me={lobby.me} clockOffsetMs={clockOffsetMs} />
        // The server ends the round within about a second.
        : over ? <CenteredMessage><h1 ref={focusTitle} tabIndex={-1} className="text-4xl font-semibold tracking-tight outline-none">Time&apos;s up!</h1></CenteredMessage>
          : failed ? (
            <CenteredMessage>
              <p role="alert" className="text-base font-medium text-destructive">Your network couldn&apos;t be loaded.</p>
              <Button variant="outline" className="h-11 px-4" onClick={readAgain}><RotateCw aria-hidden />Try again</Button>
            </CenteredMessage>
          ) : <OpeningNetwork />}
    </PlayerPage>
  )
}
