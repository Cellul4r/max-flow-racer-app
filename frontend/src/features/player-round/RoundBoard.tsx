import type { ReactNode } from 'react'
import type { PlayerAttemptResponse, RoundProgressResponse } from '@/api/generated/models'
import { ThemeToggle } from '@/components/layout/ThemeToggle'
import type { Attempt } from '@/features/gameplay/rules/attempt'
import { GameBoard } from '@/features/gameplay/GameBoard'
import { MODES } from '@/features/gameplay/rules/moves'
import { useBoard } from '@/features/gameplay/useBoard'
import type { BoardActions } from '@/features/gameplay/useBoard'
import { RoundTimer } from './RoundTimer'

/** The board of a real round. The server checks and saves everything the player does on it. */
export function RoundBoard({ round, rounds, view, attempt, actions, said, notices, clockOffsetMs }: {
  round: RoundProgressResponse
  /** How many the game has. */
  rounds: number
  view: PlayerAttemptResponse
  attempt: Attempt
  actions: BoardActions
  /** Something to tell the player at the start. */
  said?: string
  notices: ReactNode
  clockOffsetMs: number
}) {
  const challenge = view.mode === 'CHALLENGE'
  // Guided Mode never keeps a wrong move, so there is nothing to start over from.
  const board = useBoard(attempt, challenge ? actions : { ...actions, restart: undefined }, said)
  return (
    <GameBoard
      board={board}
      title={`Round ${round.roundNumber}`}
      longTitle={`Round ${round.roundNumber} of ${rounds}`}
      mode={MODES[view.mode]}
      timer={<RoundTimer round={round} clockOffsetMs={clockOffsetMs} />}
      notice={notices}
      tools={<ThemeToggle />}
      wrongAnswers={challenge ? { count: view.incorrectFinalSubmissions, costPoints: view.penaltiesEnabled } : undefined}
    />
  )
}
