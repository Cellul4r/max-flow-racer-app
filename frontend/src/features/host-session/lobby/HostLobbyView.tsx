import { Fragment, useEffect, useState } from 'react'
import { Check, Copy, Lock, Maximize2, Play, Users, WifiOff } from 'lucide-react'
import { QRCodeSVG } from 'qrcode.react'
import type { GameSessionResponse, HostLobbyPlayerResponse, HostLobbyPlayerResponseAvatar, SessionRoundResponse } from '@/api/generated/models'
import { PlayerAvatar } from '@/components/session/PlayerAvatar'
import { WaitingDots } from '@/components/session/WaitingDots'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from '@/components/ui/dialog'
import { cn } from '@/lib/utils'
import { formatJoinCode, joinAddressDisplay, joinLink, LOBBY_CAPACITY } from '../format'
import { PlayerTile } from './PlayerTile'
import { RemovePlayerDialog } from './RemovePlayerDialog'
import { useStartNextRound } from '../useStartNextRound'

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
  firstRound,
}: {
  session: GameSessionResponse
  players: HostLobbyPlayerResponse[]
  firstRound: SessionRoundResponse
}) {
  const { start, starting, error } = useStartNextRound(session.id, firstRound)
  const [removing, setRemoving] = useState<HostLobbyPlayerResponse | null>(null)
  const [copied, setCopied] = useState(false)
  const [quipIndex, setQuipIndex] = useState(0)

  useEffect(() => {
    const interval = window.setInterval(() => {
      setQuipIndex(prev => (prev + 1) % WAITING_QUIPS.length)
    }, 4_500)
    return () => window.clearInterval(interval)
  }, [])

  const joinAddress = joinAddressDisplay()
  const formattedPin = formatJoinCode(session.joinCode)
  const disconnectedCount = players.filter(player => !player.connected).length
  const isFull = players.length >= LOBBY_CAPACITY
  const capacityShare = Math.min(1, players.length / LOBBY_CAPACITY)

  const copyPin = async () => {
    try {
      await navigator.clipboard.writeText(session.joinCode)
      setCopied(true)
      window.setTimeout(() => setCopied(false), 2000)
    } catch {
      // Clipboard may be unavailable in restricted contexts.
    }
  }

  return (
    <div className="lobby-grid flex min-h-[calc(100dvh-3.5rem)] flex-col sm:min-h-[calc(100dvh-4rem)]">
      <main className="mx-auto flex w-full max-w-[1440px] flex-1 flex-col gap-6 px-4 py-4 sm:gap-8 sm:px-6 sm:py-8">
        {/* Top projector join band */}
        <section
          aria-label="Join details"
          className="flex flex-col items-start justify-between gap-5 rounded-2xl border bg-card p-5 shadow-[0_12px_32px_-16px_var(--shadow-dialog)] sm:grid sm:grid-cols-[minmax(0,1fr)_auto] sm:gap-x-8 sm:p-8 lg:px-10 xl:flex xl:flex-row xl:items-center"
        >
          <div className="grid gap-1">
            <p className="text-base font-medium text-muted-foreground sm:text-xl">Join the game at</p>
            <p className="text-2xl font-bold tracking-tight text-foreground break-all sm:text-4xl lg:text-5xl xl:text-4xl 2xl:text-5xl">
              {joinAddress}
            </p>
            <p className="text-sm text-muted-foreground sm:text-lg">on a phone or laptop</p>
          </div>

          {/* Dark on white in both themes: many cameras can't read an inverted code. Clickable to enlarge on a projector. */}
          <Dialog>
            <DialogTrigger asChild>
              <button
                type="button"
                aria-label="Enlarge QR code"
                className="relative order-last flex shrink-0 cursor-pointer flex-col items-center gap-1.5 self-center rounded-2xl border bg-white p-2.5 text-[#475569] shadow-sm transition-[border-color,box-shadow,transform] hover:border-primary hover:shadow-md active:scale-[0.98] focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50 sm:order-none sm:row-span-2"
              >
                <span aria-hidden className="pointer-events-none absolute top-1.5 left-1.5 size-3 rounded-tl-md border-t-2 border-l-2 border-primary" />
                <span aria-hidden className="pointer-events-none absolute top-1.5 right-1.5 size-3 rounded-tr-md border-t-2 border-r-2 border-primary" />
                <span aria-hidden className="pointer-events-none absolute bottom-1.5 left-1.5 size-3 rounded-bl-md border-b-2 border-l-2 border-primary" />
                <span aria-hidden className="pointer-events-none absolute right-1.5 bottom-1.5 size-3 rounded-br-md border-r-2 border-b-2 border-primary" />
                <QRCodeSVG
                  value={joinLink(session.joinCode)}
                  role="img"
                  title=""
                  aria-label={`QR code to join with PIN ${session.joinCode}`}
                  marginSize={3}
                  bgColor="#ffffff"
                  fgColor="#0f172a"
                  className="size-36 sm:size-52 lg:size-56 xl:size-44"
                />
                <span className="inline-flex items-center gap-1.5 font-mono text-[10px] font-semibold tracking-[0.18em] text-[#475569] uppercase">
                  Scan to join
                  <Maximize2 aria-hidden className="size-3" />
                </span>
              </button>
            </DialogTrigger>
            <DialogContent showCloseButton={false} className="grid max-h-[90dvh] justify-items-center gap-4 overflow-y-auto p-5 text-center sm:max-w-lg sm:p-6">
              <DialogHeader className="items-center text-center">
                <DialogTitle className="text-2xl font-bold tracking-tight">Scan to join</DialogTitle>
                <DialogDescription className="text-base">
                  Join at <strong className="font-semibold text-foreground">{joinAddress}</strong>
                </DialogDescription>
              </DialogHeader>
              <div className="relative rounded-2xl border bg-white p-3.5 shadow-sm">
                <span aria-hidden className="pointer-events-none absolute top-2 left-2 size-4 rounded-tl-md border-t-2 border-l-2 border-primary" />
                <span aria-hidden className="pointer-events-none absolute top-2 right-2 size-4 rounded-tr-md border-t-2 border-r-2 border-primary" />
                <span aria-hidden className="pointer-events-none absolute bottom-2 left-2 size-4 rounded-bl-md border-b-2 border-l-2 border-primary" />
                <span aria-hidden className="pointer-events-none absolute right-2 bottom-2 size-4 rounded-br-md border-r-2 border-b-2 border-primary" />
                <QRCodeSVG
                  value={joinLink(session.joinCode)}
                  role="img"
                  title=""
                  aria-label={`Large QR code to join with PIN ${session.joinCode}`}
                  marginSize={4}
                  bgColor="#ffffff"
                  fgColor="#0f172a"
                  className="size-56 sm:size-72 md:size-80"
                />
              </div>
              <div className="rounded-xl border border-border/80 bg-muted px-5 py-2">
                <p className="font-mono text-3xl font-bold tracking-[0.05em] [word-spacing:-0.28em] text-foreground tabular-nums sm:text-4xl">
                  {formattedPin}
                </p>
              </div>
              <div className="flex w-full items-center justify-center gap-2">
                <Button type="button" variant="outline" className="h-11 px-4 active:scale-[0.98]" onClick={() => void copyPin()}>
                  {copied ? <Check aria-hidden /> : <Copy aria-hidden />}
                  {copied ? 'PIN copied' : 'Copy PIN'}
                </Button>
                <DialogClose asChild>
                  <Button type="button" className="h-11 px-6 active:scale-[0.98]">Close</Button>
                </DialogClose>
              </div>
            </DialogContent>
          </Dialog>

          <div className="flex flex-col items-start gap-2.5 xl:items-end">
            <p className="flex items-center gap-2 text-sm font-semibold text-muted-foreground sm:text-base">
              <span aria-hidden className="size-2.5 rounded-full bg-primary motion-safe:animate-pulse" />
              Game PIN
            </p>
            <div className="rounded-2xl border border-border/80 bg-muted px-4 py-2 sm:px-6 sm:py-2.5">
              <p
                data-testid="game-pin"
                aria-label={`Game PIN ${session.joinCode.split('').join(' ')}`}
                className="font-mono text-5xl font-bold leading-none tracking-[0.05em] [word-spacing:-0.28em] whitespace-nowrap text-foreground tabular-nums sm:text-7xl lg:text-8xl"
              >
                {formattedPin}
              </p>
            </div>
            <div className="flex items-center gap-2 pt-0.5">
              <Button type="button" variant="outline" className="h-11 px-3.5 active:scale-[0.98]" onClick={() => void copyPin()}>
                {copied ? <Check aria-hidden /> : <Copy aria-hidden />}
                {copied ? 'PIN copied' : 'Copy PIN'}
              </Button>
              {copied ? <span role="status" className="sr-only">PIN copied</span> : null}
            </div>
          </div>
        </section>

        {/* Roster header */}
        <section aria-labelledby="players-heading" className="flex flex-1 flex-col gap-4">
          <div className="flex flex-wrap items-center gap-x-5 gap-y-2">
            <h1 id="players-heading" aria-live="polite" className="flex items-center gap-2 font-mono text-xl font-semibold text-foreground tabular-nums sm:text-2xl">
              <Users aria-hidden className="size-5 text-primary sm:size-6" />
              {players.length} / {LOBBY_CAPACITY} players
            </h1>
            <div aria-hidden className="hidden h-2.5 w-32 overflow-hidden rounded-full bg-border sm:block">
              <div
                className={cn(
                  'h-full origin-left rounded-full transition-transform duration-300 ease-out motion-reduce:transition-none',
                  isFull ? 'bg-(--success)' : 'bg-primary',
                )}
                style={{ transform: `scaleX(${capacityShare})` }}
              />
            </div>
            {disconnectedCount > 0 ? (
              <p className="flex items-center gap-1.5 text-sm font-medium text-muted-foreground tabular-nums sm:text-base">
                <WifiOff aria-hidden className="size-4" />
                {disconnectedCount} disconnected
              </p>
            ) : null}
            {isFull ? (
              <p className="flex items-center gap-1.5 rounded-lg border bg-accent px-3 py-1 text-sm font-semibold text-accent-foreground">
                <Lock aria-hidden className="size-4" />
                {disconnectedCount > 0
                  ? 'Game full · Remove a disconnected player to free a place.'
                  : 'Game full · No more players can join.'}
              </p>
            ) : null}
          </div>

          {players.length === 0 ? (
            <div className="flex flex-1 flex-col items-center justify-center gap-5 rounded-2xl border bg-card px-4 py-10 text-center shadow-[0_12px_32px_-16px_var(--shadow-dialog)] sm:px-6 sm:py-16">
              <div aria-hidden="true" className="flex items-center justify-center gap-1 sm:gap-2">
                {WAITING_AVATARS.map((avatar, index) => (
                  <Fragment key={avatar}>
                    {/* A little flow runs along an edge between each pair of waiting nodes. */}
                    {index > 0 ? (
                      <span className="relative flex h-2 w-4 items-center overflow-hidden sm:w-10">
                        <span className="h-0.5 w-full rounded-full bg-border" />
                        <span
                          className="absolute inset-x-0 flex items-center motion-safe:animate-edge-flow"
                          style={{ animationDelay: `${index * 350}ms` }}
                        >
                          <span className="size-1.5 rounded-full bg-primary" />
                        </span>
                      </span>
                    ) : null}
                    <div
                      className="motion-safe:animate-lobby-bob"
                      style={{ animationDelay: `${index * 160}ms` }}
                    >
                      <PlayerAvatar avatar={avatar} className="size-10 rounded-full ring-2 ring-border/70 dark:ring-stage-line/40 sm:size-16" />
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
            {error ? (
              <p role="alert" className="text-sm font-medium text-destructive">{error}</p>
            ) : (
              <p className="text-sm text-muted-foreground sm:text-base">
                {players.length === 0 ? (
                  <>Waiting for the first player<WaitingDots /></>
                ) : isFull ? 'Everyone is in. Start when you are ready.' : (
                  <>
                    Waiting for more players
                    <WaitingDots />
                    <span
                      key={quipIndex}
                      className="hidden text-muted-foreground md:inline motion-safe:animate-in motion-safe:fade-in motion-safe:duration-500"
                    >
                      {` · ${WAITING_QUIPS[quipIndex]}`}
                    </span>
                  </>
                )}
              </p>
            )}
          </div>
          <Button
            type="button"
            className="h-12 shrink-0 px-7 text-base font-semibold shadow-[0_8px_20px_-8px_rgba(37,99,235,0.45)] active:scale-[0.98]"
            disabled={players.length === 0 || starting}
            onClick={start}
          >
            <Play aria-hidden />
            {starting ? 'Starting…' : 'Start round 1'}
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
