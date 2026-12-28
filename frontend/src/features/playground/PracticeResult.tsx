import { useEffect, useRef } from 'react'
import { Play } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { activeMoves } from '@/features/gameplay/rules/attempt'
import type { Attempt } from '@/features/gameplay/rules/attempt'
import { EditorSheet } from '@/features/gameplay/EditorParts'
import { formatTimer } from '@/lib/serverClock'
import { isUsed } from './stopwatch'
import type { Stopwatch } from './stopwatch'

/** What a player sees after a right answer in practice, beside their flow moving through the network (FR-068). */
export function PracticeResult({ attempt, stopwatch, replayed = false, onAgain, onNew, onReplay }: {
  attempt: Attempt
  /** It stopped with the right answer. Its time shows only if the player used it. */
  stopwatch: Stopwatch
  /** The player comes back from the replay. */
  replayed?: boolean
  onAgain: () => void
  onNew: () => void
  onReplay: () => void
}) {
  const title = useRef<HTMLHeadingElement>(null)
  const replay = useRef<HTMLButtonElement>(null)
  // The button that was pressed is gone, so the keyboard goes on from here.
  useEffect(() => (replayed ? replay : title).current?.focus({ preventScroll: true }), [replayed])
  const moves = activeMoves(attempt)
  // A verified flow is exactly what the moves sent.
  const flow = moves.reduce((total, { bottleneck }) => total + bottleneck, 0)
  const count = `${moves.length} ${moves.length === 1 ? 'move' : 'moves'}`

  return (
    <EditorSheet label="Result" className="items-center justify-between px-3 pt-3 pb-3 text-center max-md:h-58 md:gap-6 md:px-5 md:pt-8 md:pb-5">
      <div className="flex w-full items-center justify-between gap-2">
        <h2 ref={title} tabIndex={-1} className="text-lg font-semibold whitespace-nowrap outline-none md:text-2xl">You solved it!</h2>
        <Button ref={replay} type="button" variant="outline" className="h-11 px-3 text-[15px]" onClick={onReplay}><Play aria-hidden />Watch replay</Button>
      </div>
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
