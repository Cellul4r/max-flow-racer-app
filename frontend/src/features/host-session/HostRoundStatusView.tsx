import { useMemo, useRef, useState, type MouseEvent, type RefObject } from 'react'
import { Link } from 'react-router'
import { useGetScoreboard } from '@/api/generated/live-sessions/live-sessions'
import type { GameSessionResponse, HostLobbyPlayerResponse, ScoreboardResponse } from '@/api/generated/models'
import { Button } from '@/components/ui/button'
import { roundPhase, roundSecondsLeft } from '@/lib/serverClock'
import { useNow } from '@/lib/useNow'
import { EndRoundDialog } from './EndRoundDialog'
import { HOST_AWAY_LIMIT_MINUTES, IDLE_LIMIT_HOURS } from './format'
import { LiveRound } from './LiveRound'
import { RoundCountdown } from './RoundCountdown'
import { RoundSummary } from './RoundSummary'

/**
 * The host's big screen once round 1 starts: the countdown over the round's network, the live round,
 * how a round changed the ranking, and the end of the game, where WEB-11d adds the podium.
 */
export function HostRoundStatusView({
  session,
  players,
  clockOffsetMs,
  mayMoveOn,
  endedHeadingRef,
}: {
  session: GameSessionResponse
  players: HostLobbyPlayerResponse[]
  clockOffsetMs: number
  /** Whether the next round may start by itself: the host is asked nothing and is connected. */
  mayMoveOn: boolean
  /** The heading once the game has ended, to move the focus to it. */
  endedHeadingRef: RefObject<HTMLHeadingElement | null>
}) {
  const nowMs = useNow()
  /** The round the host is asked about ending, and the button that asked. */
  const [ending, setEnding] = useState<{ roundNumber: number; trigger: HTMLElement } | null>(null)
  const finishedHeadingRef = useRef<HTMLHeadingElement | null>(null)

  const rounds = useMemo(() => session.rounds.toSorted((a, b) => a.roundNumber - b.roundNumber), [session.rounds])
  const activeRound = rounds.find(round => round.state === 'COUNTDOWN' || round.state === 'ACTIVE')
  const phase = activeRound && roundPhase(activeRound, clockOffsetMs, nowMs)
  const nextRound = rounds.find(round => round.state === 'PENDING')
  const lastEnded = rounds.toReversed().find(round => round.state === 'ENDED')

  // Kept up to date by SCOREBOARD_CHANGED and read again after a reconnect (useHostSessionLive).
  const board = useGetScoreboard(session.id, activeRound?.roundNumber ?? 0, {
    query: { enabled: phase === 'ACTIVE', retry: false, refetchOnWindowFocus: false },
  })

  const askToEnd = (roundNumber: number) => (event: MouseEvent<HTMLButtonElement>) =>
    setEnding({ roundNumber, trigger: event.currentTarget })
  const questionClosed = () => {
    // Once the round has ended, the button that opened the question is gone.
    const next = finishedHeadingRef.current ?? endedHeadingRef.current ?? ending?.trigger
    setEnding(null)
    next?.focus()
  }

  return (
    <>
      {activeRound && phase === 'ACTIVE' ? (
        <LiveRound
          key={activeRound.roundNumber}
          round={activeRound}
          rounds={rounds}
          players={players}
          board={board}
          secondsLeft={roundSecondsLeft(activeRound, clockOffsetMs, nowMs)}
          nowMs={nowMs}
          onEndRound={askToEnd(activeRound.roundNumber)}
        />
      ) : activeRound ? (
        <RoundCountdown
          key={activeRound.roundNumber}
          sessionId={session.id}
          round={activeRound}
          secondsLeft={roundSecondsLeft(activeRound, clockOffsetMs, nowMs)}
          onEndRound={askToEnd(activeRound.roundNumber)}
        />
      ) : session.state === 'BETWEEN_ROUNDS' && nextRound ? (
        <RoundSummary
          session={session}
          endedRound={lastEnded?.roundNumber ?? nextRound.roundNumber - 1}
          nextRound={nextRound}
          mayMoveOn={mayMoveOn}
          headingRef={finishedHeadingRef}
        />
      ) : (
        <main className="mx-auto flex w-full max-w-3xl flex-1 flex-col items-center justify-center gap-6 px-4 py-12 text-center sm:px-6">
          <h1 ref={endedHeadingRef} tabIndex={-1} className="text-3xl font-semibold text-foreground outline-none">This game has ended</h1>
          <p className="text-base text-pretty text-muted-foreground">{whyItEnded(session)}</p>
          <Button asChild className="h-11 px-5">
            <Link to="/host/games">Back to My games</Link>
          </Button>
        </main>
      )}
      {ending ? (
        <EndRoundDialog
          sessionId={session.id}
          roundNumber={ending.roundNumber}
          ended={activeRound?.roundNumber !== ending.roundNumber}
          consequence={whatEndingDoes(phase === 'COUNTDOWN', board.data)}
          onClosed={questionClosed}
        />
      ) : null}
    </>
  )
}

function whatEndingDoes(countingDown: boolean, board: ScoreboardResponse | undefined): string {
  if (countingDown) return 'Everyone gets 0 points for this round.'
  const solving = board?.rows.filter(row => row.status === 'RACING').length
  if (!solving) return 'Players still solving get 0 points for this round.'
  return `${solving === 1 ? '1 player is' : `${solving} players are`} still solving. They get 0 points for this round.`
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
