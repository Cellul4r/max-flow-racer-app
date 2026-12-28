import { useMemo, useState, type RefObject } from 'react'
import { Pause, Play, Trophy } from 'lucide-react'
import { useGetRoundResults } from '@/api/generated/live-sessions/live-sessions'
import { howManySolved, roundOnlyResultsBoard } from '@/features/results/board'
import { RankingTable } from '@/features/results/RankingTable'
import { usePageVisible } from '@/lib/usePageVisible'
import { RankingSkeleton } from '../round/LiveRound'
import { Fastest } from './RoundSummary'
import { Stage, StageButton, StageLoadError } from '../Stage'
import { useAutoStart } from './useAutoStart'

const TOP = 5
const loadOnce = { query: { retry: false, refetchOnWindowFocus: false } } as const

/**
 * What the host's big screen shows right after the final round ends in a multi-round game
 * (WEB-11b): who was fastest, how many solved it, and that round's top 5 solvers only — no
 * totals or overall places, keeping the podium a surprise for 10 seconds.
 */
export function LastRoundSummary({ sessionId, endedRound, headingRef, onShowFinalResults }: {
  sessionId: number
  endedRound: number
  headingRef: RefObject<HTMLHeadingElement | null>
  onShowFinalResults: () => void
}) {
  const round = useGetRoundResults(sessionId, endedRound, loadOnce)
  const roundTop = useMemo(
    () => (round.data ? roundOnlyResultsBoard(round.data.rows, endedRound, TOP) : []),
    [endedRound, round.data],
  )
  const [paused, setPaused] = useState(false)
  const pageVisible = usePageVisible()
  // Needs no live connection: the server isn't asked to start anything.
  const autoStarts = round.data !== undefined
  const secondsLeft = useAutoStart(autoStarts && pageVisible && !paused, onShowFinalResults)

  return (
    <Stage className="justify-center gap-3 py-2.5 lg:gap-4 lg:py-3 2xl:gap-8">
      <div className="flex flex-col items-center gap-3 lg:min-h-22 lg:flex-row lg:justify-between lg:gap-8 2xl:min-h-32">
        <div className="grid gap-1 text-center lg:gap-2 lg:text-left">
          <h1 ref={headingRef} tabIndex={-1} className="text-3xl font-bold tracking-tight outline-none lg:text-5xl 2xl:text-7xl">
            Round {endedRound} finished
          </h1>
          <div className="flex flex-wrap items-center justify-center gap-2.5 lg:justify-start">
            {round.data ? <p className="text-lg text-stage-muted lg:text-2xl 2xl:text-3xl">{howManySolved(round.data.rows)}</p> : null}
            <span className="rounded-full border border-stage-line/45 bg-stage-surface px-3 py-0.5 text-xs font-semibold tracking-wider text-stage-muted uppercase lg:text-sm">
              Round {endedRound} results
            </span>
          </div>
        </div>
        {round.data ? <Fastest rows={round.data.rows} /> : null}
      </div>

      {round.data ? (
        roundTop.length > 0 ? (
          <RankingTable rows={roundTop} roundNumbers={[endedRound]} currentRound={endedRound} />
        ) : null
      ) : round.isError ? (
        <StageLoadError message="The round results couldn't be loaded." retrying={round.isFetching} onRetry={() => void round.refetch()} />
      ) : (
        <RankingSkeleton rows={TOP} />
      )}

      <div className="flex flex-col items-center gap-4 lg:min-h-14 lg:flex-row lg:justify-end lg:gap-5">
        {autoStarts && secondsLeft > 0 ? (
          <>
            <div className="grid justify-items-center gap-1.5 lg:justify-items-end">
              <p role="timer" className="text-xl font-medium tabular-nums lg:text-2xl 2xl:text-3xl">
                {paused ? 'Paused' : <>Final results in <span className="inline-block min-w-[2ch] font-mono font-bold text-stage-gold">{secondsLeft}</span></>}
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
        <StageButton main onClick={onShowFinalResults}>
          <Trophy aria-hidden />
          Show final results
        </StageButton>
      </div>
    </Stage>
  )
}
