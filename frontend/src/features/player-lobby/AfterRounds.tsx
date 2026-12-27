import { lazy, Suspense, useState } from 'react'
import type { ReactNode } from 'react'
import { Link } from 'react-router'
import type { PlayerLobbyResponse } from '@/api/generated/models'
import { CenteredMessage } from '@/components/session/CenteredMessage'
import { PlayerPage } from '@/components/session/PlayerPage'
import { Button } from '@/components/ui/button'
import { loadReplay } from '@/features/player-round/load'
import { OpeningNetwork } from '@/features/player-round/OpeningNetwork'
import { WatchReplay } from '@/features/player-round/WatchReplay'
import type { RoundReplay } from '@/features/player-round/WatchReplay'
import { RoundResults } from './RoundResults'

const ReplayBoard = lazy(() => loadReplay().then(module => ({ default: module.ReplayBoard })))

/**
 * Between two rounds, and once the game is over. An open replay takes the whole window. It belongs to
 * this page, so it goes with it when the next countdown starts.
 */
export function AfterRounds({ lobby, notices }: { lobby: PlayerLobbyResponse; notices: ReactNode }) {
  const [replay, setReplay] = useState<RoundReplay | null>(null)
  const [closed, setClosed] = useState<number | null>(null)
  const [revealedSessionId, setRevealedSessionId] = useState<number | null>(null)

  if (replay) {
    return (
      <Suspense fallback={<PlayerPage title={lobby.title} notices={notices}><OpeningNetwork /></PlayerPage>}>
        <ReplayBoard
          attempt={replay.attempt} longTitle={`Replay of round ${replay.roundNumber}`} notice={notices}
          onClose={() => {
            setClosed(replay.roundNumber)
            setReplay(null)
          }}
        />
      </Suspense>
    )
  }

  const over = lobby.state === 'FINISHED'
  const ended = lobby.rounds
    .filter(round => round.state === 'ENDED')
    .map(round => round.roundNumber)
    .toSorted((a, b) => a - b)
  const next = lobby.rounds.find(round => round.state === 'PENDING')
  // Between rounds there are only seconds, enough for the one that has just ended.
  const watch = <WatchReplay sessionId={lobby.sessionId} rounds={over ? ended : ended.slice(-1)} closed={closed} onWatch={setReplay} />
  const why = whyItEnded(lobby)

  if (over && ended.length === 0) {
    return (
      <PlayerPage title={lobby.title} notices={notices}>
        <CenteredMessage>
          <h1 className="text-3xl font-semibold tracking-tight">This game has ended</h1>
          <p className="text-base text-pretty text-muted-foreground">{why}</p>
          {watch}
          <Button asChild className="h-12 px-6 text-base"><Link to="/join">Join another game</Link></Button>
        </CenteredMessage>
      </PlayerPage>
    )
  }

  const latestRound = ended.at(-1) ?? Math.max(1, ...lobby.rounds.map(round => round.roundNumber))
  return (
    <PlayerPage title={lobby.title} notices={notices}>
      <RoundResults
        lobby={lobby}
        roundNumber={latestRound}
        nextRoundNumber={next?.roundNumber}
        showFinalResults={revealedSessionId === lobby.sessionId}
        onRevealFinalResults={() => setRevealedSessionId(lobby.sessionId)}
        watchReplay={watch}
        whyEnded={why}
      />
    </PlayerPage>
  )
}

function whyItEnded({ endReason, me }: PlayerLobbyResponse): string {
  const thanks = `Thanks for playing, ${me.nickname}.`
  switch (endReason) {
    case 'HOST_LEFT':
      return "The host didn't come back, so the game closed."
    case 'ENDED_BY_HOST':
      return `The host ended the game. ${thanks}`
    case 'OPEN_TOO_LONG':
      return 'This game was open for too long, so it closed.'
    default:
      return thanks
  }
}
