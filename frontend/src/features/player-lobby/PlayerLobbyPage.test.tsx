import { onlineManager } from '@tanstack/react-query'
import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes, useLocation } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { getGetMyLobbyQueryKey } from '@/api/generated/live-sessions/live-sessions'
import type { PlayerLobbyResponse, RoundProgressResponse } from '@/api/generated/models'
import type { CreatePlayerLiveClientOptions, GameLiveEvent, LiveConnection } from '@/api/live'
import { ruleExamples } from '@/features/gameplay/rules/ruleExamples'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import { roundServer } from '@/test/roundServer'
import { server } from '@/test/server'
import PlayerLobbyPage from './PlayerLobbyPage'

const lobby = (changes: Partial<PlayerLobbyResponse> = {}): PlayerLobbyResponse => ({
  sessionId: 10,
  title: 'Graph basics',
  state: 'LOBBY',
  serverTime: new Date().toISOString(),
  me: { playerId: 1, sessionId: 10, nickname: 'Mai', avatar: 'CIRCLE' },
  players: [
    { playerId: 1, nickname: 'Mai', avatar: 'CIRCLE' },
    { playerId: 2, nickname: 'Alex', avatar: 'STAR' },
  ],
  rounds: [
    { roundNumber: 1, timeLimitMinutes: 8, state: 'PENDING' },
    { roundNumber: 2, timeLimitMinutes: 10, state: 'PENDING' },
  ],
  ...changes,
})

const round = (startsInMs: number, state: RoundProgressResponse['state'] = 'COUNTDOWN'): RoundProgressResponse => ({
  roundNumber: 1,
  timeLimitMinutes: 8,
  state,
  startedAt: new Date(Date.now() + startsInMs).toISOString(),
  deadlineAt: new Date(Date.now() + startsInMs + 480_000).toISOString(),
})

function mockLive() {
  let options: CreatePlayerLiveClientOptions | null = null
  const games: number[] = []
  const deactivate = vi.fn().mockResolvedValue(undefined)
  const event = (type: GameLiveEvent['type'], data: object = {}) => act(() => options!.onEvent({
    type, gameId: 10, serverTime: new Date().toISOString(), data,
  } as GameLiveEvent))
  return {
    connect: (given: CreatePlayerLiveClientOptions) => {
      options = given
      games.push(given.sessionId)
      return { deactivate }
    },
    deactivate,
    /** Every game the page has listened to, in order. */
    games,
    event,
    connected: () => act(() => options!.onConnected()),
    connection: (connection: LiveConnection) => act(() => options!.onConnectionStateChange!(connection)),
    refuse: (message: string) => act(() => options!.onRefused(message)),
  }
}

function Join() {
  return <h1>Join page: {(useLocation().state as { notice?: string } | null)?.notice}</h1>
}

/** The player's attempt in round 1. */
function startRound() {
  const attempt = roundServer({ graph: ruleExamples.graph })
  server.use(http.get(`${testOrigin}/api/seats/me/rounds/1/attempt`, () => HttpResponse.json(attempt.view())))
  return attempt
}

const serve = (get: () => Response) => server.use(http.get(`${testOrigin}/api/seats/me`, get))

async function open(view: PlayerLobbyResponse = lobby()) {
  const live = mockLive()
  serve(() => HttpResponse.json(view))
  renderPage(live)
  // A running round shows its network, with a bar that has no room for the game's title.
  if (view.state === 'IN_ROUND') await waitFor(() => expect(live.games).toHaveLength(1))
  else await screen.findByText('Graph basics')
  return live
}

function renderPage(live = mockLive()) {
  return renderWithProviders(
    <Routes>
      <Route path="/lobby" element={<PlayerLobbyPage connectLive={live.connect} />} />
      <Route path="/join" element={<Join />} />
    </Routes>,
    { route: '/lobby' },
  )
}

describe('PlayerLobbyPage', () => {
  useTestApiOrigin()

  it('shows my own card first, then the other players', async () => {
    await open()
    expect(screen.getByRole('heading', { level: 1, name: /Waiting for the host to start/ })).toBeInTheDocument()
    const mine = screen.getByRole('region', { name: 'You' })
    expect(mine).toHaveTextContent('Mai')
    const others = screen.getByRole('list', { name: 'Other players' })
    expect(within(others).getAllByRole('listitem')).toHaveLength(1)
    expect(others).toHaveTextContent('Alex')
  })

  it('follows players joining, changing avatar and leaving', async () => {
    const live = await open()
    live.event('PLAYER_JOINED', { playerId: 3, nickname: 'Nora', avatar: 'CROSS' })
    live.event('PLAYER_JOINED', { playerId: 3, nickname: 'Nora', avatar: 'CROSS' })
    live.event('AVATAR_CHANGED', { playerId: 2, nickname: 'Alex', avatar: 'HEXAGON' })
    const others = screen.getByRole('list', { name: 'Other players' })
    await waitFor(() => expect(within(others).getAllByRole('listitem')).toHaveLength(2))
    expect(within(others).getByTestId('player-avatar-HEXAGON')).toBeInTheDocument()
    live.event('PLAYER_REMOVED', { playerId: 3 })
    await waitFor(() => expect(others).not.toHaveTextContent('Nora'))
  })

  it('reads the lobby again on every connection', async () => {
    let reads = 0
    const live = mockLive()
    serve(() => {
      reads += 1
      return HttpResponse.json(lobby())
    })
    renderPage(live)
    await screen.findByText('Graph basics')
    live.connected()
    await waitFor(() => expect(reads).toBe(2))
  })

  const dropped = (): LiveConnection => ({ state: 'reconnecting', lostAt: Date.now(), nextTryAt: Date.now() + 2_000 })

  it('counts down to the next try when the connection drops, then says it is back', async () => {
    const live = await open()
    live.connection(dropped())
    expect(screen.getByText('Connection lost — reconnecting in 2…')).toBeInTheDocument()
    live.connection({ state: 'connected' })
    expect(screen.getAllByText('Reconnected')).not.toHaveLength(0)
    expect(screen.queryByText(/Connection lost/)).not.toBeInTheDocument()
  })

  it.each([
    ['in the lobby', () => lobby()],
    ['during a round', () => lobby({ state: 'IN_ROUND', rounds: [round(-60_000, 'ACTIVE'), lobby().rounds[1]] })],
  ])('says it is back, also when the round ended meanwhile: lost %s', async (_, before) => {
    startRound()
    const live = await open(before())
    live.connection(dropped())
    expect(await screen.findByText(/reconnecting in/)).toBeInTheDocument()
    serve(() => HttpResponse.json(lobby({ state: 'BETWEEN_ROUNDS', rounds: [round(-480_000, 'ENDED'), lobby().rounds[1]] })))
    live.connection({ state: 'connected' })
    live.connected()
    expect(await screen.findByRole('heading', { name: 'Round 1 finished' })).toBeInTheDocument()
    expect(screen.getByTestId('connection-banner')).toHaveTextContent('Reconnected')
  })

  it('keeps showing the network while the connection is lost', async () => {
    startRound()
    const live = await open(lobby({ state: 'IN_ROUND', rounds: [round(-60_000, 'ACTIVE')] }))
    live.connection(dropped())
    expect(screen.getByText(/reconnecting in/)).toBeInTheDocument()
    expect(await screen.findByRole('list', { name: 'Move history' })).toBeInTheDocument()
    expect(screen.getByText(/reconnecting in/)).toBeInTheDocument()
  })

  it('does not mention the connection once the game has ended', async () => {
    const live = await open()
    live.connection(dropped())
    serve(() => HttpResponse.json(lobby({ state: 'FINISHED', endReason: 'COMPLETED' })))
    live.connected()
    expect(await screen.findByRole('heading', { name: 'This game has ended' })).toBeInTheDocument()
    expect(screen.queryByText(/reconnect/i)).not.toBeInTheDocument()
  })

  it('sends a browser without a seat to join', async () => {
    serve(() => HttpResponse.json({ message: 'no' }, { status: 401 }))
    renderPage()
    expect(await screen.findByRole('heading', { name: "Join page: You're not in this game. Enter the game PIN to join." })).toBeInTheDocument()
  })

  it('offers another try when the lobby cannot be loaded', async () => {
    serve(() => HttpResponse.json({ message: 'x' }, { status: 500 }))
    renderPage()
    expect(await screen.findByRole('alert')).toHaveTextContent("This game couldn't be loaded.")
    serve(() => HttpResponse.json(lobby()))
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('Graph basics')).toBeInTheDocument()
  })

  const noSeat = () => HttpResponse.json({ message: 'Not in a game', errors: [] }, { status: 401 })
  /** The page asks again a second after hearing that the seat is gone. */
  const afterCheck = { timeout: 3_000 }
  const seatIsGone = [
    ['the event', (live: ReturnType<typeof mockLive>) => live.event('PLAYER_REMOVED', { playerId: 1 })],
    ['the refused connection', (live: ReturnType<typeof mockLive>) => live.refuse('You were removed from this game.')],
    ['reading the lobby again', (live: ReturnType<typeof mockLive>) => live.connected()],
  ] as const

  it.each(seatIsGone)('says the host removed me, from %s, and stops listening', async (_, tell) => {
    const live = await open()
    serve(noSeat)
    tell(live)
    expect(await screen.findByRole('heading', { name: 'The host removed you from this game' }, afterCheck)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Join a game' })).toHaveAttribute('href', '/join')
    expect(live.deactivate).toHaveBeenCalled()
  })

  it('says the host removed me when the check cannot reach the server', async () => {
    const live = await open()
    serve(() => HttpResponse.error())
    live.event('PLAYER_REMOVED', { playerId: 1 })
    expect(await screen.findByRole('heading', { name: 'The host removed you from this game' }, afterCheck)).toBeInTheDocument()
  })

  const newGame = lobby({
    sessionId: 11,
    title: 'Min cuts',
    me: { playerId: 7, sessionId: 11, nickname: 'Mai', avatar: 'CIRCLE' },
    players: [{ playerId: 7, nickname: 'Mai', avatar: 'CIRCLE' }],
  })

  it.each(seatIsGone)('says I joined another game in another tab, after %s, and opens it on request', async (_, tell) => {
    const live = await open()
    // The old tab hears it before the browser has the new game's cookie.
    const cookieArrives = Date.now() + 500
    serve(() => Date.now() < cookieArrives ? noSeat() : HttpResponse.json(newGame))
    tell(live)
    const heading = await screen.findByRole('heading', { name: /another game|removed you/ }, afterCheck)
    expect(heading).toHaveTextContent('You joined another game')
    expect(live.games).toEqual([10])

    await userEvent.click(screen.getByRole('button', { name: 'Go to your game' }))
    expect(await screen.findByText('Min cuts')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: /Waiting for the host to start/ })).toBeInTheDocument()
    expect(live.games).toEqual([10, 11])
  })

  it('says I joined another game when the lobby read again is already the new one', async () => {
    const live = await open()
    serve(() => HttpResponse.json(newGame))
    live.connected()
    expect(await screen.findByRole('heading', { name: 'You joined another game' })).toBeInTheDocument()
    expect(screen.queryByText('Min cuts')).not.toBeInTheDocument()
  })

  it('still notices being removed from the game it moved to', async () => {
    const live = await open()
    serve(() => HttpResponse.json(newGame))
    live.event('PLAYER_REMOVED', { playerId: 1 })
    await userEvent.click(await screen.findByRole('button', { name: 'Go to your game' }, afterCheck))
    await waitFor(() => expect(live.games).toEqual([10, 11]))
    serve(noSeat)
    live.event('PLAYER_REMOVED', { playerId: 7 })
    expect(await screen.findByRole('heading', { name: 'The host removed you from this game' }, afterCheck)).toBeInTheDocument()
  })

  it('saves a tapped avatar at once and keeps the picker open', async () => {
    const saved: unknown[] = []
    server.use(http.put(`${testOrigin}/api/seats/me/avatar`, async ({ request }) => {
      const body = await request.json() as { avatar: 'STAR' }
      saved.push(body)
      return HttpResponse.json({ ...lobby().me, avatar: body.avatar })
    }))
    await open()
    await userEvent.click(screen.getByRole('button', { name: 'Change avatar' }))
    const picker = await screen.findByRole('dialog', { name: 'Choose your avatar' })
    expect(within(picker).getAllByRole('radio')).toHaveLength(8)
    expect(within(picker).getByRole('radio', { name: '6-7 Node' })).toBeChecked()

    await userEvent.click(within(picker).getByRole('radio', { name: 'Turbo Flow Star' }))
    expect(within(picker).getByRole('radio', { name: 'Turbo Flow Star' })).toBeChecked()
    await waitFor(() => expect(saved).toEqual([{ avatar: 'STAR' }]))
    await userEvent.click(within(picker).getByRole('button', { name: 'Done' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(within(screen.getByRole('region', { name: 'You' })).getByTestId('player-avatar-STAR')).toBeInTheDocument()
  })

  it('goes back to the saved avatar when saving fails', async () => {
    server.use(http.put(`${testOrigin}/api/seats/me/avatar`, () => HttpResponse.json({ message: 'x' }, { status: 500 })))
    await open()
    await userEvent.click(screen.getByRole('button', { name: 'Change avatar' }))
    const picker = await screen.findByRole('dialog')
    await userEvent.click(within(picker).getByRole('radio', { name: 'Turbo Flow Star' }))
    expect(await within(picker).findByRole('alert')).toHaveTextContent("Your avatar couldn't be saved. Try again.")
    expect(within(picker).getByRole('radio', { name: '6-7 Node' })).toBeChecked()
  })

  it('lets the last of several quick taps win', async () => {
    const saved: string[] = []
    server.use(http.put(`${testOrigin}/api/seats/me/avatar`, async ({ request }) => {
      const { avatar } = await request.json() as { avatar: 'STAR' | 'CROSS' }
      // The first save is the slow one: sent side by side, it would finish last and win.
      await new Promise(resolve => setTimeout(resolve, saved.length === 0 ? 80 : 0))
      saved.push(avatar)
      return HttpResponse.json({ ...lobby().me, avatar })
    }))
    await open()
    await userEvent.click(screen.getByRole('button', { name: 'Change avatar' }))
    const picker = await screen.findByRole('dialog')
    await userEvent.click(within(picker).getByRole('radio', { name: 'Turbo Flow Star' }))
    await userEvent.click(within(picker).getByRole('radio', { name: 'Min-Cut Goblin' }))
    await waitFor(() => expect(saved).toEqual(['STAR', 'CROSS']))
    await waitFor(() => expect(within(picker).getByRole('radio', { name: 'Min-Cut Goblin' })).toBeChecked())
  })

  it('cycles playful boop quips when tapping your own avatar', async () => {
    await open()
    const mine = screen.getByRole('region', { name: 'You' })
    const boopButton = within(mine).getByRole('button', { name: 'Boop 6-7 Node' })

    await userEvent.click(boopButton)
    expect(within(mine).getByText('6-7!')).toBeInTheDocument()

    await userEvent.click(boopButton)
    expect(within(mine).getByText('Stuck at 6.5 flow')).toBeInTheDocument()
  })

  it('picks a different random avatar with Random in the picker', async () => {
    const saved: string[] = []
    server.use(http.put(`${testOrigin}/api/seats/me/avatar`, async ({ request }) => {
      const body = await request.json() as { avatar: string }
      saved.push(body.avatar)
      return HttpResponse.json({ ...lobby().me, avatar: body.avatar })
    }))
    await open()
    await userEvent.click(screen.getByRole('button', { name: 'Change avatar' }))
    const picker = await screen.findByRole('dialog', { name: 'Choose your avatar' })

    await userEvent.click(within(picker).getByRole('button', { name: 'Random' }))
    await waitFor(() => expect(saved).toHaveLength(1))
    expect(saved[0]).not.toBe('CIRCLE')
  })

  it('counts down when the host starts, then opens the network', async () => {
    const live = await open()
    startRound()
    serve(() => HttpResponse.json(lobby({ state: 'IN_ROUND', rounds: [round(900), lobby().rounds[1]] })))
    live.event('COUNTDOWN_STARTED', round(900))
    expect(await screen.findByText('Round 1 starts in')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Change avatar' })).not.toBeInTheDocument()
    expect(await screen.findByRole('list', { name: 'Move history' }, { timeout: 3000 })).toBeInTheDocument()
    expect(screen.getByRole('timer')).toHaveTextContent(/^[78]:\d\d$/)
    // The board has a bar of its own.
    expect(screen.getAllByRole('banner')).toHaveLength(1)
    expect(screen.queryByText('Graph basics')).not.toBeInTheDocument()
  })

  it('goes from the network to the end of the round, or out of the game, at once', async () => {
    startRound()
    const running = lobby({ state: 'IN_ROUND', rounds: [round(-60_000, 'ACTIVE'), lobby().rounds[1]] })
    const live = await open(running)
    await screen.findByRole('list', { name: 'Move history' })
    serve(() => HttpResponse.json({ ...running, state: 'BETWEEN_ROUNDS', rounds: [round(-60_000, 'ENDED'), lobby().rounds[1]] }))
    live.event('ROUND_ENDED', { roundNumber: 1 })
    expect(await screen.findByRole('heading', { name: 'Round 1 finished' })).toBeInTheDocument()
    expect(screen.queryByRole('list', { name: 'Move history' })).not.toBeInTheDocument()
  })

  it('tells a player who is removed in the middle of a round', async () => {
    startRound()
    const live = await open(lobby({ state: 'IN_ROUND', rounds: [round(-60_000, 'ACTIVE')] }))
    await screen.findByRole('list', { name: 'Move history' })
    serve(() => HttpResponse.json({ message: 'no' }, { status: 401 }))
    live.event('PLAYER_REMOVED', { playerId: 1 })
    expect(await screen.findByRole('heading', { name: 'The host removed you from this game' }, { timeout: 3000 })).toBeInTheDocument()
    expect(screen.queryByRole('list', { name: 'Move history' })).not.toBeInTheDocument()
  })

  it('stops counting down as soon as the host starts the round without waiting', async () => {
    const live = await open()
    startRound()
    serve(() => HttpResponse.json(lobby({ state: 'IN_ROUND', rounds: [round(5_000), lobby().rounds[1]] })))
    live.event('COUNTDOWN_STARTED', round(5_000))
    expect(await screen.findByText('Round 1 starts in')).toBeInTheDocument()

    // The event alone is enough: reading the seat again takes longer than the rest of the countdown.
    server.use(http.get(`${testOrigin}/api/seats/me`, () => new Promise(() => {})))
    live.event('COUNTDOWN_SKIPPED', round(0, 'ACTIVE'))
    expect(await screen.findByRole('list', { name: 'Move history' }, { timeout: 900 })).toBeInTheDocument()
  })

  it('waits between rounds', async () => {
    await open(lobby({ state: 'BETWEEN_ROUNDS', rounds: [round(-480_000, 'ENDED'), lobby().rounds[1]] }))
    expect(screen.getByRole('heading', { name: 'Round 1 finished' })).toBeInTheDocument()
    expect(screen.getByText(/Round 2 starts soon/)).toBeInTheDocument()
  })

  it.each(['GAME_FINISHED', 'GAME_CLOSED'] as const)('ends on %s', async type => {
    const live = await open()
    serve(() => HttpResponse.json(lobby({ state: 'FINISHED' })))
    live.event(type, { sessionId: 10, title: 'Graph basics', state: 'FINISHED', endedRounds: [], standings: [] })
    expect(await screen.findByRole('heading', { name: 'This game has ended' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Join another game' })).toHaveAttribute('href', '/join')
  })

  describe('watching a replay', () => {
    const { graph, moves } = ruleExamples
    const ended = (roundNumber: number): RoundProgressResponse => ({ ...round(-480_000, 'ENDED'), roundNumber })
    const between = lobby({ state: 'BETWEEN_ROUNDS', rounds: [ended(1), lobby().rounds[1]] })

    /** What the player did in a round that is over. */
    function played(roundNumber: number, ...names: string[]) {
      const attempt = roundServer({ graph })
      for (const name of names) attempt.elsewhere('moves', { move: moves[name] })
      server.use(http.get(`${testOrigin}/api/seats/me/rounds/${roundNumber}/attempt`, () => HttpResponse.json(attempt.view())))
      return attempt
    }
    const watch = () => screen.findByRole('button', { name: 'Watch replay' })
    const replay = () => screen.findByRole('region', { name: 'Replay' })
    // Phones and computers have a "Close" each, and CSS shows one of them.
    const close = () => userEvent.click(screen.getAllByRole('button', { name: 'Close' })[0])

    it('is there between rounds, plays my moves of the round that just ended, and leads back', async () => {
      played(1, 'S-2-T', 'S-3-T').elsewhere('undo')
      await open(between)
      await userEvent.click(await watch())
      expect(within(await replay()).getByRole('heading', { name: 'Move 1 of 1' })).toBeInTheDocument()
      expect(screen.getByRole('banner')).toHaveTextContent('Replay of round 1')
      expect(screen.queryByText('Graph basics')).not.toBeInTheDocument()

      await close()
      expect(screen.getByRole('heading', { name: 'Round 1 finished' })).toBeInTheDocument()
      expect(await watch()).toHaveFocus()
    })

    it('has the last move, even if its answer never reached this page', async () => {
      const attempt = startRound()
      const running = lobby({ state: 'IN_ROUND', rounds: [round(-60_000, 'ACTIVE'), lobby().rounds[1]] })
      const live = await open(running)
      await screen.findByRole('list', { name: 'Move history' })
      attempt.elsewhere('moves', { move: moves['S-2-T'] })
      serve(() => HttpResponse.json(between))
      live.event('ROUND_ENDED', { roundNumber: 1 })
      expect(await watch()).toBeInTheDocument()
    })

    it('closes when the next countdown starts, and stays closed after that round', async () => {
      played(1, 'S-2-T')
      played(2, 'S-3-T')
      const live = await open(between)
      await userEvent.click(await watch())
      await replay()

      const second = { ...round(5_000), roundNumber: 2 }
      serve(() => HttpResponse.json(lobby({ state: 'IN_ROUND', rounds: [ended(1), second] })))
      live.event('COUNTDOWN_STARTED', second)
      expect(await screen.findByText('Round 2 starts in')).toBeInTheDocument()
      expect(screen.queryByRole('region', { name: 'Replay' })).not.toBeInTheDocument()

      serve(() => HttpResponse.json(lobby({ state: 'BETWEEN_ROUNDS', rounds: [ended(1), ended(2), { ...lobby().rounds[1], roundNumber: 3 }] })))
      live.event('ROUND_ENDED', { roundNumber: 2 })
      expect(await screen.findByRole('heading', { name: 'Round 2 finished' })).toBeInTheDocument()
      expect(await watch()).toBeInTheDocument()
      expect(screen.queryByRole('region', { name: 'Replay' })).not.toBeInTheDocument()
    })

    it('goes on when the game ends meanwhile, and shows the messages of the game before that', async () => {
      played(1, 'S-2-T')
      const live = await open(between)
      await userEvent.click(await watch())
      await replay()
      live.connection({ state: 'reconnecting', lostAt: Date.now(), nextTryAt: Date.now() + 4_000 })
      expect(screen.getAllByText(/Connection lost/)).not.toHaveLength(0)

      serve(() => HttpResponse.json(lobby({ state: 'FINISHED', endReason: 'ENDED_BY_HOST', rounds: [ended(1), lobby().rounds[1]] })))
      live.event('GAME_FINISHED', { sessionId: 10, title: 'Graph basics', state: 'FINISHED', endedRounds: [1], standings: [] })
      await waitFor(() => expect(screen.queryByText(/Connection lost/)).not.toBeInTheDocument())
      expect(await replay()).toBeInTheDocument()
      await close()
      expect(screen.getByRole('heading', { name: 'This game has ended' })).toBeInTheDocument()
    })

    it('offers every round with a move after the game', async () => {
      played(1, 'S-2-T')
      played(2)
      played(3, 'S-2-T', 'S-3-T')
      await open(lobby({ state: 'FINISHED', endReason: 'COMPLETED', rounds: [ended(1), ended(2), ended(3)] }))
      const replays = await screen.findByRole('group', { name: 'Watch your replays' })
      await waitFor(() => expect(within(replays).getAllByRole('button').map(button => button.textContent)).toEqual(['Round 1', 'Round 3']))

      await userEvent.click(within(replays).getByRole('button', { name: 'Round 3' }))
      expect(within(await replay()).getByRole('heading', { name: 'Move 1 of 2' })).toBeInTheDocument()
      await close()
      expect(await screen.findByRole('button', { name: 'Round 3' })).toHaveFocus()
      expect(screen.getByRole('link', { name: 'Join another game' })).toBeInTheDocument()
    })

    it('is one button after a game with one round', async () => {
      played(1, 'S-2-T')
      await open(lobby({ state: 'FINISHED', endReason: 'COMPLETED', rounds: [ended(1)] }))
      expect(await watch()).toBeInTheDocument()
      expect(screen.queryByText('Watch your replays')).not.toBeInTheDocument()
    })

    it('is not there without a move, or when the moves cannot be loaded', async () => {
      const reads: string[] = []
      server.events.on('response:mocked', ({ request }) => reads.push(new URL(request.url).pathname))
      played(1)
      server.use(http.get(`${testOrigin}/api/seats/me/rounds/2/attempt`, () => HttpResponse.json({ message: 'no' }, { status: 401 })))
      await open(lobby({ state: 'FINISHED', endReason: 'COMPLETED', rounds: [ended(1), ended(2)] }))
      await waitFor(() => expect(reads.filter(path => path.endsWith('/attempt'))).toHaveLength(2))
      await act(() => new Promise(resolve => setTimeout(resolve, 20)))
      server.events.removeAllListeners()
      expect(screen.queryByRole('button', { name: /replay|Round/i })).not.toBeInTheDocument()
      expect(screen.getByRole('heading', { name: 'This game has ended' })).toBeInTheDocument()
    })

    it('shows no moves of another game played in the same tab', async () => {
      played(1, 'S-2-T')
      const live = await open(between)
      await watch()
      // Round 1 of the new game has no move of mine.
      let answer = () => {}
      server.use(http.get(`${testOrigin}/api/seats/me/rounds/1/attempt`, () => new Promise<Response>(resolve => {
        answer = () => resolve(HttpResponse.json(roundServer({ graph }).view()))
      })))
      serve(() => HttpResponse.json({ ...between, sessionId: 11, title: 'Second game' }))
      live.refuse('no seat')
      await userEvent.click(await screen.findByRole('button', { name: 'Go to your game' }, { timeout: 3000 }))
      expect(await screen.findByText('Second game')).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: 'Watch replay' })).not.toBeInTheDocument()
      act(() => answer())
    })
  })

  describe('leaving the lobby', () => {
    const leaveButton = () => screen.queryByRole('button', { name: 'Leave' })
    const askToLeave = async () => {
      await userEvent.click(leaveButton()!)
      return screen.findByRole('alertdialog', { name: 'Leave this game?' })
    }
    const confirm = (question: HTMLElement) => userEvent.click(within(question).getByRole('button', { name: 'Leave' }))
    const joinPage = () => screen.findByRole('heading', { name: 'Join page: You left Graph basics.' })

    /** Answers the requests to leave, one after another, and counts them. */
    function serveLeave(...answers: (() => Response | Promise<Response>)[]) {
      const requests = { count: 0 }
      server.use(http.delete(`${testOrigin}/api/seats/me`, () => {
        const answer = answers[Math.min(requests.count, answers.length - 1)]
        requests.count += 1
        return answer()
      }))
      return requests
    }
    const left = () => new HttpResponse(null, { status: 204 })

    it('asks first, and Cancel changes nothing', async () => {
      const requests = serveLeave(left)
      const live = await open()
      const question = await askToLeave()
      expect(question).toHaveTextContent('Your place opens up for someone else. To come back, enter the PIN again.')
      expect(within(question).getAllByRole('button').map(button => button.textContent)).toEqual(['Cancel', 'Leave'])
      await userEvent.click(within(question).getByRole('button', { name: 'Cancel' }))
      await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
      expect(leaveButton()).toHaveFocus()
      expect(requests.count).toBe(0)
      expect(live.deactivate).not.toHaveBeenCalled()
    })

    it('goes to the join page, which says what was left', async () => {
      const requests = serveLeave(left)
      const live = await open()
      await confirm(await askToLeave())
      expect(await joinPage()).toBeInTheDocument()
      expect(requests.count).toBe(1)
      expect(live.deactivate).toHaveBeenCalled()
    })

    it('forgets the lobby, so nothing can show it again', async () => {
      serveLeave(left)
      const live = mockLive()
      serve(() => HttpResponse.json(lobby()))
      const { queryClient } = renderPage(live)
      await screen.findByText('Graph basics')
      await confirm(await askToLeave())
      await joinPage()
      expect(queryClient.getQueryData(getGetMyLobbyQueryKey())).toBeUndefined()
    })

    it('waits for the answer, and does not blame the host when the live connection hears it first', async () => {
      let answer = () => {}
      serveLeave(() => new Promise(resolve => { answer = () => resolve(left()) }))
      const live = await open()
      const question = await askToLeave()
      await confirm(question)
      expect(await within(question).findByRole('button', { name: 'Leaving…' })).toBeDisabled()
      expect(within(question).getByRole('button', { name: 'Cancel' })).toBeDisabled()
      await userEvent.keyboard('{Escape}')
      expect(question).toBeInTheDocument()

      serve(noSeat)
      live.refuse('You left this game.')
      expect(await joinPage()).toBeInTheDocument()
      answer()
      await act(() => new Promise(resolve => setTimeout(resolve, 20)))
      expect(await joinPage()).toBeInTheDocument()
    })

    it('says the same in another tab of the browser', async () => {
      const live = await open()
      serve(noSeat)
      live.refuse('You left this game.')
      expect(await joinPage()).toBeInTheDocument()
    })

    it('says when it did not work, and can be tried again', async () => {
      serveLeave(() => HttpResponse.json({ message: 'x' }, { status: 500 }), left)
      await open()
      const question = await askToLeave()
      await confirm(question)
      expect(await within(question).findByRole('alert')).toHaveTextContent("You couldn't leave the game. Try again.")
      await confirm(question)
      expect(await joinPage()).toBeInTheDocument()
    })

    it('forgets an old failure when it is asked again', async () => {
      serveLeave(() => HttpResponse.json({ message: 'x' }, { status: 500 }))
      await open()
      const question = await askToLeave()
      await confirm(question)
      await within(question).findByRole('alert')
      await userEvent.click(within(question).getByRole('button', { name: 'Cancel' }))
      await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
      expect(within(await askToLeave()).queryByRole('alert')).not.toBeInTheDocument()
    })

    it('stops asking when the host starts the round', async () => {
      const live = await open()
      await askToLeave()
      serve(() => HttpResponse.json(lobby({ state: 'IN_ROUND', rounds: [round(3_000), lobby().rounds[1]] })))
      live.event('COUNTDOWN_STARTED', round(3_000))
      expect(await screen.findByText('Round 1 starts in')).toBeInTheDocument()
      expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
      expect(leaveButton()).not.toBeInTheDocument()
    })

    it('shows the round when it started just before leaving, even if the live event is missing', async () => {
      startRound()
      serveLeave(() => HttpResponse.json({ message: 'You can only leave before the first round starts.' }, { status: 409 }))
      await open()
      const question = await askToLeave()
      serve(() => HttpResponse.json(lobby({ state: 'IN_ROUND', rounds: [round(-60_000, 'ACTIVE'), lobby().rounds[1]] })))
      await confirm(question)
      expect(await screen.findByRole('list', { name: 'Move history' })).toBeInTheDocument()
      expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    })

    it('stops asking when the host removes the player', async () => {
      const live = await open()
      await askToLeave()
      serve(noSeat)
      live.refuse('You were removed from this game.')
      expect(await screen.findByRole('heading', { name: 'The host removed you from this game' }, afterCheck)).toBeInTheDocument()
      expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
      expect(leaveButton()).not.toBeInTheDocument()
    })

    it.each([
      ['during a round', { state: 'IN_ROUND', rounds: [round(-60_000, 'ACTIVE')] }],
      ['between rounds', { state: 'BETWEEN_ROUNDS', rounds: [round(-480_000, 'ENDED'), lobby().rounds[1]] }],
      ['after the game', { state: 'FINISHED', endReason: 'COMPLETED' }],
    ] as const)('is not offered %s', async (_, changes) => {
      startRound()
      await open(lobby(changes as Partial<PlayerLobbyResponse>))
      expect(leaveButton()).not.toBeInTheDocument()
    })
  })

  const at = (date: Date) => date.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' })
  const awayFor = (closesAt: Date) => ({ hostAwaySince: new Date(closesAt.getTime() - 420_000).toISOString(), closesAt: closesAt.toISOString() })

  it('tells players the host is away and until when, until the host is back', async () => {
    const live = await open()
    const closesAt = new Date(Date.now() + 300_000)
    serve(() => HttpResponse.json(lobby(awayFor(closesAt))))
    live.event('HOST_AWAY', awayFor(closesAt))
    expect(await screen.findByText(/Waiting for the host…/))
      .toHaveTextContent(`Waiting for the host… The game ends at ${at(closesAt)} if they don't come back.`)
    // The heading doesn't repeat the message above it.
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(/^You're in, Mai!$/)
    expect(screen.getByRole('region', { name: 'You' })).not.toHaveTextContent("You're in")

    serve(() => HttpResponse.json(lobby()))
    live.event('HOST_BACK')
    await waitFor(() => expect(screen.queryByText(/Waiting for the host…/)).not.toBeInTheDocument())
    expect(screen.getByRole('heading', { level: 1, name: /Waiting for the host to start/ })).toBeInTheDocument()
  })

  it('still says the host is away after the page is opened again', async () => {
    const closesAt = new Date(Date.now() + 300_000)
    await open(lobby(awayFor(closesAt)))
    expect(screen.getByText(/Waiting for the host…/)).toHaveTextContent(`The game ends at ${at(closesAt)}`)
  })

  it('tells players to keep playing when the host leaves during a round', async () => {
    startRound()
    const closesAt = new Date(Date.now() + 300_000)
    await open(lobby({ state: 'IN_ROUND', rounds: [round(-60_000, 'ACTIVE')], ...awayFor(closesAt) }))
    await screen.findByRole('list', { name: 'Move history' })
    expect(screen.getByText('Waiting for the host… Keep playing, your round goes on.')).toBeInTheDocument()
    expect(screen.queryByText(/The game ends/)).not.toBeInTheDocument()
  })

  it.each([
    ['HOST_LEFT', "The host didn't come back, so the game closed."],
    ['ENDED_BY_HOST', 'The host ended the game. Thanks for playing, Mai.'],
    ['OPEN_TOO_LONG', 'This game was open for too long, so it closed.'],
    ['COMPLETED', 'Thanks for playing, Mai.'],
  ] as const)('says why a game ended as %s', async (endReason, reason) => {
    await open(lobby({ state: 'FINISHED', endReason }))
    expect(screen.getByRole('heading', { name: 'This game has ended' })).toBeInTheDocument()
    expect(screen.getByText(reason)).toBeInTheDocument()
  })

  it('keeps showing the end of a finished game once its seat no longer works', async () => {
    const live = await open()
    serve(() => HttpResponse.json(lobby({ state: 'FINISHED', endReason: 'COMPLETED' })))
    live.event('GAME_FINISHED', { sessionId: 10, title: 'Graph basics', state: 'FINISHED', endedRounds: [1], standings: [] })
    await screen.findByRole('heading', { name: 'This game has ended' })

    // An hour later the seat has expired, and the network coming back makes the page read it again.
    let reads = 0
    serve(() => {
      reads += 1
      return HttpResponse.json({ message: 'no' }, { status: 401 })
    })
    act(() => {
      onlineManager.setOnline(false)
      onlineManager.setOnline(true)
    })
    await waitFor(() => expect(reads).toBe(1))
    await act(() => new Promise(resolve => setTimeout(resolve, 20)))
    expect(screen.getByRole('heading', { name: 'This game has ended' })).toBeInTheDocument()
    expect(screen.queryByText(/removed you/)).not.toBeInTheDocument()
  })
})
