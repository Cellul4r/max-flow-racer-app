import { act, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { ComponentProps } from 'react'
import { MemoryRouter } from 'react-router'
import { startAttempt, submitMove } from '../rules/attempt'
import type { FlowCanvas } from '../board/FlowCanvas'
import { ReplayBoard } from './ReplayBoard'
import { ruleExamples } from '../rules/ruleExamples'

// The network needs a real browser; e2e/replay.spec.ts watches it. Here it says what it was given.
vi.mock('../board/FlowCanvas', () => ({
  FlowCanvas: ({ mode, path, snapshot, changed, locked }: ComponentProps<typeof FlowCanvas>) => (
    <p data-testid="network">{JSON.stringify({ mode, lit: path?.length ?? null, left: snapshot['1:FORWARD'], changed, locked })}</p>
  ),
}))

const { graph, moves } = ruleExamples
const attempt = ['S-2-T', 'S-3-T', 'S-2-3-T last'].reduce((before, name) => {
  const result = submitMove(before, moves[name])
  if ('problem' in result) throw new Error(result.problem.message)
  return result.attempt
}, startAttempt(graph, 'GUIDED'))

async function open(props: Partial<ComponentProps<typeof ReplayBoard>> = {}) {
  const onClose = vi.fn()
  render(<MemoryRouter><ReplayBoard attempt={attempt} onClose={onClose} {...props} /></MemoryRouter>)
  // Its code is loaded on demand.
  await act(() => vi.dynamicImportSettled())
  return { onClose, sheet: within(screen.getByRole('region', { name: 'Replay' })) }
}
const network = () => JSON.parse(screen.getByTestId('network').textContent!)
const button = (name: string) => screen.getByRole('button', { name })
const press = (name: string) => act(() => button(name).click())
const after = (ms: number) => {
  for (let step = 0; step < ms / 20; step++) act(() => vi.advanceTimersByTime(20))
}

beforeEach(() => vi.useFakeTimers())
afterEach(() => vi.useRealTimers())

describe('ReplayBoard', () => {
  it('lights up the path of a move, then shows its new numbers and adds its bottleneck to the total', async () => {
    const { sheet } = await open()
    expect(sheet.getByRole('status')).toHaveTextContent('Move 1 of 3S → 2 → T adds 2')
    expect(sheet.getByTestId('total')).toHaveTextContent('0')
    expect(network()).toEqual({ mode: 'replay', lit: 0, left: 3, changed: [], locked: true })

    after(800)
    expect(network()).toMatchObject({ lit: 2, left: 3 })
    after(400)
    expect(network()).toMatchObject({ lit: 2, left: 1, changed: ['1:FORWARD', '1:BACKWARD', '4:FORWARD', '4:BACKWARD'] })
    expect(sheet.getByTestId('total')).toHaveTextContent('2')
  })

  it('ends with the whole flow on the original network and the final total', async () => {
    const { sheet } = await open()
    after(6_200)
    expect(network()).toMatchObject({ mode: 'solved', left: 0 })
    expect(sheet.getByRole('heading', { name: 'Your whole flow' })).toBeInTheDocument()
    expect(sheet.getByTestId('total')).toHaveTextContent('5')
    expect(sheet.getByText('Total flow, in 3 moves')).toBeInTheDocument()
    // Read out too: the large number itself is not.
    expect(sheet.getByRole('status')).toHaveTextContent('Your whole flowTotal flow 5')

    press('Play again')
    expect(sheet.getByRole('heading', { name: 'Move 1 of 3' })).toBeInTheDocument()
    expect(button('Pause')).toBeInTheDocument()
  })

  it('stops, goes on and steps with its buttons, and the keyboard stays on the one that was pressed', async () => {
    const { sheet } = await open()
    expect(button('Pause')).toHaveFocus()
    expect(button('Previous')).toHaveAttribute('aria-disabled', 'true')

    act(() => button('Next').focus())
    press('Next')
    expect(sheet.getByRole('heading', { name: 'Move 2 of 3' })).toBeInTheDocument()
    expect(button('Play')).toBeInTheDocument()
    press('Next')
    press('Next')
    expect(sheet.getByRole('heading', { name: 'Your whole flow' })).toBeInTheDocument()
    expect(button('Next')).toHaveAttribute('aria-disabled', 'true')
    expect(button('Next')).toHaveFocus()
    press('Next')
    expect(sheet.getByRole('heading', { name: 'Your whole flow' })).toBeInTheDocument()
    press('Previous')
    expect(sheet.getByRole('heading', { name: 'Move 3 of 3' })).toBeInTheDocument()
  })

  it('says how many moves there were, also for a single one', async () => {
    const one = submitMove(startAttempt(graph, 'GUIDED'), moves['S-2-T'])
    const { sheet } = await open({ attempt: (one as { attempt: typeof attempt }).attempt })
    press('Next')
    expect(sheet.getByText('Total flow, in 1 move')).toBeInTheDocument()
  })

  it('closes, and shows which round it is and the messages of the game', async () => {
    const { onClose } = await open({ longTitle: 'Replay of round 2', notice: <p>Connection lost</p> })
    expect(screen.getByRole('banner')).toHaveTextContent('Replay of round 2')
    expect(screen.getByText('Connection lost')).toBeInTheDocument()
    // Phones and computers have a "Close" each, and CSS shows one of them.
    act(() => screen.getAllByRole('button', { name: 'Close' })[0].click())
    expect(onClose).toHaveBeenCalledOnce()
  })
})
