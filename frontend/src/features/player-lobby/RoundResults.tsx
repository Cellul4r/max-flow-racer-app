import type { ReactNode } from 'react'
import { Check, Clock, Monitor, RotateCw, Trophy } from 'lucide-react'
import { Link } from 'react-router'
import { useGetMyGameResults, useGetMyRoundResults } from '@/api/generated/live-sessions/live-sessions'
import type { PlayerLobbyResponse, StandingResponse } from '@/api/generated/models'
import { PlayerAvatar } from '@/components/session/PlayerAvatar'
import { WaitingDots } from '@/components/session/WaitingDots'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { myPlaceHeading, myRoundOutcome, myStanding, rankingAfter, type BoardRow } from '@/features/results/board'
import { cn } from '@/lib/utils'
import { myGameResultsQueryKey, myRoundResultsQueryKey } from './resultsQuery'

const NO_RETRY_ONCE = {
  retry: false,
  refetchOnWindowFocus: false,
} as const

/**
 * Player's own view after a round finishes or once the game ends (WEB-11c + WEB-11e).
 * - Between rounds: shows game place, total, round outcome, "Round N starts soon", and full ranking.
 * - After the last round / host end: hides place, total, and ranking behind "See final results"
 *   so phones never spoil the big-screen podium reveal.
 * - Auto-closed games: show the reason and final ranking right away.
 */
export function RoundResults({
  lobby,
  roundNumber,
  nextRoundNumber,
  showFinalResults,
  onRevealFinalResults,
  watchReplay,
  whyEnded,
}: {
  lobby: PlayerLobbyResponse
  roundNumber: number
  nextRoundNumber?: number
  showFinalResults: boolean
  onRevealFinalResults: () => void
  watchReplay: ReactNode
  whyEnded: string
}) {
  const finished = lobby.state === 'FINISHED'
  const closedByItself = lobby.endReason === 'HOST_LEFT' || lobby.endReason === 'OPEN_TOO_LONG'
  const spoilerGate = finished && !closedByItself && !showFinalResults

  const roundQuery = useGetMyRoundResults(roundNumber, {
    query: {
      ...NO_RETRY_ONCE,
      queryKey: myRoundResultsQueryKey(roundNumber, lobby.sessionId),
      enabled: roundNumber > 0,
      staleTime: Infinity,
      refetchOnReconnect: false,
    },
  })
  const gameQuery = useGetMyGameResults({
    query: {
      ...NO_RETRY_ONCE,
      queryKey: myGameResultsQueryKey(lobby.sessionId),
      enabled: !spoilerGate,
      staleTime: finished ? Infinity : 0,
      refetchOnReconnect: !finished,
    },
  })

  const roundResults = roundQuery.data?.sessionId === lobby.sessionId ? roundQuery.data : undefined
  const gameResults = gameQuery.data?.sessionId === lobby.sessionId ? gameQuery.data : undefined
  const myRow = roundResults?.rows.find(row => row.playerId === lobby.me.playerId)
  const outcome = roundResults ? myRoundOutcome(myRow, roundNumber) : null
  const mine = gameResults ? myStanding(gameResults.standings, lobby.me.playerId) : null

  return (
    <div className="mx-auto grid w-full max-w-2xl content-start gap-4 px-4 py-4 sm:gap-5 sm:px-6 sm:py-8">
      <div className="grid justify-items-center gap-1 text-center">
        <h1 className="text-2xl font-bold tracking-tight text-balance sm:text-3xl">
          {finished ? 'This game has ended' : `Round ${roundNumber} finished`}
        </h1>
        {!finished && nextRoundNumber ? (
          <p className="text-base font-medium text-muted-foreground">
            Round {nextRoundNumber} starts soon<WaitingDots />
          </p>
        ) : null}
        {finished && !spoilerGate ? (
          <p className="text-base text-pretty text-muted-foreground">{whyEnded}</p>
        ) : null}
        {spoilerGate && lobby.endReason === 'ENDED_BY_HOST' ? (
          <p className="text-base text-pretty text-muted-foreground">{whyEnded}</p>
        ) : null}
      </div>

      {spoilerGate ? (
        <section
          aria-label="Your last round"
          className="overflow-hidden rounded-2xl border border-primary/60 bg-card text-center shadow-[0_14px_34px_-16px_var(--shadow-dialog)]"
        >
          <div aria-hidden className="h-1.5 w-full bg-primary" />
          <div className="grid justify-items-center gap-4 p-5">
            <PlayerAvatar avatar={lobby.me.avatar} className="size-16 rounded-full ring-3 ring-primary/35" />
            <div className="grid justify-items-center gap-2">
              <p className="text-xs font-semibold tracking-[0.12em] text-muted-foreground uppercase">
                Round {roundNumber}
              </p>
              {outcome ? (
                <RoundOutcomeBadge solved={outcome.solved} text={outcome.text} />
              ) : roundQuery.isPending ? (
                <Skeleton className="h-9 w-52 rounded-xl" />
              ) : null}
              <p className="mt-1 inline-flex items-center gap-2 text-base font-medium text-foreground">
                <Monitor aria-hidden className="size-4 shrink-0 text-primary" />
                Look at the big screen for the winners
              </p>
            </div>
            <Button type="button" className="h-12 w-full max-w-xs px-6 text-base" onClick={onRevealFinalResults}>
              <Trophy aria-hidden />
              See final results
            </Button>
          </div>
        </section>
      ) : (
        <section
          aria-label={finished ? 'Your final results' : 'Your round results'}
          className="overflow-hidden rounded-2xl border border-primary/60 bg-card shadow-[0_14px_34px_-16px_var(--shadow-dialog)]"
        >
          <div aria-hidden className="h-1.5 w-full bg-primary" />
          <div className="grid gap-3 p-4 sm:p-5">
          {gameResults && mine ? (
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="flex min-w-0 items-center gap-3">
                <PlayerAvatar avatar={lobby.me.avatar} className="size-12 shrink-0 rounded-full ring-2 ring-primary/35 sm:size-14" />
                <div className="min-w-0">
                  <p className="text-2xl font-bold tracking-tight text-balance sm:text-3xl">
                    {myPlaceHeading(mine.place, finished)}
                  </p>
                  <p className="truncate text-sm text-muted-foreground">{lobby.me.nickname}</p>
                </div>
              </div>
              {mine.place !== null || mine.totalPoints > 0 ? (
                <p className="rounded-xl bg-accent px-3.5 py-2 font-mono text-lg font-bold text-accent-foreground tabular-nums sm:text-xl">
                  {mine.totalPoints} pts
                </p>
              ) : null}
            </div>
          ) : !gameResults && gameQuery.isError ? (
            <div className="flex flex-wrap items-center justify-between gap-3">
              <p role="alert" className="text-sm font-medium text-destructive">
                {finished ? "The final ranking couldn't be loaded." : "Overall ranking isn't available yet."}
              </p>
              {finished ? (
                <Button type="button" variant="outline" className="h-11 px-4" disabled={gameQuery.isFetching} onClick={() => void gameQuery.refetch()}>
                  <RotateCw aria-hidden />
                  Try again
                </Button>
              ) : null}
            </div>
          ) : (
            <div className="flex items-center justify-between gap-3" aria-busy="true">
              <div className="flex items-center gap-3">
                <Skeleton className="size-12 rounded-full" />
                <div className="grid gap-1.5">
                  <Skeleton className="h-7 w-44" />
                  <Skeleton className="h-4 w-24" />
                </div>
              </div>
              <Skeleton className="h-10 w-20 rounded-xl" />
            </div>
          )}

          {outcome ? (
            <div className="flex flex-wrap items-center gap-2">
              <RoundOutcomeBadge solved={outcome.solved} text={outcome.text} />
            </div>
          ) : roundQuery.isPending ? (
            <Skeleton className="h-9 w-52 rounded-xl" />
          ) : null}
          </div>
        </section>
      )}

      {watchReplay ? <div className="flex flex-col items-center gap-2">{watchReplay}</div> : null}

      {!spoilerGate && gameResults && gameResults.standings.length > 0 ? (
        <PhoneRankingTable
          standings={gameResults.standings}
          endedRounds={gameResults.endedRounds.length > 0 ? gameResults.endedRounds : [roundNumber]}
          currentRound={roundNumber}
          myPlayerId={lobby.me.playerId}
        />
      ) : null}

      {finished ? (
        <div className="flex justify-center pt-1">
          <Button asChild variant={spoilerGate ? 'outline' : 'default'} className="h-12 px-6 text-base">
            <Link to="/join">Join another game</Link>
          </Button>
        </div>
      ) : null}
    </div>
  )
}

function RoundOutcomeBadge({ solved, text }: { solved: boolean; text: string }) {
  return (
    <p
      className={cn(
        'inline-flex items-center gap-2 rounded-xl border px-3 py-1.5 text-sm font-semibold sm:text-base',
        solved
          ? 'border-(--success-border) bg-(--success-surface) text-(--success)'
          : 'border-border bg-muted text-muted-foreground',
      )}
    >
      {solved ? <Check aria-hidden className="size-4 shrink-0" /> : <Clock aria-hidden className="size-4 shrink-0" />}
      <span>{text}</span>
    </p>
  )
}

function PhoneRankingTable({ standings, endedRounds, currentRound, myPlayerId }: {
  standings: StandingResponse[]
  endedRounds: number[]
  currentRound: number
  myPlayerId: number
}) {
  const orderedRounds = endedRounds.toSorted((a, b) => a - b)
  const rows: BoardRow[] = rankingAfter(standings, orderedRounds)
  const multiRound = orderedRounds.length > 1

  return (
    <section aria-label="Full ranking" className="overflow-hidden rounded-2xl border bg-card shadow-[0_2px_10px_-4px_var(--shadow-soft)]">
      <table className="w-full border-collapse">
        <caption className="sr-only">Ranking</caption>
        <thead>
          <tr className="border-b bg-muted text-xs font-semibold tracking-[0.08em] text-muted-foreground uppercase">
            <th scope="col" className="px-3 py-2.5 text-left"><span className="sr-only">Place</span>#</th>
            <th scope="col" className="w-full px-2 py-2.5 text-left">Player</th>
            {multiRound ? orderedRounds.map(round => (
              <th
                key={round}
                scope="col"
                className={cn(
                  'px-2 py-2.5 text-right whitespace-nowrap',
                  round === currentRound ? 'hidden sm:table-cell' : 'hidden md:table-cell',
                )}
              >
                R{round}
              </th>
            )) : null}
            <th scope="col" className="px-3 py-2.5 text-right whitespace-nowrap">
              {multiRound ? 'Total' : `Round ${orderedRounds[0]}`}
            </th>
          </tr>
        </thead>
        <tbody className="divide-y divide-border text-sm sm:text-base">
          {rows.map(row => {
            const isMe = row.playerId === myPlayerId
            const cellTone = isMe ? 'bg-accent text-foreground' : 'bg-card text-card-foreground'
            return (
              <tr key={row.playerId} aria-current={isMe ? 'true' : undefined}>
                <td className={cn('px-3 py-2.5 font-mono font-bold tabular-nums', cellTone, isMe && 'shadow-[inset_4px_0_0_var(--primary)]')}>
                  <PhonePlace place={row.place} />
                </td>
                <th scope="row" className={cn('px-2 py-2.5 text-left font-medium', cellTone)}>
                  <span className="flex items-center gap-2">
                    <PlayerAvatar avatar={row.avatar} className="size-7 shrink-0 rounded-full ring-1 ring-border" />
                    <span className={cn('wrap-anywhere', isMe && 'font-bold')}>{row.nickname}</span>
                    {isMe ? (
                      <span className="rounded-full bg-primary px-2 py-0.5 text-xs font-semibold text-primary-foreground">
                        You
                      </span>
                    ) : null}
                  </span>
                </th>
                {multiRound ? row.cells.map(cell => (
                  <td
                    key={cell.roundNumber}
                    className={cn(
                      'px-2 py-2.5 text-right font-mono tabular-nums',
                      cellTone,
                      cell.roundNumber === currentRound ? 'hidden sm:table-cell' : 'hidden md:table-cell',
                    )}
                  >
                    {cell.kind === 'points' ? cell.points : '–'}
                  </td>
                )) : null}
                <td className={cn('px-3 py-2.5 text-right font-mono font-bold tabular-nums', cellTone)}>
                  {row.totalPoints}
                </td>
              </tr>
            )
          })}
        </tbody>
      </table>
    </section>
  )
}

function PhonePlace({ place }: { place: number | null }) {
  if (place === 1) {
    return <span className="inline-grid size-6 place-items-center rounded-full bg-stage-gold text-xs font-bold text-stage-gold-foreground">1</span>
  }
  if (place === 2) {
    return <span className="inline-grid size-6 place-items-center rounded-full bg-rank-silver-surface text-xs font-bold text-rank-silver-foreground">2</span>
  }
  if (place === 3) {
    return <span className="inline-grid size-6 place-items-center rounded-full bg-rank-bronze-surface text-xs font-bold text-rank-bronze-foreground">3</span>
  }
  return <span className="inline-block min-w-6 text-center text-muted-foreground">{place ?? '–'}</span>
}
