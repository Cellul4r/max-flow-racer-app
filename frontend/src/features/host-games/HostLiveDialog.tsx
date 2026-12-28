import { useId, useRef, useState, type KeyboardEvent } from 'react'
import { useQueries } from '@tanstack/react-query'
import { ChevronDown, ChevronUp, Play, TriangleAlert } from 'lucide-react'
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
import { problemQueryOptions } from '@/features/game-editor/queries'
import { cn } from '@/lib/utils'
import { difficultyLabel, modeLabel, roundsSummary } from './format'

/**
 * Confirmation dialog before launching a saved game into a live lobby (FR-016).
 * Lets the host review settings and optionally expand round graph previews first.
 */
export function HostLiveDialog({
  game,
  launching,
  error,
  onConfirm,
  onClose,
}: {
  game: GameConfigurationResponse
  launching: boolean
  error: string | null
  onConfirm: () => void
  onClose: () => void
}) {
  const { open, close, onCloseAutoFocus } = useDialogClose(onClose)
  const idPrefix = useId()
  const rounds = game.rounds.toSorted((a, b) => a.roundNumber - b.roundNumber)
  const [showPreview, setShowPreview] = useState(false)
  const [selectedIndex, setSelectedIndex] = useState(0)
  const tabRefs = useRef<(HTMLButtonElement | null)[]>([])
  const activeIndex = Math.min(selectedIndex, Math.max(rounds.length - 1, 0))
  const activeRound = rounds[activeIndex]
  const isChallenge = game.mode === 'CHALLENGE'

  const problemQueries = useQueries({
    queries: rounds.map(round => ({
      ...problemQueryOptions(round.problemId),
      enabled: showPreview,
    })),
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

  const tabId = (index: number) => `${idPrefix}-launch-tab-${index}`
  const panelId = (index: number) => `${idPrefix}-launch-panel-${index}`

  return (
    <Dialog open={open} onOpenChange={isOpen => { if (!isOpen && !launching) close() }}>
      <DialogContent onCloseAutoFocus={onCloseAutoFocus} showCloseButton={false} className="gap-5 p-6 sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle className="text-xl font-semibold">
            Host &ldquo;{game.title}&rdquo; live?
          </DialogTitle>
          <DialogDescription>
            Opens a live lobby with a 6-digit game PIN for up to 50 players.
            {game.description ? ` ${game.description}` : ''}
          </DialogDescription>
        </DialogHeader>

        <dl
          className={cn(
            'grid grid-cols-2 gap-x-6 gap-y-3 border-y py-3 text-sm',
            isChallenge ? 'sm:grid-cols-4' : 'sm:grid-cols-3',
          )}
        >
          <Setting label="Mode" value={modeLabel[game.mode]} />
          <Setting label="Difficulty" value={difficultyLabel[game.difficulty]} />
          {isChallenge ? (
            <Setting label="Penalties" value={game.penaltiesEnabled ? 'On (−50 pts)' : 'Off'} />
          ) : null}
          <Setting label="Watch others" value={game.spectatingEnabled ? 'Allowed' : 'Off'} />
          <div className="col-span-2 grid gap-0.5 sm:col-span-full">
            <dt className="text-muted-foreground">Rounds</dt>
            <dd className="font-medium text-foreground tabular-nums">{roundsSummary(game.rounds)}</dd>
          </div>
        </dl>

        <div className="grid gap-3">
          <Button
            type="button"
            variant="outline"
            className="h-11 justify-between px-4"
            aria-expanded={showPreview}
            onClick={() => setShowPreview(prev => !prev)}
          >
            <span>Preview rounds</span>
            {showPreview ? <ChevronUp aria-hidden className="size-4" /> : <ChevronDown aria-hidden className="size-4" />}
          </Button>

          {showPreview && activeRound ? (
            <div className="grid gap-3">
              {rounds.length > 1 ? (
                <div role="tablist" aria-label="Rounds to preview" className="flex flex-wrap gap-2">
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
                className="flex min-h-[240px] items-center justify-center rounded-lg border bg-background p-4"
              >
                {activeQuery?.isPending ? (
                  <p role="status" className="text-sm text-muted-foreground">Loading network…</p>
                ) : activeQuery?.isError ? (
                  <div role="alert" className="flex flex-col items-center gap-3 text-center text-sm">
                    <p className="text-destructive">This round&apos;s network couldn&apos;t be loaded.</p>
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
        </div>

        {error ? (
          <div role="alert" className="flex items-center gap-2 rounded-lg border border-(--destructive-border) bg-(--destructive-surface) px-3.5 py-2.5 text-sm font-medium text-destructive">
            <TriangleAlert aria-hidden className="size-4 shrink-0" />
            <p>{error}</p>
          </div>
        ) : null}

        <DialogFooter className="-mx-6 -mb-6 gap-2 px-6 sm:justify-end">
          <DialogClose asChild>
            <Button type="button" variant="outline" className="h-11 px-4" disabled={launching}>
              Cancel
            </Button>
          </DialogClose>
          <Button
            type="button"
            className="h-11 px-5"
            disabled={launching}
            onClick={onConfirm}
          >
            <Play aria-hidden />
            {launching ? 'Starting lobby…' : 'Start lobby'}
          </Button>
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
