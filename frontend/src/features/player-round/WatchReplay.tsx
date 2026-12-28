import { useQueries } from '@tanstack/react-query'
import { Play } from 'lucide-react'
import { getGetMyAttemptQueryOptions } from '@/api/generated/gameplay/gameplay'
import { Button } from '@/components/ui/button'
import { activeMoves } from '@/features/gameplay/rules/attempt'
import type { Attempt } from '@/features/gameplay/rules/attempt'
import { attemptQueryKey, noAnswer } from './attemptQuery'
import { attemptFrom } from './roundAttempt'

/** The player's moves in a round that is over. */
export type RoundReplay = { roundNumber: number; attempt: Attempt }

const READS = 3

/**
 * A button for each of these rounds that the player can watch again: they need at least one move in it,
 * finished or not. Without any, or if they can't be loaded, there is nothing.
 */
export function WatchReplay({ sessionId, rounds, closed, onWatch }: {
  sessionId: number
  /** The numbers of rounds that are over. */
  rounds: number[]
  /** The round whose replay the player has just closed. The keyboard goes on from its button. */
  closed: number | null
  onWatch: (replay: RoundReplay) => void
}) {
  const reads = useQueries({
    queries: rounds.map(roundNumber => getGetMyAttemptQueryOptions(roundNumber, {
      query: {
        queryKey: attemptQueryKey(roundNumber, sessionId),
        // The tab may know the round from playing it, but not an action whose answer got lost.
        staleTime: Infinity,
        refetchOnMount: 'always',
        retry: (tries, error) => noAnswer(error) && tries < READS,
      },
    })),
  })
  const replays = rounds.flatMap((roundNumber, index): RoundReplay[] => {
    const view = reads[index].data
    const attempt = view && attemptFrom(view)
    return attempt && activeMoves(attempt).length > 0 ? [{ roundNumber, attempt }] : []
  })
  const button = (replay: RoundReplay, name: string) => (
    <Button
      key={replay.roundNumber} type="button" variant="outline" className="h-12 px-5 text-base"
      autoFocus={replay.roundNumber === closed} onClick={() => onWatch(replay)}
    >
      <Play aria-hidden />{name}
    </Button>
  )

  if (replays.length === 0) return null
  if (replays.length === 1) return button(replays[0], 'Watch replay')
  return (
    <div role="group" aria-labelledby="watch-replays" className="grid gap-3">
      <h2 id="watch-replays" className="text-base font-medium">Watch your replays</h2>
      <div className="flex flex-wrap justify-center gap-2">{replays.map(replay => button(replay, `Round ${replay.roundNumber}`))}</div>
    </div>
  )
}
