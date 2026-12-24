import { useDeferredValue, useEffect, useId, useMemo, useRef, useState, type MouseEvent, type RefObject } from 'react'
import { Network, Square, WifiOff } from 'lucide-react'
import type { HostLobbyPlayerResponse, ScoreboardResponse, SessionRoundResponse } from '@/api/generated/models'
import { Skeleton } from '@/components/ui/skeleton'
import { liveBoard, type BoardRow } from '@/features/results/board'
import { RankingTable } from '@/features/results/RankingTable'
import { formatTimer } from '@/lib/serverClock'
import { cn } from '@/lib/utils'
import { AnswerNewsLines } from './AnswerNewsLines'
import { RoundNetwork } from './RoundNetwork'
import { Stage, StageButton, StageLoadError } from './Stage'
import { TimeEdge } from './TimeEdge'
import { useBoardNews } from './useBoardNews'

type Board = {
  data?: ScoreboardResponse
  isError: boolean
  isFetching: boolean
  refetch: () => unknown
}

const LAST_SECONDS = 60

/**
 * The host's big screen while a round runs (FR-096 to FR-098): the time left on top, and under it
 * the game's ranking, which changes with every finish. The page may be longer than the screen.
 */
export function LiveRound({ round, rounds, players, board, secondsLeft, nowMs, onEndRound }: {
  round: SessionRoundResponse
  /** Every round of the game, in order. */
  rounds: SessionRoundResponse[]
  players: HostLobbyPlayerResponse[]
  board: Board
  secondsLeft: number
  nowMs: number
  onEndRound: (event: MouseEvent<HTMLButtonElement>) => void
}) {
  const { roundNumber } = round
  const [networkShown, setNetworkShown] = useState(false)
  const networkId = useId()
  const timerRef = useRef<HTMLParagraphElement>(null)
  const timerInView = useInView(timerRef)

  const roundNumbers = useMemo(() => rounds.map(each => each.roundNumber), [rounds])
  const rows = useMemo(() => board.data && liveBoard(board.data, roundNumbers), [board.data, roundNumbers])
  const { answers, changes } = useBoardNews(rows, nowMs)
  // A new order waits for a transition, in which the rows slide to their places. Anything else shows at once.
  const earlierRows = useDeferredValue(rows)
  const shownRows = rows && earlierRows && !sameOrder(rows, earlierRows) ? earlierRows : rows
  const disconnected = useMemo(
    () => new Set(players.filter(player => !player.connected).map(player => player.playerId)),
    [players],
  )

  const timeLeft = formatTimer(secondsLeft)
  const timeColor = secondsLeft <= LAST_SECONDS && 'text-stage-gold'

  return (
    <Stage className="gap-4 pt-4 pb-28">
      {/* Keeps the time in view once the large timer has scrolled away. It takes no room, not even the gap
          after it, so the timer stands exactly where the countdown was. */}
      <div aria-hidden className="sticky top-14 z-10 -mb-4 h-0 sm:top-16">
        {timerInView ? null : (
          <p className="absolute inset-x-0 -top-px mx-auto w-fit rounded-b-2xl bg-foreground px-6 pt-2 pb-3 text-4xl leading-none font-bold text-background tabular-nums [view-transition-name:stage-timer] lg:text-6xl">
            {timeLeft}
          </p>
        )}
      </div>

      <div className="grid justify-items-center gap-4 lg:grid-cols-[1fr_auto_1fr] lg:items-end lg:gap-8">
        <div className="grid justify-items-center gap-1 lg:justify-items-start lg:gap-2 lg:justify-self-start">
          <h1 className="text-2xl font-bold tracking-tight lg:text-5xl">Round {roundNumber}</h1>
          {board.data ? <PlayerCounts board={board.data} disconnected={disconnected.size} /> : null}
        </div>
        <p
          ref={timerRef}
          role="timer"
          data-testid="round-timer"
          className={cn('text-[clamp(5rem,min(3rem+7.5vw,17dvh),12rem)] leading-[0.85] font-bold tracking-tight tabular-nums lg:self-start', timeColor)}
        >
          {timeLeft}
        </p>
        <div className="flex flex-wrap justify-center gap-3 lg:justify-end lg:justify-self-end">
          <StageButton
            aria-expanded={networkShown}
            aria-controls={networkShown ? networkId : undefined}
            onClick={() => setNetworkShown(shown => !shown)}
          >
            <Network aria-hidden />
            {networkShown ? 'Hide network' : 'Show network'}
          </StageButton>
          <StageButton onClick={onEndRound}>
            <Square aria-hidden />
            End round {roundNumber}
          </StageButton>
        </div>
      </div>

      <TimeEdge share={1 - secondsLeft / (round.timeLimitMinutes * 60)} />

      {networkShown ? (
        <div id={networkId}>
          <RoundNetwork problemId={round.problemId} />
        </div>
      ) : null}

      {shownRows ? (
        <RankingTable rows={shownRows} roundNumbers={roundNumbers} currentRound={roundNumber} disconnected={disconnected} changes={changes} />
      ) : board.isError ? (
        <StageLoadError message="The ranking couldn't be loaded." retrying={board.isFetching} onRetry={() => void board.refetch()} />
      ) : (
        <RankingSkeleton rows={players.length} />
      )}
      <AnswerNewsLines answers={answers} />
    </Stage>
  )
}

export function RankingSkeleton({ rows }: { rows: number }) {
  return (
    <div aria-busy="true" className="grid gap-2">
      <p role="status" className="sr-only">Loading the ranking…</p>
      {Array.from({ length: rows }, (_, index) => <Skeleton key={index} className="h-16 w-full rounded-2xl" />)}
    </div>
  )
}

/** FR-097. Nobody has timed out while a round runs, so that count belongs to its results. */
function PlayerCounts({ board, disconnected }: { board: ScoreboardResponse; disconnected: number }) {
  const solving = board.rows.filter(row => row.status === 'RACING').length
  return (
    <div aria-live="polite">
      <ul aria-label="Players" className="flex flex-wrap items-center justify-center gap-x-5 text-lg text-stage-muted tabular-nums lg:justify-start lg:text-2xl">
        <li>{solving} solving</li>
        <li>{board.rows.length - solving} finished</li>
        {disconnected > 0 ? (
          <li>
            {disconnected} disconnected
            <WifiOff aria-hidden className="ml-2 inline size-[0.9em]" />
          </li>
        ) : null}
      </ul>
    </div>
  )
}

function sameOrder(a: BoardRow[], b: BoardRow[]) {
  return a.length === b.length && a.every((row, index) => row.playerId === b[index].playerId)
}

/** Whether an element is on the screen, below the page's header. */
function useInView(ref: RefObject<HTMLElement | null>) {
  const [inView, setInView] = useState(true)
  useEffect(() => {
    const observer = new IntersectionObserver(entries => setInView(entries.at(-1)!.isIntersecting), { rootMargin: '-64px 0px 0px' })
    observer.observe(ref.current!)
    return () => observer.disconnect()
  }, [ref])
  return inView
}
