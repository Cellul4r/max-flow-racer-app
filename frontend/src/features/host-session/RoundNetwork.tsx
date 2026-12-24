import { useGetProblem } from '@/api/generated/problems/problems'
import { NetworkDiagram } from '@/components/network/NetworkDiagram'
import { Skeleton } from '@/components/ui/skeleton'
import { cn } from '@/lib/utils'
import { networkQuery } from './networkQuery'
import { StageLoadError } from './Stage'

/**
 * The network everyone solves in a round. With `fill` it takes the room that is left on the stage,
 * so the page doesn't scroll; otherwise it is about half as tall as the screen.
 */
export function RoundNetwork({ problemId, fill = false }: { problemId: number; fill?: boolean }) {
  const problem = useGetProblem(problemId, { query: networkQuery })
  const card = cn('w-full rounded-2xl bg-card', fill ? 'relative min-h-64 flex-1' : 'p-4 sm:p-6')
  const drawing = fill ? 'absolute inset-0 size-full p-4 sm:p-6' : 'mx-auto block max-h-[45dvh] w-full'
  if (problem.data) {
    return (
      <div className={card}>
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
