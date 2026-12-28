import { useMemo, useState } from 'react'
import { boardChanges, type BoardChange, type BoardRow } from '@/features/results/board'

/** How long the class sees a change: enough to read a line from the back of the room. */
const SHOWN_MS = 4_500

export type AnswerNews = BoardChange & Required<Pick<BoardChange, 'answer'>> & { id: string }
export type BoardNews = {
  /** Right and wrong answers, oldest first. */
  answers: AnswerNews[]
  /** What happened to each player, by player ID. */
  changes: ReadonlyMap<number, Pick<BoardChange, 'answer' | 'moved'>>
}
type Update = { until: number; changes: BoardChange[] }

/**
 * What changed on the live board in the last few seconds. The first board is no news: it shows
 * answers from before the page was opened. `nowMs` is the page's clock, which ends old news.
 */
export function useBoardNews(board: BoardRow[] | undefined, nowMs: number): BoardNews {
  const [seen, setSeen] = useState(board)
  const [updates, setUpdates] = useState<Update[]>([])
  if (board !== seen) {
    setSeen(board)
    const changes = board && seen ? boardChanges(seen, board) : []
    if (changes.length > 0) {
      setUpdates([...updates.filter(update => update.until > nowMs), { until: nowMs + SHOWN_MS, changes }])
    }
  }

  const over = updates.filter(update => update.until <= nowMs).length
  // The same object until the news changes, so the table doesn't draw again with every tick.
  return useMemo(() => newsOf(updates.slice(over)), [updates, over])
}

function newsOf(updates: Update[]): BoardNews {
  const changes = new Map<number, Pick<BoardChange, 'answer' | 'moved'>>()
  for (const { playerId, answer, moved } of updates.flatMap(update => update.changes)) {
    const earlier = changes.get(playerId)
    changes.set(playerId, { answer: answer ?? earlier?.answer, moved: moved + (earlier?.moved ?? 0) })
  }
  const answers = updates.flatMap(update => update.changes.flatMap(({ answer, ...change }) =>
    answer ? [{ ...change, answer, id: `${update.until}-${change.playerId}` }] : []))
  return { answers, changes }
}
