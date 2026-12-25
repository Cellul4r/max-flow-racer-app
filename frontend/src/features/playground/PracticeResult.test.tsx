import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, it, vi } from 'vitest'
import { startAttempt, submitMove, undo } from '@/features/gameplay/attempt'
import type { AttemptResult } from '@/features/gameplay/attempt'
import { ruleExamples } from '@/features/gameplay/ruleExamples'
import { PracticeResult } from './PracticeResult'

const { graph, moves } = ruleExamples

function accepted(result: AttemptResult) {
  if ('problem' in result) throw new Error(result.problem.message)
  return result.attempt
}
const after = (...names: string[]) => names.reduce((attempt, name) => accepted(submitMove(attempt, moves[name])), startAttempt(graph, 'GUIDED'))

it('shows the maximum flow and the number of moves, and starts the same network again', async () => {
  const onAgain = vi.fn()
  render(<PracticeResult attempt={after('S-2-T', 'S-3-T', 'S-2-3-T last')} onAgain={onAgain} />)

  expect(screen.getByRole('heading', { name: 'You solved it!' })).toHaveFocus()
  expect(screen.getByText('5')).toBeInTheDocument()
  expect(screen.getByText('Maximum flow, in 3 moves')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Try this one again' }))
  expect(onAgain).toHaveBeenCalledOnce()
})

it('counts only the moves that led there, not the undone ones', () => {
  render(<PracticeResult attempt={accepted(undo(after('S-2-T', 'S-3-T')))} onAgain={() => {}} />)
  expect(screen.getByText('2')).toBeInTheDocument()
  expect(screen.getByText('Maximum flow, in 1 move')).toBeInTheDocument()
})
