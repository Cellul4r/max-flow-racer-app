import { Eye, Redo2, Undo2 } from 'lucide-react'
import type { ReactNode } from 'react'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'
import { activeMoves, visibleHistory } from '../rules/attempt'
import type { Attempt } from '../rules/attempt'
import { movePath, pathNodes } from '../rules/path'
import { nodeName } from '../rules/residual'

/**
 * The player's moves as stops on one line, from the start to the last one listed, with Undo and Redo.
 * The line is dashed after the current move. Nothing here says whether a move was right (FR-075).
 */
export function MoveList({ attempt, viewed, onOpen, onUndo, onRedo, onRestart }: {
  attempt: Attempt
  /** The move the player is looking at; its step is null for the start. */
  viewed: { step: number | null } | null
  onOpen: (step: number | null) => void
  onUndo: () => void
  onRedo: () => void
  /** Clears the list. Without it there is no "Restart". */
  onRestart?: () => void
}) {
  const { graph, head } = attempt
  const moves = visibleHistory(attempt)
  const someUndone = moves.some(move => move.undone)
  const solving = attempt.status === 'SOLVING'
  return (
    <div className="flex min-h-0 flex-col gap-3">
      <div className="flex shrink-0 gap-2">
        <Button type="button" variant="outline" className="h-11 flex-1" disabled={!solving || head === null} onClick={onUndo}><Undo2 aria-hidden /> Undo</Button>
        <Button type="button" variant="outline" className="h-11 flex-1" disabled={!solving || !someUndone} onClick={onRedo}><Redo2 aria-hidden /> Redo</Button>
        {onRestart ? <Button type="button" variant="outline" className="h-11 flex-1" disabled={!solving || moves.length === 0} onClick={onRestart}>Restart</Button> : null}
      </div>
      {/* The padding leaves room for the rows' focus rings, which this would cut off when it scrolls. */}
      <ol aria-label="Move history" className="-mx-1 min-h-0 overscroll-contain px-1 py-1 max-md:overflow-y-auto">
        <Stop
          title="Start"
          detail="Original network"
          current={head === null}
          viewed={viewed?.step === null}
          after={moves[0]?.undone ? 'dashed' : moves[0] ? 'solid' : undefined}
          onOpen={() => onOpen(null)}
        />
        {moves.map(({ step, number, move, current, undone }, index) => (
          <Stop
            key={step}
            number={number}
            title={pathNodes(graph, movePath(graph, move)).map(id => nodeName(graph, id)).join(' → ')}
            detail={<>Bottleneck <span className="font-semibold tabular-nums">{move.bottleneck}</span></>}
            current={current}
            undone={undone}
            viewed={viewed?.step === step}
            before={undone ? 'dashed' : 'solid'}
            after={moves[index + 1]?.undone ? 'dashed' : moves[index + 1] ? 'solid' : undefined}
            onOpen={() => onOpen(step)}
          />
        ))}
      </ol>
      {moves.length === 0 ? <p className="text-sm text-muted-foreground">Your saved moves show up here.</p> : null}
      {someUndone && solving ? <p className="shrink-0 text-[13px] text-muted-foreground">A new move removes the undone ones.</p> : null}
    </div>
  )
}

type Line = 'solid' | 'dashed'

/** One row: a circle on the line, and what happened there. */
function Stop({ number, title, detail, current, undone = false, viewed, before, after, onOpen }: {
  /** None for the start, which is a small circle. */
  number?: number
  title: string
  detail: ReactNode
  current: boolean
  undone?: boolean
  viewed: boolean
  before?: Line
  after?: Line
  onOpen: () => void
}) {
  return (
    <li>
      <button
        type="button"
        aria-pressed={viewed}
        aria-current={current ? 'step' : undefined}
        onClick={onOpen}
        className={cn(
          'relative flex min-h-14 w-full cursor-pointer items-center gap-3 rounded-lg px-2 py-2 text-left outline-none focus-visible:ring-3 focus-visible:ring-ring/50',
          viewed ? 'bg-accent text-accent-foreground' : 'hover:bg-interactive-hover active:bg-interactive-pressed',
        )}
      >
        <span aria-hidden className={cn('absolute top-0 left-[1.3125rem] h-1/2', lineOf(before))} />
        <span aria-hidden className={cn('absolute bottom-0 left-[1.3125rem] h-1/2', lineOf(after))} />
        <span className="relative grid w-7 shrink-0 place-items-center">
          <span
            className={cn(
              'grid place-items-center rounded-full border-2 text-sm leading-none font-semibold tabular-nums',
              number === undefined ? 'size-3.5' : 'size-7',
              current ? 'border-primary bg-primary text-primary-foreground'
                : undone ? 'border-dashed border-input bg-card text-muted-foreground' : 'border-primary bg-card text-primary',
            )}
          >
            {number === undefined ? null : <><span className="sr-only">Move </span>{number}</>}
          </span>
        </span>
        <span className="grid min-w-0 flex-1 gap-0.5">
          <span className={cn('text-[15px] leading-snug font-medium wrap-anywhere', undone && !viewed && 'text-muted-foreground')}>{title}</span>
          <span className={cn('text-[13px] leading-snug', !viewed && 'text-muted-foreground')}>{detail}</span>
        </span>
        {current || undone ? <span className={cn('shrink-0 text-[13px] font-semibold', current ? 'text-primary' : 'text-muted-foreground', viewed && 'text-accent-foreground')}>{current ? 'Current' : 'Undone'}</span> : null}
        {viewed ? <Eye aria-hidden className="size-4.5 shrink-0" /> : null}
      </button>
    </li>
  )
}

function lineOf(line?: Line) {
  if (!line) return 'hidden'
  return line === 'dashed' ? 'border-l-2 border-dashed border-input' : 'border-l-2 border-primary'
}

/** How many moves count. It pops once when that changes, the same for a right and a wrong Challenge move (FR-075). */
export function MoveCount({ attempt }: { attempt: Attempt }) {
  const count = activeMoves(attempt).length
  return (
    <span
      key={attempt.revision}
      data-testid="saved-moves"
      className={cn('grid h-6 min-w-6 place-items-center rounded-full bg-accent px-1.5 text-sm font-semibold text-accent-foreground tabular-nums', attempt.revision > 0 && 'motion-safe:animate-tile-pop')}
    >
      {count}
    </span>
  )
}
