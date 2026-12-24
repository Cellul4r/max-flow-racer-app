import { Undo2 } from 'lucide-react'
import type { Graph, ResidualEdgeRequest } from '@/api/generated/models'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'
import { activeMoves, visibleHistory } from './attempt'
import type { Attempt } from './attempt'
import { pathNodes } from './path'
import { nodeName, residualEdges } from './residual'

/** The saved moves, and Undo for the last one. */
export function MoveList({ attempt, onUndo }: { attempt: Attempt; onUndo: () => void }) {
  const moves = visibleHistory(attempt).filter(entry => !entry.undone)
  return (
    <>
      {moves.length === 0 ? <p className="text-sm text-muted-foreground">Your saved moves show up here.</p> : (
        <ol>
          {moves.map(({ step, number, move }) => (
            <li key={step} className="flex items-center gap-3 border-b py-2.5 text-[15px] last:border-b-0">
              <span aria-hidden className="w-5 shrink-0 text-right text-muted-foreground tabular-nums">{number}</span>
              <span className="min-w-0 flex-1 font-medium wrap-anywhere">{movePath(attempt.graph, move.path)}</span>
              <span className="shrink-0 text-sm text-muted-foreground">Bottleneck <strong className="text-foreground tabular-nums">{move.bottleneck}</strong></span>
            </li>
          ))}
        </ol>
      )}
      <Button type="button" variant="outline" className="h-11 w-full" disabled={moves.length === 0 || attempt.status !== 'SOLVING'} onClick={onUndo}>
        <Undo2 aria-hidden /> Undo last move
      </Button>
    </>
  )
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

/** A move's nodes, such as 'S → A → T'. */
function movePath(graph: Graph, path: ResidualEdgeRequest[]): string {
  const edges = path.map(id => residualEdges(graph).find(edge => edge.edge === id.edge && edge.direction === id.direction)!)
  return pathNodes(graph, edges).map(id => nodeName(graph, id)).join(' → ')
}
