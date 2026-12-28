import { useEffect, useMemo, useRef, useState, type RefObject } from 'react'
import { ArrowDown, ArrowLeft, Trophy, Zap } from 'lucide-react'
import { Link } from 'react-router'
import { useQueries } from '@tanstack/react-query'
import { getGetRoundResultsQueryOptions, useGetGameResults } from '@/api/generated/live-sessions/live-sessions'
import type { GameSessionResponse, StandingResponse } from '@/api/generated/models'
import { PlayerAvatar } from '@/components/session/PlayerAvatar'
import { Skeleton } from '@/components/ui/skeleton'
import { fastestOfGame, podiumSteps, podiumWinnerHeading, rankingAfter, type PodiumStep } from '@/features/results/board'
import { RankingTable } from '@/features/results/RankingTable'
import { cn } from '@/lib/utils'
import { HOST_AWAY_LIMIT_MINUTES, IDLE_LIMIT_HOURS } from '../format'
import { PlayAgainButton } from './PlayAgainButton'
import { PodiumConfetti } from './PodiumConfetti'
import { createPodiumSoundPlayer } from '../sound/podiumSound'
import { Stage, StageButton, StageLoadError } from '../Stage'
import type { LobbyMusic } from '../sound/useLobbyMusic'
import { usePodiumReveal } from './usePodiumReveal'

const loadOnce = { query: { retry: false, refetchOnWindowFocus: false } } as const

const OLYMPIC_SLOTS = [2, 1, 3] as const

const STEP_STYLE: Record<1 | 2 | 3, {
  order: string
  pedestal: string
  ring: string
  label: string
}> = {
  1: {
    order: 'order-1 sm:order-2',
    pedestal: 'h-20 bg-stage-gold text-stage-gold-foreground sm:h-28 lg:h-32 2xl:h-44',
    ring: 'ring-stage-gold/70',
    label: '1st',
  },
  2: {
    order: 'order-2 sm:order-1',
    pedestal: 'h-16 bg-rank-silver-surface text-rank-silver-foreground sm:h-20 lg:h-24 2xl:h-32',
    ring: 'ring-(--rank-silver)/70',
    label: '2nd',
  },
  3: {
    order: 'order-3 sm:order-3',
    pedestal: 'h-14 bg-rank-bronze-surface text-rank-bronze-foreground sm:h-16 lg:h-20 2xl:h-24',
    ring: 'ring-(--rank-bronze)/70',
    label: '3rd',
  },
}

/**
 * The host's end-of-game big screen (WEB-11d + WEB-11f): rising podium steps (3rd, 2nd, 1st),
 * fastest-of-game spotlight, CSS confetti, drum roll -> cheer audio, Play again, and the full
 * ranking revealed once the winner appears. Auto-closed games show the reason and ranking without
 * a podium.
 */
export function PodiumView({ session, headingRef, sound }: {
  session: GameSessionResponse
  headingRef: RefObject<HTMLHeadingElement | null>
  sound: LobbyMusic
}) {
  const endedRounds = useMemo(
    () => session.rounds.filter(round => round.state === 'ENDED').map(round => round.roundNumber).toSorted((a, b) => a - b),
    [session.rounds],
  )
  const closedEarly = session.endReason === 'HOST_LEFT' || session.endReason === 'OPEN_TOO_LONG'
  const results = useGetGameResults(session.id, {
    query: { ...loadOnce.query, enabled: endedRounds.length > 0 },
  })

  const [playAgainError, setPlayAgainError] = useState<string | null>(null)
  const backActions = (
    <div className="flex flex-wrap items-center justify-center gap-3">
      {session.sourceConfigurationId ? (
        <PlayAgainButton configurationId={session.sourceConfigurationId} onError={setPlayAgainError} />
      ) : null}
      <StageButton asChild>
        <Link to="/host/games">
          <ArrowLeft aria-hidden />
          Back to My games
        </Link>
      </StageButton>
    </div>
  )

  if (endedRounds.length === 0) {
    return (
      <Stage className="items-center justify-center gap-6 py-10 text-center">
        <h1 ref={headingRef} tabIndex={-1} className="text-3xl font-bold tracking-tight outline-none lg:text-5xl">
          This game has ended
        </h1>
        <p className="max-w-xl text-lg text-pretty text-stage-muted lg:text-2xl">{whyItEnded(session)}</p>
        {playAgainError ? <ErrorLine message={playAgainError} /> : null}
        {backActions}
      </Stage>
    )
  }

  if (results.isError) {
    return (
      <Stage className="items-center justify-center gap-6 py-10 text-center">
        <h1 ref={headingRef} tabIndex={-1} className="text-3xl font-bold tracking-tight outline-none lg:text-5xl">
          Final results
        </h1>
        <div className="w-full max-w-2xl">
          <StageLoadError message="The final ranking couldn't be loaded." retrying={results.isFetching} onRetry={() => void results.refetch()} />
        </div>
        {playAgainError ? <ErrorLine message={playAgainError} /> : null}
        {backActions}
      </Stage>
    )
  }

  if (!results.data) {
    return (
      <Stage className="items-center justify-center gap-6 py-10">
        <h1 ref={headingRef} tabIndex={-1} className="text-3xl font-bold tracking-tight outline-none lg:text-5xl">
          And the winners are…
        </h1>
        <p role="status" className="sr-only">Loading final results…</p>
        <div aria-busy="true" className="grid w-full max-w-4xl grid-cols-3 items-end gap-4">
          <Skeleton className="h-24 rounded-t-2xl bg-stage-surface" />
          <Skeleton className="h-36 rounded-t-2xl bg-stage-surface" />
          <Skeleton className="h-20 rounded-t-2xl bg-stage-surface" />
        </div>
      </Stage>
    )
  }

  const standings = results.data.standings
  const hasScorers = standings.some(standing => standing.totalPoints > 0)

  if (closedEarly) {
    return (
      <Stage className="gap-6 py-8">
        <div className="grid justify-items-center gap-3 text-center">
          <h1 ref={headingRef} tabIndex={-1} className="text-3xl font-bold tracking-tight outline-none lg:text-5xl">
            This game has ended
          </h1>
          <p className="max-w-2xl text-lg text-pretty text-stage-muted lg:text-2xl">{whyItEnded(session)}</p>
          {playAgainError ? <ErrorLine message={playAgainError} /> : null}
          {backActions}
        </div>
        {hasScorers ? (
          <RankingTable
            rows={rankingAfter(standings, endedRounds)}
            roundNumbers={endedRounds}
            currentRound={endedRounds.at(-1)!}
          />
        ) : null}
      </Stage>
    )
  }

  if (!hasScorers) {
    const naturallyCompleted = session.endReason === 'COMPLETED'
    return (
      <Stage className="items-center justify-center gap-6 py-10 text-center">
        <h1 ref={headingRef} tabIndex={-1} className="text-3xl font-bold tracking-tight outline-none lg:text-5xl">
          {naturallyCompleted ? 'Nobody scored this time' : 'This game has ended'}
        </h1>
        <p className="max-w-xl text-lg text-pretty text-stage-muted lg:text-2xl">{whyItEnded(session)}</p>
        {playAgainError ? <ErrorLine message={playAgainError} /> : null}
        {backActions}
      </Stage>
    )
  }

  return (
    <ScoredPodium
      session={session}
      standings={standings}
      endedRounds={endedRounds}
      headingRef={headingRef}
      sound={sound}
    />
  )
}

function ScoredPodium({ session, standings, endedRounds, headingRef, sound }: {
  session: GameSessionResponse
  standings: StandingResponse[]
  endedRounds: number[]
  headingRef: RefObject<HTMLHeadingElement | null>
  sound: LobbyMusic
}) {
  const steps = useMemo(() => podiumSteps(standings), [standings])
  const { revealedCount, done, wasSkipped } = usePodiumReveal(session.id, steps.length, true)
  const revealedSteps = steps.slice(0, revealedCount)
  const revealedPlaces = new Set(revealedSteps.map(step => step.place))
  const firstStep = steps.find(step => step.place === 1) ?? steps.at(-1)
  const announcement = revealedSteps.at(-1)
  const fullRankingRef = useRef<HTMLElement>(null)
  const [playAgainError, setPlayAgainError] = useState<string | null>(null)

  const roundQueries = useQueries({
    queries: endedRounds.map(roundNumber => getGetRoundResultsQueryOptions(session.id, roundNumber, loadOnce)),
  })
  const allRoundsLoaded = roundQueries.every(query => query.data !== undefined && !query.isError)
  const gameFastest = useMemo(() => {
    if (!allRoundsLoaded) return null
    return fastestOfGame(
      endedRounds.map((roundNumber, index) => ({ roundNumber, rows: roundQueries[index].data!.rows })),
      endedRounds.length,
    )
  }, [allRoundsLoaded, endedRounds, roundQueries])

  // Podium audio lifecycle (WEB-11f): drum roll while steps rise, cheer once on 1st place (SFX channel).
  const [soundPlayer] = useState(() => createPodiumSoundPlayer(sound.sfxVolume))
  const cheeredRef = useRef(false)

  useEffect(() => {
    soundPlayer.setVolume(sound.sfxVolume)
  }, [sound.sfxVolume, soundPlayer])

  useEffect(() => {
    if (!sound.sfxOn || wasSkipped) {
      soundPlayer.stop()
      return
    }
    if (!done) {
      soundPlayer.startDrumRoll()
    } else if (!cheeredRef.current) {
      cheeredRef.current = true
      soundPlayer.playCheer()
    }
  }, [done, sound.sfxOn, soundPlayer, wasSkipped])

  useEffect(() => () => soundPlayer.stop(), [soundPlayer])

  const scrollToRanking = () => {
    fullRankingRef.current?.scrollIntoView({ behavior: wasSkipped ? 'auto' : 'smooth' })
  }

  return (
    <Stage className="gap-5 pt-2 pb-12">
      {done && !wasSkipped ? <PodiumConfetti /> : null}

      <section
        aria-label="Podium"
        className="flex min-h-[calc(100dvh-4.75rem)] flex-col justify-between gap-3 py-1 sm:py-2 2xl:gap-6 2xl:py-6"
      >
        <div className="grid justify-items-center gap-2 text-center">
          <div className="inline-flex items-center gap-2 rounded-full border border-stage-line/45 bg-stage-surface px-3.5 py-1 text-xs font-semibold tracking-[0.14em] text-stage-gold uppercase">
            <Trophy aria-hidden className="size-3.5" />
            Final podium
          </div>
          <h1 ref={headingRef} tabIndex={-1} className="text-3xl font-bold tracking-tight text-balance outline-none sm:text-4xl lg:text-5xl 2xl:text-6xl">
            {done && firstStep ? podiumWinnerHeading(firstStep) : 'And the winners are…'}
          </h1>
          {done && gameFastest ? (
            <p className="inline-flex items-center gap-2 rounded-full border border-stage-line/45 bg-stage-surface px-4 py-1 text-sm font-medium text-stage-foreground motion-safe:animate-badge-pop lg:text-base 2xl:text-lg">
              <Zap aria-hidden className="size-4 shrink-0 text-stage-gold" />
              {gameFastest.sentence}
            </p>
          ) : null}
        </div>

        <p aria-live="polite" className="sr-only">
          {announcement
            ? `${STEP_STYLE[announcement.place].label} place: ${announcement.players.map(p => p.nickname).join(' and ')}, ${announcement.points} points`
            : ''}
        </p>

        <div className="mx-auto grid w-full max-w-5xl grid-cols-1 items-end gap-4 sm:grid-cols-3 sm:gap-5 lg:gap-7">
          {OLYMPIC_SLOTS.map(place => {
            const step = steps.find(each => each.place === place)
            if (!step) return null
            return (
              <PedestalColumn
                key={place}
                step={step}
                revealed={revealedPlaces.has(place)}
                animate={!wasSkipped}
              />
            )
          })}
        </div>

        <div className="grid min-h-14 justify-items-center gap-2">
          {playAgainError ? <ErrorLine message={playAgainError} /> : null}
          {done ? (
            <div className="flex flex-wrap items-center justify-center gap-3 motion-safe:animate-in motion-safe:fade-in motion-safe:duration-300">
              <StageButton onClick={scrollToRanking}>
                <ArrowDown aria-hidden />
                Full ranking
              </StageButton>
              {session.sourceConfigurationId ? (
                <PlayAgainButton configurationId={session.sourceConfigurationId} onError={setPlayAgainError} />
              ) : null}
              <StageButton asChild>
                <Link to="/host/games">
                  <ArrowLeft aria-hidden />
                  Back to My games
                </Link>
              </StageButton>
            </div>
          ) : null}
        </div>
      </section>

      {done ? (
        <section ref={fullRankingRef} id="full-ranking" aria-label="Full ranking" className="grid gap-3 pt-4">
          <h2 className="text-xl font-bold tracking-tight text-stage-foreground lg:text-3xl">Full ranking</h2>
          <RankingTable
            rows={rankingAfter(standings, endedRounds)}
            roundNumbers={endedRounds}
            currentRound={endedRounds.at(-1)!}
          />
        </section>
      ) : null}
    </Stage>
  )
}

function PedestalColumn({ step, revealed, animate }: {
  step: PodiumStep
  revealed: boolean
  animate: boolean
}) {
  const style = STEP_STYLE[step.place]
  const tied = step.players.length > 1
  return (
    <div data-testid={`podium-step-${step.place}`} className={cn('grid justify-items-center gap-2.5 text-center', style.order)}>
      {revealed ? (
        <div className={cn('grid w-full justify-items-center gap-1.5', animate && 'motion-safe:animate-podium-player')}>
          <div className={cn('flex flex-wrap items-center justify-center gap-2', tied && 'gap-x-3 gap-y-1')}>
            {step.players.map(player => (
              <div key={player.playerId} className="grid justify-items-center gap-1">
                <PlayerAvatar
                  avatar={player.avatar}
                  className={cn(
                    'rounded-full ring-3',
                    style.ring,
                    tied ? 'size-12 sm:size-13 lg:size-15 2xl:size-18' : 'size-16 sm:size-18 lg:size-20 2xl:size-26',
                  )}
                />
                <p className={cn(
                  'max-w-full font-bold wrap-anywhere text-stage-foreground',
                  tied ? 'text-base sm:text-lg lg:text-xl 2xl:text-2xl' : 'text-xl sm:text-2xl lg:text-3xl 2xl:text-4xl',
                )}>
                  {player.nickname}
                </p>
              </div>
            ))}
          </div>
          <p className="rounded-full border border-stage-line/45 bg-stage-surface px-3 py-0.5 font-mono text-sm font-bold text-stage-gold tabular-nums lg:text-base 2xl:text-lg">
            {step.points} pts
          </p>
        </div>
      ) : (
        <div aria-hidden className="h-24 sm:h-28 lg:h-32" />
      )}

      {revealed ? (
        <div
          className={cn(
            'flex w-full items-center justify-center rounded-t-2xl font-mono text-2xl font-bold shadow-[0_14px_30px_-10px_rgba(11,17,32,0.45)] sm:text-3xl lg:text-4xl 2xl:text-5xl',
            style.pedestal,
            animate && 'motion-safe:animate-podium-rise',
          )}
        >
          {style.label}
        </div>
      ) : (
        <div
          aria-hidden
          className="h-4 w-full rounded-t-xl border border-b-0 border-stage-line/40 bg-stage-surface/70"
        />
      )}
    </div>
  )
}

function ErrorLine({ message }: { message: string }) {
  return (
    <p role="alert" className="rounded-lg bg-(--destructive-surface) px-4 py-2 text-base font-medium text-destructive">
      {message}
    </p>
  )
}

function whyItEnded({ title, endReason, rounds }: GameSessionResponse): string {
  const kept = rounds.some(round => round.state === 'ENDED') ? ' Finished rounds are kept.' : ''
  switch (endReason) {
    case 'HOST_LEFT':
      return `You were away for ${HOST_AWAY_LIMIT_MINUTES} minutes, so ${title} closed.${kept}`
    case 'ENDED_BY_HOST':
      return `You ended ${title}.${kept}`
    case 'OPEN_TOO_LONG':
      return `No round started for ${IDLE_LIMIT_HOURS} hours, so ${title} closed.${kept}`
    default:
      return `${title} is over, and its PIN no longer works.`
  }
}
