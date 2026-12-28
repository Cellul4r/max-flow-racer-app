import { useEffect, useRef } from 'react'
import type { Graph } from '@/api/generated/models'
import { cn } from '@/lib/utils'
import { pathNodes } from '../rules/path'
import { nodeName } from '../rules/residual'
import type { ResidualEdge, Snapshot } from '../rules/residual'

/**
 * The chosen path laid out flat, drawn like on the board: circles joined by thick lines, dashed and
 * amber for a backward edge. It scrolls sideways and keeps its newest node in view. With a snapshot
 * each line carries its capacity, and a long path wraps instead: no number may be out of sight.
 */
export function PathStrip({ graph, path, snapshot, onNode }: {
  graph: Graph
  path: ResidualEdge[]
  snapshot?: Snapshot
  onNode: (id: number) => void
}) {
  const strip = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (strip.current) strip.current.scrollLeft = strip.current.scrollWidth
  }, [path.length])

  return (
    <div
      ref={strip}
      role="group"
      aria-label="Selected path"
      className={cn('flex min-w-0 items-center', snapshot ? 'flex-wrap' : 'touch-pan-x touch-pinch-zoom overflow-x-auto overscroll-x-contain [scrollbar-width:none]')}
    >
      {pathNodes(graph, path).map((id, index) => {
        const label = nodeName(graph, id)
        const edge = index > 0 ? path[index - 1] : null
        const last = index === path.length
        return (
          <span key={id} className="flex shrink-0 items-center">
            {edge ? <PathLine backward={edge.direction === 'BACKWARD'} capacity={snapshot?.[edge.key]} /> : null}
            <button
              type="button"
              aria-label={`Take ${label} off the path`}
              onClick={() => onNode(id)}
              className="group -mx-1 grid size-11 shrink-0 cursor-pointer place-items-center rounded-full outline-none"
            >
              <span
                className={cn(
                  'grid size-8.5 place-items-center rounded-full border-2 border-primary text-sm font-semibold group-focus-visible:outline-3 group-focus-visible:outline-offset-1 group-focus-visible:outline-ring',
                  last
                    ? 'bg-primary text-primary-foreground group-hover:bg-primary-hover group-active:bg-primary-pressed'
                    : 'bg-accent text-accent-foreground group-hover:bg-interactive-hover group-active:bg-interactive-pressed',
                )}
              >
                {label}
              </span>
            </button>
          </span>
        )
      })}
    </div>
  )
}

function PathLine({ backward, capacity }: { backward: boolean; capacity?: number }) {
  return (
    <span data-backward={backward} className={cn('relative flex h-6 shrink-0 items-center', capacity === undefined ? 'w-5' : 'w-11', backward ? 'text-(--edge-backward)' : 'text-primary')}>
      <span aria-hidden className={cn('flex-1 border-t-3 border-current', backward && 'border-dashed')} />
      <span aria-hidden className="size-0 border-y-5 border-l-7 border-y-transparent border-l-current" />
      {capacity === undefined ? null : (
        <span
          className={cn(
            'absolute top-1/2 left-[calc(50%-0.25rem)] grid h-6 min-w-7 -translate-1/2 place-items-center rounded-[5px] border-2 border-current px-1 text-sm leading-none font-semibold tabular-nums',
            backward ? 'bg-(--warning-surface)' : 'bg-accent',
          )}
        >
          {capacity}
        </span>
      )}
    </span>
  )
}
