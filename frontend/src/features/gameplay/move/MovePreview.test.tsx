import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { startAttempt, submitMove, undo } from '../rules/attempt'
import type { Attempt, AttemptResult } from '../rules/attempt'
import { MovePreview } from './MovePreview'
import { ruleExamples } from '../rules/ruleExamples'

const { graph, moves } = ruleExamples

function accepted(result: AttemptResult): Attempt {
  if ('problem' in result) throw new Error(result.problem.message)
  return result.attempt
}

const twoMoves = ['S-2-T', 'S-3-T'].reduce((attempt, name) => accepted(submitMove(attempt, moves[name])), startAttempt(graph, 'GUIDED'))

function show(attempt: Attempt, step: number | null) {
  const actions = { onBack: vi.fn(), onContinue: vi.fn() }
  render(<MovePreview attempt={attempt} step={step} {...actions} />)
  return { user: userEvent.setup(), ...actions }
}

const buttons = () => screen.getAllByRole('button').map(button => button.textContent)

describe('MovePreview', () => {
  it('says whose numbers show, and leads back or on from there', async () => {
    const { user, onBack, onContinue } = show(twoMoves, 1)

    expect(screen.getByRole('status')).toHaveTextContent('This is your network after move 1.')
    await user.click(screen.getByRole('button', { name: 'Back to current' }))
    expect(onBack).toHaveBeenCalledOnce()
    await user.click(screen.getByRole('button', { name: 'Continue from here' }))
    expect(onContinue).toHaveBeenCalledOnce()
  })

  it('names the start, and a move by its place in the list', () => {
    show(twoMoves, null)
    expect(screen.getByRole('status')).toHaveTextContent('This is the network before your first move.')
  })

  it('counts the moves as the list does, not the ones that are gone', () => {
    // The third move saved takes the second place in the list.
    show(accepted(undo(accepted(submitMove(accepted(undo(twoMoves)), moves['S-3-T'])))), 3)
    expect(screen.getByRole('status')).toHaveTextContent('This is your network after move 2.')
    expect(buttons()).toEqual(['Back to current', 'Continue from here'])
  })

  it('only leads back from the current move, and after the end', () => {
    show(twoMoves, 2)
    expect(buttons()).toEqual(['Back'])
  })

  it('only leads back after the end', () => {
    show({ ...twoMoves, status: 'VERIFIED_FINISHED' }, 1)
    expect(buttons()).toEqual(['Back'])
  })
})
