import { cn } from '@/lib/utils'

type Kind = 'forward' | 'backward' | 'available' | 'selected' | 'empty'

const colors: Record<Kind, string> = {
  forward: 'text-(--edge-forward)',
  backward: 'text-(--edge-backward)',
  available: 'text-primary',
  selected: 'text-primary',
  empty: 'text-(--edge-zero)',
}

/** A short piece of one kind of edge, drawn as on the board (BoardEdge). */
export function LegendEdge({ kind }: { kind: Kind }) {
  const backward = kind === 'backward'
  const empty = kind === 'empty'
  return <svg className={cn('h-3 w-6.5 shrink-0', colors[kind])} data-legend-kind={kind} width="26" height="12" viewBox="0 0 26 12" aria-hidden="true" focusable="false">
    <line x1={backward ? 6 : 1} x2={backward ? 25 : empty ? 19 : 20} y1="6" y2="6" stroke="currentColor" strokeWidth={kind === 'selected' ? 3.5 : empty ? 1.1 : 2}
      strokeDasharray={kind === 'available' ? '1 7' : backward ? '5 4' : undefined} strokeLinecap="round" />
    <path d={backward ? 'M 1 6 L 7 2 L 7 10 Z' : 'M 25 6 L 19 2 L 19 10 Z'} fill={empty ? 'none' : 'currentColor'} stroke={empty ? 'currentColor' : undefined} strokeLinejoin="round" />
  </svg>
}
