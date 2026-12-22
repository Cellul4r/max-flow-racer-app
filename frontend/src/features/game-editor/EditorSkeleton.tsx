import { Skeleton } from '@/components/ui/skeleton'

/** Shown while the editor's code or its game loads: shaped like the editor, so nothing jumps. */
export function EditorSkeleton() {
  return (
    <div aria-busy="true" className="w-full px-4 pt-4 sm:px-6 sm:pt-8">
      <p role="status" className="sr-only">Loading the game editor…</p>
      <div className="mx-auto grid max-w-[880px] gap-6">
        <Skeleton className="h-4 w-36" />
        <Skeleton className="h-9 w-48" />
        <Skeleton className="h-11 w-full" />
        <Skeleton className="h-24 w-full" />
        <div className="grid gap-3 sm:grid-cols-3">
          {[0, 1, 2].map(index => <Skeleton key={index} className="h-20" />)}
        </div>
        <Skeleton className="h-44 w-full rounded-xl" />
      </div>
    </div>
  )
}
