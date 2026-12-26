import { Skeleton } from '@/components/ui/skeleton'

/** A placeholder matching a saved game row, so nothing jumps when the games arrive. */
export function GameCardSkeleton() {
  return (
    <div
      data-testid="game-card-skeleton"
      aria-hidden
      className="flex flex-col gap-3 px-5 py-4 sm:flex-row sm:items-center sm:justify-between sm:gap-6"
    >
      <div className="grid min-w-0 flex-1 gap-2">
        <Skeleton className="h-5 w-44 max-w-full" />
        <Skeleton className="h-4 w-72 max-w-full" />
      </div>
      <div className="flex shrink-0 gap-2">
        <Skeleton className="h-11 w-20" />
        <Skeleton className="h-11 w-16" />
        <Skeleton className="h-11 w-16" />
      </div>
    </div>
  )
}
