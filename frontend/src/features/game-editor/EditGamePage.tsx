import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { useQueries, useQuery, useQueryClient } from '@tanstack/react-query'
import { RotateCw, TriangleAlert } from 'lucide-react'
import {
  getGetGameConfigurationQueryKey,
  getListGameConfigurationsQueryKey,
  useUpdateGameConfiguration,
} from '@/api/generated/game-configurations/game-configurations'
import type { GameConfigurationResponse, ProblemResponse } from '@/api/generated/models'
import { ApiError } from '@/api/http'
import { Button } from '@/components/ui/button'
import { DeleteGameDialog } from '@/features/host-games/DeleteGameDialog'
import { EditorSkeleton } from './EditorSkeleton'
import { GameEditorForm } from './GameEditorForm'
import { fromResponse, toUpdateRequest, type GameFormValues } from './form'
import { gameQueryOptions, problemQueryOptions } from './queries'

/** /host/games/:gameId/edit: a saved game, with each round's saved network (FR-016, FR-023). */
export default function EditGamePage() {
  const id = Number(useParams().gameId)
  const known = Number.isSafeInteger(id) && id > 0
  const game = useQuery({ ...gameQueryOptions(id), enabled: known })
  // Every round's problem loads at once, in parallel, as soon as the game says which they are.
  const problems = useQueries({
    queries: (game.data?.rounds ?? []).map(round => problemQueryOptions(round.problemId)),
  })

  if (!known || (game.error instanceof ApiError && game.error.status === 404)) return <GameGone />
  if (game.isError || problems.some(problem => problem.isError)) {
    return (
      <LoadFailed
        retrying={game.isFetching || problems.some(problem => problem.isFetching)}
        onRetry={() => {
          if (game.isError) void game.refetch()
          for (const problem of problems) if (problem.isError) void problem.refetch()
        }}
      />
    )
  }
  if (!game.data || problems.some(problem => !problem.data)) return <EditorSkeleton />

  return (
    // A new revision (after Reload) starts the form again from the latest saved game.
    <EditForm
      key={game.data.revision}
      game={game.data}
      problems={problems.map(problem => problem.data as ProblemResponse)}
      onReload={() => void game.refetch()}
    />
  )
}

function EditForm({ game, problems, onReload }: {
  game: GameConfigurationResponse
  problems: ProblemResponse[]
  onReload: () => void
}) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { mutateAsync } = useUpdateGameConfiguration()
  // Made once: the values the host's changes are measured against when they leave.
  const [initialValues] = useState(() => fromResponse(game, problems))
  const [deleting, setDeleting] = useState(false)

  const save = async (values: GameFormValues) => {
    const saved = await mutateAsync({ id: game.id, data: toUpdateRequest(values, game.revision) })
    queryClient.setQueryData(getGetGameConfigurationQueryKey(game.id), saved)
    void queryClient.invalidateQueries({ queryKey: getListGameConfigurationsQueryKey() })
    navigate('/host/games', { state: { notice: 'Game saved' } })
  }

  return (
    <Page>
      <GameEditorForm
        heading="Edit game"
        initialValues={initialValues}
        discardTitle="Discard your changes?"
        confirmDifficultyChange
        onSave={save}
        onLeave={() => navigate('/host/games')}
        onReload={onReload}
        onDelete={() => setDeleting(true)}
      />
      {deleting ? (
        <DeleteGameDialog
          game={game}
          onClose={() => setDeleting(false)}
          onDeleted={() => navigate('/host/games', { state: { notice: 'Game deleted' } })}
        />
      ) : null}
    </Page>
  )
}

function GameGone() {
  return (
    <Page>
      <h1 className="text-[2rem] leading-tight font-semibold tracking-tight">This game no longer exists.</h1>
      <p className="mt-3 text-muted-foreground">It may have been deleted, here or in another tab.</p>
      <Button asChild variant="outline" className="mt-6 h-11 px-4">
        <Link to="/host/games">Back to my games</Link>
      </Button>
    </Page>
  )
}

function LoadFailed({ retrying, onRetry }: { retrying: boolean; onRetry: () => void }) {
  return (
    <Page>
      <div role="alert" className="flex flex-wrap items-center gap-3 rounded-lg border border-(--destructive-border) bg-(--destructive-surface) p-4 text-destructive">
        <TriangleAlert aria-hidden className="size-5" />
        <p className="flex-1">This game couldn't be loaded.</p>
        <Button variant="outline" className="h-11 px-4" onClick={onRetry} disabled={retrying}>
          <RotateCw aria-hidden />
          Try again
        </Button>
      </div>
    </Page>
  )
}

function Page({ children }: { children: React.ReactNode }) {
  return (
    <div className="w-full overflow-x-clip px-4 pt-4 sm:px-6 sm:pt-8">
      <title>Edit game · MaxFlow Racer</title>
      <div className="mx-auto max-w-[880px]">{children}</div>
    </div>
  )
}
