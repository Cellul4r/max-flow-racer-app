import type { RoundResultRowResponse, ScoreboardResponse, StandingResponse } from '@/api/generated/models'
import { formatTimer } from '@/lib/serverClock'

/** One player's round in the game's ranking. */
export type RoundCell = { roundNumber: number } & (
  | { kind: 'points'; points: number; timeTakenMillis?: number }
  | { kind: 'solving'; wrongAnswers: number }
  | { kind: 'notPlayed' }
)

type Player = Pick<StandingResponse, 'playerId' | 'nickname' | 'avatar'>

export type BoardRow = Player & {
  totalPoints: number
  /** Null while nobody has points: the server then ranks everyone first. */
  place: number | null
  cells: RoundCell[]
}

/** What one update of the live board means for a player. */
export type BoardChange = Player & {
  /** Their final answer, if they just gave one. */
  answer?: 'right' | 'wrong'
  /** With a right answer. */
  timeTakenMillis?: number
  /** Places won, or lost if below 0. */
  moved: number
}

/**
 * The game's ranking while a round runs, like an IOI scoreboard: the server's order by total, with
 * one cell for each round of the game (owner, 2026-12-23). A player still solving counts as 0 points
 * in the total, but their cell says that they are solving.
 */
export function liveBoard({ roundNumber: running, rows, standings }: ScoreboardResponse, roundNumbers: number[]): BoardRow[] {
  const inRound = new Map(rows.map(row => [row.playerId, row]))
  return ranking(standings, roundNumbers, (playerId, roundNumber, points) => {
    if (roundNumber !== running) return { roundNumber, kind: 'points', points }
    const now = inRound.get(playerId)
    if (now?.status === 'RACING') return { roundNumber, kind: 'solving', wrongAnswers: now.wrongFinalAnswers }
    return { roundNumber, kind: 'points', points, timeTakenMillis: now?.timeTakenMillis }
  })
}

/** The game's ranking when no round is running. */
export function rankingAfter(standings: StandingResponse[], roundNumbers: number[]): BoardRow[] {
  return ranking(standings, roundNumbers, (_, roundNumber, points) => ({ roundNumber, kind: 'points', points }))
}

function ranking(
  standings: StandingResponse[],
  roundNumbers: number[],
  playedCell: (playerId: number, roundNumber: number, points: number) => RoundCell,
): BoardRow[] {
  const anyPoints = standings.some(standing => standing.totalPoints > 0)
  return standings.map(({ playerId, nickname, avatar, totalPoints, rank, rounds }) => ({
    playerId,
    nickname,
    avatar,
    totalPoints,
    place: anyPoints ? rank : null,
    cells: roundNumbers.map(roundNumber => {
      const played = rounds.find(round => round.roundNumber === roundNumber)
      return played ? playedCell(playerId, roundNumber, played.points) : { roundNumber, kind: 'notPlayed' }
    }),
  }))
}

/** What happened between two boards of the same round: right and wrong answers, and who changed place. */
export function boardChanges(before: BoardRow[], after: BoardRow[]): BoardChange[] {
  const earlier = new Map(before.map(row => [row.playerId, row]))
  return after.flatMap(row => {
    const old = earlier.get(row.playerId)
    if (!old) return []
    const { playerId, nickname, avatar } = row
    const moved = old.place && row.place ? old.place - row.place : 0
    const answer = answerSince(old, row)
    return answer || moved !== 0 ? [{ playerId, nickname, avatar, ...answer, moved }] : []
  })
}

function answerSince(old: BoardRow, row: BoardRow): Pick<BoardChange, 'answer' | 'timeTakenMillis'> | undefined {
  const solving = old.cells.find(cell => cell.kind === 'solving')
  const now = row.cells.find(cell => cell.roundNumber === solving?.roundNumber)
  if (!solving || !now) return undefined
  if (now.kind === 'points') return { answer: 'right', timeTakenMillis: now.timeTakenMillis }
  return now.kind === 'solving' && now.wrongAnswers > solving.wrongAnswers ? { answer: 'wrong' } : undefined
}

/**
 * The standings as they were before a round. Players are ranked by total alone, the same total
 * shares a place, and tied players stay in the order they joined, as on the server.
 */
export function standingsBefore(standings: StandingResponse[], roundNumber: number): StandingResponse[] {
  const earlier = standings.map(standing => {
    const rounds = standing.rounds.filter(round => round.roundNumber < roundNumber)
    return { ...standing, rounds, totalPoints: rounds.reduce((sum, round) => sum + round.points, 0) }
  })
  return earlier
    .map(standing => ({ ...standing, rank: 1 + earlier.filter(other => other.totalPoints > standing.totalPoints).length }))
    .toSorted((a, b) => b.totalPoints - a.totalPoints || a.playerId - b.playerId)
}

/**
 * How many places each player won (or lost, below 0) in a round, by player ID. Empty while nobody
 * had points before it, because there were no places to change.
 */
export function movesInRound(standings: StandingResponse[], roundNumber: number): Map<number, number> {
  const before = standingsBefore(standings, roundNumber)
  if (before.every(({ totalPoints }) => totalPoints === 0)) return new Map()
  const placeNow = new Map(standings.map(({ playerId, rank }) => [playerId, rank]))
  return new Map(before.map(({ playerId, rank }) => [playerId, rank - placeNow.get(playerId)!]))
}

/** The players who solved a round, the fastest first. The points also count wrong answers, so the winner may be another. */
export function solversByTime(rows: RoundResultRowResponse[]) {
  return rows
    .flatMap(({ nickname, avatar, status, timeTakenMillis }) =>
      status === 'FINISHED' && timeTakenMillis !== undefined ? [{ nickname, avatar, timeTakenMillis }] : [])
    .toSorted((a, b) => a.timeTakenMillis - b.timeTakenMillis)
}

/** How long a player took, such as `'3:12'`. */
export function formatTimeTaken(millis: number): string {
  return formatTimer(millis / 1000)
}
