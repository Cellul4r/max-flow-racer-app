import { useDeferredValue, useEffect, useMemo, useState, type RefObject } from 'react'
import { Pause, Play, Zap } from 'lucide-react'
import { useGetGameResults, useGetRoundResults } from '@/api/generated/live-sessions/live-sessions'
import type { GameSessionResponse, RoundResultRowResponse, SessionRoundResponse, StandingResponse } from '@/api/generated/models'
import { PlayerAvatar } from '@/components/session/PlayerAvatar'
import {
  formatTimeTaken,
  howManySolved,
  movesInRound,
  rankingAfter,
  roundOnlyResultsBoard,
  solversByTime,
  standingsBefore,
} from '@/features/results/board'
import { RankingTable } from '@/features/results/RankingTable'
import { cn } from '@/lib/utils'
import { usePageVisible } from '@/lib/usePageVisible'
import { RankingSkeleton } from '../round/LiveRound'
import { Stage, StageButton, StageLoadError } from '../Stage'
import { useAutoStart } from './useAutoStart'
import { useStartNextRound } from '../useStartNextRound'

/** As many players as Kahoot shows between questions; the others see their place on their phone. */
const TOP = 5
/** How long Stage 1 shows this round's top 5 before flipping to the overall standings. */
const ROUND_STAGE_MS = 2_200
/** Long enough to find the old overall order before it slides to the new one. */
const OLD_ORDER_MS = 1_300

const loadOnce = { query: { retry: false, refetchOnWindowFocus: false } } as const

/**
 * The host's big screen between rounds: who was fastest in the round that just ended, this
 * round's top 5 first (from round 2 onward), then how it changed the overall ranking (FR-046,
 * FR-099). Like Kahoot's autoplay, it moves on to the next round by itself; the host may pause
 * it, toggle between views, or go on at once (FR-047).
 */
export function RoundSummary({ session, endedRound, nextRound, mayMoveOn, headingRef }: {
  session: GameSessionResponse
  endedRound: number
  nextRound: SessionRoundResponse
  mayMoveOn: boolean
  headingRef: RefObject<HTMLHeadingElement | null>
}) {
  const { start, starting, error } = useStartNextRound(session.id, nextRound)
  const results = useGetGameResults(session.id, loadOnce)
  const round = useGetRoundResults(session.id, endedRound, loadOnce)
  const roundNumbers = useMemo(() => session.rounds.map(each => each.roundNumber).toSorted((a, b) => a - b), [session.rounds])
  // An answer kept from an earlier round doesn't know this one yet.
  const standings = results.data?.endedRounds.includes(endedRound) ? results.data.standings : undefined
  const roundTop = useMemo(
    () => (round.data ? roundOnlyResultsBoard(round.data.rows, endedRound, TOP) : []),
    [endedRound, round.data],
  )
  const hasTwoStages = endedRound > 1 && roundTop.length > 0 && standings !== undefined
  const [manualView, setManualView] = useState<'round' | 'overall' | null>(null)
  const roundStageDone = useTimedFlag(hasTwoStages && manualView === null, ROUND_STAGE_MS)
  const showingRoundOnly = manualView === 'round' || (manualView === null && hasTwoStages && !roundStageDone)

  const moves = useMemo(() => movesInRound(standings ?? [], endedRound), [standings, endedRound])
  const changed = useTimedFlag(!showingRoundOnly && standings !== undefined, OLD_ORDER_MS) || manualView === 'overall'

  const [paused, setPaused] = useState(false)
  const pageVisible = usePageVisible()
  // A class that hasn't seen the ranking isn't ready, and a round the server refused needs the host.
  const autoStarts = standings !== undefined && !starting && error === null
  const secondsLeft = useAutoStart(autoStarts && mayMoveOn && pageVisible && !paused, start)

  return (
    <Stage className="justify-center gap-3 py-2.5 lg:gap-3.5 lg:py-3 2xl:gap-8">
      <div className="flex flex-col items-center gap-3 lg:min-h-22 lg:flex-row lg:justify-between lg:gap-8 2xl:min-h-32">
        <div className="grid gap-1 text-center lg:gap-2 lg:text-left">
          <h1 ref={headingRef} tabIndex={-1} className="text-3xl font-bold tracking-tight outline-none lg:text-5xl 2xl:text-7xl">
            Round {endedRound} finished
          </h1>
          <div className="flex flex-wrap items-center justify-center gap-2.5 lg:justify-start">
            {round.data ? <p className="text-lg text-stage-muted lg:text-2xl 2xl:text-3xl">{howManySolved(round.data.rows)}</p> : null}
            {hasTwoStages ? (
              <div role="group" aria-label="Scoreboard view" className="inline-flex rounded-full border border-stage-line/45 bg-stage-surface p-0.5">
                <button
                  type="button"
                  aria-pressed={showingRoundOnly}
                  onClick={() => setManualView('round')}
                  className={cn(
                    'cursor-pointer rounded-full px-3 py-0.5 text-xs font-semibold tracking-wider uppercase transition-colors lg:text-sm',
                    showingRoundOnly ? 'bg-stage-foreground text-stage' : 'text-stage-muted hover:text-stage-foreground',
                  )}
                >
                  This round
                </button>
                <button
                  type="button"
                  aria-pressed={!showingRoundOnly}
                  onClick={() => setManualView('overall')}
                  className={cn(
                    'cursor-pointer rounded-full px-3 py-0.5 text-xs font-semibold tracking-wider uppercase transition-colors lg:text-sm',
                    !showingRoundOnly ? 'bg-stage-foreground text-stage' : 'text-stage-muted hover:text-stage-foreground',
                  )}
                >
                  Overall
                </button>
              </div>
            ) : null}
            {!showingRoundOnly && standings && moves.size > 0 ? (
              <span className="rounded-full border border-stage-line/45 bg-stage-surface px-3 py-0.5 text-xs font-semibold tracking-wider text-stage-muted uppercase lg:text-sm">
                {changed ? `Standings after round ${endedRound}` : `Before round ${endedRound}`}
              </span>
            ) : null}
          </div>
        </div>
        {round.data ? <Fastest rows={round.data.rows} /> : null}
      </div>

      {showingRoundOnly ? (
        roundTop.length > 0 ? (
          <RankingTable rows={roundTop} roundNumbers={[endedRound]} currentRound={endedRound} />
        ) : results.isError ? (
          <StageLoadError message="The ranking couldn't be loaded." retrying={results.isFetching} onRetry={() => void results.refetch()} />
        ) : (
          <RankingSkeleton rows={TOP} />
        )
      ) : standings ? (
        <ChangingRanking standings={standings} moves={moves} changed={changed} roundNumbers={roundNumbers} endedRound={endedRound} />
      ) : results.isError ? (
        <StageLoadError message="The ranking couldn't be loaded." retrying={results.isFetching} onRetry={() => void results.refetch()} />
      ) : (
        <RankingSkeleton rows={TOP} />
      )}

      <div className="flex flex-col items-center gap-4 lg:min-h-14 lg:flex-row lg:justify-between lg:gap-8">
        <div aria-live="polite" className="text-center text-lg font-medium text-pretty lg:text-left lg:text-xl 2xl:text-3xl">
          {!showingRoundOnly && standings && changed
            ? rankingNews(standings, moves).map(sentence => <p key={sentence}>{sentence}</p>)
            : null}
        </div>
        <div className="flex flex-wrap items-center justify-center gap-x-5 gap-y-3 lg:shrink-0">
          {error ? (
            <p role="alert" className="rounded-lg bg-(--destructive-surface) px-4 py-2 text-base font-medium text-destructive">{error}</p>
          ) : null}
          {autoStarts && secondsLeft > 0 ? (
            <>
              <div className="grid justify-items-center gap-1.5 lg:justify-items-end">
                <p role="timer" className="text-xl font-medium tabular-nums lg:text-2xl 2xl:text-3xl">
                  {paused ? 'Paused' : <>Next round in <span className="inline-block min-w-[2ch] font-mono font-bold text-stage-gold">{secondsLeft}</span></>}
                </p>
                <div aria-hidden className="h-1 w-36 overflow-hidden rounded-full bg-stage-line/40 lg:w-44">
                  <div
                    className="h-full origin-left bg-stage-gold transition-transform duration-300 ease-out motion-reduce:transition-none"
                    style={{ transform: `scaleX(${secondsLeft / 10})` }}
                  />
                </div>
              </div>
              <StageButton onClick={() => setPaused(!paused)}>
                {paused ? <Play aria-hidden /> : <Pause aria-hidden />}
                {paused ? 'Continue' : 'Pause'}
              </StageButton>
            </>
          ) : null}
          <StageButton main disabled={starting} onClick={start}>
            <Play aria-hidden />
            {starting ? 'Starting…' : `Start round ${nextRound.roundNumber}`}
          </StageButton>
        </div>
      </div>
    </Stage>
  )
}

function useTimedFlag(active: boolean, delayMs: number): boolean {
  const [done, setDone] = useState(false)
  useEffect(() => {
    if (!active) return
    const timer = window.setTimeout(() => setDone(true), delayMs)
    return () => window.clearTimeout(timer)
  }, [active, delayMs])
  return active && done
}

/** The round's star: the one player everybody hears about. */
export function Fastest({ rows }: { rows: RoundResultRowResponse[] }) {
  const [fastest, ...others] = solversByTime(rows)
  if (!fastest) return null
  const { nickname, avatar, timeTakenMillis } = fastest
  return (
    <div data-testid="fastest-solver" className="flex max-w-full min-w-0 items-center gap-3.5 rounded-2xl border border-stage-line/45 bg-stage-surface px-4 py-2 shadow-[0_12px_28px_-10px_rgba(11,17,32,0.35)] motion-safe:animate-tile-pop 2xl:gap-6 2xl:px-6 2xl:py-3.5">
      <PlayerAvatar avatar={avatar} className="size-16 rounded-full ring-2 ring-stage-gold/60 lg:size-18 2xl:size-28" />
      <div className="grid min-w-0 gap-0.5">
        <p className="inline-flex items-center gap-1.5 text-xs font-semibold tracking-[0.12em] text-stage-muted uppercase 2xl:text-sm">
          <Zap aria-hidden className="size-3.5 text-stage-gold" />
          Fastest solver
        </p>
        <p className="text-lg font-bold wrap-anywhere lg:text-2xl 2xl:text-3xl">
          {others.length > 0 ? `${nickname} was the fastest!` : `Only ${nickname} solved it!`}
        </p>
        <p className="font-mono text-3xl leading-none font-bold text-stage-gold tabular-nums lg:text-4xl 2xl:text-6xl">{formatTimeTaken(timeTakenMillis)}</p>
      </div>
    </div>
  )
}

/** The top players before the round, who then slide to the place they won or lost in it. */
function ChangingRanking({ standings, moves, changed, roundNumbers, endedRound }: {
  standings: StandingResponse[]
  /** Places won or lost in the round, by player ID. */
  moves: Map<number, number>
  /** Whether to show the order after the round. */
  changed: boolean
  roundNumbers: number[]
  endedRound: number
}) {
  const board = useMemo(() => {
    // Without points before the round there was no order to change.
    const old = !changed && moves.size > 0
    return {
      rows: rankingAfter(old ? standingsBefore(standings, endedRound) : standings, roundNumbers).slice(0, TOP),
      changes: new Map(old ? [] : [...moves].map(([playerId, moved]) => [playerId, { moved }])),
    }
  }, [changed, endedRound, moves, roundNumbers, standings])
  // Deferred, so React shows the new order in a transition and the rows slide to their places.
  const shown = useDeferredValue(board)

  return <RankingTable rows={shown.rows} roundNumbers={roundNumbers} currentRound={endedRound} changes={shown.changes} />
}

function rankingNews(standings: StandingResponse[], moves: Map<number, number>): string[] {
  if (moves.size === 0) return []
  const news: string[] = []
  const [leader, ...otherLeaders] = standings.filter(({ rank }) => rank === 1)
  if (otherLeaders.length === 0) news.push(moves.get(leader.playerId)! > 0 ? `${leader.nickname} takes the lead!` : `${leader.nickname} stays on top.`)

  const places = Math.max(...moves.values())
  const [climber, ...otherClimbers] = standings.filter(({ playerId }) => moves.get(playerId) === places)
  if (places > 0 && otherClimbers.length === 0 && climber !== leader) {
    news.push(`${climber.nickname} climbed the most: up ${places} ${places === 1 ? 'place' : 'places'}.`)
  }
  return news
}
