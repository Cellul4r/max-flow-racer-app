import { useId, type Ref } from 'react'
import { Link } from 'react-router'
import type { GameConfigurationResponse } from '@/api/generated/models'
import { Button } from '@/components/ui/button'
import { EditGameLink } from './EditGameLink'
import { difficultyLabel, editedLabel, modeLabel, roundsSummary } from './format'
import { usePreloadGameEditor } from './usePreloadGameEditor'

/** One saved game row. Clicking the title or Edit opens the editor; Preview opens its read-only modal. */
export function GameCard({ game, onPreview, onDelete, ref }: {
  game: GameConfigurationResponse
  onPreview: (trigger: HTMLElement) => void
  onDelete: () => void
  ref?: Ref<HTMLElement>
}) {
  const titleId = useId()
  const { preloadProblems, preloadEditor } = usePreloadGameEditor(game)

  return (
    <article
      ref={ref}
      tabIndex={-1}
      aria-labelledby={titleId}
      className="flex flex-col gap-3 px-5 py-4 outline-none focus-visible:ring-3 focus-visible:ring-ring/50 sm:flex-row sm:items-center sm:justify-between sm:gap-6"
    >
      <div className="min-w-0 flex-1">
        <h2 id={titleId} className="text-base font-semibold">
          <Link
            to={`/host/games/${game.id}/edit`}
            onMouseEnter={preloadEditor}
            onFocus={preloadEditor}
            className="rounded-sm outline-none hover:text-primary hover:underline underline-offset-4 focus-visible:ring-3 focus-visible:ring-ring/50"
          >
            {game.title}
          </Link>
        </h2>
        {game.description ? (
          <p className="mt-0.5 line-clamp-2 text-sm text-muted-foreground">{game.description}</p>
        ) : null}
        <ul aria-label="Details" className="mt-1.5 flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-muted-foreground tabular-nums">
          <li>{roundsSummary(game.rounds)}</li>
          <li>{modeLabel[game.mode]}</li>
          <li>{difficultyLabel[game.difficulty]}</li>
          {game.penaltiesEnabled ? <li>Penalties on</li> : null}
          <li>{editedLabel(game.updatedAt)}</li>
        </ul>
      </div>
      <div className="flex shrink-0 flex-wrap items-center gap-2">
        <Button
          type="button"
          variant="outline"
          className="h-11 px-3.5"
          aria-label={`Preview ${game.title}`}
          onMouseEnter={preloadProblems}
          onFocus={preloadProblems}
          onClick={event => onPreview(event.currentTarget)}
        >
          Preview
        </Button>
        <EditGameLink game={game} />
        <Button
          type="button"
          variant="ghost"
          className="h-11 px-3 text-destructive hover:bg-(--destructive-surface) hover:text-destructive"
          aria-label={`Delete ${game.title}`}
          onClick={onDelete}
        >
          Delete
        </Button>
      </div>
    </article>
  )
}
