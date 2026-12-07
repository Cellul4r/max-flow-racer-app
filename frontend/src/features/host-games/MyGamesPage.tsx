import { useState } from 'react'
import { LayoutGrid, RotateCw, TriangleAlert } from 'lucide-react'
import { useListGameConfigurations } from '@/api/generated/game-configurations/game-configurations'
import type { GameConfigurationResponse } from '@/api/generated/models'
import { Button } from '@/components/ui/button'
import { DeleteGameDialog } from './DeleteGameDialog'
import { GameCard } from './GameCard'
import { GameCardSkeleton } from './GameCardSkeleton'
import { newestFirst } from './format'

/** The host's saved games (FR-015). Reads them from the API; never keeps its own copy. */
export function MyGamesPage() {
  const games = useListGameConfigurations()
  const [toDelete, setToDelete] = useState<GameConfigurationResponse | null>(null)

  return (
    <div className="mx-auto w-full max-w-6xl px-6 py-10">
      <title>My games · MaxFlow Racer</title>
      <header className="mb-8 flex items-center justify-between gap-4">
        <h1 className="text-3xl font-semibold tracking-tight">My games</h1>
      </header>

      {games.isPending && <LoadingGrid />}

      {games.isError && (
        <div role="alert" className="flex flex-wrap items-center gap-3 rounded-lg border border-(--destructive-border) bg-(--destructive-surface) p-4 text-destructive">
          <TriangleAlert aria-hidden className="size-5" />
          <p className="flex-1">Your games couldn't be loaded.</p>
          <Button variant="outline" onClick={() => games.refetch()} disabled={games.isFetching}>
            <RotateCw aria-hidden />
            Try again
          </Button>
        </div>
      )}

      {games.isSuccess && games.data.length === 0 && (
        <section className={`flex flex-col items-center gap-3 rounded-xl border border-dashed bg-card px-6 py-16 text-center ${entrance}`}>
          <LayoutGrid aria-hidden className="size-8 text-muted-foreground" />
          <h2 className="text-xl font-semibold">No games yet</h2>
          <p className="max-w-sm text-muted-foreground">Create a game, then launch it to get a game PIN for your class.</p>
        </section>
      )}

      {games.isSuccess && games.data.length > 0 && (
        <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
          {newestFirst(games.data).map((game, index) => (
            // Each card rises in shortly after the one before it; a card plays this only when it first appears.
            <div
              key={game.id}
              className={entrance}
              style={{ animationDelay: `${Math.min(index, 5) * 60}ms` }}
            >
              <GameCard game={game} onDelete={() => setToDelete(game)} />
            </div>
          ))}
        </div>
      )}

      {toDelete && <DeleteGameDialog key={toDelete.id} game={toDelete} onClose={() => setToDelete(null)} />}
    </div>
  )
}

/** Short, calm entrance for host pages, applied only when the device allows motion (otherwise no animation at all). */
const entrance = 'motion-safe:animate-in fade-in slide-in-from-bottom-3 duration-300 ease-out fill-mode-both'

function LoadingGrid() {
  return (
    <div aria-busy="true">
      <p role="status" className="sr-only">Loading your games…</p>
      <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
        {[0, 1, 2].map(index => <GameCardSkeleton key={index} />)}
      </div>
    </div>
  )
}
