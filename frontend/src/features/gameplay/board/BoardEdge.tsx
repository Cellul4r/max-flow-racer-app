import { memo } from 'react'
import { BaseEdge, EdgeLabelRenderer } from '@xyflow/react'
import type { Edge, EdgeProps } from '@xyflow/react'
import { arrowhead, curvePath, trimmed } from '@/components/network/curve'
import { FlowDots } from '@/components/network/FlowDots'
import { cn } from '@/lib/utils'
import type { Line } from './boardLayout'

export type DrawnEdge = Edge<{
  line: Line
  /** The labels of the nodes it points from and to. */
  from: string
  to: string
  capacity: number
  backward: boolean
  /** Drawn with its capacity in the original network, to choose a cut. */
  original: boolean
  /** On the path, or chosen for the cut. */
  chosen: boolean
  /** The path can go along it next. */
  available: boolean
  /** The player's flow is shown travelling along it. */
  flowing: boolean
  /** Its number has just changed in a replay. */
  pops: boolean
  disabled: boolean
}, 'board'>

/**
 * An edge with its number. Its kind shows without color too: a backward edge has long dashes, one that
 * can come next has dots, a chosen one is the thickest, and one with capacity 0 is thin with an empty
 * arrowhead (NFR-043).
 */
export const BoardEdge = memo(function BoardEdge({ id, data }: EdgeProps<DrawnEdge>) {
  if (!data) return null
  const { line: { curve, label }, from, to, capacity, backward, original, chosen, available, flowing, pops, disabled } = data
  const empty = capacity === 0
  // The line stops inside its arrowhead, so a thick one doesn't stick out past the tip.
  const shaft = trimmed(curve, { center: curve.from, radius: 0 }, { center: curve.to, radius: 6 })
  return (
    <>
      <g className={colorOf(data)}>
        <BaseEdge
          id={id}
          path={curvePath(shaft)}
          interactionWidth={14}
          style={{
            stroke: 'currentColor',
            strokeWidth: chosen ? 3.5 : available ? 2.8 : empty ? 1.1 : 1.8,
            strokeDasharray: available ? '1 7' : backward ? '6 5' : undefined,
            strokeLinecap: 'round',
          }}
        />
        {flowing ? <FlowDots path={curvePath(shaft)} rim={chosen} /> : null}
        <polygon
          points={arrowhead(curve)}
          stroke="currentColor"
          strokeWidth={chosen ? 2.5 : 1}
          strokeLinejoin="round"
          className={empty ? 'fill-(--graph-canvas)' : 'fill-current'}
        />
      </g>
      <EdgeLabelRenderer>
        {/*
          * A click bubbles to the edge around it, so the number and the line do the same. The button is
          * no larger than what shows, because the next number can be this close, and lies over the part
          * of a node's tap area outside its circle.
          */}
        <button
          type="button"
          data-testid={`${original ? 'edge' : 'residual'}-${id}`}
          data-available={available}
          disabled={disabled}
          aria-pressed={chosen}
          aria-label={`${original ? 'Select cut edge' : 'Select edge'} ${from} to ${to}, ${backward ? 'backward edge' : 'forward edge'}, ${original ? 'original capacity' : 'residual'} ${capacity}`}
          aria-description={available ? 'Available next edge in your displayed graph' : undefined}
          title={`${from} → ${to}: ${capacity}${backward ? ' (backward edge)' : ''}`}
          className="group pointer-events-auto absolute z-1 h-5.5 w-6.5 cursor-pointer touch-none rounded-[5px] focus-visible:outline-3 focus-visible:outline-offset-3 focus-visible:outline-ring disabled:cursor-default!"
          style={{ transform: `translate(-50%, -50%) translate(${label.x}px, ${label.y}px)` }}
        >
          <span
            className={cn(
              'grid size-full place-items-center rounded-[5px] border font-semibold tabular-nums',
              // A label never grows, so it can't cover its neighbors; only a wrong Challenge move has numbers this long.
              capacity > 999 ? 'text-[9px] tracking-tighter' : capacity > 99 ? 'text-[11px]' : 'text-[13px]',
              'leading-none',
              backward && !empty
                ? 'border-(--edge-backward-border) bg-(--warning-surface) text-(--edge-backward) group-enabled:group-hover:border-(--edge-backward) group-enabled:group-hover:bg-(--warning-hover)'
                : 'border-border bg-card text-foreground group-enabled:group-hover:border-primary group-enabled:group-hover:bg-accent',
              empty && 'text-muted-foreground',
              (chosen || available) && 'border-2 border-current',
              (chosen || available) && !backward && 'bg-accent text-primary',
              available && 'border-dashed font-bold',
              pops && 'motion-safe:animate-tile-pop',
            )}
          >
            {capacity}
          </span>
        </button>
      </EdgeLabelRenderer>
    </>
  )
})

function colorOf({ capacity, backward, chosen, available }: NonNullable<DrawnEdge['data']>) {
  if (capacity === 0 && !chosen) return 'text-(--edge-zero)'
  if (backward) return 'text-(--edge-backward)'
  return chosen || available ? 'text-(--graph-selected)' : 'text-(--edge-forward)'
}
