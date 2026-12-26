import { useEffect } from 'react'
import { Hourglass, RotateCw } from 'lucide-react'
import { Link, Navigate } from 'react-router'
import type { PlayerLobbyResponse } from '@/api/generated/models'
import { CenteredMessage } from '@/components/session/CenteredMessage'
import { ConnectionBanner } from '@/components/session/ConnectionBanner'
import { PlayerPage } from '@/components/session/PlayerPage'
import { WaitingDots } from '@/components/session/WaitingDots'
import { Button } from '@/components/ui/button'
import { loadRoundEarly } from '@/features/player-round/load'
import { LeaveGame } from './LeaveGame'
import { RoundView } from './RoundView'
import { usePlayerLobbyLive, type PlayerLiveClientFactory } from './usePlayerLobbyLive'
import { WaitingRoom } from './WaitingRoom'

/** /lobby: the player's place in their game, found from the seat cookie, through every round, to the end of the game. */
export default function PlayerLobbyPage({ connectLive }: { connectLive?: PlayerLiveClientFactory }) {
  const { lobbyQuery, connection, status, leftGame, showLeft, openOtherGame, clockOffsetMs } = usePlayerLobbyLive(connectLive)
  const lobby = status === 'joinedAnother' ? undefined : lobbyQuery.data
  useEffect(loadRoundEarly, [])

  if (status === 'left') {
    return <Navigate to="/join" replace state={{ notice: `You left ${leftGame}.` }} />
  }
  if (status === 'noSeat') {
    return <Navigate to="/join" replace state={{ notice: "You're not in this game. Enter the game PIN to join." }} />
  }
  const playing = status === 'seated' && lobby && lobby.state !== 'FINISHED'
  const notices = playing ? (
    <>
      {lobby.closesAt ? <HostAwayNotice until={lobby.closesAt} inRound={lobby.state === 'IN_ROUND'} /> : null}
      <ConnectionBanner connection={connection} />
    </>
  ) : null

  const running = playing && lobby.state === 'IN_ROUND' ? lobby.rounds.find(({ state }) => state === 'COUNTDOWN' || state === 'ACTIVE') : undefined
  if (playing && running) {
    // A new round starts with nothing left of the one before.
    return <RoundView key={running.roundNumber} lobby={lobby} round={running} connected={connection.state === 'connected'} notices={notices} clockOffsetMs={clockOffsetMs} />
  }

  return (
    <PlayerPage title={lobby?.title} tools={playing && lobby.state === 'LOBBY' ? <LeaveGame onLeft={showLeft} /> : null} notices={notices}>
      {status === 'removed' ? (
        <CenteredMessage>
          <h1 className="text-2xl font-semibold text-balance">The host removed you from this game</h1>
          <Button asChild className="h-12 px-6 text-base"><Link to="/join">Join a game</Link></Button>
        </CenteredMessage>
      ) : status === 'joinedAnother' ? (
        <CenteredMessage>
          <h1 className="text-2xl font-semibold text-balance">You joined another game</h1>
          <Button className="h-12 px-6 text-base" onClick={openOtherGame}>Go to your game</Button>
        </CenteredMessage>
      ) : lobby ? (
        <Stage lobby={lobby} />
      ) : lobbyQuery.isError ? (
        <CenteredMessage>
          <p role="alert" className="text-base font-medium text-destructive">This game couldn&apos;t be loaded.</p>
          <Button variant="outline" className="h-11 px-4" disabled={lobbyQuery.isFetching} onClick={() => void lobbyQuery.refetch()}>
            <RotateCw aria-hidden />
            Try again
          </Button>
        </CenteredMessage>
      ) : (
        <CenteredMessage>
          <p role="status" className="text-muted-foreground">Finding your game<WaitingDots /></p>
        </CenteredMessage>
      )}
    </PlayerPage>
  )
}

/** Everything but a round that is on. */
function Stage({ lobby }: { lobby: PlayerLobbyResponse }) {
  if (lobby.state === 'LOBBY') return <WaitingRoom lobby={lobby} />
  if (lobby.state === 'FINISHED') {
    return (
      <CenteredMessage>
        <h1 className="text-3xl font-semibold tracking-tight">This game has ended</h1>
        <p className="text-base text-pretty text-muted-foreground">
          {whyItEnded(lobby)}
        </p>
        <Button asChild className="h-12 px-6 text-base"><Link to="/join">Join another game</Link></Button>
      </CenteredMessage>
    )
  }
  const ended = lobby.rounds.filter(round => round.state === 'ENDED').map(round => round.roundNumber)
  const next = lobby.rounds.find(round => round.state === 'PENDING')
  return (
    <CenteredMessage>
      <h1 className="text-3xl font-semibold tracking-tight">Round {Math.max(1, ...ended)} finished</h1>
      {next ? (
        <p className="text-base text-muted-foreground">Round {next.roundNumber} starts soon<WaitingDots /></p>
      ) : null}
    </CenteredMessage>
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

/** The server closes a game whose host stays away, but never cuts a running round short (FR-106, FR-109). */
function HostAwayNotice({ until, inRound }: { until: string; inRound: boolean }) {
  const time = new Date(until).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' })
  return (
    <p role="status" className="border-b bg-(--warning-surface) px-4 py-2.5 text-center text-sm font-medium text-balance text-(--warning)">
      <Hourglass aria-hidden className="mr-2 inline size-4 align-text-bottom" />
      {inRound
        ? 'Waiting for the host… Keep\u00a0playing, your round goes on.'
        : `Waiting for the host… The game ends at ${time} if they don't come back.`}
    </p>
  )
}
