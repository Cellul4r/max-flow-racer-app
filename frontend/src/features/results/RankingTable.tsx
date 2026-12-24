import { memo, ViewTransition } from 'react'
import { ArrowDown, ArrowUp, Check, WifiOff, X } from 'lucide-react'
import { PlayerAvatar } from '@/components/session/PlayerAvatar'
import { cn } from '@/lib/utils'
import { formatTimeTaken, type BoardChange, type BoardRow, type RoundCell } from './board'

type Change = Pick<BoardChange, 'answer' | 'moved'>

const ENDS = 'first:pl-3 last:pr-3 sm:first:pl-6 sm:last:pr-6 lg:first:pl-8 lg:last:pr-8'
const HEAD = cn('px-1.5 pb-1 text-sm font-medium whitespace-nowrap text-stage-muted sm:px-4 sm:text-base lg:text-xl', ENDS)
/** One row is one solid bar: its cells share a colour, and only the ends are round. */
const CELL = cn('bg-card px-1.5 first:rounded-l-2xl last:rounded-r-2xl sm:px-4', ENDS)
const NUMBER_CELL = cn(CELL, 'text-right whitespace-nowrap tabular-nums')
/** Wide enough for four digits, or for the time and points of a finish, so no column shifts when a player finishes. */
const POINTS_HEAD = 'text-right sm:min-w-28 xl:min-w-36 2xl:min-w-44'
const CURRENT_ROUND_HEAD = 'text-stage-foreground sm:min-w-40 xl:min-w-52 2xl:min-w-60'

/** The better the place, the larger the row: the leaders can be read from the back of the room. */
function rowSize(place: number | null) {
  if (place === 1) return 'text-[clamp(1.25rem,1rem+1.7vw,3.25rem)]'
  if (place !== null && place <= 3) return 'text-[clamp(1.125rem,0.9rem+1.35vw,2.75rem)]'
  return 'text-[clamp(1rem,0.875rem+1vw,2.25rem)]'
}

const answerTone = {
  right: '[&_*]:text-inherit [&>*]:bg-(--success) [&>*]:text-card motion-safe:animate-answer-right',
  wrong: '[&_*]:text-inherit [&>*]:bg-destructive [&>*]:text-card motion-safe:animate-answer-wrong',
}

/**
 * The game's ranking for the big screen, with one column per round like an IOI scoreboard. It
 * stands on the stage's colour. Players slide to their new place when `rows` changes in a
 * transition, such as useDeferredValue.
 */
export const RankingTable = memo(function RankingTable({ rows, roundNumbers, currentRound, disconnected, changes }: {
  rows: BoardRow[]
  roundNumbers: number[]
  /** The round running now, or the one that just ended. */
  currentRound: number
  /** The IDs of players without a live connection. */
  disconnected?: ReadonlySet<number>
  /** What to point out, by player ID: an answer just given, and places won or lost. */
  changes?: ReadonlyMap<number, Change>
}) {
  const showTotal = roundNumbers.length > 1
  /** A narrow screen has room for the current round and the total only. */
  const roundColumn = (roundNumber: number) => roundNumber === currentRound ? '' : 'hidden xl:table-cell'

  return (
    <table className="w-full border-separate border-spacing-x-0 border-spacing-y-2">
      <caption className="sr-only">Ranking</caption>
      <thead>
        <tr>
          <th scope="col" className={HEAD}><span className="sr-only">Place</span></th>
          <th scope="col" className={cn(HEAD, 'w-full text-left')}>Player</th>
          {roundNumbers.map(roundNumber => (
            <th
              key={roundNumber}
              scope="col"
              className={cn(HEAD, POINTS_HEAD, roundColumn(roundNumber), roundNumber === currentRound && CURRENT_ROUND_HEAD)}
            >
              Round {roundNumber}
            </th>
          ))}
          {showTotal ? <th scope="col" className={cn(HEAD, POINTS_HEAD)}>Total</th> : null}
        </tr>
      </thead>
      <tbody className="leading-none">
        {rows.map(row => {
          const { answer, moved = 0 } = changes?.get(row.playerId) ?? {}
          return (
            <ViewTransition key={row.playerId} default={moved > 0 ? 'ranking-row ranking-row-up' : 'ranking-row'}>
              <tr className={cn('h-[2.2em] text-card-foreground [&>*]:transition-colors [&>*]:duration-300', rowSize(row.place), answer && answerTone[answer])}>
                <td className={cn(CELL, 'font-bold tabular-nums')}>
                  <span className="flex items-center gap-[0.3em]">
                    {row.place === 1 ? (
                      <span className="grid size-[1.4em] place-items-center rounded-full bg-stage-gold text-stage-gold-foreground!">1</span>
                    ) : <span className="min-w-[1.4em] text-center">{row.place}</span>}
                    <span className="sm:w-[1.5em]">{moved === 0 ? null : <Move places={moved} />}</span>
                  </span>
                </td>
                <th scope="row" className={cn(CELL, 'text-left font-semibold')}>
                  <span className="flex items-center gap-[0.5em]">
                    <PlayerAvatar avatar={row.avatar} className="size-[1.6em] rounded-[0.35em] max-[24rem]:hidden" />
                    <span className="wrap-anywhere">{row.nickname}</span>
                    {/* One icon at a time, so a long name keeps its line. */}
                    {answer ? <AnswerMark answer={answer} /> : null}
                    {disconnected?.has(row.playerId) ? (
                      <>
                        {answer ? null : <WifiOff aria-hidden className="size-[0.8em] shrink-0 text-muted-foreground" />}
                        <span className="sr-only">, disconnected</span>
                      </>
                    ) : null}
                  </span>
                </th>
                {row.cells.map(cell => (
                  <td key={cell.roundNumber} className={cn(NUMBER_CELL, roundColumn(cell.roundNumber))}>
                    <CellText cell={cell} />
                  </td>
                ))}
                {showTotal ? <td className={cn(NUMBER_CELL, 'font-bold')}>{row.totalPoints}</td> : null}
              </tr>
            </ViewTransition>
          )
        })}
      </tbody>
    </table>
  )
})

/** Places won or lost, such as an arrow up and '3'. */
function Move({ places }: { places: number }) {
  const up = places > 0
  const Arrow = up ? ArrowUp : ArrowDown
  const count = Math.abs(places)
  return (
    <span className={cn('flex items-center text-[0.6em]', up ? 'text-(--success)' : 'text-muted-foreground')}>
      <span className="sr-only">, {up ? 'up' : 'down'} </span>
      <Arrow aria-hidden strokeWidth={3} className="size-[1.1em] shrink-0" />
      {count}
      <span className="sr-only"> {count === 1 ? 'place' : 'places'}</span>
    </span>
  )
}

/** Tells a right answer from a wrong one without relying on the row's colour. */
function AnswerMark({ answer }: { answer: 'right' | 'wrong' }) {
  const Icon = answer === 'right' ? Check : X
  return <Icon aria-hidden strokeWidth={3} className="size-[1em] shrink-0" />
}

function CellText({ cell }: { cell: RoundCell }) {
  switch (cell.kind) {
    case 'solving':
      return (
        <span className="text-[0.7em] text-muted-foreground">
          Solving
          {cell.wrongAnswers > 0 ? <span className="font-medium text-destructive max-sm:block max-sm:pt-1"> {cell.wrongAnswers} wrong</span> : null}
        </span>
      )
    case 'notPlayed':
      return (
        <>
          <span aria-hidden className="text-muted-foreground before:content-['–']" />
          <span className="sr-only">Not played yet</span>
        </>
      )
    case 'points':
      return cell.timeTakenMillis === undefined ? cell.points : (
        <>
          <span className="mr-[0.4em] text-[0.7em] text-muted-foreground max-sm:hidden">{formatTimeTaken(cell.timeTakenMillis)}</span>
          {' '}
          <span className="font-semibold">{cell.points}</span>
        </>
      )
  }
}
