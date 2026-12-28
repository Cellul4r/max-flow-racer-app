import { useState } from 'react'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { MoveRequest } from '@/api/generated/models'
import { Button } from '@/components/ui/button'
import { easyGraph } from '@/test/networks'
import { startAttempt, submitMove } from '../rules/attempt'
import { MoveEditor } from './MoveEditor'
import type { Mode } from '../rules/moves'
import { useMove } from './useMove'

/** The editor with a button per node in place of the board, checked in the browser like the playground. */
function Practice({ mode, saving }: { mode: Mode; saving?: boolean }) {
  const [attempt, setAttempt] = useState(() => startAttempt(easyGraph, mode))
  const move = useMove(attempt, (request: MoveRequest) => {
    const result = submitMove(attempt, request)
    if ('problem' in result) return result.problem
    setAttempt(result.attempt)
    return null
  })
  return (
    <>
      {easyGraph.nodes.map(({ id, label }) => <button key={id} onClick={() => move.tapNode(id)}>node {label}</button>)}
      <MoveEditor move={move} saving={saving} whenIdle={<Button>Submit solution</Button>} />
    </>
  )
}

function open(mode: Mode = 'GUIDED') {
  const user = userEvent.setup()
  render(<Practice mode={mode} />)
  return {
    user,
    pick: async (...labels: string[]) => { for (const label of labels) await user.click(screen.getByRole('button', { name: `node ${label}` })) },
  }
}

const strip = () => screen.getByLabelText('Selected path')
const field = (from: string, to: string) => screen.getByRole('textbox', { name: new RegExp(`^New capacity ${from} to ${to},`) })
const bottleneck = () => screen.getByRole('textbox', { name: 'How much can this path carry?' })

describe('MoveEditor', () => {
  it('shows the path as it grows, with Clear and Next in place of Submit solution', async () => {
    const { user, pick } = open()
    expect(screen.getByText('Tap S to start your path.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Submit solution' })).toBeInTheDocument()

    await pick('S', '2', '4')
    expect(strip()).toHaveTextContent('S24')
    expect(screen.queryByRole('button', { name: 'Submit solution' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled()

    await user.click(screen.getByRole('button', { name: 'Take 4 off the path' }))
    expect(strip()).toHaveTextContent('S2')
    await user.click(screen.getByRole('button', { name: 'Clear' }))
    expect(screen.getByRole('button', { name: 'Submit solution' })).toBeInTheDocument()
    // A second press of the same key must not open the final answer.
    expect(screen.getByRole('button', { name: 'Submit solution' })).not.toHaveFocus()
  })

  it('plays a whole move with Enter: each field is ready to type over', async () => {
    const { user, pick } = open()
    await pick('S', '2', '4', 'T')
    await user.click(screen.getByRole('button', { name: 'Next' }))
    // The path's own capacities, to read while the phone's keyboard covers the network.
    expect(strip()).toHaveTextContent('S92749T')
    expect(bottleneck()).toHaveFocus()

    await user.keyboard('7{Enter}')
    expect(field('S', '2')).toHaveFocus()
    expect(field('S', '2')).toHaveValue('9')
    expect(field('2', 'S')).toHaveValue('0')
    await user.keyboard('2{Enter}7{Enter}0{Enter}7{Enter}2{Enter}7{Enter}')

    expect(await screen.findByRole('status')).toHaveTextContent('Correct! Move 1 is saved.')
    expect(screen.getByText('Tap S to start your path.')).toBeInTheDocument()
  })

  it('puts the cursor in the field to fix, with the reason above it', async () => {
    const { user, pick } = open()
    await pick('S', '2', '4', 'T')
    await user.click(screen.getByRole('button', { name: 'Next' }))
    await user.keyboard('8{Enter}1{Enter}')
    await user.click(screen.getByRole('button', { name: 'Check move' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Bottleneck 8 is more than Edge 2->4 can carry.')
    expect(bottleneck()).toHaveFocus()
    expect(bottleneck()).toBeInvalid()
    expect(bottleneck()).toHaveAccessibleDescription('Bottleneck 8 is more than Edge 2->4 can carry.')

    await user.keyboard('7{Enter}')
    expect(field('S', '2')).toHaveValue('1')
    await user.click(screen.getByRole('button', { name: 'Check move' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Edge S->2 is on the path')
    expect(field('S', '2')).toHaveFocus()
    expect(field('S', '2')).toBeInvalid()
    expect(field('2', 'S')).toBeValid()
  })

  it('goes back with everything typed, and asks before a new path clears it', async () => {
    const { user, pick } = open('CHALLENGE')
    await pick('S', '2', '4', 'T')
    await user.click(screen.getByRole('button', { name: 'Next' }))
    await user.keyboard('5{Enter}4')
    expect(screen.getByRole('button', { name: 'Save move' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Back' }))
    expect(bottleneck()).toHaveValue('5')
    await user.click(screen.getByRole('button', { name: 'Back' }))

    await user.click(screen.getByRole('button', { name: 'Clear' }))
    const question = screen.getByRole('alertdialog', { name: 'Clear the numbers you typed?' })
    await user.click(within(question).getByRole('button', { name: 'Keep them' }))
    expect(strip()).toHaveTextContent('S24T')
    await user.click(screen.getByRole('button', { name: 'Next' }))
    expect(bottleneck()).toHaveValue('5')

    await pick('4')
    await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Clear them' }))
    expect(strip()).toHaveTextContent('S2')
  })
})

describe('the shake after a mistake', () => {
  // jsdom animates nothing: this only notes what the page asks to move, by its field name or its text.
  let shaken: string[] = []
  beforeEach(() => {
    shaken = []
    Object.defineProperty(Element.prototype, 'animate', {
      configurable: true,
      value(this: Element) { shaken.push(this.getAttribute('name') ?? this.textContent!) },
    })
  })
  afterEach(() => {
    Reflect.deleteProperty(Element.prototype, 'animate')
    vi.unstubAllGlobals()
  })
  const reason = 'Bottleneck 8 is more than Edge 2->4 can carry.'

  /** Enters S -> 2 -> 4 -> T, which can carry 7, with a bottleneck of 8. */
  async function enterWrongMove(mode: Mode) {
    const { user, pick } = open(mode)
    await pick('S', '2', '4', 'T')
    await user.click(screen.getByRole('button', { name: 'Next' }))
    await user.keyboard('8{Enter}')
    return user
  }

  it('moves the message and the field to fix, again for the same mistake', async () => {
    const user = await enterWrongMove('GUIDED')
    expect(shaken).toEqual([])

    await user.click(screen.getByRole('button', { name: 'Check move' }))
    await screen.findByRole('alert')
    expect(shaken).toEqual([reason, 'bottleneck'])

    await user.keyboard('{Enter}')
    await user.click(screen.getByRole('button', { name: 'Check move' }))
    await screen.findByRole('alert')
    expect(shaken).toEqual([reason, 'bottleneck', reason, 'bottleneck'])
  })

  it('moves only the message for a wrong tap, each time', async () => {
    const { pick } = open()
    await pick('T', 'T', 'S')

    expect(shaken).toEqual(['Every path starts at S.', 'Every path starts at S.'])
  })

  it('never tells that a saved Challenge move is wrong (FR-075), only that a number is not allowed', async () => {
    const user = await enterWrongMove('CHALLENGE')
    await user.clear(field('S', '2'))
    await user.click(screen.getByRole('button', { name: 'Save move' }))
    await screen.findByRole('alert')
    expect(shaken).toEqual(['Edge S->2 must be a whole number from 0 to 9,999.', 'capacities.1:FORWARD'])

    await user.keyboard('5')
    await user.click(screen.getByRole('button', { name: 'Save move' }))
    expect(await screen.findByText('Move saved. It will be checked with your final answer.')).toBeInTheDocument()
    expect(shaken).toHaveLength(2)
  })

  it('moves nothing for a player who asked for less motion', async () => {
    vi.stubGlobal('matchMedia', (query: string) => ({ matches: query === '(prefers-reduced-motion: reduce)' }))
    const { pick } = open()
    await pick('T')

    expect(screen.getByRole('alert')).toHaveTextContent('Every path starts at S.')
    expect(shaken).toEqual([])
  })
})

describe('while an answer takes long', () => {
  it('says so on the button that was pressed', async () => {
    const user = userEvent.setup()
    const { rerender } = render(<Practice mode="GUIDED" />)
    for (const label of ['S', '2', '4', 'T']) await user.click(screen.getByRole('button', { name: `node ${label}` }))
    await user.click(screen.getByRole('button', { name: 'Next' }))
    await user.type(bottleneck(), '7{Enter}')

    rerender(<Practice mode="GUIDED" saving />)
    expect(screen.getByRole('button', { name: 'Saving…' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Check move' })).not.toBeInTheDocument()
  })

  it('says so above the first step for Undo, which has no button here', () => {
    render(<Practice mode="GUIDED" saving />)
    expect(screen.getByRole('status')).toHaveTextContent('Saving…')
  })
})
