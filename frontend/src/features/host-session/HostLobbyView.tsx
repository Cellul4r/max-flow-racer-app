import { Fragment, useEffect, useState } from 'react'
import { Check, Copy, Lock, Play, Users, WifiOff } from 'lucide-react'
import { useQueryClient } from '@tanstack/react-query'
import { QRCodeSVG } from 'qrcode.react'
import {
  getGetGameSessionQueryKey,
  useStartRound,
} from '@/api/generated/live-sessions/live-sessions'
import type { ApiErrorResponse, GameSessionResponse, HostLobbyPlayerResponse, HostLobbyPlayerResponseAvatar } from '@/api/generated/models'
import { ApiError } from '@/api/http'
import type { LiveConnectionState } from '@/api/live'
import { PlayerAvatar } from '@/components/session/PlayerAvatar'
import { Button } from '@/components/ui/button'
import { formatJoinCode, joinAddressDisplay, joinLink, LOBBY_CAPACITY } from './format'
import { PlayerTile } from './PlayerTile'
import { RemovePlayerDialog } from './RemovePlayerDialog'
import { WaitingDots } from '@/components/session/WaitingDots'

const WAITING_AVATARS: HostLobbyPlayerResponseAvatar[] = ['CIRCLE', 'SQUARE', 'TRIANGLE', 'PENTAGON', 'STAR']

const WAITING_QUIPS = [
  'Squeezing past the bottleneck…',
  'Tell the back row to stop mewing and enter the PIN…',
  'Checking if anyone brought a 6-7 node…',
  'Warming up the augmenting paths…',
  'Keeping an eye out for sneaky backward edges…',
]

/**
 * Projector-readable host lobby (FR-027, FR-030, FR-032–FR-035, FR-094, FR-095).
 * Never displays any round graph, problem preview, score, or chat.
 */
export function HostLobbyView({
  session,
  players,
  liveStatus,
}: {
  session: GameSessionResponse
  players: HostLobbyPlayerResponse[]
  liveStatus: LiveConnectionState
}) {
  const queryClient = useQueryClient()
  const startRound = useStartRound()
  const [removing, setRemoving] = useState<HostLobbyPlayerResponse | null>(null)
  const [copied, setCopied] = useState(false)
  const [startError, setStartError] = useState<string | null>(null)
  const [quipIndex, setQuipIndex] = useState(0)

  useEffect(() => {
    if (players.length > 0) return
    const interval = window.setInterval(() => {
      setQuipIndex(prev => (prev + 1) % WAITING_QUIPS.length)
    }, 4_500)
    return () => window.clearInterval(interval)
  }, [players.length])

  const joinAddress = joinAddressDisplay()
  const formattedPin = formatJoinCode(session.joinCode)
  const disconnectedCount = players.filter(player => !player.connected).length
  const isFull = players.length >= LOBBY_CAPACITY
  const canStart = players.length > 0 && !startRound.isPending

  const copyPin = async () => {
    try {
      await navigator.clipboard.writeText(session.joinCode)
      setCopied(true)
      window.setTimeout(() => setCopied(false), 2000)
    } catch {
      // Clipboard may be unavailable in restricted contexts.
    }
  }

  const handleStart = async () => {
    setStartError(null)
    try {
      const updated = await startRound.mutateAsync({ sessionId: session.id, roundNumber: 1 })
      queryClient.setQueryData(getGetGameSessionQueryKey(session.id), updated)
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 409) {
        const message = (caught.body as ApiErrorResponse | undefined)?.message
        setStartError(message || 'Round 1 could not be started.')
        void queryClient.invalidateQueries({ queryKey: getGetGameSessionQueryKey(session.id) })
        return
      }
      setStartError("Round 1 couldn't be started. Try again.")
    }
  }

  return (
    <div className="flex min-h-[calc(100dvh-3.5rem)] flex-col sm:min-h-[calc(100dvh-4rem)]">
      <main className="mx-auto flex w-full max-w-[1440px] flex-1 flex-col gap-6 px-4 py-4 sm:gap-8 sm:px-6 sm:py-8">
        {/* Top projector join band */}
        <section
          aria-label="Join details"
          className="flex flex-col items-start justify-between gap-5 rounded-2xl border bg-card p-5 sm:grid sm:grid-cols-[minmax(0,1fr)_auto] sm:gap-x-8 sm:p-8 lg:px-10 xl:flex xl:flex-row xl:items-center"
        >
          <div className="grid gap-1">
            <p className="text-base font-medium text-muted-foreground sm:text-xl">Join the game at</p>
            <p className="text-2xl font-bold tracking-tight text-foreground break-all sm:text-4xl lg:text-5xl xl:text-4xl 2xl:text-5xl">
              {joinAddress}
            </p>
            <p className="text-sm text-muted-foreground sm:text-lg">on a phone or laptop</p>
          </div>

          {/* Dark on white in both themes: many cameras can't read an inverted code. */}
          <QRCodeSVG
            value={joinLink(session.joinCode)}
            role="img"
            title=""
            aria-label={`QR code to join with PIN ${session.joinCode}`}
            marginSize={4}
            bgColor="#ffffff"
            fgColor="#0f172a"
            className="order-last size-40 shrink-0 self-center rounded-xl border sm:order-none sm:row-span-2 sm:size-56 lg:size-64 xl:size-48"
          />

          <div className="flex flex-col items-start gap-2 xl:items-end">
            <p className="flex items-center gap-2 text-sm font-semibold text-muted-foreground sm:text-base">
              <span aria-hidden className="size-2.5 rounded-full bg-primary motion-safe:animate-pulse" />
              Game PIN
            </p>
            <p
              data-testid="game-pin"
              aria-label={`Game PIN ${session.joinCode.split('').join(' ')}`}
              className="text-5xl font-bold leading-none tracking-[0.08em] whitespace-nowrap text-foreground tabular-nums sm:text-7xl lg:text-8xl"
            >
              {formattedPin}
            </p>
            <div className="flex items-center gap-2 pt-1">
              <Button type="button" variant="outline" className="h-11 px-3.5" onClick={() => void copyPin()}>
                {copied ? <Check aria-hidden /> : <Copy aria-hidden />}
                {copied ? 'PIN copied' : 'Copy PIN'}
              </Button>
              {copied ? <span role="status" className="sr-only">PIN copied</span> : null}
            </div>
          </div>
        </section>

        {/* Roster header */}
        <section aria-labelledby="players-heading" className="flex flex-1 flex-col gap-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex flex-wrap items-center gap-x-5 gap-y-2">
              <h1 id="players-heading" aria-live="polite" className="flex items-center gap-2 text-xl font-semibold text-foreground tabular-nums sm:text-2xl">
                <Users aria-hidden className="size-5 text-primary sm:size-6" />
                {players.length} / {LOBBY_CAPACITY} players
              </h1>
              {disconnectedCount > 0 ? (
                <p className="flex items-center gap-1.5 text-sm font-medium text-muted-foreground tabular-nums sm:text-base">
                  <WifiOff aria-hidden className="size-4" />
                  {disconnectedCount} disconnected
                </p>
              ) : null}
              {isFull ? (
                <p className="flex items-center gap-1.5 rounded-lg border bg-accent px-3 py-1 text-sm font-semibold text-accent-foreground">
                  <Lock aria-hidden className="size-4" />
                  Game full · No more players can join.
                </p>
              ) : null}
            </div>
            {liveStatus === 'reconnecting' ? (
              <p role="status" className="text-sm text-muted-foreground">Reconnecting live updates…</p>
            ) : null}
          </div>

          {players.length === 0 ? (
            <div className="flex flex-1 flex-col items-center justify-center gap-5 rounded-2xl border bg-card px-4 py-10 text-center sm:px-6 sm:py-16">
              <div aria-hidden="true" className="flex items-center justify-center gap-1 sm:gap-2">
                {WAITING_AVATARS.map((avatar, index) => (
                  <Fragment key={avatar}>
                    {/* A little flow runs along an edge between each pair of waiting nodes. */}
                    {index > 0 ? (
                      <span className="relative h-0.5 w-3 rounded-full bg-border sm:w-10">
                        <span
                          className="absolute -top-0.5 left-0 size-1.5 rounded-full bg-primary opacity-0 motion-safe:animate-edge-flow"
                          style={{ animationDelay: `${index * 350}ms` }}
                        />
                      </span>
                    ) : null}
                    <div
                      className="motion-safe:animate-lobby-bob"
                      style={{ animationDelay: `${index * 160}ms` }}
                    >
                      <PlayerAvatar avatar={avatar} className="size-9 sm:size-16" />
                    </div>
                  </Fragment>
                ))}
              </div>
              <div className="grid gap-2">
                <p className="text-2xl font-semibold text-foreground sm:text-3xl">
                  Waiting for players
                  <WaitingDots />
                </p>
                <p
                  key={quipIndex}
                  className="text-sm text-muted-foreground motion-safe:animate-in motion-safe:fade-in motion-safe:slide-in-from-bottom-1 motion-safe:duration-500 sm:text-base"
                >
                  {WAITING_QUIPS[quipIndex]}
                </p>
              </div>
            </div>
          ) : (
            <ul
              aria-label="Players in lobby"
              className="grid grid-cols-1 gap-3 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5"
            >
              {players.map(player => (
                <PlayerTile
                  key={player.playerId}
                  player={player}
                  onRemove={() => setRemoving(player)}
                />
              ))}
            </ul>
          )}
        </section>
      </main>

      {/* Sticky bottom action bar */}
      <footer className="sticky bottom-0 z-10 border-t bg-card px-4 py-3 sm:px-6 sm:py-4">
        <div className="mx-auto flex w-full max-w-[1440px] flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="min-w-0">
            {startError ? (
              <p role="alert" className="text-sm font-medium text-destructive">{startError}</p>
            ) : (
              <p className="text-sm text-muted-foreground sm:text-base">
                {players.length === 0 ? (
                  <>Waiting for the first player<WaitingDots /></>
                ) : isFull ? 'Everyone is in. Start when you are ready.' : (
                  <>Waiting for more players<WaitingDots /></>
                )}
              </p>
            )}
          </div>
          <Button
            type="button"
            className="h-12 shrink-0 px-6 text-base"
            disabled={!canStart}
            onClick={() => void handleStart()}
          >
            <Play aria-hidden />
            {startRound.isPending ? 'Starting…' : 'Start round 1'}
          </Button>
        </div>
      </footer>

      {removing ? (
        <RemovePlayerDialog
          sessionId={session.id}
          player={removing}
          onClose={() => setRemoving(null)}
        />
      ) : null}
    </div>
  )
}
