import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, it, vi } from 'vitest'
import { startAttempt, submitMove, undo } from '@/features/gameplay/rules/attempt'
import type { AttemptResult } from '@/features/gameplay/rules/attempt'
import { ruleExamples } from '@/features/gameplay/rules/ruleExamples'
import { PracticeResult } from './PracticeResult'
import { unused } from './stopwatch'

const { graph, moves } = ruleExamples

function accepted(result: AttemptResult) {
  if ('problem' in result) throw new Error(result.problem.message)
  return result.attempt
}
const after = (...names: string[]) => names.reduce((attempt, name) => accepted(submitMove(attempt, moves[name])), startAttempt(graph, 'GUIDED'))

it('shows the maximum flow and the number of moves, and goes on with the same network or a new one', async () => {
  const [onAgain, onNew, onReplay] = [vi.fn(), vi.fn(), vi.fn()]
  render(<PracticeResult attempt={after('S-2-T', 'S-3-T', 'S-2-3-T last')} stopwatch={unused} onAgain={onAgain} onNew={onNew} onReplay={onReplay} />)

  expect(screen.getByRole('heading', { name: 'You solved it!' })).toHaveFocus()
  expect(screen.getByText('5')).toBeInTheDocument()
  expect(screen.getByText('Maximum flow, in 3 moves')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Try this one again' }))
  expect(onAgain).toHaveBeenCalledOnce()
  await userEvent.click(screen.getByRole('button', { name: 'New network' }))
  expect(onNew).toHaveBeenCalledOnce()
  await userEvent.click(screen.getByRole('button', { name: 'Watch replay' }))
  expect(onReplay).toHaveBeenCalledOnce()
})

it('goes back to "Watch replay" after the replay', () => {
  render(<PracticeResult attempt={after('S-2-T')} stopwatch={unused} replayed onAgain={() => {}} onNew={() => {}} onReplay={() => {}} />)
  expect(screen.getByRole('button', { name: 'Watch replay' })).toHaveFocus()
})

it('shows the time when the player used the timer', () => {
  render(<PracticeResult attempt={after('S-2-T')} stopwatch={{ before: 125_900, since: null }} onAgain={() => {}} onNew={() => {}} onReplay={() => {}} />)
  expect(screen.getByText('Maximum flow, with 1 move in 2:05')).toBeInTheDocument()
})

it('counts only the moves that led there, not the undone ones', () => {
  render(<PracticeResult attempt={accepted(undo(after('S-2-T', 'S-3-T')))} stopwatch={unused} onAgain={() => {}} onNew={() => {}} onReplay={() => {}} />)
  expect(screen.getByText('2')).toBeInTheDocument()
  expect(screen.getByText('Maximum flow, in 1 move')).toBeInTheDocument()
})
