type Kind = 'forward' | 'backward' | 'available' | 'selected'

export function LegendEdge({ kind }: { kind: Kind }) {
  const backward = kind === 'backward'
  const variant = backward ? 'backward-line' : kind === 'available' ? 'available-line' : kind === 'selected' ? 'selected-line' : ''
  return <svg className={`legend-line ${variant}`} data-legend-kind={kind} width="26" height="12" viewBox="0 0 26 12" aria-hidden="true" focusable="false">
    <line x1={backward ? 6 : 1} x2={backward ? 25 : 20} y1="6" y2="6" stroke="currentColor" strokeWidth={kind === 'selected' ? 3.5 : 2}
      strokeDasharray={kind === 'available' ? '1 7' : backward ? '5 4' : undefined} strokeLinecap="round" />
    <path d={backward ? 'M 1 6 L 7 2 L 7 10 Z' : 'M 25 6 L 19 2 L 19 10 Z'} fill="currentColor" />
  </svg>
}
