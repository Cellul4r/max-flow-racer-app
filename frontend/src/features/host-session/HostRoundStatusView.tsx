import { useEffect, useState } from 'react'
import { Play, Square } from 'lucide-react'
import { useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router'
import {
  getGetGameSessionQueryKey,
  useEndRound,
  useStartRound,
} from '@/api/generated/live-sessions/live-sessions'
import type { GameSessionResponse } from '@/api/generated/models'
import { Button } from '@/components/ui/button'
import { formatTimer, remainingSeconds, roundPhase } from '@/lib/serverClock'
import { HOST_AWAY_LIMIT_MINUTES } from './format'

/**
 * Transitional host view once round 1 starts (countdown, running timer, between rounds, finished).
 * WEB-7 replaces this with the full live scoreboard and round/final results projector screens.
 */
export function HostRoundStatusView({
  session,
  clockOffsetMs,
}: {
  session: GameSessionResponse
  clockOffsetMs: number
}) {
  const queryClient = useQueryClient()
  const startRound = useStartRound()
  const endRound = useEndRound()
  const [nowMs, setNowMs] = useState(() => Date.now())
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    const timer = window.setInterval(() => setNowMs(Date.now()), 250)
    return () => window.clearInterval(timer)
  }, [])

  const rounds = session.rounds.toSorted((a, b) => a.roundNumber - b.roundNumber)
  const activeRound = rounds.find(round => round.state === 'COUNTDOWN' || round.state === 'ACTIVE')
  const phase = activeRound && roundPhase(activeRound, clockOffsetMs, nowMs)
  const nextRound = rounds.find(round => round.state === 'PENDING')
  const lastEnded = rounds.toReversed().find(round => round.state === 'ENDED')

  const handleStart = async (roundNumber: number) => {
    setError(null)
    try {
      const updated = await startRound.mutateAsync({ sessionId: session.id, roundNumber })
      queryClient.setQueryData(getGetGameSessionQueryKey(session.id), updated)
    } catch {
      setError(`Round ${roundNumber} couldn't be started. Try again.`)
    }
  }

  const handleEnd = async (roundNumber: number) => {
    setError(null)
    try {
      const updated = await endRound.mutateAsync({ sessionId: session.id, roundNumber })
      queryClient.setQueryData(getGetGameSessionQueryKey(session.id), updated)
    } catch {
      setError(`Round ${roundNumber} couldn't be ended. Try again.`)
    }
  }

  return (
    <main className="mx-auto flex min-h-[calc(100dvh-3.5rem)] w-full max-w-3xl flex-col items-center justify-center gap-6 px-4 sm:min-h-[calc(100dvh-4rem)] sm:px-6 py-12 text-center">
      {activeRound && phase === 'COUNTDOWN' ? (
        <>
          <p className="text-lg font-medium text-muted-foreground sm:text-xl">
            Round {activeRound.roundNumber} starting in
          </p>
          <p data-testid="round-countdown" className="text-8xl font-bold leading-none text-primary tabular-nums sm:text-9xl">
            {remainingSeconds(activeRound.startedAt, clockOffsetMs, nowMs)}
          </p>
          <Button
            type="button"
            variant="outline"
            className="h-11 px-5"
            disabled={endRound.isPending}
            onClick={() => void handleEnd(activeRound.roundNumber)}
          >
            <Square aria-hidden />
            End round {activeRound.roundNumber}
          </Button>
        </>
      ) : activeRound ? (
        <>
          <p className="text-lg font-medium text-muted-foreground sm:text-xl">
            Round {activeRound.roundNumber} in progress
          </p>
          <p data-testid="round-timer" className="text-7xl font-bold leading-none text-foreground tabular-nums sm:text-8xl">
            {formatTimer(remainingSeconds(activeRound.deadlineAt, clockOffsetMs, nowMs))}
          </p>
          <Button
            type="button"
            variant="destructive"
            className="h-11 px-5"
            disabled={endRound.isPending}
            onClick={() => void handleEnd(activeRound.roundNumber)}
          >
            <Square aria-hidden />
            {endRound.isPending ? 'Ending…' : `End round ${activeRound.roundNumber}`}
          </Button>
        </>
      ) : session.state === 'BETWEEN_ROUNDS' && nextRound ? (
        <>
          <h1 className="text-3xl font-semibold text-foreground">
            Round {lastEnded?.roundNumber ?? nextRound.roundNumber - 1} finished
          </h1>
          <p className="text-base text-muted-foreground">
            Ready to start round {nextRound.roundNumber} ({nextRound.timeLimitMinutes} min).
          </p>
          <Button
            type="button"
            className="h-12 px-6 text-base"
            disabled={startRound.isPending}
            onClick={() => void handleStart(nextRound.roundNumber)}
          >
            <Play aria-hidden />
            {startRound.isPending ? 'Starting…' : `Start round ${nextRound.roundNumber}`}
          </Button>
        </>
      ) : (
        <>
          <h1 className="text-3xl font-semibold text-foreground">This game has ended</h1>
          <p className="text-base text-muted-foreground">
            {session.endReason === 'HOST_LEFT'
              ? `You were away for ${HOST_AWAY_LIMIT_MINUTES} minutes, so ${session.title} closed.${lastEnded ? ' Finished rounds are kept.' : ''}`
              : `${session.title} is over, and its PIN no longer works.`}
          </p>
          <Button asChild className="h-11 px-5">
            <Link to="/host/games">Back to My games</Link>
          </Button>
        </>
      )}

      {error ? (
        <p role="alert" className="rounded-lg border border-(--destructive-border) bg-(--destructive-surface) px-4 py-2 text-sm text-destructive">
          {error}
        </p>
      ) : null}
    </main>
  )
}
