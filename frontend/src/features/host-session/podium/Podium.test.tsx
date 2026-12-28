import { act, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { GameResultsResponse, GameSessionResponse, RoundResultRowResponse } from '@/api/generated/models'
import { testOrigin, useTestApiOrigin } from '@/test/render'
import { server } from '@/test/server'
import { baseSession, renderLobby, samplePlayers, serveNetworks } from '../hostSessionTestHelpers'

const api = `${testOrigin}/api/sessions/10`
const failure = () => HttpResponse.json({ message: 'Unexpected server error' }, { status: 500 })

function finishedSession(overrides: Partial<GameSessionResponse> = {}, roundCount = 2): GameSessionResponse {
  return {
    ...baseSession,
    state: 'FINISHED',
    endReason: 'COMPLETED',
    sourceConfigurationId: 42,
    serverTime: new Date().toISOString(),
    rounds: Array.from({ length: roundCount }, (_, index) => ({
      roundNumber: index + 1,
      timeLimitMinutes: 10,
      problemId: index + 1,
      state: 'ENDED' as const,
      endReason: 'ALL_FINISHED' as const,
    })),
    ...overrides,
  }
}

function makeStandings(players: [string, number[]][]): GameResultsResponse {
  const totals = players.map(([, points]) => points.reduce((sum, value) => sum + value, 0))
  return {
    sessionId: 10,
    title: 'Graph basics',
    state: 'FINISHED',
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

const roundRows = (players: [string, number | null][]): RoundResultRowResponse[] => players.map(([nickname, seconds], index) => ({
  playerId: index + 1,
  nickname,
  avatar: 'CIRCLE',
  rank: index + 1,
  wrongFinalAnswers: 0,
  ...(seconds === null ? { status: 'TIMEOUT', points: 0 } : { status: 'FINISHED', points: 500, timeTakenMillis: seconds * 1000 }),
}))

describe('the podium and final ranking (WEB-11d & WEB-11f)', () => {
  useTestApiOrigin()
  serveNetworks()

  beforeEach(() => {
    sessionStorage.clear()
    localStorage.removeItem('mfr-lobby-music')
    localStorage.removeItem('mfr-lobby-volume')
    localStorage.removeItem('mfr-sfx')
    localStorage.removeItem('mfr-sfx-volume')
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.restoreAllMocks()
    sessionStorage.clear()
  })

  it('reveals 3rd, 2nd, and 1st place in order within ~9s, then shows confetti, fastest of game, and full ranking', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    // 1-round game goes straight to podium without LastRoundSummary.
    server.use(
      http.get(api, () => HttpResponse.json(finishedSession({}, 1))),
      http.get(`${api}/players`, () => HttpResponse.json(samplePlayers)),
      http.get(`${api}/results`, () => HttpResponse.json(makeStandings([
        ['Mai', [950]], ['An', [820]], ['Bo', [710]], ['Kim', [400]],
      ]))),
      http.get(`${api}/rounds/1/results`, () => HttpResponse.json({
        rows: roundRows([['Mai', 61], ['An', 90], ['Bo', 120], ['Kim', 200]]),
      })),
    )

    renderLobby()
    expect(await screen.findByRole('heading', { name: 'And the winners are…' })).toBeInTheDocument()
    expect(screen.queryByRole('table', { name: 'Ranking' })).not.toBeInTheDocument()
    expect(screen.queryByTestId('podium-confetti')).not.toBeInTheDocument()

    // 3rd place rises first (~1.5s)
    await act(() => vi.advanceTimersByTimeAsync(1_600))
    expect(within(screen.getByTestId('podium-step-3')).getByText('Bo')).toBeInTheDocument()
    expect(within(screen.getByTestId('podium-step-2')).queryByText('An')).not.toBeInTheDocument()

    // 2nd place rises (~4.2s)
    await act(() => vi.advanceTimersByTimeAsync(2_700))
    expect(within(screen.getByTestId('podium-step-2')).getByText('An')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'And the winners are…' })).toBeInTheDocument()

    // 1st place rises (~7.2s)
    await act(() => vi.advanceTimersByTimeAsync(3_100))
    expect(await screen.findByRole('heading', { name: 'Mai wins!' })).toBeInTheDocument()
    expect(screen.getByTestId('podium-confetti')).toBeInTheDocument()
    expect(screen.getByText('Mai was the fastest: 1:01')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Full ranking' })).toBeInTheDocument()
    expect(screen.getByRole('table', { name: 'Ranking' })).toBeInTheDocument()
  })

  it('handles tied winners, skips empty 2nd step, excludes 0-point players, and names round for fastest of multi-round game', async () => {
    sessionStorage.setItem('mfr-podium-seen-10', '1')
    server.use(
      http.get(api, () => HttpResponse.json(finishedSession({}, 2))),
      http.get(`${api}/players`, () => HttpResponse.json(samplePlayers)),
      http.get(`${api}/results`, () => HttpResponse.json(makeStandings([
        ['Mai', [800, 600]], ['An', [600, 800]], ['Bo', [500, 0]], ['Zero', [0, 0]],
      ]))),
      http.get(`${api}/rounds/1/results`, () => HttpResponse.json({ rows: roundRows([['Mai', 110], ['An', 150]]) })),
      http.get(`${api}/rounds/2/results`, () => HttpResponse.json({ rows: roundRows([['MinCutKing', 61], ['Mai', 120]]) })),
    )

    renderLobby()
    expect(await screen.findByRole('heading', { name: 'Mai and An win!' })).toBeInTheDocument()
    expect(screen.queryByTestId('podium-step-2')).not.toBeInTheDocument()
    expect(within(screen.getByTestId('podium-step-3')).getByText('Bo')).toBeInTheDocument()
    expect(screen.getByTestId('podium-step-3')).not.toHaveTextContent('Zero')
    expect(await screen.findByText('MinCutKing was the fastest: 1:01 in round 2')).toBeInTheDocument()
    // No confetti after a refresh.
    expect(screen.queryByTestId('podium-confetti')).not.toBeInTheDocument()
  })

  it('omits the fastest-of-game line when a round result cannot be loaded', async () => {
    sessionStorage.setItem('mfr-podium-seen-10', '1')
    server.use(
      http.get(api, () => HttpResponse.json(finishedSession({}, 2))),
      http.get(`${api}/players`, () => HttpResponse.json(samplePlayers)),
      http.get(`${api}/results`, () => HttpResponse.json(makeStandings([['Mai', [800, 600]]]))),
      http.get(`${api}/rounds/1/results`, () => HttpResponse.json({ rows: roundRows([['Mai', 61]]) })),
      http.get(`${api}/rounds/2/results`, failure),
    )

    renderLobby()
    expect(await screen.findByRole('heading', { name: 'Mai wins!' })).toBeInTheDocument()
    expect(screen.queryByText(/was the fastest:/)).not.toBeInTheDocument()
  })

  it('says Nobody scored this time with no podium or ranking when everyone has 0 points', async () => {
    server.use(
      http.get(api, () => HttpResponse.json(finishedSession({}, 1))),
      http.get(`${api}/players`, () => HttpResponse.json(samplePlayers)),
      http.get(`${api}/results`, () => HttpResponse.json(makeStandings([['Mai', [0]], ['Bo', [0]]]))),
      http.get(`${api}/rounds/1/results`, () => HttpResponse.json({ rows: roundRows([['Mai', null], ['Bo', null]]) })),
    )

    renderLobby()
    expect(await screen.findByRole('heading', { name: 'Nobody scored this time' })).toBeInTheDocument()
    expect(screen.queryByTestId('podium-step-1')).not.toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
  })

  it('shows reason and ranking without a podium for an auto-closed game', async () => {
    server.use(
      http.get(api, () => HttpResponse.json(finishedSession({ endReason: 'HOST_LEFT' }, 1))),
      http.get(`${api}/players`, () => HttpResponse.json(samplePlayers)),
      http.get(`${api}/results`, () => HttpResponse.json(makeStandings([['Mai', [800]], ['Bo', [500]]]))),
    )

    renderLobby()
    expect(await screen.findByRole('heading', { name: 'This game has ended' })).toBeInTheDocument()
    expect(screen.getByText('You were away for 7 minutes, so Graph basics closed. Finished rounds are kept.')).toBeInTheDocument()
    expect(screen.queryByTestId('podium-step-1')).not.toBeInTheDocument()
    expect(screen.getByRole('table', { name: 'Ranking' })).toBeInTheDocument()
  })

  it('offers Try again when final results cannot be loaded, then starts the podium', async () => {
    let works = false
    server.use(
      http.get(api, () => HttpResponse.json(finishedSession({}, 1))),
      http.get(`${api}/players`, () => HttpResponse.json(samplePlayers)),
      http.get(`${api}/results`, () => works ? HttpResponse.json(makeStandings([['Mai', [900]]])) : failure()),
      http.get(`${api}/rounds/1/results`, () => HttpResponse.json({ rows: roundRows([['Mai', 61]]) })),
    )

    renderLobby()
    expect(await screen.findByRole('alert')).toHaveTextContent("The final ranking couldn't be loaded.")
    works = true
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('And the winners are…')).toBeInTheDocument()
  })

  it('plays drum roll then cheer only when Sound effects is on, and stops on unmount', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    localStorage.setItem('mfr-sfx', 'on')
    const play = vi.spyOn(HTMLMediaElement.prototype, 'play').mockResolvedValue()
    const pause = vi.spyOn(HTMLMediaElement.prototype, 'pause').mockReturnValue()
    server.use(
      http.get(api, () => HttpResponse.json(finishedSession({}, 1))),
      http.get(`${api}/players`, () => HttpResponse.json(samplePlayers)),
      http.get(`${api}/results`, () => HttpResponse.json(makeStandings([['Mai', [900]]]))),
      http.get(`${api}/rounds/1/results`, () => HttpResponse.json({ rows: roundRows([['Mai', 61]]) })),
    )

    const { unmount } = renderLobby()
    await screen.findByTestId('podium-step-1')
    expect(play).toHaveBeenCalledTimes(1)

    await act(() => vi.advanceTimersByTimeAsync(1_500))
    expect(await screen.findByRole('heading', { name: 'Mai wins!' })).toBeInTheDocument()
    expect(play).toHaveBeenCalledTimes(2)

    unmount()
    expect(pause).toHaveBeenCalled()
  })

  describe('Play again', () => {
    beforeEach(() => {
      sessionStorage.setItem('mfr-podium-seen-10', '1')
      server.use(
        http.get(api, () => HttpResponse.json(finishedSession({}, 1))),
        http.get(`${api}/players`, () => HttpResponse.json(samplePlayers)),
        http.get(`${api}/results`, () => HttpResponse.json(makeStandings([['Mai', [900]]]))),
        http.get(`${api}/rounds/1/results`, () => HttpResponse.json({ rows: roundRows([['Mai', 61]]) })),
      )
    })

    it('opens a new lobby of the saved game and guards against double clicks', async () => {
      let launches = 0
      const user = userEvent.setup()
      server.use(
        http.post(`${testOrigin}/api/sessions`, () => {
          launches += 1
          return HttpResponse.json({
            ...baseSession,
            id: 22,
            joinCode: '888111',
            state: 'LOBBY',
            rounds: [{ roundNumber: 1, timeLimitMinutes: 8, problemId: 1, state: 'PENDING' }],
          }, { status: 201 })
        }),
        http.get(`${testOrigin}/api/sessions/22`, () => HttpResponse.json({ ...baseSession, id: 22, joinCode: '888111', state: 'LOBBY' })),
        http.get(`${testOrigin}/api/sessions/22/players`, () => HttpResponse.json([])),
      )

      renderLobby()
      const button = await screen.findByRole('button', { name: 'Play again' })
      await user.click(button)
      expect(await screen.findByTestId('game-pin')).toHaveTextContent('888 111')
      expect(launches).toBe(1)
    })

    it.each([
      [404, 'This game is no longer in My games.'],
      [429, 'You did this very often. Please try again in 2 minutes.'],
      [500, "The new lobby couldn't be opened. Try again."],
    ])('shows an error when Play again returns %i', async (status, message) => {
      server.use(http.post(`${testOrigin}/api/sessions`, () => HttpResponse.json({ message: status === 429 ? message : 'err' }, { status })))
      renderLobby()
      await userEvent.click(await screen.findByRole('button', { name: 'Play again' }))
      expect(await screen.findByRole('alert')).toHaveTextContent(message)
    })
  })
})
