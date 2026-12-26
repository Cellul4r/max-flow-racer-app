import { useEffect, useRef } from 'react'
import { Button } from '@/components/ui/button'
import { activeMoves } from '@/features/gameplay/attempt'
import type { Attempt } from '@/features/gameplay/attempt'
import { EditorSheet } from '@/features/gameplay/EditorParts'
import { formatTimer } from '@/lib/serverClock'
import { isUsed } from './stopwatch'
import type { Stopwatch } from './stopwatch'

/** What a player sees after a right answer in practice, beside their flow moving through the network (FR-068). */
export function PracticeResult({ attempt, stopwatch, onAgain, onNew }: {
  attempt: Attempt
  /** It stopped with the right answer. Its time shows only if the player used it. */
  stopwatch: Stopwatch
  onAgain: () => void
  onNew: () => void
}) {
  const title = useRef<HTMLHeadingElement>(null)
  // The button that was pressed is gone, so the keyboard goes on from here.
  useEffect(() => title.current?.focus({ preventScroll: true }), [])
  const moves = activeMoves(attempt)
  // A verified flow is exactly what the moves sent.
  const flow = moves.reduce((total, { bottleneck }) => total + bottleneck, 0)
  const count = `${moves.length} ${moves.length === 1 ? 'move' : 'moves'}`

  return (
    <EditorSheet label="Result" className="items-center justify-between px-3 pt-4 pb-3 text-center max-md:h-58 md:gap-6 md:px-5 md:pt-8 md:pb-5">
      <h2 ref={title} tabIndex={-1} className="text-lg font-semibold outline-none md:text-2xl">You solved it!</h2>
      <p>
        <strong className="block text-7xl leading-none font-bold tracking-tight text-primary tabular-nums motion-safe:animate-tile-pop md:text-9xl">{flow}</strong>
        <span className="mt-1 block text-[15px] text-muted-foreground md:mt-3 md:text-base">
          {isUsed(stopwatch) ? `Maximum flow, with ${count} in ${formatTimer(stopwatch.before / 1000)}` : `Maximum flow, in ${count}`}
        </span>
      </p>
      <div className="flex w-full gap-2">
        <Button type="button" variant="outline" className="h-12 flex-auto px-3 text-base" onClick={onAgain}>Try this one again</Button>
        <Button type="button" className="h-12 flex-auto px-3 text-base" onClick={onNew}>New network</Button>
      </div>
    </EditorSheet>
  )
}
