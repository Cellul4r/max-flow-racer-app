import { useEffect, useRef, type MouseEvent } from 'react'
import { Play, Square } from 'lucide-react'
import { useQueryClient } from '@tanstack/react-query'
import { getGetGameSessionQueryKey, useSkipCountdown } from '@/api/generated/live-sessions/live-sessions'
import type { SessionRoundResponse } from '@/api/generated/models'
import { RoundNetwork } from './RoundNetwork'
import { Stage, StageButton } from '../Stage'

/**
 * The last seconds before a round (FR-039), counted down where its timer will be, over the network
 * the class is about to solve (owner, 2026-12-23, FR-027). It runs by itself; the host may skip the rest.
 */
export function RoundCountdown({ sessionId, round, secondsLeft, onEndRound }: {
  sessionId: number
  round: SessionRoundResponse
  secondsLeft: number
  onEndRound: (event: MouseEvent<HTMLButtonElement>) => void
}) {
  const { roundNumber, timeLimitMinutes } = round
  const queryClient = useQueryClient()
  const skipCountdown = useSkipCountdown()
  const headingRef = useRef<HTMLHeadingElement>(null)
  // The button that started the round is gone.
  useEffect(() => headingRef.current?.focus(), [])

  const startNow = () => skipCountdown.mutate({ sessionId, roundNumber }, {
    onSuccess: updated => queryClient.setQueryData(getGetGameSessionQueryKey(sessionId), updated),
    // The countdown goes on by itself, so there is nothing to say; only the round may have ended meanwhile.
    onError: () => void queryClient.invalidateQueries({ queryKey: getGetGameSessionQueryKey(sessionId) }),
  })

  return (
    <Stage className="gap-4 pt-4">
      <div className="grid justify-items-center gap-4 lg:grid-cols-[1fr_auto_1fr] lg:items-end lg:gap-8">
        <div className="grid justify-items-center gap-1 text-center lg:justify-items-start lg:gap-2 lg:justify-self-start lg:text-left">
          <h1 ref={headingRef} tabIndex={-1} className="text-3xl font-bold tracking-tight outline-none lg:text-5xl">Round {roundNumber} starts in</h1>
          <p className="text-lg text-pretty text-stage-muted lg:text-2xl">
            Find the maximum flow. You have {timeLimitMinutes} {timeLimitMinutes === 1 ? 'minute' : 'minutes'}.
          </p>
        </div>
        <div className="relative flex items-center justify-center lg:self-start">
          <span
            aria-hidden
            key={`ring-${secondsLeft}`}
            className="pointer-events-none absolute size-24 rounded-full border-4 border-stage-gold/60 motion-safe:animate-countdown-ring lg:size-36"
          />
          <p
            key={secondsLeft}
            data-testid="round-countdown"
            className="relative font-mono text-[clamp(5rem,min(3rem+7.5vw,17dvh),12rem)] leading-[0.85] font-bold text-stage-gold tabular-nums motion-safe:animate-countdown-punch"
          >
            {secondsLeft}
          </p>
        </div>
        <div className="flex flex-wrap items-center justify-center gap-3 lg:justify-end lg:justify-self-end">
          <StageButton onClick={onEndRound}>
            <Square aria-hidden />
            End round {roundNumber}
          </StageButton>
          <StageButton main disabled={skipCountdown.isPending} onClick={startNow}>
            <Play aria-hidden />
            Start now
          </StageButton>
        </div>
      </div>
      <RoundNetwork problemId={round.problemId} fill />
    </Stage>
  )
}
