import type { ReactNode } from 'react'
import { cn } from '@/lib/utils'

type Kind = 'forward' | 'backward' | 'available' | 'selected' | 'flow' | 'empty'

/** What the lines on the board mean, and the choice to show edges with capacity 0. */
export function EdgeLegend({ network, showZero, onShowZero }: {
  /**
   * The one that shows: the residual one, also while a move is played again, or the original one to choose
   * the minimum cut, or with the flow, or with both once it is solved.
   */
  network: 'residual' | 'replay' | 'original' | 'flow' | 'solved'
  /** Without it there is no such choice. */
  showZero?: boolean
  onShowZero?: (show: boolean) => void
}) {
  if (network === 'original' || network === 'flow' || network === 'solved') {
    return (
      <>
        <Entry kind="forward">Original edge</Entry>
        {network === 'flow' ? null : <Entry kind="selected">{network === 'solved' ? 'Minimum cut' : 'Selected cut edge'}</Entry>}
        {network === 'original' ? null : <Entry kind="flow">Your flow</Entry>}
      </>
    )
  }
  return (
    <>
      <Entry kind="forward">Forward edge</Entry>
      <Entry kind="backward">Backward edge</Entry>
      <Entry kind={network === 'replay' ? 'flow' : 'available'}>{network === 'replay' ? 'Your flow' : 'Available next'}</Entry>
      {onShowZero ? <label className="flex min-h-11 cursor-pointer items-center gap-2 text-sm md:ml-auto md:text-[13px]">
        <input type="checkbox" className="size-4 cursor-pointer accent-primary" checked={showZero} onChange={event => onShowZero(event.target.checked)} />
        <EdgeLine kind="empty" />
        Show edges with capacity 0
      </label> : null}
    </>
  )
}

function Entry({ kind, children }: { kind: Kind; children: ReactNode }) {
  return <span className="flex min-h-8 items-center gap-2 text-sm text-muted-foreground md:text-[13px]"><EdgeLine kind={kind} />{children}</span>
}

const colors: Record<Kind, string> = {
  forward: 'text-(--edge-forward)',
  backward: 'text-(--edge-backward)',
  available: 'text-primary',
  selected: 'text-primary',
  flow: 'text-primary',
  empty: 'text-(--edge-zero)',
}

/** A short piece of one kind of edge, drawn as on the board (BoardEdge). */
export function EdgeLine({ kind }: { kind: Kind }) {
  if (kind === 'flow') {
    return <svg className={cn('h-3 w-6.5 shrink-0', colors[kind])} data-legend-kind={kind} width="26" height="12" viewBox="0 0 26 12" aria-hidden="true" focusable="false">
      <line x1="4" x2="22" y1="6" y2="6" stroke="currentColor" strokeWidth="6" strokeDasharray="0 9" strokeLinecap="round" />
    </svg>
  }
  const backward = kind === 'backward'
  const empty = kind === 'empty'
  return <svg className={cn('h-3 w-6.5 shrink-0', colors[kind])} data-legend-kind={kind} width="26" height="12" viewBox="0 0 26 12" aria-hidden="true" focusable="false">
    <line x1={backward ? 6 : 1} x2={backward ? 25 : empty ? 19 : 20} y1="6" y2="6" stroke="currentColor" strokeWidth={kind === 'selected' ? 3.5 : empty ? 1.1 : 2}
      strokeDasharray={kind === 'available' ? '1 7' : backward ? '5 4' : undefined} strokeLinecap="round" />
    <path d={backward ? 'M 1 6 L 7 2 L 7 10 Z' : 'M 25 6 L 19 2 L 19 10 Z'} fill={empty ? 'none' : 'currentColor'} stroke={empty ? 'currentColor' : undefined} strokeLinejoin="round" />
  </svg>
}
