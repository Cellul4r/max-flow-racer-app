import { useEffect, useRef, useState } from 'react'
import { useLocation } from 'react-router'
import { CircleCheck, RotateCw, TriangleAlert } from 'lucide-react'
import { useListGameConfigurations } from '@/api/generated/game-configurations/game-configurations'
import type { GameConfigurationResponse } from '@/api/generated/models'
import { Button } from '@/components/ui/button'
import { CreateGameLink } from './CreateGameLink'
import { DeleteGameDialog } from './DeleteGameDialog'
import { GameCard } from './GameCard'
import { GameCardSkeleton } from './GameCardSkeleton'
import { GamePreviewDialog } from './GamePreviewDialog'
import { newestFirst } from './format'

const PAGE_SIZE = 6

/** The host's saved games (FR-015). Reads them from the API; never keeps its own copy. */
export function MyGamesPage() {
  const games = useListGameConfigurations()
  const [previewing, setPreviewing] = useState<GameConfigurationResponse | null>(null)
  const [toDelete, setToDelete] = useState<GameConfigurationResponse | null>(null)
  const [visibleCount, setVisibleCount] = useState(PAGE_SIZE)
  const pendingFocusIndex = useRef<number | null>(null)
  const previewTriggerRef = useRef<HTMLElement | null>(null)
  const rowRefs = useRef<(HTMLElement | null)[]>([])

  // A page that sent the host here can leave a short note, such as "Game saved".
  const sentNotice = (useLocation().state as { notice?: string } | null)?.notice
  const [deletedNotice, setDeletedNotice] = useState<string | null>(null)
  const notice = deletedNotice ?? sentNotice

  const sorted = games.isSuccess ? newestFirst(games.data) : []
  const shown = sorted.slice(0, visibleCount)
  const isEmpty = games.isSuccess && sorted.length === 0

  useEffect(() => {
    if (pendingFocusIndex.current === null) return
    const target = rowRefs.current[pendingFocusIndex.current]
    if (!target) return
    pendingFocusIndex.current = null
    target.focus()
  }, [shown.length])

  const openPreview = (game: GameConfigurationResponse, trigger: HTMLElement) => {
    previewTriggerRef.current = trigger
    setPreviewing(game)
  }

  const closePreview = () => {
    setPreviewing(null)
    // Wait for the dialog to unmount and release its focus lock before restoring focus.
    queueMicrotask(() => {
      previewTriggerRef.current?.focus()
      previewTriggerRef.current = null
    })
  }

  const showMore = () => {
    const nextCount = visibleCount + PAGE_SIZE
    // When this reveals the final batch, the "Show more" button unmounts; move focus to the first new row.
    if (nextCount >= sorted.length) pendingFocusIndex.current = visibleCount
    setVisibleCount(nextCount)
  }

  return (
    <div className="mx-auto w-full max-w-[880px] px-6 py-10">
      <title>My games · MaxFlow Racer</title>
      <header className="mb-8 flex min-h-11 items-center justify-between gap-4">
        <h1 className="text-3xl font-semibold tracking-tight">My games</h1>
        {!isEmpty ? <CreateGameLink /> : null}
      </header>

      {notice ? (
        <p role="status" className="mb-6 flex items-center gap-2 rounded-lg border border-(--success-border) bg-(--success-surface) px-4 py-3 text-sm font-medium text-(--success)">
          <CircleCheck aria-hidden className="size-4" />
          {notice}
        </p>
      ) : null}

      {games.isPending && <LoadingList />}

      {games.isError && (
        <div role="alert" className="flex flex-wrap items-center gap-3 rounded-lg border border-(--destructive-border) bg-(--destructive-surface) p-4 text-destructive">
          <TriangleAlert aria-hidden className="size-5" />
          <p className="flex-1">Your games couldn't be loaded.</p>
          <Button variant="outline" className="h-11 px-4" onClick={() => games.refetch()} disabled={games.isFetching}>
            <RotateCw aria-hidden />
            Try again
          </Button>
        </div>
      )}

      {isEmpty && (
        <section className="flex flex-col items-start gap-4 rounded-xl border bg-card p-6 sm:flex-row sm:items-center sm:justify-between">
          <div className="grid gap-1">
            <h2 className="text-lg font-semibold">No games yet</h2>
            <p className="text-sm text-muted-foreground">Create a game, then launch it to get a game PIN for your class.</p>
          </div>
          <CreateGameLink />
        </section>
      )}

      {games.isSuccess && sorted.length > 0 && (
        <>
          <div className="divide-y rounded-xl border bg-card">
            {shown.map((game, index) => (
              <GameCard
                key={game.id}
                ref={element => { rowRefs.current[index] = element }}
                game={game}
                onPreview={trigger => openPreview(game, trigger)}
                onDelete={() => setToDelete(game)}
              />
            ))}
          </div>

          {sorted.length > PAGE_SIZE && (
            <div className="mt-4 flex flex-wrap items-center justify-between gap-3">
              <p className="text-sm text-muted-foreground tabular-nums">
                Showing {shown.length} of {sorted.length} games
              </p>
              {shown.length < sorted.length ? (
                <Button type="button" variant="outline" className="h-11 px-4" onClick={showMore}>
                  Show more
                </Button>
              ) : null}
            </div>
          )}
        </>
      )}

      {previewing ? (
        <GamePreviewDialog
          key={previewing.id}
          game={previewing}
          onClose={closePreview}
        />
      ) : null}

      {toDelete ? (
        <DeleteGameDialog
          key={toDelete.id}
          game={toDelete}
          onClose={() => setToDelete(null)}
          onDeleted={() => {
            setToDelete(null)
            setDeletedNotice('Game deleted')
          }}
        />
      ) : null}
    </div>
  )
}

function LoadingList() {
  return (
    <div aria-busy="true">
      <p role="status" className="sr-only">Loading your games…</p>
      <div className="divide-y rounded-xl border bg-card">
        {[0, 1, 2].map(index => <GameCardSkeleton key={index} />)}
      </div>
    </div>
  )
}
