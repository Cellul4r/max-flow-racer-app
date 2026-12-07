import { Card, CardContent, CardFooter, CardHeader } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'

/** A placeholder with the same layout as GameCard, so nothing jumps when the games arrive. */
export function GameCardSkeleton() {
  return (
    <Card className="h-full" data-testid="game-card-skeleton" aria-hidden>
      <CardHeader>
        <Skeleton className="h-6 w-2/3" />
        <Skeleton className="h-4 w-1/2" />
      </CardHeader>
      <CardContent className="flex flex-1 flex-col gap-3 border-t pt-4">
        <Skeleton className="h-5 w-3/5" />
        <div className="flex gap-2">
          <Skeleton className="h-5 w-24 rounded-full" />
          <Skeleton className="h-5 w-16 rounded-full" />
          <Skeleton className="h-5 w-20 rounded-full" />
        </div>
        <Skeleton className="h-3 w-28" />
      </CardContent>
      <CardFooter className="justify-end bg-transparent">
        <Skeleton className="size-8" />
      </CardFooter>
    </Card>
  )
}
