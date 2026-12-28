import { useEffect, useRef, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { useLocation, useNavigate } from 'react-router'
import { CircleCheck, RotateCw, TriangleAlert } from 'lucide-react'
import { getListGameConfigurationsQueryKey, useListGameConfigurations } from '@/api/generated/game-configurations/game-configurations'
import { getGetGameSessionQueryKey, useLaunchSession } from '@/api/generated/live-sessions/live-sessions'
import type { GameConfigurationResponse } from '@/api/generated/models'
import { ApiError } from '@/api/http'
import { tooOften } from '@/api/tooOften'
import { Button } from '@/components/ui/button'
import { CreateGameLink } from './CreateGameLink'
import { DeleteGameDialog } from './DeleteGameDialog'
import { GameCard } from './GameCard'
import { GameCardSkeleton } from './GameCardSkeleton'
import { GamePreviewDialog } from './GamePreviewDialog'
import { HostLiveDialog } from './HostLiveDialog'
import { newestFirst } from './format'

const PAGE_SIZE = 6

/** The host's saved games (FR-015). Reads them from the API; never keeps its own copy. */
export function MyGamesPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const games = useListGameConfigurations()
  const launch = useLaunchSession()
  const [previewing, setPreviewing] = useState<GameConfigurationResponse | null>(null)
  const [toHost, setToHost] = useState<GameConfigurationResponse | null>(null)
  const [toDelete, setToDelete] = useState<GameConfigurationResponse | null>(null)
  const [visibleCount, setVisibleCount] = useState(PAGE_SIZE)
  const [launchingGameId, setLaunchingGameId] = useState<number | null>(null)
  const [launchError, setLaunchError] = useState<string | null>(null)
  const pendingFocusIndex = useRef<number | null>(null)
  const previewTriggerRef = useRef<HTMLElement | null>(null)
  const hostTriggerRef = useRef<HTMLElement | null>(null)
  const rowRefs = useRef<(HTMLElement | null)[]>([])

  // A page that sent the host here can leave a short note, such as "Game saved".
  const sentNotice = (useLocation().state as { notice?: string } | null)?.notice
  const [deletedNotice, setDeletedNotice] = useState<string | null>(null)
  const notice = deletedNotice ?? sentNotice

  const openHostDialog = (game: GameConfigurationResponse, trigger: HTMLElement) => {
    hostTriggerRef.current = trigger
    setLaunchError(null)
    setToHost(game)
  }

  const closeHostDialog = () => {
    setToHost(null)
    setLaunchError(null)
    queueMicrotask(() => {
      hostTriggerRef.current?.focus()
      hostTriggerRef.current = null
    })
  }

  const launchGame = async (gameId: number) => {
    setLaunchError(null)
    setLaunchingGameId(gameId)
    try {
      const session = await launch.mutateAsync({ data: { configurationId: gameId } })
      queryClient.setQueryData(getGetGameSessionQueryKey(session.id), session)
      setPreviewing(null)
      setToHost(null)
      navigate(`/host/sessions/${session.id}`)
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 404) {
        setLaunchError('This game no longer exists.')
        void queryClient.invalidateQueries({ queryKey: getListGameConfigurationsQueryKey() })
      } else {
        setLaunchError(tooOften(caught) ?? "This game couldn't be launched. Try again.")
      }
      setLaunchingGameId(null)
    }
  }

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
    <div className="mx-auto w-full max-w-[880px] px-4 py-6 sm:px-6 sm:py-10">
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

      {launchError && !toHost ? (
        <div role="alert" className="mb-6 flex items-center gap-2 rounded-lg border border-(--destructive-border) bg-(--destructive-surface) px-4 py-3 text-sm font-medium text-destructive">
          <TriangleAlert aria-hidden className="size-4 shrink-0" />
          <p>{launchError}</p>
        </div>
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
                onLaunch={trigger => openHostDialog(game, trigger)}
                launching={launchingGameId === game.id}
                launchDisabled={launchingGameId !== null}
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
          onLaunch={() => void launchGame(previewing.id)}
          launching={launchingGameId === previewing.id}
          launchDisabled={launchingGameId !== null}
          onClose={closePreview}
        />
      ) : null}

      {toHost ? (
        <HostLiveDialog
          key={toHost.id}
          game={toHost}
          launching={launchingGameId === toHost.id}
          error={launchError}
          onConfirm={() => void launchGame(toHost.id)}
          onClose={closeHostDialog}
        />
      ) : null}

      {toDelete ? (
        <DeleteGameDialog
          key={toDelete.id}
          game={toDelete}
          onClose={() => setToDelete(null)}
          onDeleted={() => setDeletedNotice('Game deleted')}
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
