import { useDeferredValue, useEffect, useId, useMemo, useRef, useState, type MouseEvent, type RefObject } from 'react'
import { Network, Square, WifiOff } from 'lucide-react'
import type { HostLobbyPlayerResponse, ScoreboardResponse, SessionRoundResponse } from '@/api/generated/models'
import { Skeleton } from '@/components/ui/skeleton'
import { liveBoard, roundOnlyLiveBoard, type BoardRow } from '@/features/results/board'
import { RankingTable } from '@/features/results/RankingTable'
import { formatTimer } from '@/lib/serverClock'
import { cn } from '@/lib/utils'
import { AnswerNewsLines } from './AnswerNewsLines'
import { RoundNetwork } from './RoundNetwork'
import { Stage, StageButton, StageLoadError } from '../Stage'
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
export function LiveRound({ round, rounds, players, board, secondsLeft, nowMs, onAnswerSound, onEndRound }: {
  round: SessionRoundResponse
  /** Every round of the game, in order. */
  rounds: SessionRoundResponse[]
  players: HostLobbyPlayerResponse[]
  board: Board
  secondsLeft: number
  nowMs: number
  /** Plays right/wrong answer SFX for newly arrived answers when host sound is enabled. */
  onAnswerSound?: (answer: 'right' | 'wrong') => void
  onEndRound: (event: MouseEvent<HTMLButtonElement>) => void
}) {
  const { roundNumber } = round
  const [networkShown, setNetworkShown] = useState(false)
  const networkId = useId()
  const timerRef = useRef<HTMLParagraphElement>(null)
  const timerInView = useInView(timerRef)

  const roundNumbers = useMemo(() => rounds.map(each => each.roundNumber), [rounds])
  const isFinalRoundFreeze = roundNumbers.length > 1 && roundNumber === Math.max(...roundNumbers)
  const shownRoundNumbers = useMemo(() => (isFinalRoundFreeze ? [roundNumber] : roundNumbers), [isFinalRoundFreeze, roundNumber, roundNumbers])
  const rows = useMemo(
    () => board.data && (isFinalRoundFreeze ? roundOnlyLiveBoard(board.data) : liveBoard(board.data, shownRoundNumbers)),
    [board.data, isFinalRoundFreeze, shownRoundNumbers],
  )
  const { answers, changes } = useBoardNews(rows, nowMs)
  const heardAnswersRef = useRef<Set<string>>(new Set())
  useEffect(() => {
    for (const item of answers) {
      if (heardAnswersRef.current.has(item.id)) continue
      heardAnswersRef.current.add(item.id)
      onAnswerSound?.(item.answer)
    }
  }, [answers, onAnswerSound])
  // A new order waits for a transition, in which the rows slide to their places. Anything else shows at once.
  const earlierRows = useDeferredValue(rows)
  const shownRows = rows && earlierRows && !sameOrder(rows, earlierRows) ? earlierRows : rows
  const disconnected = useMemo(
    () => new Set(players.filter(player => !player.connected).map(player => player.playerId)),
    [players],
  )

  const timeLeft = formatTimer(secondsLeft)
  const urgent = secondsLeft <= LAST_SECONDS
  const timeColor = urgent && 'text-stage-gold'
  const share = Math.min(1, Math.max(0, 1 - secondsLeft / (round.timeLimitMinutes * 60)))
  const solvingCount = board.data?.rows.filter(row => row.status === 'RACING').length ?? 0

  return (
    <Stage className="gap-4 pt-4 pb-28">
      <div className="grid justify-items-center gap-4 lg:grid-cols-[1fr_auto_1fr] lg:items-end lg:gap-8">
        <div className="grid justify-items-center gap-1 lg:justify-items-start lg:gap-2 lg:justify-self-start">
          <div className="flex flex-wrap items-center justify-center gap-2.5 lg:justify-start">
            <h1 className="text-2xl font-bold tracking-tight lg:text-5xl">Round {roundNumber}</h1>
            {isFinalRoundFreeze ? (
              <span className="rounded-full border border-stage-line/45 bg-stage-surface px-3 py-0.5 font-mono text-xs font-semibold tracking-wider text-stage-gold uppercase">
                Final round · Totals hidden
              </span>
            ) : null}
          </div>
          {board.data ? <PlayerCounts board={board.data} disconnected={disconnected.size} /> : null}
        </div>
        <p
          ref={timerRef}
          role="timer"
          data-testid="round-timer"
          className={cn('font-mono text-[clamp(5rem,min(3rem+7.5vw,17dvh),12rem)] leading-[0.85] font-bold tracking-tight tabular-nums lg:self-start', timeColor)}
        >
          {secondsLeft <= 10 && secondsLeft > 0 ? (
            <span key={secondsLeft} className="inline-block motion-safe:animate-timer-tick">{timeLeft}</span>
          ) : timeLeft}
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

      {/* Slim docked Broadcast HUD bar when the main timer scrolls out of view. */}
      {timerInView ? null : (
        <div
          aria-hidden
          className="fixed inset-x-0 top-14 z-10 border-b border-stage-line/40 bg-stage-chrome text-stage-foreground shadow-[0_12px_28px_-8px_rgba(11,17,32,0.45)] motion-safe:animate-hud-drop [view-transition-name:stage-timer] sm:top-16"
        >
          <div className="mx-auto grid max-w-[1600px] grid-cols-[1fr_auto_1fr] items-center gap-3 px-4 py-2 sm:px-8">
            <p className="text-sm font-semibold tracking-tight text-stage-muted sm:text-base">
              Round {roundNumber}
            </p>
            <p
              data-testid="pinned-timer"
              className={cn('font-mono text-2xl leading-none font-bold tabular-nums sm:text-3xl lg:text-4xl', timeColor || 'text-stage-foreground')}
            >
              {timeLeft}
            </p>
            <p className="justify-self-end font-mono text-xs font-medium text-stage-muted tabular-nums sm:text-sm">
              {board.data ? `${board.data.rows.length - solvingCount}/${board.data.rows.length} finished` : null}
            </p>
          </div>
          <div className="h-0.5 w-full bg-stage-line/35">
            <div
              className="h-full origin-left bg-stage-gold transition-transform duration-300 ease-out motion-reduce:transition-none"
              style={{ transform: `scaleX(${share})` }}
            />
          </div>
        </div>
      )}

      <TimeEdge share={share} urgent={urgent} />

      {networkShown ? (
        <div id={networkId}>
          <RoundNetwork problemId={round.problemId} />
        </div>
      ) : null}

      {shownRows ? (
        <RankingTable rows={shownRows} roundNumbers={shownRoundNumbers} currentRound={roundNumber} disconnected={disconnected} changes={changes} />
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
        <li className="inline-flex items-center gap-2">
          {solving > 0 ? <span aria-hidden className="size-2 rounded-full bg-stage-gold motion-safe:animate-pulse" /> : null}
          {solving} solving
        </li>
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
