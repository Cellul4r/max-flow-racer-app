import { describe, expect, it } from 'vitest'
import type { RoundResultRowResponse, ScoreboardResponse, StandingResponse } from '@/api/generated/models'
import {
  boardChanges,
  fastestOfGame,
  formatTimeTaken,
  liveBoard,
  movesInRound,
  myPlaceHeading,
  myRoundOutcome,
  myStanding,
  ordinal,
  podiumSteps,
  podiumWinnerHeading,
  rankingAfter,
  roundOnlyLiveBoard,
  roundOnlyResultsBoard,
  standingsBefore,
} from './board'

const player = (playerId: number, nickname: string) => ({ playerId, nickname, avatar: 'CIRCLE' as const })
const finished = (playerId: number, nickname: string, rank: number, points: number, timeTakenMillis: number): RoundResultRowResponse =>
  ({ ...player(playerId, nickname), rank, status: 'FINISHED', points, timeTakenMillis, wrongFinalAnswers: 0 })
const racing = (playerId: number, nickname: string, rank: number, wrongFinalAnswers = 0): RoundResultRowResponse =>
  ({ ...player(playerId, nickname), rank, status: 'RACING', points: 0, wrongFinalAnswers })
const standing = (playerId: number, nickname: string, rank: number, points: number[]): StandingResponse => ({
  ...player(playerId, nickname),
  rank,
  totalPoints: points.reduce((sum, value) => sum + value, 0),
  rounds: points.map((value, index) => ({ roundNumber: index + 1, points: value })),
})

/** Round 2 of 3: An leads after round 1, then Mai and Bo finish round 2 first. */
const roundTwo: ScoreboardResponse = {
  sessionId: 10,
  roundNumber: 2,
  rows: [finished(1, 'Mai', 1, 680, 192_400), finished(2, 'Bo', 2, 590, 246_000), racing(3, 'An', 3), racing(4, 'Kim', 3)],
  standings: [
    standing(2, 'Bo', 1, [810, 590]),
    standing(1, 'Mai', 2, [400, 680]),
    standing(3, 'An', 3, [900, 0]),
    standing(4, 'Kim', 4, [0, 0]),
  ],
}

describe('liveBoard', () => {
  it('lists players by total, with a cell for every round of the game', () => {
    const board = liveBoard(roundTwo, [1, 2, 3])

    expect(board.map(row => [row.place, row.nickname, row.totalPoints])).toEqual([
      [1, 'Bo', 1400], [2, 'Mai', 1080], [3, 'An', 900], [4, 'Kim', 0],
    ])
    expect(board[0].cells).toEqual([
      { roundNumber: 1, kind: 'points', points: 810 },
      { roundNumber: 2, kind: 'points', points: 590, timeTakenMillis: 246_000 },
      { roundNumber: 3, kind: 'notPlayed' },
    ])
  })

  it('shows a player still solving as solving, not as 0 points', () => {
    const an = liveBoard(roundTwo, [1, 2, 3])[2]

    expect(an.cells).toEqual([
      { roundNumber: 1, kind: 'points', points: 900 },
      { roundNumber: 2, kind: 'solving', wrongAnswers: 0 },
      { roundNumber: 3, kind: 'notPlayed' },
    ])
  })

  it('counts the wrong answers of a player still solving', () => {
    const board = liveBoard({ ...roundTwo, rows: [racing(3, 'An', 3, 2)] }, [1, 2, 3])

    expect(board[2].cells[1]).toEqual({ roundNumber: 2, kind: 'solving', wrongAnswers: 2 })
  })

  it('gives no places while nobody has points, when the server ranks everyone first', () => {
    const start: ScoreboardResponse = {
      sessionId: 10,
      roundNumber: 1,
      rows: [racing(1, 'Mai', 1), racing(2, 'Bo', 1)],
      standings: [standing(1, 'Mai', 1, [0]), standing(2, 'Bo', 1, [0])],
    }

    expect(liveBoard(start, [1]).map(row => row.place)).toEqual([null, null])
  })

  it('keeps the place players share', () => {
    const tied: ScoreboardResponse = {
      ...roundTwo,
      standings: [standing(2, 'Bo', 1, [500, 590]), standing(1, 'Mai', 1, [410, 680]), standing(3, 'An', 3, [900, 0])],
    }

    expect(liveBoard(tied, [1, 2]).map(row => row.place)).toEqual([1, 1, 3])
  })
})

describe('boardChanges', () => {
  /** Before Mai finishes: Bo leads, An is second, Mai third. */
  const before = liveBoard({
    ...roundTwo,
    rows: [finished(2, 'Bo', 1, 590, 246_000), racing(1, 'Mai', 2), racing(3, 'An', 2), racing(4, 'Kim', 2)],
    standings: [
      standing(2, 'Bo', 1, [810, 590]),
      standing(3, 'An', 2, [900, 0]),
      standing(1, 'Mai', 3, [400, 0]),
      standing(4, 'Kim', 4, [0, 0]),
    ],
  }, [1, 2, 3])

  it('says who solved it, and who moved up and down because of it', () => {
    const changes = boardChanges(before, liveBoard(roundTwo, [1, 2, 3]))

    expect(changes).toEqual([
      { ...player(1, 'Mai'), answer: 'right', timeTakenMillis: 192_400, moved: 1 },
      { ...player(3, 'An'), moved: -1 },
    ])
  })

  it('says who gave a wrong answer, which moves nobody', () => {
    const after = before.map(row => row.nickname !== 'An' ? row : {
      ...row,
      cells: row.cells.map(cell => cell.kind === 'solving' ? { ...cell, wrongAnswers: 1 } : cell),
    })

    expect(boardChanges(before, after)).toEqual([{ ...player(3, 'An'), answer: 'wrong', moved: 0 }])
  })

  it('counts no moves when the first points of the game give out the first places', () => {
    const roundOne = (rows: RoundResultRowResponse[], standings: StandingResponse[]) =>
      liveBoard({ sessionId: 10, roundNumber: 1, rows, standings }, [1])
    const start = roundOne([racing(1, 'Mai', 1), racing(2, 'Bo', 1)], [standing(1, 'Mai', 1, [0]), standing(2, 'Bo', 1, [0])])
    const first = roundOne([finished(2, 'Bo', 1, 700, 60_000), racing(1, 'Mai', 2)], [standing(2, 'Bo', 1, [700]), standing(1, 'Mai', 2, [0])])

    expect(boardChanges(start, first)).toEqual([{ ...player(2, 'Bo'), answer: 'right', timeTakenMillis: 60_000, moved: 0 }])
  })

  it('finds nothing when the board is the same, or a player has only just appeared', () => {
    expect(boardChanges(before, before)).toEqual([])
    expect(boardChanges(before.slice(0, 3), before)).toEqual([])
  })
})

describe('the ranking after a round', () => {
  const standings = [
    standing(2, 'Bo', 1, [810, 590]),
    standing(1, 'Mai', 2, [400, 680]),
    standing(3, 'An', 3, [900, 0]),
    standing(4, 'Kim', 4, [0, 0]),
  ]

  it('has the points of each round played, and a dash for the others', () => {
    const [bo] = rankingAfter(standings, [1, 2, 3])

    expect([bo.place, bo.totalPoints]).toEqual([1, 1400])
    expect(bo.cells).toEqual([
      { roundNumber: 1, kind: 'points', points: 810 },
      { roundNumber: 2, kind: 'points', points: 590 },
      { roundNumber: 3, kind: 'notPlayed' },
    ])
  })

  it('can go back to the standings before the round', () => {
    expect(standingsBefore(standings, 2)).toEqual([
      standing(3, 'An', 1, [900]),
      standing(2, 'Bo', 2, [810]),
      standing(1, 'Mai', 3, [400]),
      standing(4, 'Kim', 4, [0]),
    ])
  })

  it('knows how many places each player won or lost in the round', () => {
    // After round 1: An 900, Bo 810, Mai 400, Kim 0.
    expect(movesInRound(standings, 2)).toEqual(new Map([[2, 1], [1, 1], [3, -2], [4, 0]]))
  })

  it('shares places the way the server does, also before the round', () => {
    // After round 1, Bo and Mai shared 1st place, so An was 3rd.
    const tied = [standing(3, 'An', 1, [100, 900]), standing(2, 'Bo', 2, [500, 0]), standing(1, 'Mai', 2, [500, 0])]

    expect(movesInRound(tied, 2)).toEqual(new Map([[3, 2], [2, -1], [1, -1]]))
  })

  it('has no moves in round 1, or while nobody had points before', () => {
    expect(movesInRound([standing(1, 'Mai', 1, [700]), standing(2, 'Bo', 2, [0])], 1)).toEqual(new Map())
    expect(movesInRound([standing(1, 'Mai', 1, [0, 700]), standing(2, 'Bo', 2, [0, 0])], 2)).toEqual(new Map())
  })
})

describe('formatTimeTaken', () => {
  it.each([
    [192_400, '3:12'],
    [59_999, '0:59'],
    [600_000, '10:00'],
  ])('writes %i ms as %s', (millis, text) => {
    expect(formatTimeTaken(millis)).toBe(text)
  })
})

describe('roundOnlyLiveBoard', () => {
  it('ranks finished players ahead of solving players with that round cell only', () => {
    const board = roundOnlyLiveBoard({
      sessionId: 10,
      roundNumber: 3,
      rows: [
        racing(3, 'An', 3, 1),
        finished(1, 'Mai', 1, 780, 145_000),
        finished(2, 'Bo', 2, 780, 160_000),
      ],
      standings: [],
    })

    expect(board.map(row => [row.place, row.nickname, row.cells])).toEqual([
      [1, 'Mai', [{ roundNumber: 3, kind: 'points', points: 780, timeTakenMillis: 145_000 }]],
      [1, 'Bo', [{ roundNumber: 3, kind: 'points', points: 780, timeTakenMillis: 160_000 }]],
      [3, 'An', [{ roundNumber: 3, kind: 'solving', wrongAnswers: 1 }]],
    ])
  })

  it('gives null places while nobody has scored in the round', () => {
    const board = roundOnlyLiveBoard({
      sessionId: 10,
      roundNumber: 3,
      rows: [racing(1, 'Mai', 1), racing(2, 'Bo', 1)],
      standings: [],
    })
    expect(board.map(row => row.place)).toEqual([null, null])
  })
})

describe('roundOnlyResultsBoard', () => {
  it('returns the top solvers of that round only, and empty when nobody solved it', () => {
    const rows: RoundResultRowResponse[] = [
      { ...player(1, 'Mai'), rank: 4, status: 'TIMEOUT', points: 0, wrongFinalAnswers: 1 },
      finished(2, 'Bo', 1, 820, 120_000),
      finished(3, 'An', 2, 700, 140_000),
      finished(4, 'Kim', 3, 700, 160_000),
    ]
    const board = roundOnlyResultsBoard(rows, 3, 2)
    expect(board.map(row => [row.place, row.nickname, row.cells])).toEqual([
      [1, 'Bo', [{ roundNumber: 3, kind: 'points', points: 820, timeTakenMillis: 120_000 }]],
      [2, 'An', [{ roundNumber: 3, kind: 'points', points: 700, timeTakenMillis: 140_000 }]],
    ])
    expect(roundOnlyResultsBoard([rows[0]], 3)).toEqual([])
  })
})

describe('podiumSteps & podiumWinnerHeading', () => {
  it('groups tied players, skips empty 2nd step after two 1sts, and excludes 0 points', () => {
    const tiedFirst = [
      standing(1, 'Mai', 1, [900, 500]),
      standing(2, 'An', 1, [800, 600]),
      standing(3, 'Bo', 3, [700, 0]),
      standing(4, 'Kim', 4, [0, 0]),
    ]
    const steps = podiumSteps(tiedFirst)
    expect(steps.map(step => [step.place, step.points, step.players.map(p => p.nickname)])).toEqual([
      [3, 700, ['Bo']],
      [1, 1400, ['Mai', 'An']],
    ])
    expect(podiumWinnerHeading(steps[1])).toBe('Mai and An win!')
  })

  it('works for 1-player, 2-player, 3-way tie, and all-zero games', () => {
    const solo = podiumSteps([standing(1, 'Mai', 1, [900]), standing(2, 'Bo', 2, [0])])
    expect(solo.map(step => step.place)).toEqual([1])
    expect(podiumWinnerHeading(solo[0])).toBe('Mai wins!')

    const threeWay = podiumSteps([standing(1, 'Mai', 1, [500]), standing(2, 'An', 1, [500]), standing(3, 'Bo', 1, [500])])
    expect(podiumWinnerHeading(threeWay[0])).toBe('Mai, An and Bo win!')

    expect(podiumSteps([standing(1, 'Mai', 1, [0]), standing(2, 'Bo', 1, [0])])).toEqual([])
  })
})

describe('fastestOfGame', () => {
  it('picks the quickest right answer across all played rounds and omits round number for 1-round games', () => {
    const rounds = [
      { roundNumber: 1, rows: [finished(1, 'Mai', 1, 900, 80_000)] },
      { roundNumber: 2, rows: [finished(2, 'MinCutKing', 1, 950, 61_000), finished(1, 'Mai', 2, 800, 90_000)] },
    ]
    expect(fastestOfGame(rounds, 2)?.sentence).toBe('MinCutKing was the fastest: 1:01 in round 2')
    expect(fastestOfGame([rounds[0]], 1)?.sentence).toBe('Mai was the fastest: 1:20')
    expect(fastestOfGame([{ roundNumber: 1, rows: [{ ...player(1, 'Mai'), rank: 1, status: 'TIMEOUT', points: 0, wrongFinalAnswers: 0 }] }], 1)).toBeNull()
  })
})

describe('player phone helpers', () => {
  it('formats ordinals including teens and 20s', () => {
    expect([1, 2, 3, 4, 11, 12, 13, 21, 22, 23, 25].map(ordinal)).toEqual([
      '1st', '2nd', '3rd', '4th', '11th', '12th', '13th', '21st', '22nd', '23rd', '25th',
    ])
  })

  it('finds my standing, hides places when all are 0, and builds headings', () => {
    const scored = [standing(1, 'Mai', 1, [900]), standing(2, 'Alex', 2, [700]), standing(3, 'Nora', 3, [500])]
    expect(myStanding(scored, 3)).toEqual({ place: 3, totalPoints: 500 })
    expect(myStanding(scored, 99)).toBeNull()
    expect(myPlaceHeading(3, false)).toBe("You're in 3rd place")
    expect(myPlaceHeading(1, true)).toBe('You finished 1st!')
    expect(myPlaceHeading(4, true)).toBe('You finished 4th')

    const zeroes = [standing(1, 'Mai', 1, [0]), standing(2, 'Alex', 1, [0])]
    expect(myStanding(zeroes, 2)).toEqual({ place: null, totalPoints: 0 })
    expect(myPlaceHeading(null, false)).toBe('No points yet')
    expect(myPlaceHeading(null, true)).toBe('Nobody scored this time')
  })

  it('describes a solved or unsolved round outcome', () => {
    expect(myRoundOutcome(finished(1, 'Mai', 2, 780, 132_000), 2)).toEqual({
      solved: true,
      text: '+780 points, solved in 2:12',
    })
    expect(myRoundOutcome({ ...player(1, 'Mai'), rank: 1, status: 'FINISHED', points: 500, wrongFinalAnswers: 0 }, 2)).toEqual({
      solved: true,
      text: '+500 points',
    })
    expect(myRoundOutcome({ ...player(1, 'Mai'), rank: 2, status: 'TIMEOUT', points: 0, wrongFinalAnswers: 1 }, 2)).toEqual({
      solved: false,
      text: "You didn't solve round 2",
    })
    expect(myRoundOutcome(undefined, 2)).toEqual({
      solved: false,
      text: "You didn't solve round 2",
    })
  })
})
