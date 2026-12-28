import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { GameResultsResponse, GameSessionResponse, RoundResultRowResponse, SessionRoundResponse } from '@/api/generated/models'
import { easyGraph } from '@/test/networks'
import { testOrigin, useTestApiOrigin } from '@/test/render'
import { server } from '@/test/server'
import { baseSession, createMockLive, renderLobby, samplePlayers } from '../hostSessionTestHelpers'

const api = `${testOrigin}/api/sessions/10`
const failure = () => HttpResponse.json({ message: 'Unexpected server error' }, { status: 500 })

/** A game of three rounds of which the first `ended` are over. */
function gameAfter(ended: number): GameSessionResponse {
  return {
    ...baseSession,
    state: ended === 0 ? 'LOBBY' : 'BETWEEN_ROUNDS',
    serverTime: new Date().toISOString(),
    rounds: [1, 2, 3].map((roundNumber): SessionRoundResponse => ({
      roundNumber,
      timeLimitMinutes: 10,
      problemId: roundNumber,
      state: roundNumber <= ended ? 'ENDED' : 'PENDING',
      ...(roundNumber <= ended ? { endReason: 'ALL_FINISHED' } : {}),
    })),
  }
}

/** The game with this round counting down, or already running once `seconds` is 0. */
function startingIn(seconds: number, game: GameSessionResponse, roundNumber: number): GameSessionResponse {
  const startsAt = Date.now() + seconds * 1000
  return {
    ...game,
    state: 'IN_ROUND',
    serverTime: new Date().toISOString(),
    rounds: game.rounds.map(round => round.roundNumber !== roundNumber ? round : {
      ...round,
      state: seconds > 0 ? 'COUNTDOWN' : 'ACTIVE',
      countdownStartedAt: new Date(startsAt - (seconds > 0 ? seconds : 2) * 1000).toISOString(),
      startedAt: new Date(startsAt).toISOString(),
      deadlineAt: new Date(startsAt + 600_000).toISOString(),
    }),
  }
}

/** Each player's points per round, already sorted by total. */
function resultsOf(players: [string, number[]][]): GameResultsResponse {
  const totals = players.map(([, points]) => points.reduce((sum, value) => sum + value, 0))
  return {
    sessionId: 10,
    title: 'Graph basics',
    state: 'BETWEEN_ROUNDS',
    endedRounds: players[0][1].map((_, index) => index + 1),
    standings: players.map(([nickname, points], index) => ({
      playerId: index + 1,
      nickname,
      avatar: 'CIRCLE',
      rank: 1 + totals.filter(total => total > totals[index]).length,
      totalPoints: totals[index],
      rounds: points.map((value, round) => ({ roundNumber: round + 1, points: value })),
    })),
  }
}

/** After round 1: An 900, Bo 810, Kim 700, Lee 650, Mai 400, Zoe 300. In round 2, Mai does best and Bo gets nothing. */
const afterTwo = resultsOf([
  ['An', [900, 500]], ['Mai', [400, 900]], ['Kim', [700, 300]], ['Lee', [650, 300]], ['Bo', [810, 0]], ['Zoe', [300, 0]],
])

/** How each player did in the round that just ended: the time of a finish in seconds, or null. */
const roundRows = (players: [string, number | null][]): RoundResultRowResponse[] => players.map(([nickname, seconds], index) => ({
  playerId: index + 1,
  nickname,
  avatar: 'CIRCLE',
  rank: index + 1,
  wrongFinalAnswers: 0,
  ...(seconds === null ? { status: 'TIMEOUT', points: 0 } : { status: 'FINISHED', points: 500, timeTakenMillis: seconds * 1000 }),
}))

function serveGame(game: GameSessionResponse, {
  results = () => HttpResponse.json(afterTwo),
  round = () => HttpResponse.json({ rows: roundRows([['An', 200], ['Mai', 132], ['Kim', 300], ['Lee', 301], ['Bo', null], ['Zoe', null]]) }),
  problem = () => HttpResponse.json({ id: 1, graph: easyGraph }),
  start,
  skip,
}: { results?: () => Response; round?: () => Response; problem?: () => Response; start?: () => Response; skip?: () => Response } = {}) {
  /** The rounds the page started, whose countdown it skipped, and whose network it loaded. */
  const asked = { started: [] as number[], skipped: [] as number[], networks: [] as number[] }
  let current = game
  server.use(
    http.get(api, () => HttpResponse.json(current)),
    http.get(`${api}/players`, () => HttpResponse.json(samplePlayers)),
    http.get(`${api}/results`, results),
    http.get(`${api}/rounds/:round/results`, round),
    http.get(`${api}/rounds/:round/scoreboard`, failure),
    http.get(`${testOrigin}/api/problems/:id`, ({ params }) => {
      asked.networks.push(Number(params.id))
      return problem()
    }),
    http.post(`${api}/rounds/:round/start`, ({ params }) => {
      asked.started.push(Number(params.round))
      if (start) return start()
      current = startingIn(5, game, Number(params.round))
      return HttpResponse.json(current)
    }),
    http.post(`${api}/rounds/:round/skip-countdown`, ({ params }) => {
      asked.skipped.push(Number(params.round))
      if (skip) return skip()
      current = startingIn(0, game, Number(params.round))
      return HttpResponse.json(current)
    }),
  )
  return asked
}

const rows = () => within(screen.getByRole('table', { name: 'Ranking' })).getAllByRole('row').slice(1)
  .map(row => [...row.children].map(cell => cell.textContent))

describe("a round's countdown", () => {
  useTestApiOrigin()

  it.each([[0, 1], [2, 3]])('after %i rounds, starts round %i at once and shows its network while it counts down', async (ended, roundNumber) => {
    const { started } = serveGame(gameAfter(ended))
    renderLobby()

    await userEvent.click(await screen.findByRole('button', { name: `Start round ${roundNumber}` }))

    expect(await screen.findByRole('heading', { name: `Round ${roundNumber} starts in` })).toHaveFocus()
    expect(screen.getByTestId('round-countdown')).toHaveTextContent(/^[45]$/)
    expect(screen.getByText('Find the maximum flow. You have 10 minutes.')).toBeInTheDocument()
    expect(screen.getByRole('img', { name: 'Network with 5 nodes and 6 edges' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Back|Start countdown/ })).not.toBeInTheDocument()
    expect(started).toEqual([roundNumber])
  })

  it('has loaded the network before the countdown, which is too short to wait for it', async () => {
    const { networks } = serveGame(gameAfter(2))
    renderLobby()
    await waitFor(() => expect(networks).toEqual([3]))
    expect(screen.queryByRole('img', { name: /Network/ })).not.toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Start round 3' }))

    await screen.findByRole('img', { name: 'Network with 5 nodes and 6 edges' })
    expect(networks).toEqual([3])
  })

  it('starts the round at once when the host presses Start now', async () => {
    const { skipped } = serveGame(gameAfter(0))
    renderLobby()
    await userEvent.click(await screen.findByRole('button', { name: 'Start round 1' }))

    await userEvent.click(await screen.findByRole('button', { name: 'Start now' }))

    expect(await screen.findByTestId('round-timer')).toHaveTextContent(/^(10:00|9:59)$/)
    expect(screen.queryByTestId('round-countdown')).not.toBeInTheDocument()
    expect(skipped).toEqual([1])
  })

  it('goes on counting down when it could not be skipped', async () => {
    const { skipped, started } = serveGame(gameAfter(0), { skip: failure })
    renderLobby()
    await userEvent.click(await screen.findByRole('button', { name: 'Start round 1' }))

    await userEvent.click(await screen.findByRole('button', { name: 'Start now' }))

    await waitFor(() => expect(skipped).toEqual([1]))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Start now' })).toBeEnabled())
    expect(screen.getByTestId('round-countdown')).toHaveTextContent(/^[1-5]$/)
    expect(started).toEqual([1])
  })

  it("counts down without the network when it can't be loaded", async () => {
    serveGame(gameAfter(0), { problem: failure })
    renderLobby()

    await userEvent.click(await screen.findByRole('button', { name: 'Start round 1' }))

    expect(await screen.findByRole('alert')).toHaveTextContent("The network couldn't be loaded.")
    expect(screen.getByTestId('round-countdown')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Start now' })).toBeEnabled()
  })

  describe.each([[0, 1, 'the lobby'], [2, 3, 'the ranking']])('after %i rounds, when round %i could not be started', (ended, roundNumber, page) => {
    it.each([
      ["the server can't say why", failure, `Round ${roundNumber} couldn't be started. Try again.`],
      ['the server says why', () => HttpResponse.json({ message: 'Wait for at least one player to join.' }, { status: 409 }), 'Wait for at least one player to join.'],
    ])(`stays on ${page} and says so when %s`, async (_, start, message) => {
      serveGame(gameAfter(ended), { start })
      renderLobby()

      await userEvent.click(await screen.findByRole('button', { name: `Start round ${roundNumber}` }))

      expect(await screen.findByText(message)).toHaveAttribute('role', 'alert')
      await waitFor(() => expect(screen.getByRole('button', { name: `Start round ${roundNumber}` })).toBeEnabled())
      expect(screen.queryByTestId('round-countdown')).not.toBeInTheDocument()
    })
  })
})

describe('the host page between rounds', () => {
  useTestApiOrigin()

  it('shows this round top 5 first from round 2 onward, then overall before and after the round, with a manual toggle', async () => {
    serveGame(gameAfter(2))
    const user = userEvent.setup()
    renderLobby()

    expect(await screen.findByRole('heading', { name: 'Round 2 finished' })).toBeInTheDocument()
    // Stage 1: Round 2 solvers only (no totals).
    await screen.findByRole('table', { name: 'Ranking' })
    expect(within(screen.getByRole('table', { name: 'Ranking' })).getAllByRole('columnheader').map(h => h.textContent))
      .toEqual(['Place', 'Player', 'Round 2'])
    expect(rows().map(([place, name, r2]) => [place, name, r2])).toEqual([
      ['1', 'Mai', '2:12 500'],
      ['1', 'An', '3:20 500'],
      ['1', 'Kim', '5:00 500'],
      ['1', 'Lee', '5:01 500'],
    ])

    // Stage 2: overall top 5 before Round 2, then slides to after Round 2.
    await waitFor(() => expect(rows().map(([place, name, , , , total]) => [place, name, total])).toEqual([
      ['1', 'An', '900'], ['2', 'Bo', '810'], ['3', 'Kim', '700'], ['4', 'Lee', '650'], ['5', 'Mai', '400'],
    ]), { timeout: 3_500 })

    await waitFor(() => expect(rows()[1][1]).toBe('Mai'), { timeout: 3_000 })
    expect(rows()).toEqual([
      ['1', 'An', '900', '500', 'Not played yet', '1400'],
      ['2, up 3 places', 'Mai', '400', '900', 'Not played yet', '1300'],
      ['3', 'Kim', '700', '300', 'Not played yet', '1000'],
      ['4', 'Lee', '650', '300', 'Not played yet', '950'],
      ['5, down 3 places', 'Bo', '810', '0', 'Not played yet', '810'],
    ])

    // Host can flip back to This round and Overall manually.
    await user.click(screen.getByRole('button', { name: 'This round' }))
    expect(within(screen.getByRole('table', { name: 'Ranking' })).getAllByRole('columnheader').map(h => h.textContent))
      .toEqual(['Place', 'Player', 'Round 2'])
    await user.click(screen.getByRole('button', { name: 'Overall' }))
    expect(within(screen.getByRole('table', { name: 'Ranking' })).getAllByRole('columnheader').map(h => h.textContent))
      .toEqual(['Place', 'Player', 'Round 1', 'Round 2', 'Round 3', 'Total'])
  })

  it('names the biggest climber, who may be outside the top 5', async () => {
    serveGame(gameAfter(2), {
      results: () => HttpResponse.json(resultsOf([
        ['An', [900, 500]], ['Bo', [810, 400]], ['Kim', [700, 300]], ['Lee', [650, 300]], ['Mai', [600, 300]],
        ['Tom', [0, 590]], ['Zoe', [300, 0]], ['Ivy', [200, 0]],
      ])),
    })
    renderLobby()

    expect(await screen.findByText('Tom climbed the most: up 2 places.', undefined, { timeout: 5_000 })).toBeInTheDocument()
    expect(rows()).toHaveLength(5)
  })

  it('names nobody when two players climbed equally far', async () => {
    // Bo and Mai each win one place from An.
    serveGame(gameAfter(2), {
      results: () => HttpResponse.json(resultsOf([['Bo', [800, 500]], ['Mai', [700, 500]], ['An', [900, 0]]])),
    })
    renderLobby()

    await screen.findByRole('table', { name: 'Ranking' })
    await waitFor(() => expect(rows().map(cells => cells[0])).toEqual(['1, up 1 place', '2, up 1 place', '3, down 2 places']), { timeout: 5_000 })
    expect(screen.queryByText(/climbed the most/)).not.toBeInTheDocument()
  })

  it('has no changes to show after round 1', async () => {
    serveGame(gameAfter(1), { results: () => HttpResponse.json(resultsOf([['An', [900]], ['Bo', [810]]])) })
    renderLobby()

    await screen.findByRole('table', { name: 'Ranking' })
    expect(rows().map(cells => cells[0])).toEqual(['1', '2'])
    expect(screen.queryByText(/climbed the most/)).not.toBeInTheDocument()
  })

  it("can start the next round when the ranking can't be loaded", async () => {
    let works = false
    serveGame(gameAfter(2), { results: () => works ? HttpResponse.json(afterTwo) : failure() })
    const user = userEvent.setup()
    renderLobby()

    expect(await screen.findByRole('alert')).toHaveTextContent("The ranking couldn't be loaded.")
    expect(screen.getByRole('button', { name: 'Start round 3' })).toBeEnabled()

    works = true
    await user.click(screen.getByRole('button', { name: 'Try again' }))
    await waitFor(() => expect(rows()).toHaveLength(5), { timeout: 3_500 })
  })
})

describe('what the class hears about the round', () => {
  useTestApiOrigin()

  const says = (rows: [string, number | null][]) => ({ round: () => HttpResponse.json({ rows: roundRows(rows) }) })

  it('says how many solved it, and celebrates the fastest player, who may not have the most points', async () => {
    serveGame(gameAfter(2))
    renderLobby()

    expect(await screen.findByText('Mai was the fastest!')).toBeInTheDocument()
    expect(within(screen.getByTestId('fastest-solver')).getByText('2:12')).toBeInTheDocument()
    expect(screen.getByText('4 of 6 players solved it')).toBeInTheDocument()
  })

  it('celebrates the only player who solved it', async () => {
    serveGame(gameAfter(2), says([['An', null], ['Kim', 95]]))
    renderLobby()

    expect(await screen.findByText('Only Kim solved it!')).toBeInTheDocument()
    expect(within(screen.getByTestId('fastest-solver')).getByText('1:35')).toBeInTheDocument()
    expect(screen.queryByText(/fastest/)).not.toBeInTheDocument()
  })

  it.each([
    ['Everyone solved it', [['An', 95], ['Kim', 96]]],
    ['Nobody solved it this time', [['An', null], ['Kim', null]]],
  ] as [string, [string, number | null][]][])('says "%s"', async (sentence, rows) => {
    serveGame(gameAfter(2), says(rows))
    renderLobby()

    expect(await screen.findByText(sentence)).toBeInTheDocument()
  })

  it('still shows the ranking when the round itself could not be loaded', async () => {
    serveGame(gameAfter(2), { round: failure })
    renderLobby()

    await waitFor(() => expect(rows()).toHaveLength(5))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.queryByText(/solved it/)).not.toBeInTheDocument()
  })

  it.each([
    ['Mai takes the lead!', [['Mai', [500, 900]], ['An', [900, 100]], ['Bo', [700, 0]], ['Kim', [100, 550]]]],
    ['An stays on top.', [['An', [900, 500]], ['Mai', [400, 900]], ['Bo', [810, 0]]]],
  ] as [string, [string, number[]][]][])('says "%s"', async (sentence, players) => {
    serveGame(gameAfter(2), { results: () => HttpResponse.json(resultsOf(players)) })
    renderLobby()

    // Only once the class sees the new overall order.
    await screen.findByRole('table', { name: 'Ranking' })
    expect(screen.queryByText(sentence)).not.toBeInTheDocument()
    expect(await screen.findByText(sentence, undefined, { timeout: 5_000 })).toBeInTheDocument()
  })

  it('names nobody as the leader when two players share first place', async () => {
    serveGame(gameAfter(2), {
      results: () => HttpResponse.json(resultsOf([['Bo', [800, 500]], ['Mai', [700, 600]], ['An', [900, 0]]])),
    })
    renderLobby()

    await waitFor(() => expect(rows()[0][0]).toBe('1, up 1 place'), { timeout: 5_000 })
    expect(screen.queryByText(/takes the lead|stays on top/)).not.toBeInTheDocument()
  })
})

describe('moving on to the next round by itself', () => {
  useTestApiOrigin()
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
  })
  afterEach(() => {
    vi.useRealTimers()
    vi.restoreAllMocks()
  })

  const user = userEvent.setup({ advanceTimers: ms => vi.advanceTimersByTime(ms) })
  /** Second by second, because the page shows each one before it counts the next. */
  const wait = async (seconds: number) => {
    for (let second = 0; second < seconds; second++) await act(() => vi.advanceTimersByTimeAsync(1_000))
  }
  const nextRoundIn = () => Number(screen.getByRole('timer').textContent!.match(/^Next round in (\d+)$/)![1])

  async function openRanking(options?: Parameters<typeof serveGame>[1]) {
    const asked = serveGame(gameAfter(2), options)
    const live = createMockLive()
    renderLobby('/host/sessions/10', live.connectLive)
    act(() => live.emitConnection({ state: 'connected' }))
    await screen.findByRole('table', { name: 'Ranking' })
    return { ...asked, live }
  }

  it('shows the ranking for 10 seconds, then the network of the next round', async () => {
    const { started } = await openRanking()
    expect(nextRoundIn()).toBeGreaterThanOrEqual(9)

    await wait(8)
    expect(nextRoundIn()).toBeLessThanOrEqual(2)
    expect(started).toEqual([])

    await wait(2)
    expect(await screen.findByRole('heading', { name: 'Round 3 starts in' })).toHaveFocus()
    expect(screen.getByRole('img', { name: 'Network with 5 nodes and 6 edges' })).toBeInTheDocument()
    expect(started).toEqual([3])
  })

  it('waits while the host has paused it, and goes on from there', async () => {
    const { started } = await openRanking()
    await wait(4)

    await user.click(screen.getByRole('button', { name: 'Pause' }))
    expect(screen.getByRole('timer')).toHaveTextContent('Paused')
    await wait(60)
    expect(started).toEqual([])

    await user.click(screen.getByRole('button', { name: 'Continue' }))
    expect(nextRoundIn()).toBeLessThanOrEqual(6)
    await wait(7)
    await waitFor(() => expect(started).toEqual([3]))
  })

  it('lets the host start the round while it is paused', async () => {
    const { started } = await openRanking()
    await user.click(screen.getByRole('button', { name: 'Pause' }))

    await user.click(screen.getByRole('button', { name: 'Start round 3' }))

    await screen.findByRole('heading', { name: 'Round 3 starts in' })
    expect(started).toEqual([3])
  })

  it.each([['End game', 'Cancel'], ['Exit', 'Stay here']])('waits while the host is asked about %s', async (button, cancel) => {
    const { started } = await openRanking()
    await user.click(screen.getByRole('button', { name: button }))
    const dialog = await screen.findByRole('alertdialog')
    await wait(60)
    expect(started).toEqual([])

    await user.click(within(dialog).getByRole('button', { name: cancel }))
    await wait(11)
    await waitFor(() => expect(started).toEqual([3]))
  })

  it('waits while the connection is lost', async () => {
    const { started, live } = await openRanking()
    act(() => live.emitConnection({ state: 'reconnecting', lostAt: Date.now(), nextTryAt: null }))
    await wait(60)
    expect(started).toEqual([])

    act(() => live.emitConnection({ state: 'connected' }))
    await wait(11)
    await waitFor(() => expect(started).toEqual([3]))
  })

  it('waits while the page is hidden, because the class would miss the network', async () => {
    const { started } = await openRanking()
    const visibility = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden')
    act(() => void document.dispatchEvent(new Event('visibilitychange')))
    await wait(60)
    expect(started).toEqual([])

    visibility.mockReturnValue('visible')
    act(() => void document.dispatchEvent(new Event('visibilitychange')))
    await wait(11)
    await waitFor(() => expect(started).toEqual([3]))
  })

  it('does not move on before the class has seen the ranking', async () => {
    let works = false
    const { started } = serveGame(gameAfter(2), { results: () => works ? HttpResponse.json(afterTwo) : failure() })
    const live = createMockLive()
    renderLobby('/host/sessions/10', live.connectLive)
    act(() => live.emitConnection({ state: 'connected' }))
    await screen.findByText("The ranking couldn't be loaded.")
    await wait(60)
    expect(started).toEqual([])
    expect(screen.queryByRole('timer')).not.toBeInTheDocument()

    works = true
    await user.click(screen.getByRole('button', { name: 'Try again' }))
    await screen.findByRole('table', { name: 'Ranking' })
    expect(nextRoundIn()).toBeGreaterThanOrEqual(9)
  })

  it('tries only once when the round could not be started, and leaves the rest to the host', async () => {
    const { started } = await openRanking({ start: failure })
    await wait(11)

    expect(await screen.findByRole('alert')).toHaveTextContent("Round 3 couldn't be started. Try again.")
    await wait(60)
    expect(started).toEqual([3])
    expect(screen.queryByRole('timer')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Pause' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Start round 3' })).toBeEnabled()
  })
})

describe('after the last round on the big screen (WEB-11b)', () => {
  useTestApiOrigin()

  function finishedLastRound(): GameSessionResponse {
    return {
      ...baseSession,
      state: 'FINISHED',
      endReason: 'COMPLETED',
      serverTime: new Date().toISOString(),
      rounds: [1, 2, 3].map(roundNumber => ({
        roundNumber,
        timeLimitMinutes: 10,
        problemId: roundNumber,
        state: 'ENDED',
        endReason: 'ALL_FINISHED',
      })),
    }
  }

  afterEach(() => {
    vi.useRealTimers()
    vi.restoreAllMocks()
    sessionStorage.clear()
  })

  it('shows that round only (no totals), celebrates the fastest solver, and lets the host jump to final results', async () => {
    serveGame(finishedLastRound(), {
      round: () => HttpResponse.json({
        rows: roundRows([['An', 200], ['Mai', 95], ['Kim', 300], ['Lee', 301], ['Bo', 302], ['Zoe', 303], ['Ivy', null]]),
      }),
      results: () => HttpResponse.json(afterTwo),
    })
    renderLobby()

    expect(await screen.findByRole('heading', { name: 'Round 3 finished' })).toBeInTheDocument()
    expect(await screen.findByText('Mai was the fastest!')).toBeInTheDocument()
    expect(screen.getByText('6 of 7 players solved it')).toBeInTheDocument()
    const table = await screen.findByRole('table', { name: 'Ranking' })
    expect(within(table).getAllByRole('columnheader').map(h => h.textContent)).toEqual(['Place', 'Player', 'Round 3'])
    expect(rows()).toHaveLength(5)
    expect(screen.getByRole('timer')).toHaveTextContent(/^Final results in \d+$/)
    expect(screen.getByRole('button', { name: 'Sound settings' })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Show final results' }))
    expect(await screen.findByText('And the winners are…')).toBeInTheDocument()
  })

  it('shows no ranking list when nobody solved the last round', async () => {
    serveGame(finishedLastRound(), {
      round: () => HttpResponse.json({ rows: roundRows([['An', null], ['Mai', null]]) }),
    })
    renderLobby()

    expect(await screen.findByText('Nobody solved it this time')).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Show final results' })).toBeEnabled()
  })

  it('keeps Show final results working when the round results cannot be loaded', async () => {
    serveGame(finishedLastRound(), { round: failure, results: () => HttpResponse.json(afterTwo) })
    renderLobby()

    expect(await screen.findByRole('alert')).toHaveTextContent("The round results couldn't be loaded.")
    expect(screen.queryByRole('timer')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Show final results' }))
    expect(await screen.findByText('And the winners are…')).toBeInTheDocument()
  })

  it('auto-advances to the podium after 10 seconds, pausing when requested or tab hidden', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    const user = userEvent.setup({ advanceTimers: ms => vi.advanceTimersByTime(ms) })
    const wait = async (seconds: number) => {
      for (let second = 0; second < seconds; second++) await act(() => vi.advanceTimersByTimeAsync(1_000))
    }
    serveGame(finishedLastRound(), { results: () => HttpResponse.json(afterTwo) })
    renderLobby()

    await screen.findByRole('table', { name: 'Ranking' })
    await wait(4)
    await user.click(screen.getByRole('button', { name: 'Pause' }))
    expect(screen.getByRole('timer')).toHaveTextContent('Paused')
    await wait(30)
    expect(screen.queryByText('And the winners are…')).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Continue' }))
    await wait(7)
    expect(await screen.findByText('And the winners are…')).toBeInTheDocument()
  })
})
