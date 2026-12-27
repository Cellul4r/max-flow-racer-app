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

/**
 * Single-round live ranking (e.g. final round with cumulative totals hidden). Sorts finished
 * players ahead of solving players by points descending, then solve time ascending.
 */
export function roundOnlyLiveBoard({ roundNumber, rows }: ScoreboardResponse): BoardRow[] {
  const sorted = rows.toSorted((a, b) =>
    (b.status === 'FINISHED' ? b.points : -1) - (a.status === 'FINISHED' ? a.points : -1)
    || (a.timeTakenMillis ?? Infinity) - (b.timeTakenMillis ?? Infinity)
    || a.playerId - b.playerId)
  const anyPoints = sorted.some(row => row.points > 0)
  return sorted.map(row => ({
    playerId: row.playerId,
    nickname: row.nickname,
    avatar: row.avatar,
    totalPoints: row.points,
    place: !anyPoints ? null : 1 + sorted.findIndex(other => other.points === row.points),
    cells: [
      row.status === 'RACING'
        ? { roundNumber, kind: 'solving', wrongAnswers: row.wrongFinalAnswers }
        : { roundNumber, kind: 'points', points: row.points, timeTakenMillis: row.timeTakenMillis },
    ],
  }))
}

/**
 * Top solvers of a single ended round (place, time, points in that round only; no totals).
 * Returns an empty list if nobody solved the round.
 */
export function roundOnlyResultsBoard(rows: RoundResultRowResponse[], roundNumber: number, limit = 5): BoardRow[] {
  const solvers = rows
    .filter(row => row.status === 'FINISHED')
    .toSorted((a, b) =>
      b.points - a.points
      || (a.timeTakenMillis ?? Infinity) - (b.timeTakenMillis ?? Infinity)
      || a.playerId - b.playerId)
  return solvers.slice(0, limit).map(row => ({
    playerId: row.playerId,
    nickname: row.nickname,
    avatar: row.avatar,
    totalPoints: row.points,
    place: 1 + solvers.findIndex(other => other.points === row.points),
    cells: [{ roundNumber, kind: 'points', points: row.points, timeTakenMillis: row.timeTakenMillis }],
  }))
}

export type PodiumStep = {
  place: 1 | 2 | 3
  points: number
  players: Player[]
}

/**
 * Groups top-3 scoring players into podium steps in reveal order (3rd, 2nd, 1st). Empty steps
 * (e.g. 2nd after two tied 1st-place players) and 0-point players are excluded.
 */
export function podiumSteps(standings: StandingResponse[]): PodiumStep[] {
  const steps: PodiumStep[] = []
  for (const place of [3, 2, 1] as const) {
    const group = standings.filter(standing => standing.rank === place && standing.totalPoints > 0)
    if (group.length === 0) continue
    steps.push({
      place,
      points: group[0].totalPoints,
      players: group.map(({ playerId, nickname, avatar }) => ({ playerId, nickname, avatar })),
    })
  }
  return steps
}

/** Headline once 1st place rises on the podium, handling ties naturally. */
export function podiumWinnerHeading(firstStep: PodiumStep): string {
  const names = firstStep.players.map(player => player.nickname)
  if (names.length === 1) return `${names[0]} wins!`
  return `${names.slice(0, -1).join(', ')} and ${names.at(-1)} win!`
}

export type GameFastest = {
  nickname: string
  avatar: RoundResultRowResponse['avatar']
  timeTakenMillis: number
  roundNumber: number
  sentence: string
}

/**
 * Quickest solved answer across all played rounds. Omits "in round 1" when the game only had
 * one played round. Returns null if nobody solved any round.
 */
export function fastestOfGame(
  rounds: { roundNumber: number; rows: RoundResultRowResponse[] }[],
  totalPlayedRounds: number,
): GameFastest | null {
  let best: (Omit<GameFastest, 'sentence'> & { playerId: number }) | null = null
  const ordered = rounds.toSorted((a, b) => a.roundNumber - b.roundNumber)
  for (const round of ordered) {
    for (const row of round.rows) {
      if (row.status !== 'FINISHED' || row.timeTakenMillis === undefined) continue
      const better = !best
        || row.timeTakenMillis < best.timeTakenMillis
        || (row.timeTakenMillis === best.timeTakenMillis && (
          round.roundNumber < best.roundNumber
          || (round.roundNumber === best.roundNumber && row.playerId < best.playerId)
        ))
      if (better) {
        best = {
          playerId: row.playerId,
          nickname: row.nickname,
          avatar: row.avatar,
          timeTakenMillis: row.timeTakenMillis,
          roundNumber: round.roundNumber,
        }
      }
    }
  }
  if (!best) return null
  const time = formatTimeTaken(best.timeTakenMillis)
  const suffix = totalPlayedRounds === 1 ? '' : ` in round ${best.roundNumber}`
  return {
    nickname: best.nickname,
    avatar: best.avatar,
    timeTakenMillis: best.timeTakenMillis,
    roundNumber: best.roundNumber,
    sentence: `${best.nickname} was the fastest: ${time}${suffix}`,
  }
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

/** How many players solved a round, in plain words for the big screen. */
export function howManySolved(rows: RoundResultRowResponse[]): string {
  const solved = solversByTime(rows).length
  if (solved === 0) return 'Nobody solved it this time'
  return solved === rows.length ? 'Everyone solved it' : `${solved} of ${rows.length} players solved it`
}

/** How long a player took, such as `'3:12'`. */
export function formatTimeTaken(millis: number): string {
  return formatTimer(millis / 1000)
}

/** English ordinal for places (`1st`, `2nd`, `3rd`, `4th`, `11th`, `21st`). */
export function ordinal(n: number): string {
  const mod100 = n % 100
  if (mod100 >= 11 && mod100 <= 13) return `${n}th`
  switch (n % 10) {
    case 1: return `${n}st`
    case 2: return `${n}nd`
    case 3: return `${n}rd`
    default: return `${n}th`
  }
}

/**
 * The current player's place and total from game standings. `place` is null while everyone in the
 * game has 0 points.
 */
export function myStanding(
  standings: StandingResponse[],
  playerId: number,
): { place: number | null; totalPoints: number } | null {
  const found = standings.find(standing => standing.playerId === playerId)
  if (!found) return null
  const anyPoints = standings.some(standing => standing.totalPoints > 0)
  return {
    place: anyPoints ? found.rank : null,
    totalPoints: found.totalPoints,
  }
}

/** Large headline for the player's phone between rounds or on final results (WEB-11c / WEB-11e). */
export function myPlaceHeading(place: number | null, finished: boolean): string {
  if (!finished) return place !== null ? `You're in ${ordinal(place)} place` : 'No points yet'
  if (place === null) return 'Nobody scored this time'
  return place <= 3 ? `You finished ${ordinal(place)}!` : `You finished ${ordinal(place)}`
}

/** What one ended round gave this player (WEB-11c). */
export function myRoundOutcome(
  row: RoundResultRowResponse | undefined,
  roundNumber: number,
): { solved: boolean; text: string } {
  if (row?.status === 'FINISHED') {
    const time = row.timeTakenMillis !== undefined ? `, solved in ${formatTimeTaken(row.timeTakenMillis)}` : ''
    return { solved: true, text: `+${row.points} points${time}` }
  }
  return { solved: false, text: `You didn't solve round ${roundNumber}` }
}
