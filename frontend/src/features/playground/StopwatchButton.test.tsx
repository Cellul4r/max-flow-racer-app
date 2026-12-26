import { act, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { StopwatchButton } from './StopwatchButton'
import { unused } from './stopwatch'

const NOON = Date.parse('2026-12-25T12:00:00Z')
beforeEach(() => { vi.useFakeTimers({ now: NOON }) })
afterEach(() => { vi.useRealTimers() })

it('shows no time until the player starts it', () => {
  const onChange = vi.fn()
  render(<StopwatchButton stopwatch={unused} over={false} onChange={onChange} />)
  expect(screen.queryByRole('timer')).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Reset timer' })).not.toBeInTheDocument()
  fireEvent.click(screen.getByRole('button', { name: 'Start timer' }))
  expect(onChange).toHaveBeenCalledExactlyOnceWith({ before: 0, since: NOON })
})

it('counts up while it runs, and stops at the time it shows', () => {
  const onChange = vi.fn()
  render(<StopwatchButton stopwatch={{ before: 60_000, since: NOON }} over={false} onChange={onChange} />)
  expect(screen.getByRole('timer')).toHaveTextContent('1:00')
  act(() => vi.advanceTimersByTime(65_000))
  expect(screen.getByRole('timer')).toHaveTextContent('2:05')
  fireEvent.click(screen.getByRole('button', { name: 'Stop timer' }))
  expect(onChange).toHaveBeenCalledExactlyOnceWith({ before: 125_000, since: null })
})

it('stands still after it is stopped, and can go on', () => {
  const onChange = vi.fn()
  render(<StopwatchButton stopwatch={{ before: 4_500_000, since: null }} over={false} onChange={onChange} />)
  act(() => vi.advanceTimersByTime(5_000))
  expect(screen.getByRole('timer')).toHaveTextContent('75:00')
  fireEvent.click(screen.getByRole('button', { name: 'Start timer' }))
  expect(onChange).toHaveBeenCalledExactlyOnceWith({ before: 4_500_000, since: NOON + 5_000 })
})

it.each([
  { is: 'runs', stopwatch: { before: 60_000, since: NOON }, button: 'Stop timer' },
  { is: 'is stopped', stopwatch: { before: 60_000, since: null }, button: 'Start timer' },
])('can be reset while it $is, and the keyboard stays at the timer', ({ stopwatch, button }) => {
  const onChange = vi.fn()
  render(<StopwatchButton stopwatch={stopwatch} over={false} onChange={onChange} />)
  fireEvent.click(screen.getByRole('button', { name: 'Reset timer' }))
  expect(onChange).toHaveBeenCalledExactlyOnceWith(unused)
  // "Reset timer" is about to go, so the focus can't stay on it.
  expect(screen.getByRole('button', { name: button })).toHaveFocus()
})

it('only shows the time once the network is solved, and nothing if it was not used', () => {
  const { rerender, container } = render(<StopwatchButton stopwatch={{ before: 125_000, since: null }} over onChange={() => {}} />)
  expect(screen.getByRole('timer')).toHaveTextContent('2:05')
  expect(screen.queryByRole('button')).not.toBeInTheDocument()
  rerender(<StopwatchButton stopwatch={unused} over onChange={() => {}} />)
  expect(container).toBeEmptyDOMElement()
})
