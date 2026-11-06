import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { MoveEditor } from './MoveEditor'
import { initialCapacities, initialSession, network } from './model'
import type { Stage } from './model'

describe('manual move editor', () => {
  it('requires a bottleneck and keeps both residual fields unchanged until the player edits them', async () => {
    const user = userEvent.setup()
    const onStage = vi.fn()
    const onSave = vi.fn()
    const props = {
      graph: network,
      session: { ...initialSession(), started: true, path: ['sa:f', 'ab:f', 'bd:f', 'dt:f'] },
      snapshot: initialCapacities(network), expanded: true, choices: [],
      onExpand: vi.fn(), onClear: vi.fn(), onArc: vi.fn(), onStage, onSave, onInvalid: vi.fn(), onDirtyChange: vi.fn(), onBackNode: vi.fn(),
    }
    const { rerender } = render(<MoveEditor {...props} stage={1} />)
    await user.click(screen.getByRole('button', { name: /Edit residual capacities/ }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Enter a positive whole number.')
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
    expect(onSave).toHaveBeenCalledWith(3, expect.objectContaining({ 'sa:f': '5', 'sa:r': '0' }))
  })
})
