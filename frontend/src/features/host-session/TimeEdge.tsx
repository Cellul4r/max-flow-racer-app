const NODE = 'grid size-9 shrink-0 place-items-center rounded-full border-3 border-stage-foreground text-lg font-bold lg:size-14 lg:text-2xl'

/**
 * The round's time as flow along an edge from S to T, in the game's own drawing style: the round
 * is over when it reaches T. `share` is the part of the time that is over, from 0 to 1. Decoration
 * beside the timer, which says the same in numbers.
 */
export function TimeEdge({ share }: { share: number }) {
  return (
    <div aria-hidden className="flex items-center">
      <span className={NODE}>S</span>
      <span className="relative h-2 flex-1 bg-stage-line lg:h-3">
        <span data-testid="time-flow" className="absolute inset-y-0 left-0 bg-stage-gold" style={{ width: `${Math.min(1, Math.max(0, share)) * 100}%` }} />
      </span>
      <svg viewBox="0 0 12 16" className="-ml-px h-6 shrink-0 fill-stage-line lg:h-9"><path d="M0 0 12 8 0 16Z" /></svg>
      <span className={`${NODE} bg-stage-foreground text-stage`}>T</span>
    </div>
  )
}
