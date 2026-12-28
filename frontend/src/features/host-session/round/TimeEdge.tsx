import { cn } from '@/lib/utils'

const NODE = 'grid size-9 shrink-0 place-items-center rounded-full border-3 border-stage-foreground font-mono text-lg font-bold shadow-[0_4px_12px_-4px_rgba(11,17,32,0.4)] lg:size-14 lg:text-2xl'

/**
 * The round's time as flow along an edge from S to T, in the game's own drawing style: the round
 * is over when it reaches T. `share` is the part of the time that is over, from 0 to 1. Decoration
 * beside the timer, which says the same in numbers. Uses GPU-composited scaleX rather than width.
 */
export function TimeEdge({ share, urgent = false }: { share: number; urgent?: boolean }) {
  const clamped = Math.min(1, Math.max(0, share))
  const nearSink = urgent || clamped >= 0.9

  return (
    <div aria-hidden className="flex items-center">
      <span className={NODE}>S</span>
      <span className="relative h-2.5 flex-1 overflow-hidden bg-stage-line/70 lg:h-3.5">
        <span
          data-testid="time-flow"
          data-share={clamped.toFixed(4)}
          className="absolute inset-0 origin-left bg-stage-gold transition-transform duration-300 ease-out motion-reduce:transition-none"
          style={{ transform: `scaleX(${clamped})` }}
        />
        {clamped > 0 && clamped < 1 ? (
          <span className="pointer-events-none absolute inset-y-0 left-0 w-1/4 bg-gradient-to-r from-transparent via-white/55 to-transparent motion-safe:animate-flow-pulse motion-reduce:hidden" />
        ) : null}
      </span>
      <svg
        viewBox="0 0 12 16"
        className={cn('-ml-px h-6 shrink-0 transition-colors duration-500 lg:h-9', nearSink ? 'fill-stage-gold' : 'fill-stage-line')}
      >
        <path d="M0 0 12 8 0 16Z" />
      </svg>
      <span className={cn(NODE, 'bg-stage-foreground text-stage transition-shadow duration-500', nearSink && 'ring-4 ring-stage-gold/45')}>
        T
      </span>
    </div>
  )
}
