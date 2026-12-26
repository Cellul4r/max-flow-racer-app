import { useId, useRef, useState, type KeyboardEvent } from 'react'
import { Play } from 'lucide-react'
import { Link } from 'react-router'
import { useQueries } from '@tanstack/react-query'
import type { GameConfigurationResponse } from '@/api/generated/models'
import { NetworkDiagram } from '@/components/network/NetworkDiagram'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { useDialogClose } from '@/components/ui/useDialogClose'
import { loadEditGamePage } from '@/features/game-editor/load'
import { problemQueryOptions } from '@/features/game-editor/queries'
import { cn } from '@/lib/utils'
import { difficultyLabel, modeLabel } from './format'

/**
 * Read-only preview of a saved game's settings and each round's starting network (FR-023).
 * Never shows maximum-flow values.
 */
export function GamePreviewDialog({ game, onLaunch, launching = false, launchDisabled = false, onClose }: {
  game: GameConfigurationResponse
  onLaunch?: () => void
  launching?: boolean
  launchDisabled?: boolean
  onClose: () => void
}) {
  const { open, close, onCloseAutoFocus } = useDialogClose(onClose)
  const idPrefix = useId()
  const rounds = game.rounds.toSorted((a, b) => a.roundNumber - b.roundNumber)
  const [selectedIndex, setSelectedIndex] = useState(0)
  const tabRefs = useRef<(HTMLButtonElement | null)[]>([])
  const activeIndex = Math.min(selectedIndex, Math.max(rounds.length - 1, 0))
  const activeRound = rounds[activeIndex]

  const problemQueries = useQueries({
    queries: rounds.map(round => problemQueryOptions(round.problemId)),
  })
  const activeQuery = problemQueries[activeIndex]

  const selectTab = (index: number) => {
    setSelectedIndex(index)
    tabRefs.current[index]?.focus()
  }

  const onTabKeyDown = (event: KeyboardEvent<HTMLButtonElement>, index: number) => {
    if (event.key === 'ArrowRight') {
      event.preventDefault()
      selectTab((index + 1) % rounds.length)
    } else if (event.key === 'ArrowLeft') {
      event.preventDefault()
      selectTab((index - 1 + rounds.length) % rounds.length)
    }
  }

  const tabId = (index: number) => `${idPrefix}-round-tab-${index}`
  const panelId = (index: number) => `${idPrefix}-round-panel-${index}`
  const isChallenge = game.mode === 'CHALLENGE'

  return (
    <Dialog open={open} onOpenChange={isOpen => { if (!isOpen) close() }}>
      <DialogContent onCloseAutoFocus={onCloseAutoFocus} showCloseButton={false} className="gap-5 p-6 sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle className="text-xl font-semibold">{game.title}</DialogTitle>
          <DialogDescription className={game.description ? undefined : 'sr-only'}>
            {game.description || `Settings and round networks for ${game.title}`}
          </DialogDescription>
        </DialogHeader>

        <dl className={cn('grid grid-cols-2 gap-x-6 gap-y-3 border-y py-3 text-sm', isChallenge ? 'sm:grid-cols-4' : 'sm:grid-cols-3')}>
          <Setting label="Mode" value={modeLabel[game.mode]} />
          <Setting label="Difficulty" value={difficultyLabel[game.difficulty]} />
          {isChallenge ? <Setting label="Penalties" value={game.penaltiesEnabled ? 'On (−50 pts)' : 'Off'} /> : null}
          <Setting label="Watch others" value={game.spectatingEnabled ? 'Allowed' : 'Off'} />
        </dl>

        {activeRound ? (
          <div className="grid gap-3">
            {rounds.length > 1 ? (
              <div role="tablist" aria-label="Rounds" className="flex flex-wrap gap-2">
                {rounds.map((round, index) => {
                  const active = index === activeIndex
                  return (
                    <button
                      key={round.roundNumber}
                      ref={element => { tabRefs.current[index] = element }}
                      type="button"
                      role="tab"
                      id={tabId(index)}
                      aria-selected={active}
                      aria-controls={panelId(index)}
                      tabIndex={active ? 0 : -1}
                      onClick={() => setSelectedIndex(index)}
                      onKeyDown={event => onTabKeyDown(event, index)}
                      className={cn(
                        'h-10 rounded-lg border px-3.5 text-sm font-medium tabular-nums outline-none transition-colors focus-visible:ring-3 focus-visible:ring-ring/50',
                        active
                          ? 'border-primary bg-accent text-accent-foreground'
                          : 'bg-card text-muted-foreground hover:text-foreground',
                      )}
                    >
                      Round {round.roundNumber} ({round.timeLimitMinutes} min)
                    </button>
                  )
                })}
              </div>
            ) : (
              <p className="text-sm font-medium tabular-nums">
                Round {activeRound.roundNumber} ({activeRound.timeLimitMinutes} min)
              </p>
            )}

            <div
              role={rounds.length > 1 ? 'tabpanel' : undefined}
              id={rounds.length > 1 ? panelId(activeIndex) : undefined}
              aria-labelledby={rounds.length > 1 ? tabId(activeIndex) : undefined}
              className="flex min-h-[300px] items-center justify-center rounded-lg border bg-background p-4"
            >
              {activeQuery?.isPending ? (
                <p role="status" className="text-sm text-muted-foreground">Loading network…</p>
              ) : activeQuery?.isError ? (
                <div role="alert" className="flex flex-col items-center gap-3 text-center text-sm">
                  <p className="text-destructive">This round's network couldn't be loaded.</p>
                  <Button
                    type="button"
                    variant="outline"
                    className="h-11 px-4"
                    onClick={() => void activeQuery.refetch()}
                    disabled={activeQuery.isFetching}
                  >
                    Try again
                  </Button>
                </div>
              ) : activeQuery?.data ? (
                <NetworkDiagram graph={activeQuery.data.graph} size="large" />
              ) : null}
            </div>
          </div>
        ) : null}

        <DialogFooter className="-mx-6 -mb-6 gap-2 px-6 sm:justify-between">
          <div className="flex flex-wrap items-center gap-2">
            {onLaunch ? (
              <Button
                type="button"
                className="h-11 px-4"
                disabled={launchDisabled}
                onClick={onLaunch}
              >
                <Play aria-hidden />
                {launching ? 'Starting…' : 'Host live'}
              </Button>
            ) : null}
            <Button asChild variant="outline" className="h-11 px-4">
              <Link
                to={`/host/games/${game.id}/edit`}
                onMouseEnter={() => void loadEditGamePage()}
                onFocus={() => void loadEditGamePage()}
              >
                Edit game
              </Link>
            </Button>
          </div>
          <DialogClose asChild>
            <Button type="button" variant="outline" className="h-11 px-5">Close</Button>
          </DialogClose>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

function Setting({ label, value }: { label: string; value: string }) {
  return (
    <div className="grid gap-0.5">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="font-medium text-foreground">{value}</dd>
    </div>
  )
}
