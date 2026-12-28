import { useGetProblem } from '@/api/generated/problems/problems'
import { NetworkDiagram } from '@/components/network/NetworkDiagram'
import { Skeleton } from '@/components/ui/skeleton'
import { cn } from '@/lib/utils'
import { networkQuery } from './networkQuery'
import { StageLoadError } from '../Stage'

/**
 * The network everyone solves in a round. With `fill` it takes the room that is left on the stage,
 * so the page doesn't scroll; otherwise it is about half as tall as the screen.
 */
export function RoundNetwork({ problemId, fill = false }: { problemId: number; fill?: boolean }) {
  const problem = useGetProblem(problemId, { query: networkQuery })
  const card = cn(
    'relative w-full rounded-2xl border border-stage-line/35 bg-card shadow-[0_20px_48px_-16px_rgba(11,17,32,0.45)]',
    fill ? 'min-h-64 flex-1' : 'p-4 sm:p-6',
  )
  const drawing = fill ? 'absolute inset-0 size-full p-4 sm:p-6' : 'mx-auto block max-h-[45dvh] w-full'
  if (problem.data) {
    const { nodes, edges } = problem.data.graph
    return (
      <div className={card}>
        <span
          aria-hidden
          className="pointer-events-none absolute top-3 right-3 z-10 rounded-full border border-border bg-muted px-2.5 py-0.5 font-mono text-xs font-medium text-muted-foreground tabular-nums sm:top-4 sm:right-4"
        >
          {nodes.length} nodes · {edges.length} edges
        </span>
        <NetworkDiagram graph={problem.data.graph} className={drawing} />
      </div>
    )
  }
  if (problem.isError) {
    return <StageLoadError message="The network couldn't be loaded." retrying={problem.isFetching} onRetry={() => void problem.refetch()} />
  }
  return (
    <div aria-busy="true" className={card}>
      <p role="status" className="sr-only">Loading the network…</p>
      <div className={drawing}><Skeleton className={fill ? 'size-full' : 'h-[24rem] max-h-[45dvh] w-full'} /></div>
    </div>
  )
}
