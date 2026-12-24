import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { MoveEditor } from './MoveEditor'
import { residualEdges, startingSnapshot } from '@/features/gameplay/residual'
import { network } from './network'
import { newSession } from './session'
import type { Stage } from './session'

describe('manual move editor', () => {
  it('requires a bottleneck and keeps both residual fields unchanged until the player edits them', async () => {
    const user = userEvent.setup()
    const onStage = vi.fn()
    const onSave = vi.fn()
    const props = {
      graph: network,
      session: { ...newSession(network), started: true, path: ['1:FORWARD', '3:FORWARD', '5:FORWARD', '8:FORWARD'].map(key => residualEdges(network).find(edge => edge.key === key)!) },
      snapshot: startingSnapshot(network), expanded: true, choices: [],
      onExpand: vi.fn(), onClear: vi.fn(), onEdge: vi.fn(), onStage, onSave, onInvalid: vi.fn(), onDirtyChange: vi.fn(), onBackNode: vi.fn(),
    }
    const { rerender } = render(<MoveEditor {...props} stage={1} />)
    await user.click(screen.getByRole('button', { name: /Edit residual capacities/ }))
    expect(await screen.findByRole('alert')).toHaveTextContent('The bottleneck must be a whole number from 1 to 9,999.')
    expect(onStage).not.toHaveBeenCalled()
    await user.type(screen.getByLabelText('Bottleneck value'), '3')
    await user.click(screen.getByRole('button', { name: /Edit residual capacities/ }))
    expect(onStage).toHaveBeenCalledWith(2)
    rerender(<MoveEditor {...props} stage={2 as Stage} />)
    expect(screen.getByLabelText('New residual S to A')).toHaveValue('8')
    expect(screen.getByLabelText('New residual A to S')).toHaveValue('0')
    await user.clear(screen.getByLabelText('New residual S to A'))
    await user.type(screen.getByLabelText('New residual S to A'), '5')
    // Editing one direction never silently changes its paired value.
    expect(screen.getByLabelText('New residual A to S')).toHaveValue('0')
    await user.click(screen.getByRole('button', { name: /Check & record move/ }))
    // Only what the player changed is sent, as the API expects.
    expect(onSave).toHaveBeenCalledWith({
      path: [1, 3, 5, 8].map(edge => ({ edge, direction: 'FORWARD' })), bottleneck: 3,
      edits: [{ edge: 1, direction: 'FORWARD', capacity: 5 }],
    })
  })

  it('says which number is not allowed, with its limit', async () => {
    const user = userEvent.setup()
    const onSave = vi.fn()
    const onInvalid = vi.fn()
    render(<MoveEditor graph={network} snapshot={startingSnapshot(network)} stage={2} expanded choices={[]}
      session={{ ...newSession(network), started: true, path: residualEdges(network).filter(edge => ['1:FORWARD', '4:FORWARD', '7:FORWARD'].includes(edge.key)) }}
      onExpand={vi.fn()} onStage={vi.fn()} onClear={vi.fn()} onEdge={vi.fn()} onSave={onSave} onInvalid={onInvalid} onDirtyChange={vi.fn()} onBackNode={vi.fn()} />)

    await user.clear(screen.getByLabelText('New residual A to S'))
    await user.type(screen.getByLabelText('New residual A to S'), '10000')
    await user.click(screen.getByRole('button', { name: /Check & record move/ }))

    expect(await screen.findByText('Edge A->S must be a whole number from 0 to 9,999.')).toBeInTheDocument()
    expect(onInvalid).toHaveBeenCalledWith('The bottleneck must be a whole number from 1 to 9,999.', 'bottleneck')
    expect(onSave).not.toHaveBeenCalled()
  })
})
