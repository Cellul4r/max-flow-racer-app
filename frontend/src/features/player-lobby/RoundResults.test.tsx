import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import type {
  GameResultsResponse,
  PlayerLobbyResponse,
  RoundProgressResponse,
  RoundResultsResponse,
  StandingResponse,
} from '@/api/generated/models'
import type { CreatePlayerLiveClientOptions, GameLiveEvent } from '@/api/live'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import { server } from '@/test/server'
import PlayerLobbyPage from './PlayerLobbyPage'

const ended = (roundNumber: number): RoundProgressResponse => ({
  roundNumber,
  timeLimitMinutes: 10,
  state: 'ENDED',
  startedAt: new Date(Date.now() - 300_000).toISOString(),
  deadlineAt: new Date(Date.now() + 300_000).toISOString(),
})

const pending = (roundNumber: number): RoundProgressResponse => ({
  roundNumber,
  timeLimitMinutes: 10,
  state: 'PENDING',
})

const standing = (playerId: number, nickname: string, avatar: StandingResponse['avatar'], rank: number, points: number[]): StandingResponse => ({
  playerId,
  nickname,
  avatar,
  rank,
  totalPoints: points.reduce((sum, value) => sum + value, 0),
  rounds: points.map((value, index) => ({ roundNumber: index + 1, points: value })),
})

const makeLobby = (changes: Partial<PlayerLobbyResponse> = {}): PlayerLobbyResponse => ({
  sessionId: 10,
  title: 'Graph basics',
  state: 'BETWEEN_ROUNDS',
  serverTime: new Date().toISOString(),
  me: { playerId: 3, sessionId: 10, nickname: 'Nora', avatar: 'TRIANGLE' },
  players: [
    { playerId: 1, nickname: 'Mai', avatar: 'CIRCLE' },
    { playerId: 2, nickname: 'Alex', avatar: 'STAR' },
    { playerId: 3, nickname: 'Nora', avatar: 'TRIANGLE' },
  ],
  rounds: [ended(1), ended(2), pending(3)],
  ...changes,
})

const roundTwoResults = (sessionId = 10, solved = true): RoundResultsResponse => ({
  sessionId,
  roundNumber: 2,
  timeLimitMinutes: 10,
  endReason: 'ALL_FINISHED',
  endedAt: new Date().toISOString(),
  myPlayerId: 3,
  rows: [
    { playerId: 1, nickname: 'Mai', avatar: 'CIRCLE', rank: 1, status: 'FINISHED', points: 930, timeTakenMillis: 95_000, wrongFinalAnswers: 0 },
    { playerId: 2, nickname: 'Alex', avatar: 'STAR', rank: 2, status: 'FINISHED', points: 820, timeTakenMillis: 112_000, wrongFinalAnswers: 0 },
    solved
      ? { playerId: 3, nickname: 'Nora', avatar: 'TRIANGLE', rank: 3, status: 'FINISHED', points: 780, timeTakenMillis: 132_000, wrongFinalAnswers: 0 }
      : { playerId: 3, nickname: 'Nora', avatar: 'TRIANGLE', rank: 3, status: 'TIMEOUT', points: 0, wrongFinalAnswers: 1 },
  ],
})

const gameResults = (sessionId = 10, standings?: StandingResponse[], endedRounds = [1, 2]): GameResultsResponse => ({
  sessionId,
  title: 'Graph basics',
  state: 'BETWEEN_ROUNDS',
  myPlayerId: 3,
  endedRounds,
  standings: standings ?? [
    standing(1, 'Mai', 'CIRCLE', 1, [900, 930]),
    standing(2, 'Alex', 'STAR', 2, [850, 820]),
    standing(3, 'Nora', 'TRIANGLE', 3, [670, 780]),
  ],
})

function mockLive() {
  let options: CreatePlayerLiveClientOptions | null = null
  const deactivate = vi.fn().mockResolvedValue(undefined)
  return {
    connect: (given: CreatePlayerLiveClientOptions) => {
      options = given
      return { deactivate }
    },
    isConnected: () => options !== null,
    event: (type: GameLiveEvent['type'], data: object) => act(() => options!.onEvent({
      type, gameId: 10, serverTime: new Date().toISOString(), data,
    } as GameLiveEvent)),
    refuse: (message: string) => act(() => options!.onRefused(message)),
  }
}

function servePlayerApis(lobbyView: PlayerLobbyResponse, roundView?: RoundResultsResponse, overallView?: GameResultsResponse) {
  let currentLobby = lobbyView
  const requests: string[] = []
  server.use(
    http.get(`${testOrigin}/api/seats/me`, () => HttpResponse.json(currentLobby)),
    http.get(`${testOrigin}/api/seats/me/rounds/:roundNumber/attempt`, () => HttpResponse.json({ message: 'none' }, { status: 404 })),
    http.get(`${testOrigin}/api/seats/me/rounds/:roundNumber/results`, ({ request }) => {
      requests.push(new URL(request.url).pathname)
      if (!roundView) return HttpResponse.json({ message: 'unavailable' }, { status: 500 })
      return HttpResponse.json(roundView)
    }),
    http.get(`${testOrigin}/api/seats/me/results`, ({ request }) => {
      requests.push(new URL(request.url).pathname)
      if (!overallView) return HttpResponse.json({ message: 'unavailable' }, { status: 500 })
      return HttpResponse.json(overallView)
    }),
  )
  return {
    requests,
    setLobby: (next: PlayerLobbyResponse) => { currentLobby = next },
  }
}

function openResults(lobbyView = makeLobby(), roundView?: RoundResultsResponse, overallView?: GameResultsResponse, live = mockLive()) {
  const api = servePlayerApis(lobbyView, roundView, overallView)
  renderWithProviders(
    <Routes>
      <Route path="/lobby" element={<PlayerLobbyPage connectLive={live.connect} />} />
      <Route path="/join" element={<h1>Join page</h1>} />
    </Routes>,
    { route: '/lobby' },
  )
  return { live, ...api }
}

describe('RoundResults (WEB-11c & WEB-11e)', () => {
  useTestApiOrigin()

  it('shows place, total, solved round outcome, next-round notice, and marked row between rounds', async () => {
    openResults(makeLobby(), roundTwoResults(), gameResults())

    expect(await screen.findByText("You're in 3rd place")).toBeInTheDocument()
    expect(screen.getByText('1450 pts')).toBeInTheDocument()
    expect(screen.getByText('+780 points, solved in 2:12')).toBeInTheDocument()
    expect(screen.getByText(/Round 3 starts soon/)).toBeInTheDocument()

    const table = screen.getByRole('table', { name: 'Ranking' })
    const myRow = within(table).getByRole('row', { name: /Nora/ })
    expect(myRow).toHaveAttribute('aria-current', 'true')
    expect(myRow).toHaveTextContent('You')
    expect(myRow).toHaveTextContent('1450')
  })

  it('shows unsolved round message and hides places when everyone has 0 points', async () => {
    const zeroStandings = [standing(1, 'Mai', 'CIRCLE', 1, [0, 0]), standing(3, 'Nora', 'TRIANGLE', 1, [0, 0])]
    openResults(makeLobby(), roundTwoResults(10, false), gameResults(10, zeroStandings))

    expect(await screen.findByText('No points yet')).toBeInTheDocument()
    expect(screen.getByText("You didn't solve round 2")).toBeInTheDocument()
    expect(screen.queryByText('0 pts')).not.toBeInTheDocument()
  })

  it('uses ROUND_ENDED event payload immediately without re-fetching that round', async () => {
    const live = mockLive()
    const running = makeLobby({
      state: 'IN_ROUND',
      rounds: [ended(1), { roundNumber: 2, timeLimitMinutes: 10, state: 'ACTIVE', startedAt: new Date(Date.now() - 60_000).toISOString(), deadlineAt: new Date(Date.now() + 540_000).toISOString() }, pending(3)],
    })
    server.use(http.get(`${testOrigin}/api/seats/me/rounds/2/attempt`, () => HttpResponse.json({
      sessionId: 10, roundNumber: 2, mode: 'CHALLENGE', status: 'RACING', serverTime: new Date().toISOString(),
      graph: { nodes: [{ id: 1, label: 'S', x: 0, y: 0 }, { id: 2, label: 'T', x: 1, y: 0 }], edges: [{ id: 1, from: 1, to: 2, capacity: 5 }], sourceId: 1, sinkId: 2, maxFlow: 5 },
      moves: [], currentStep: 0, residual: [{ from: 1, to: 2, direction: 'FORWARD', capacity: 5 }], penaltiesEnabled: false,
    })))

    const { requests, setLobby } = openResults(running, roundTwoResults(), gameResults(), live)
    await waitFor(() => expect(live.isConnected()).toBe(true))
    expect(requests.filter(p => p.includes('/rounds/2/results'))).toHaveLength(0)

    setLobby(makeLobby())
    live.event('ROUND_ENDED', roundTwoResults(10, true))

    expect(await screen.findByText('+780 points, solved in 2:12')).toBeInTheDocument()
    expect(requests.filter(p => p === '/api/seats/me/rounds/2/results')).toHaveLength(0)
  })

  it('still shows round-over status between rounds if results fail to load', async () => {
    openResults(makeLobby())
    expect(await screen.findByRole('heading', { name: 'Round 2 finished' })).toBeInTheDocument()
    expect(screen.getByText(/Round 3 starts soon/)).toBeInTheDocument()
    expect(await screen.findByRole('alert')).toHaveTextContent("Overall ranking isn't available yet.")
  })

  it('never leaks cached results from another game in the same tab', async () => {
    const live = mockLive()
    const { setLobby } = openResults(makeLobby(), roundTwoResults(10, true), gameResults(10), live)
    expect(await screen.findByText("You're in 3rd place")).toBeInTheDocument()

    setLobby(makeLobby({
      sessionId: 11,
      title: 'Min cuts',
      me: { playerId: 1, sessionId: 11, nickname: 'Nora', avatar: 'TRIANGLE' },
      rounds: [ended(1), ended(2), pending(3)],
    }))
    server.use(
      http.get(`${testOrigin}/api/seats/me/rounds/2/results`, () => HttpResponse.json({
        ...roundTwoResults(11, false),
        rows: [{ playerId: 1, nickname: 'Nora', avatar: 'TRIANGLE', rank: 1, status: 'TIMEOUT', points: 0, wrongFinalAnswers: 0 }],
      })),
      http.get(`${testOrigin}/api/seats/me/results`, () => HttpResponse.json({
        ...gameResults(11, [standing(1, 'Nora', 'TRIANGLE', 1, [999, 0])]),
      })),
    )

    live.refuse('You were removed from this game.')
    await userEvent.click(await screen.findByRole('button', { name: 'Go to your game' }, { timeout: 3_000 }))
    expect(await screen.findByText('You\'re in 1st place')).toBeInTheDocument()
    expect(screen.getByText('999 pts')).toBeInTheDocument()
    expect(screen.queryByText('1450 pts')).not.toBeInTheDocument()
  })

  it('hides place, total, and ranking after the last round until See final results is clicked, then keeps them after seat expiry', async () => {
    const finishedLobby = makeLobby({
      state: 'FINISHED',
      endReason: 'COMPLETED',
      rounds: [ended(1), ended(2), ended(3)],
    })
    const finalStandings = [
      standing(3, 'Nora', 'TRIANGLE', 1, [900, 900, 950]),
      standing(1, 'Mai', 'CIRCLE', 2, [900, 930, 800]),
    ]
    const roundThree: RoundResultsResponse = {
      ...roundTwoResults(10, true),
      roundNumber: 3,
      rows: [
        { playerId: 3, nickname: 'Nora', avatar: 'TRIANGLE', rank: 1, status: 'FINISHED', points: 950, timeTakenMillis: 75_000, wrongFinalAnswers: 0 },
        { playerId: 1, nickname: 'Mai', avatar: 'CIRCLE', rank: 2, status: 'FINISHED', points: 800, timeTakenMillis: 95_000, wrongFinalAnswers: 0 },
      ],
    }

    const { setLobby } = openResults(finishedLobby, roundThree, { ...gameResults(10, finalStandings, [1, 2, 3]), state: 'FINISHED' })

    expect(await screen.findByText('+950 points, solved in 1:15')).toBeInTheDocument()
    expect(screen.getByText('Look at the big screen for the winners')).toBeInTheDocument()
    expect(screen.queryByText(/place|2750 pts/i)).not.toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'See final results' }))

    expect(await screen.findByText('You finished 1st!')).toBeInTheDocument()
    expect(screen.getByText('2750 pts')).toBeInTheDocument()
    const table = screen.getByRole('table', { name: 'Ranking' })
    const myRow = within(table).getByRole('row', { name: /Nora/ })
    expect(myRow).toHaveAttribute('aria-current', 'true')

    // Seat cookie later expires on reconnect: final results stay on screen.
    setLobby(finishedLobby)
    server.use(http.get(`${testOrigin}/api/seats/me/results`, () => HttpResponse.json({ message: 'no' }, { status: 401 })))
    expect(screen.getByText('You finished 1st!')).toBeInTheDocument()
    expect(screen.getByRole('table', { name: 'Ranking' })).toBeInTheDocument()
  })

  it('shows the reason and final ranking immediately when a game closed by itself', async () => {
    const autoClosed = makeLobby({
      state: 'FINISHED',
      endReason: 'HOST_LEFT',
      rounds: [ended(1), ended(2), pending(3)],
    })
    openResults(autoClosed, roundTwoResults(), { ...gameResults(), state: 'FINISHED' })

    expect(await screen.findByText("The host didn't come back, so the game closed.")).toBeInTheDocument()
    expect(await screen.findByText('You finished 3rd!')).toBeInTheDocument()
    expect(screen.getByRole('table', { name: 'Ranking' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'See final results' })).not.toBeInTheDocument()
  })

  it('shows only the reason when an auto-closed game had no played rounds', async () => {
    const noRounds = makeLobby({
      state: 'FINISHED',
      endReason: 'OPEN_TOO_LONG',
      rounds: [pending(1), pending(2)],
    })
    openResults(noRounds)

    expect(await screen.findByText('This game was open for too long, so it closed.')).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'See final results' })).not.toBeInTheDocument()
  })
})
