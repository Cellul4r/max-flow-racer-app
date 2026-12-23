import { Hourglass, RotateCw } from 'lucide-react'
import { Link, Navigate } from 'react-router'
import type { PlayerLobbyResponse } from '@/api/generated/models'
import { BrandMark } from '@/components/layout/BrandLogo'
import { ThemeToggle } from '@/components/layout/ThemeToggle'
import { ConnectionBanner } from '@/components/session/ConnectionBanner'
import { WaitingDots } from '@/components/session/WaitingDots'
import { Button } from '@/components/ui/button'
import { CenteredMessage } from './CenteredMessage'
import { LeaveGame } from './LeaveGame'
import { RoundView } from './RoundView'
import { usePlayerLobbyLive, type PlayerLiveClientFactory } from './usePlayerLobbyLive'
import { WaitingRoom } from './WaitingRoom'

/** /lobby: the player's place in their game, found from the seat cookie, until rounds are played here (WEB-7). */
export default function PlayerLobbyPage({ connectLive }: { connectLive?: PlayerLiveClientFactory }) {
  const { lobbyQuery, connection, status, leftGame, showLeft, openOtherGame, clockOffsetMs } = usePlayerLobbyLive(connectLive)
  const lobby = status === 'joinedAnother' ? undefined : lobbyQuery.data

  if (status === 'left') {
    return <Navigate to="/join" replace state={{ notice: `You left ${leftGame}.` }} />
  }
  if (status === 'noSeat') {
    return <Navigate to="/join" replace state={{ notice: "You're not in this game. Enter the game PIN to join." }} />
  }
  const playing = status === 'seated' && lobby && lobby.state !== 'FINISHED'

  return (
    <div className="flex min-h-dvh flex-col">
      <title>{lobby ? `${lobby.title} · MaxFlow Racer` : 'Lobby · MaxFlow Racer'}</title>
      <header className="sticky top-0 z-20 flex h-14 items-center justify-between gap-3 border-b bg-card px-3 sm:h-16 sm:px-6">
        <div className="flex min-w-0 items-center gap-3">
          <BrandMark className="h-6 shrink-0 sm:h-8" />
          <p className="truncate text-sm font-semibold sm:text-base">{lobby?.title ?? 'MaxFlow Racer'}</p>
        </div>
        <div className="flex shrink-0 items-center gap-1">
          {playing && lobby.state === 'LOBBY' ? <LeaveGame onLeft={showLeft} /> : null}
          <ThemeToggle />
        </div>
      </header>
      {playing && lobby.closesAt ? <HostAwayNotice until={lobby.closesAt} inRound={lobby.state === 'IN_ROUND'} /> : null}
      {playing ? <ConnectionBanner connection={connection} /> : null}
      <main className="flex flex-1 flex-col">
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
          <Stage lobby={lobby} clockOffsetMs={clockOffsetMs} />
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
      </main>
    </div>
  )
}

function Stage({ lobby, clockOffsetMs }: { lobby: PlayerLobbyResponse; clockOffsetMs: number }) {
  const running = lobby.rounds.find(round => round.state === 'COUNTDOWN' || round.state === 'ACTIVE')
  if (lobby.state === 'LOBBY') return <WaitingRoom lobby={lobby} />
  if (lobby.state === 'IN_ROUND' && running) return <RoundView round={running} me={lobby.me} clockOffsetMs={clockOffsetMs} />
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
        <p className="text-base text-muted-foreground">Waiting for the host to start round {next.roundNumber}<WaitingDots /></p>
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
    <p role="status" className="flex items-center justify-center gap-2 border-b bg-(--warning-surface) px-4 py-2.5 text-center text-sm font-medium text-(--warning)">
      <Hourglass aria-hidden className="size-4 shrink-0" />
      <span>
        {inRound
          ? 'Waiting for the host… Keep playing, your round goes on.'
          : `Waiting for the host… The game ends at ${time} if they don't come back.`}
      </span>
    </p>
  )
}
