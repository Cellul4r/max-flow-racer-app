import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { moveToStep, startAttempt, submitFinalAnswer, submitMove, undo } from '../rules/attempt'
import type { Attempt, AttemptResult } from '../rules/attempt'
import { MoveList } from './MoveList'
import type { Mode } from '../rules/moves'
import { ruleExamples } from '../rules/ruleExamples'

const { graph, moves, finalAnswers } = ruleExamples

function accepted(result: AttemptResult): Attempt {
  if ('problem' in result) throw new Error(result.problem.message)
  return result.attempt
}

const played = (mode: Mode, ...names: string[]) =>
  names.reduce((attempt, name) => accepted(submitMove(attempt, moves[name])), startAttempt(graph, mode))

function show(attempt: Attempt, viewed: { step: number | null } | null = null) {
  const actions = { onOpen: vi.fn(), onUndo: vi.fn(), onRedo: vi.fn() }
  const { container } = render(<MoveList attempt={attempt} viewed={viewed} {...actions} />)
  return { user: userEvent.setup(), container, ...actions }
}

const rows = () => within(screen.getByRole('list', { name: 'Move history' })).getAllByRole('button')
const words = () => rows().map(row => row.textContent)
const button = (name: string) => screen.getByRole('button', { name })

describe('MoveList', () => {
  it('starts with the original network, and says where the moves will be', () => {
    show(startAttempt(graph, 'GUIDED'))

    expect(words()).toEqual(['StartOriginal networkCurrent'])
    expect(screen.getByText('Your saved moves show up here.')).toBeInTheDocument()
    expect(button('Undo')).toBeDisabled()
    expect(button('Redo')).toBeDisabled()
  })

  it('shows each move with its path and bottleneck as entered, and where the player is', async () => {
    const { user, onUndo } = show(played('GUIDED', 'S-2-T', 'S-3-T'))

    expect(words()).toEqual(['StartOriginal network', 'Move 1S → 2 → TBottleneck 2', 'Move 2S → 3 → TBottleneck 2Current'])
    expect(rows()[2]).toHaveAttribute('aria-current', 'step')
    expect(rows()[1]).not.toHaveAttribute('aria-current')
    expect(screen.queryByText('Your saved moves show up here.')).not.toBeInTheDocument()
    expect(screen.queryByText('A new move removes the undone ones.')).not.toBeInTheDocument()
    expect(button('Redo')).toBeDisabled()
    await user.click(button('Undo'))
    expect(onUndo).toHaveBeenCalledOnce()
  })

  it('keeps undone moves in the list, and says what a new move does to them (FR-073)', async () => {
    const { user, onRedo, onOpen } = show(accepted(undo(played('GUIDED', 'S-2-T', 'S-3-T'))))

    expect(words()).toEqual(['StartOriginal network', 'Move 1S → 2 → TBottleneck 2Current', 'Move 2S → 3 → TBottleneck 2Undone'])
    expect(screen.getByText('A new move removes the undone ones.')).toBeInTheDocument()
    await user.click(button('Redo'))
    expect(onRedo).toHaveBeenCalledOnce()
    await user.click(rows()[2])
    expect(onOpen).toHaveBeenLastCalledWith(2)
  })

  it('has nothing to undo at the start, also with every move undone', () => {
    show(accepted(moveToStep(played('GUIDED', 'S-2-T', 'S-3-T'), null)))

    expect(words()[0]).toBe('StartOriginal networkCurrent')
    expect(button('Undo')).toBeDisabled()
    expect(button('Redo')).toBeEnabled()
  })

  it('opens every row, and shows which one the player is looking at', async () => {
    const { user, onOpen } = show(played('GUIDED', 'S-2-T'), { step: null })

    expect(rows().map(row => row.getAttribute('aria-pressed'))).toEqual(['true', 'false'])
    for (const row of rows()) await user.click(row)
    expect(onOpen.mock.calls).toEqual([[null], [1]])
  })

  it('looks the same for a right and a wrong Challenge move (FR-075)', () => {
    const [right, wrong] = ['S-2-T', 'S-2-T with a wrong number'].map(name => show(played('CHALLENGE', name)).container)

    expect(wrong.innerHTML).toBe(right.innerHTML)
    expect(right.querySelector('ol')!.innerHTML).not.toMatch(/success|destructive/)
  })

  it('locks Undo and Redo after the end, but still opens the moves', async () => {
    const solved = finalAnswers.find(example => example.failure === null)!
    const { user, onOpen } = show(accepted(submitFinalAnswer(played('GUIDED', ...solved.moves), solved.answer)))

    expect(button('Undo')).toBeDisabled()
    expect(button('Redo')).toBeDisabled()
    await user.click(rows()[1])
    expect(onOpen).toHaveBeenCalledWith(1)
  })

  it('has Restart only where the page offers it, and only with moves to clear', async () => {
    show(played('CHALLENGE', 'S-2-T'))
    expect(screen.queryByRole('button', { name: 'Restart' })).not.toBeInTheDocument()

    const onRestart = vi.fn()
    const list = (attempt: Attempt) => <MoveList attempt={attempt} viewed={null} onOpen={vi.fn()} onUndo={vi.fn()} onRedo={vi.fn()} onRestart={onRestart} />
    const { rerender } = render(list(startAttempt(graph, 'CHALLENGE')))
    expect(button('Restart')).toBeDisabled()
    // Undone moves are still in the list, so there is something to clear.
    rerender(list(accepted(undo(played('CHALLENGE', 'S-2-T')))))
    await userEvent.click(button('Restart'))
    expect(onRestart).toHaveBeenCalledTimes(1)
  })
})
