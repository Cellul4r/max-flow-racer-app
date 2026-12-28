import { memo } from 'react'
import { Handle, Position } from '@xyflow/react'
import type { Node, NodeProps } from '@xyflow/react'
import type { NodeRole } from '@/components/network/layout'
import { cn } from '@/lib/utils'

export type DrawnNode = Node<{
  label: string
  role: NodeRole
  /** On the path, or chosen as reachable. */
  chosen: boolean
  /** The last node of the path. */
  current: boolean
  /** The path can go here next. */
  available: boolean
  disabled: boolean
  /** The player is choosing reachable nodes, not a path. */
  reachable: boolean
}, 'board'>

/** A node: a circle inside a slightly larger round area that can be tapped. */
export const BoardNode = memo(function BoardNode({ data }: NodeProps<DrawnNode>) {
  const { label, role, chosen, current, available, disabled, reachable } = data
  return (
    <>
      {/* React Flow only draws an edge between two of these; the board's edges bring their own lines. */}
      <Handle type="source" position={Position.Top} isConnectable={false} className="opacity-0" />
      <Handle type="target" position={Position.Top} isConnectable={false} className="opacity-0" />
      <button
        type="button"
        data-testid={`node-${label}`}
        data-available={available}
        disabled={disabled}
        aria-pressed={chosen}
        aria-label={`${chosen ? 'Unselect' : 'Select'} ${reachable ? 'reachable ' : ''}node ${label}${role === 'inner' ? '' : ` (${role})`}`}
        aria-description={available ? 'Available next node in your displayed graph' : undefined}
        // One that can't be chosen lets a tap through, to the number of an edge right beside it.
        className="group pointer-events-auto grid size-full cursor-pointer touch-none place-items-center rounded-full outline-none! disabled:pointer-events-none"
      >
        <span
          className={cn(
            'grid size-12 place-items-center rounded-full border-2 border-primary text-lg font-[650] transition-colors duration-100 motion-reduce:transition-none',
            lookOf({ role, chosen, current }),
            available && 'outline-2 outline-offset-4 outline-primary outline-dashed',
            'group-focus-visible:outline-3 group-focus-visible:outline-offset-3 group-focus-visible:outline-ring group-focus-visible:outline-solid',
          )}
        >
          {label}
        </span>
      </button>
    </>
  )
})

function lookOf({ role, chosen, current }: Pick<DrawnNode['data'], 'role' | 'chosen' | 'current'>) {
  if (current) {
    return 'bg-primary text-primary-foreground shadow-[0_0_0_5px_var(--selection-halo)] group-enabled:group-hover:bg-primary-hover group-enabled:group-active:bg-primary-pressed'
  }
  if (chosen) return 'bg-accent text-accent-foreground shadow-[0_0_0_4px_var(--node-halo)]'
  if (role === 'source') return 'bg-card text-primary shadow-[0_0_0_4px_var(--node-halo)] group-enabled:group-hover:bg-accent'
  if (role === 'sink') return 'border-foreground bg-foreground text-card shadow-[0_0_0_4px_var(--muted)] group-enabled:group-hover:border-primary'
  return 'border-[1.5px] border-input bg-card text-foreground shadow-[0_2px_7px_var(--shadow-soft)] group-enabled:group-hover:border-primary group-enabled:group-hover:bg-accent'
}
