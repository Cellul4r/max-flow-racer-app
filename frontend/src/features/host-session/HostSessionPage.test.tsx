import { act, fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { GameSessionResponse, HostLobbyPlayerResponse } from '@/api/generated/models'
import type { LiveConnection } from '@/api/live'
import { server } from '@/test/server'
import { testOrigin, useTestApiOrigin } from '@/test/render'
import { baseSession, createMockLive, renderLobby, samplePlayers, serveNetworks } from './hostSessionTestHelpers'

afterEach(() => {
  vi.restoreAllMocks()
  localStorage.removeItem('mfr-lobby-volume')
  localStorage.removeItem('mfr-lobby-music')
  localStorage.removeItem('mfr-sfx')
  localStorage.removeItem('mfr-sfx-volume')
})

describe('HostSessionPage', () => {
  useTestApiOrigin()
  serveNetworks()

  it('shows a loading skeleton while the lobby loads', () => {
    server.use(
      http.get(`${testOrigin}/api/sessions/10`, () => new Promise(() => {})),
      http.get(`${testOrigin}/api/sessions/10/players`, () => new Promise(() => {})),
    )

    renderLobby()

    expect(screen.getByRole('status')).toHaveTextContent('Loading lobby…')
  })

  it('says so when the session does not exist or the id is invalid', async () => {
    server.use(
      http.get(`${testOrigin}/api/sessions/999`, () => HttpResponse.json({ message: 'Not found' }, { status: 404 })),
      http.get(`${testOrigin}/api/sessions/999/players`, () => HttpResponse.json({ message: 'Not found' }, { status: 404 })),
    )

    renderLobby('/host/sessions/999')
    expect(await screen.findByRole('heading', { name: "This game session wasn't found." })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Back to My games' })).toHaveAttribute('href', '/host/games')
  })

  it('shows the formatted PIN, no graph, empty waiting state, and disables Start round 1 with 0 players', async () => {
    server.use(
      http.get(`${testOrigin}/api/sessions/10`, () => HttpResponse.json(baseSession)),
      http.get(`${testOrigin}/api/sessions/10/players`, () => HttpResponse.json([])),
    )

    renderLobby()

    expect(await screen.findByTestId('game-pin')).toHaveTextContent('042 719')
    expect(screen.getByText('Graph basics')).toBeInTheDocument()
    expect(screen.getByText('2 rounds · Challenge Mode · Medium')).toBeInTheDocument()
    expect(screen.getByText('0 / 50 players')).toBeInTheDocument()
    expect(screen.getByText('Waiting for players')).toBeInTheDocument()
    expect(screen.getByText('Waiting for the first player')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Start round 1' })).toBeDisabled()
    expect(screen.queryByRole('img', { name: /Network with/i })).not.toBeInTheDocument()
  })

  it('enlarges the QR code in a modal dialog for the projector and closes cleanly', async () => {
    server.use(
      http.get(`${testOrigin}/api/sessions/10`, () => HttpResponse.json(baseSession)),
      http.get(`${testOrigin}/api/sessions/10/players`, () => HttpResponse.json([])),
    )
    const user = userEvent.setup()
    renderLobby()

    await user.click(await screen.findByRole('button', { name: 'Enlarge QR code' }))
    const dialog = await screen.findByRole('dialog', { name: 'Scan to join' })
    expect(within(dialog).getByRole('img', { name: 'Large QR code to join with PIN 042719' })).toBeInTheDocument()
    expect(within(dialog).getByText('042 719')).toBeInTheDocument()

    await user.click(within(dialog).getByRole('button', { name: 'Close' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })

  it('toggles lobby music independently inside Sound settings and stops lobby track once round 1 starts', async () => {
    const startedAt = new Date(Date.now() + 5_000).toISOString()
    const deadlineAt = new Date(Date.now() + 485_000).toISOString()
    const startedSession: GameSessionResponse = {
      ...baseSession,
      state: 'IN_ROUND',
      serverTime: new Date().toISOString(),
      rounds: [
        { roundNumber: 1, timeLimitMinutes: 8, problemId: 1, state: 'COUNTDOWN', startedAt, deadlineAt },
        baseSession.rounds[1],
      ],
    }
    server.use(
      http.get(`${testOrigin}/api/sessions/10`, () => HttpResponse.json(baseSession)),
      http.get(`${testOrigin}/api/sessions/10/players`, () => HttpResponse.json(samplePlayers)),
      http.post(`${testOrigin}/api/sessions/10/rounds/1/start`, () => HttpResponse.json(startedSession)),
    )
    const user = userEvent.setup()
    renderLobby()

    const play = vi.spyOn(HTMLMediaElement.prototype, 'play').mockResolvedValue()
    const pause = vi.spyOn(HTMLMediaElement.prototype, 'pause').mockReturnValue()

    await user.click(await screen.findByRole('button', { name: 'Sound settings' }))
    const musicSwitch = screen.getByRole('switch', { name: 'Music' })
    const sfxSwitch = screen.getByRole('switch', { name: 'Sound effects' })
    expect(musicSwitch).not.toBeChecked()
    expect(sfxSwitch).not.toBeChecked()

    await user.click(musicSwitch)
    expect(musicSwitch).toBeChecked()
    expect(sfxSwitch).not.toBeChecked()
    expect(play).toHaveBeenCalledTimes(1)
    expect(pause).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: 'Start round 1' }))
    expect(await screen.findByText('Round 1 starts in')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Sound settings' })).toBeInTheDocument()
    expect(pause).toHaveBeenCalled()
  })

  it('lets the host change music and sound effects volumes separately, and Mute all turns both off', async () => {
    const play = vi.spyOn(HTMLMediaElement.prototype, 'play').mockResolvedValue()
    vi.spyOn(HTMLMediaElement.prototype, 'pause').mockReturnValue()
    serveSession(baseSession)
    const { unmount } = renderLobby()

    await userEvent.click(await screen.findByRole('button', { name: 'Sound settings' }))
    expect(screen.queryByRole('slider', { name: 'Music volume' })).not.toBeInTheDocument()
    expect(screen.queryByRole('slider', { name: 'Sound effects volume' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Mute all' })).toBeDisabled()

    await userEvent.click(screen.getByRole('switch', { name: 'Music' }))
    const musicSlider = screen.getByRole('slider', { name: 'Music volume' })
    expect(musicSlider).toHaveValue('35')
    const track = play.mock.contexts[0] as HTMLAudioElement
    expect(track.volume).toBeCloseTo(0.052, 3)

    fireEvent.change(musicSlider, { target: { value: '60' } })
    expect(musicSlider).toHaveValue('60')
    expect(musicSlider).toHaveAttribute('aria-valuetext', '60%')
    expect(track.volume).toBeCloseTo(0.087, 3)

    await userEvent.click(screen.getByRole('switch', { name: 'Sound effects' }))
    const sfxSlider = screen.getByRole('slider', { name: 'Sound effects volume' })
    expect(sfxSlider).toHaveValue('65')
    fireEvent.change(sfxSlider, { target: { value: '80' } })
    expect(sfxSlider).toHaveValue('80')

    unmount()
    renderLobby()
    await userEvent.click(await screen.findByRole('button', { name: 'Sound settings' }))
    expect(screen.getByRole('slider', { name: 'Music volume' })).toHaveValue('60')
    expect(screen.getByRole('slider', { name: 'Sound effects volume' })).toHaveValue('80')
    expect((play.mock.contexts.at(-1) as HTMLAudioElement).volume).toBeCloseTo(0.087, 3)

    await userEvent.click(screen.getByRole('button', { name: 'Mute all' }))
    expect(screen.getByRole('switch', { name: 'Music' })).not.toBeChecked()
    expect(screen.getByRole('switch', { name: 'Sound effects' })).not.toBeChecked()
  })

  /** The lobby's music with a browser that plays sound, or refuses it until `allow()`. */
  function serveMusic({ blocked = false } = {}) {
    let refuses = blocked
    const play = vi.spyOn(HTMLMediaElement.prototype, 'play').mockImplementation(() => refuses
      ? Promise.reject(new DOMException('The user has not interacted with the page', 'NotAllowedError'))
      : Promise.resolve())
    vi.spyOn(HTMLMediaElement.prototype, 'pause').mockReturnValue()
    return { play, allow: () => { refuses = false } }
  }

  it('keeps the music on after a refresh, until the host turns it off', async () => {
    const { play } = serveMusic()
    serveSession(baseSession)
    let page = renderLobby()
    await userEvent.click(await screen.findByRole('button', { name: 'Sound settings' }))
    await userEvent.click(screen.getByRole('switch', { name: 'Music' }))
    expect(play).toHaveBeenCalledTimes(1)

    page.unmount()
    page = renderLobby()
    await userEvent.click(await screen.findByRole('button', { name: 'Sound settings' }))
    expect(screen.getByRole('switch', { name: 'Music' })).toBeChecked()
    expect(play).toHaveBeenCalledTimes(2)
    await userEvent.click(screen.getByRole('switch', { name: 'Music' }))

    page.unmount()
    renderLobby()
    await userEvent.click(await screen.findByRole('button', { name: 'Sound settings' }))
    expect(screen.getByRole('switch', { name: 'Music' })).not.toBeChecked()
    await userEvent.click(screen.getByText('Graph basics'))
    expect(play).toHaveBeenCalledTimes(2)
  })

  it.each([
    ['anywhere on the page', () => screen.getByText('Graph basics')],
    ['on the Sound button', () => screen.getByRole('button', { name: 'Sound settings' })],
  ])('starts the music again at the first click %s when the browser blocks sound after a refresh', async (_, target) => {
    localStorage.setItem('mfr-lobby-music', 'on')
    const { play, allow } = serveMusic({ blocked: true })
    serveSession(baseSession)
    renderLobby()
    expect(await screen.findByText('Graph basics')).toBeInTheDocument()
    expect(play).toHaveBeenCalledTimes(1)

    allow()
    await userEvent.click(target())
    await waitFor(() => expect(play).toHaveBeenCalledTimes(2))
    expect(localStorage.getItem('mfr-lobby-music')).toBe('on')
  })

  it('plays round_loop during active rounds only when Music is on, independent of Sound effects', async () => {
    const play = vi.spyOn(HTMLMediaElement.prototype, 'play').mockResolvedValue()
    const pause = vi.spyOn(HTMLMediaElement.prototype, 'pause').mockReturnValue()
    serveSession(inRound())
    const { unmount } = renderLobby()

    expect(await screen.findByRole('heading', { name: 'Round 1' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Sound settings' })).toBeInTheDocument()
    expect(play).not.toHaveBeenCalled()

    unmount()
    localStorage.setItem('mfr-lobby-music', 'on')
    localStorage.setItem('mfr-sfx', 'off')
    renderLobby()

    expect(await screen.findByRole('heading', { name: 'Round 1' })).toBeInTheDocument()
    await waitFor(() => expect(play).toHaveBeenCalledTimes(1))
    expect((play.mock.contexts[0] as HTMLAudioElement).src).toContain('/sound/music/round_loop.mp3')

    await userEvent.click(screen.getByRole('button', { name: 'Sound settings' }))
    await userEvent.click(screen.getByRole('switch', { name: 'Music' }))
    expect(pause).toHaveBeenCalled()
    expect(screen.getByRole('switch', { name: 'Music' })).not.toBeChecked()
  })

  it.each(['loud', '-5', '900', ''])('starts at the normal volume when the remembered one is "%s"', async stored => {
    localStorage.setItem('mfr-lobby-volume', stored)
    vi.spyOn(HTMLMediaElement.prototype, 'play').mockResolvedValue()
    vi.spyOn(HTMLMediaElement.prototype, 'pause').mockReturnValue()
    serveSession(baseSession)
    renderLobby()
    await userEvent.click(await screen.findByRole('button', { name: 'Sound settings' }))
    await userEvent.click(screen.getByRole('switch', { name: 'Music' }))
    expect(screen.getByRole('slider', { name: 'Music volume' })).toHaveValue('35')
  })

  it('turns the music switch back off when the track cannot be played', async () => {
    vi.spyOn(HTMLMediaElement.prototype, 'play').mockRejectedValue(new DOMException('No supported source', 'NotSupportedError'))
    serveSession(baseSession)
    renderLobby()
    await userEvent.click(await screen.findByRole('button', { name: 'Sound settings' }))
    await userEvent.click(screen.getByRole('switch', { name: 'Music' }))
    await waitFor(() => expect(screen.getByRole('switch', { name: 'Music' })).not.toBeChecked())
  })

  it('renders joined players, marks disconnected players, and applies live STOMP events immediately', async () => {
    const live = createMockLive()
    server.use(
      http.get(`${testOrigin}/api/sessions/10`, () => HttpResponse.json(baseSession)),
      http.get(`${testOrigin}/api/sessions/10/players`, () => HttpResponse.json(samplePlayers)),
    )

    renderLobby('/host/sessions/10', live.connectLive)

    const list = await screen.findByRole('list', { name: 'Players in lobby' })
    const items = within(list).getAllByRole('listitem')
    expect(items).toHaveLength(2)
    expect(items[0]).toHaveTextContent('Mai')
    expect(items[0]).not.toHaveTextContent('Disconnected')
    expect(items[1]).toHaveTextContent('Alex')
    expect(items[1]).toHaveTextContent('Disconnected')
    expect(screen.getByText('1 disconnected')).toBeInTheDocument()

    act(() => {
      live.emitEvent({
        type: 'PLAYER_JOINED',
        gameId: 10,
        serverTime: '2026-12-22T09:00:05Z',
        data: { playerId: 3, nickname: 'Nora', avatar: 'DIAMOND' },
      })
      live.emitEvent({
        type: 'AVATAR_CHANGED',
        gameId: 10,
        serverTime: '2026-12-22T09:00:06Z',
        data: { playerId: 1, nickname: 'Mai', avatar: 'HEXAGON' },
      })
      live.emitEvent({
        type: 'PLAYER_CONNECTION',
        gameId: 10,
        serverTime: '2026-12-22T09:00:07Z',
        data: { playerId: 2, connected: true },
      })
    })

    await waitFor(() => expect(within(list).getAllByRole('listitem')).toHaveLength(3))
    expect(screen.getByText('3 / 50 players')).toBeInTheDocument()
    expect(screen.queryByText(/disconnected/i)).not.toBeInTheDocument()
    expect(within(list).getByTestId('player-avatar-HEXAGON')).toBeInTheDocument()
    expect(within(list).getByText('Nora')).toBeInTheDocument()

    act(() => {
      live.emitEvent({
        type: 'PLAYER_REMOVED',
        gameId: 10,
        serverTime: '2026-12-22T09:00:08Z',
        data: { playerId: 3 },
      })
    })
    await waitFor(() => expect(within(list).getAllByRole('listitem')).toHaveLength(2))
  })

  const inRound = (): GameSessionResponse => ({
    ...baseSession,
    state: 'IN_ROUND',
    serverTime: new Date().toISOString(),
    rounds: [
      {
        ...baseSession.rounds[0],
        state: 'ACTIVE',
        startedAt: new Date(Date.now() - 60_000).toISOString(),
        deadlineAt: new Date(Date.now() + 420_000).toISOString(),
      },
      baseSession.rounds[1],
    ],
  })
  const betweenRounds = (): GameSessionResponse => ({
    ...baseSession, state: 'BETWEEN_ROUNDS', rounds: [{ ...baseSession.rounds[0], state: 'ENDED' }, baseSession.rounds[1]],
  })
  const finished = (): GameSessionResponse => ({ ...betweenRounds(), state: 'FINISHED', endReason: 'COMPLETED' })
  const dropped = (): LiveConnection => ({ state: 'reconnecting', lostAt: Date.now(), nextTryAt: Date.now() + 2_000 })

  async function openSession(session: GameSessionResponse) {
    const live = createMockLive()
    server.use(
      http.get(`${testOrigin}/api/sessions/10`, () => HttpResponse.json(session)),
      http.get(`${testOrigin}/api/sessions/10/players`, () => HttpResponse.json(samplePlayers)),
    )
    renderLobby('/host/sessions/10', live.connectLive)
    await screen.findAllByText('Graph basics')
    return live
  }

  it.each([
    ['in the lobby', () => baseSession],
    ['during a round', inRound],
    ['between rounds', betweenRounds],
  ])('counts down to the next try when the connection drops %s, then says it is back', async (_, session) => {
    const live = await openSession(session())
    act(() => live.emitConnection(dropped()))
    expect(screen.getByText('Connection lost — reconnecting in 2…')).toBeInTheDocument()
    act(() => live.emitConnection({ state: 'connected' }))
    expect(screen.getAllByText('Reconnected')).not.toHaveLength(0)
  })

  it('does not mention the connection once the game has ended', async () => {
    const live = await openSession(finished())
    act(() => live.emitConnection(dropped()))
    expect(screen.queryByText(/reconnect/i)).not.toBeInTheDocument()
  })

  const minutes = (count: number) => count * 60_000
  /** A time on a server whose clock runs an hour ahead of this computer. */
  const serverTime = (msFromNow: number) => new Date(Date.now() + minutes(60) + msFromNow).toISOString()
  const awayUntil = (msFromNow: number) => ({
    serverTime: serverTime(0), hostAwaySince: serverTime(msFromNow - minutes(7)), closesAt: serverTime(msFromNow),
  })
  const lostFor = (ms: number): LiveConnection => ({ ...dropped(), lostAt: Date.now() - ms } as LiveConnection)
  const neverWorked = (): LiveConnection => ({ ...dropped(), lostAt: null } as LiveConnection)

  it.each([
    ['7 minutes after the connection dropped', () => baseSession, () => lostFor(minutes(1)), '6:00'],
    ["at the server's time when no connection has worked", () => ({ ...baseSession, ...awayUntil(minutes(5)) }), neverWorked, '5:00'],
    ["at the server's time when it noticed the drop later", () => ({ ...baseSession, ...awayUntil(minutes(6.5)) }), () => lostFor(minutes(1)), '6:30'],
    ['not at the time left from an earlier absence', () => ({ ...baseSession, ...awayUntil(minutes(-2)) }), () => lostFor(0), '7:00'],
  ])('tells the host the game would close %s', async (_, session, connection, time) => {
    const live = await openSession(session())
    act(() => live.emitConnection(connection()))
    expect(screen.getByText(`The game closes in ${time} if the connection doesn't come back.`)).toBeInTheDocument()
    act(() => live.emitConnection({ state: 'connected' }))
    expect(screen.queryByText(/The game closes/)).not.toBeInTheDocument()
  })

  it('names no closing time when the server never saw the host leave', async () => {
    const live = await openSession(baseSession)
    act(() => live.emitConnection(neverWorked()))
    expect(screen.getByText(/reconnecting in/)).toBeInTheDocument()
    expect(screen.queryByText(/The game/)).not.toBeInTheDocument()
  })

  it('never tells a connected host that they are away', async () => {
    const live = await openSession({ ...baseSession, ...awayUntil(minutes(5)) })
    act(() => live.emitConnection({ state: 'connected' }))
    expect(screen.queryByText(/The game closes/)).not.toBeInTheDocument()
  })

  it.each([
    ['The game may have closed.', () => baseSession, 8],
    ["The round keeps going. The game closes in 6:00 if the connection doesn't come back.", inRound, 1],
    ["The round keeps going. The game closes when it ends if the connection doesn't come back.", inRound, 8],
    // The deadline passed while the connection was lost, so the page can't know more.
    ['The game may have closed.', () => {
      const session = inRound()
      session.rounds[0].deadlineAt = new Date(Date.now() - 1_000).toISOString()
      return session
    }, 8],
  ])('says "%s"', async (message, session, minutesLost) => {
    const live = await openSession(session())
    act(() => live.emitConnection(lostFor(minutes(minutesLost))))
    expect(screen.getByText(message)).toBeInTheDocument()
  })

  const openFor = (ms: number) => ({ serverTime: serverTime(0), openUntil: serverTime(ms) })
  const closingSoon = /No round has started for almost 8 hours/

  it.each([
    ['in the lobby', () => baseSession],
    ['between rounds', betweenRounds],
  ])('warns the host %s when the 8 hours are almost over', async (_, session) => {
    const live = await openSession({ ...session(), ...openFor(minutes(10) - 1_000) })
    act(() => live.emitConnection({ state: 'connected' }))
    expect(screen.getByTestId('idle-closing-notice')).toHaveTextContent('No round has started for almost 8 hours. This game closes in 9:59.')
  })

  it('starts warning 10 minutes before the game closes, not earlier', async () => {
    const live = await openSession({ ...baseSession, ...openFor(minutes(10) + 900) })
    act(() => live.emitConnection({ state: 'connected' }))
    expect(screen.queryByText(closingSoon)).not.toBeInTheDocument()
    expect(await screen.findByTestId('idle-closing-notice', undefined, { timeout: 3_000 }))
      .toHaveTextContent('No round has started for almost 8 hours. This game closes in 10:00.')
  })

  it('tells screen readers once when the game closes, instead of every second', async () => {
    const closes = new Date(Date.now() + minutes(9))
    const live = await openSession({ ...baseSession, ...openFor(minutes(9)) })
    act(() => live.emitConnection({ state: 'connected' }))
    const time = closes.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' })
    expect(screen.getAllByRole('status').map(status => status.textContent))
      .toContain(`No round has started for almost 8 hours. This game closes at ${time}.`)
    expect(screen.getByText(/This game closes in 9:00/).closest('[aria-hidden=true]')).not.toBeNull()
  })

  it('leaves the closing time to the connection message while the connection is lost', async () => {
    const live = await openSession({ ...baseSession, ...openFor(minutes(5)) })
    act(() => live.emitConnection(dropped()))
    expect(screen.queryByText(closingSoon)).not.toBeInTheDocument()
  })

  it('does not warn during a round, which has no time limit of its own', async () => {
    const live = await openSession(inRound())
    act(() => live.emitConnection({ state: 'connected' }))
    expect(screen.getByRole('heading', { name: 'Round 1' })).toBeInTheDocument()
    expect(screen.queryByText(closingSoon)).not.toBeInTheDocument()
  })

  it('keeps the lobby on screen when reading it again fails', async () => {
    const live = await openSession(baseSession)
    let reads = 0
    const fail = () => {
      reads += 1
      return new HttpResponse(null, { status: 500 })
    }
    server.use(
      http.get(`${testOrigin}/api/sessions/10`, fail),
      http.get(`${testOrigin}/api/sessions/10/players`, fail),
    )
    act(() => live.emitConnect())
    await waitFor(() => expect(reads).toBe(2))
    // Let both failures reach the page before looking at it.
    await act(() => new Promise(resolve => setTimeout(resolve, 50)))
    expect(screen.queryByText("This lobby couldn't be loaded.")).not.toBeInTheDocument()
    expect(screen.getByText('2 / 50 players')).toBeInTheDocument()
  })

  it.each([
    ['everyone is connected', 50, 0, 'Game full · No more players can join.'],
    ['someone is disconnected', 50, 2, 'Game full · Remove a disconnected player to free a place.'],
    ['there are places left', 49, 2, null],
  ])('says how a full lobby gets a free place when %s', async (_, count, disconnected, message) => {
    const players: HostLobbyPlayerResponse[] = Array.from({ length: count }, (_player, index) => ({
      playerId: index + 1,
      nickname: `Player${index + 1}`,
      avatar: 'CIRCLE',
      connected: index >= disconnected,
    }))
    server.use(
      http.get(`${testOrigin}/api/sessions/10`, () => HttpResponse.json(baseSession)),
      http.get(`${testOrigin}/api/sessions/10/players`, () => HttpResponse.json(players)),
    )

    renderLobby()

    expect(await screen.findByText(`${count} / 50 players`)).toBeInTheDocument()
    expect(screen.queryByText(/Game full/)?.textContent ?? null).toBe(message)
  })

  it('asks before removing a player, deletes on confirm, and keeps dialog open on server error', async () => {
    let deleteStatus = 500
    const deleted: string[] = []
    server.use(
      http.get(`${testOrigin}/api/sessions/10`, () => HttpResponse.json(baseSession)),
      http.get(`${testOrigin}/api/sessions/10/players`, () => HttpResponse.json(samplePlayers)),
      http.delete(`${testOrigin}/api/sessions/10/players/:playerId`, ({ params }) => {
        deleted.push(String(params.playerId))
        return deleteStatus === 204
          ? new HttpResponse(null, { status: 204 })
          : HttpResponse.json({ message: 'Failed' }, { status: deleteStatus })
      }),
    )
    const user = userEvent.setup()
    renderLobby()

    await user.click(await screen.findByRole('button', { name: 'Remove Mai' }))
    const dialog = await screen.findByRole('alertdialog')
    expect(dialog).toHaveTextContent('Remove “Mai” from the game?')
    expect(dialog).toHaveTextContent('They can join again with the PIN as a new player.')

    await user.click(within(dialog).getByRole('button', { name: 'Remove player' }))
    expect(await within(dialog).findByRole('alert')).toHaveTextContent("This player couldn't be removed. Try again.")

    deleteStatus = 204
    await user.click(within(dialog).getByRole('button', { name: 'Remove player' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    expect(screen.queryByText('Mai')).not.toBeInTheDocument()
    expect(deleted).toEqual(['1', '1'])
  })

  it('starts round 1 and transitions into the 5-second countdown view', async () => {
    const startedAt = new Date(Date.now() + 5_000).toISOString()
    const deadlineAt = new Date(Date.now() + 485_000).toISOString()
    const startedSession: GameSessionResponse = {
      ...baseSession,
      state: 'IN_ROUND',
      serverTime: new Date().toISOString(),
      rounds: [
        { roundNumber: 1, timeLimitMinutes: 8, problemId: 1, state: 'COUNTDOWN', startedAt, deadlineAt },
        baseSession.rounds[1],
      ],
    }
    server.use(
      http.get(`${testOrigin}/api/sessions/10`, () => HttpResponse.json(baseSession)),
      http.get(`${testOrigin}/api/sessions/10/players`, () => HttpResponse.json(samplePlayers)),
      http.post(`${testOrigin}/api/sessions/10/rounds/1/start`, () => HttpResponse.json(startedSession)),
    )
    const user = userEvent.setup()
    renderLobby()

    await user.click(await screen.findByRole('button', { name: 'Start round 1' }))
    expect(await screen.findByText('Round 1 starts in')).toBeInTheDocument()
    expect(screen.getByTestId('round-countdown')).toBeInTheDocument()
  })

  const activeSession: GameSessionResponse = {
    ...baseSession,
    state: 'IN_ROUND',
    rounds: [
      {
        roundNumber: 1,
        timeLimitMinutes: 8,
        problemId: 1,
        state: 'ACTIVE',
        startedAt: '2026-12-22T09:00:00Z',
        deadlineAt: '2026-12-22T09:08:00Z',
      },
      baseSession.rounds[1],
    ],
  }

  function serveSession(session: GameSessionResponse) {
    server.use(
      http.get(`${testOrigin}/api/sessions/10`, () => HttpResponse.json(session)),
      http.get(`${testOrigin}/api/sessions/10/players`, () => HttpResponse.json(samplePlayers)),
      http.get(`${testOrigin}/api/sessions/10/results`, () => HttpResponse.json({
        sessionId: 10,
        title: session.title,
        state: 'FINISHED',
        endedRounds: session.rounds.filter(round => round.state === 'ENDED').map(round => round.roundNumber),
        standings: samplePlayers.map(player => ({
          playerId: player.playerId,
          nickname: player.nickname,
          avatar: player.avatar,
          rank: 1,
          totalPoints: 0,
          rounds: [],
        })),
      })),
    )
  }

  it('tells players where to join the game', async () => {
    serveSession(baseSession)
    renderLobby()

    expect(await screen.findByText('Join the game at')).toBeInTheDocument()
    expect(screen.getByText('localhost:3000/join')).toBeInTheDocument()
    expect(screen.getByRole('img', { name: 'QR code to join with PIN 042719' })).toBeInTheDocument()
  })

  it('explains what exiting the lobby does and the 7-minute limit, and leaves only on confirm', async () => {
    serveSession(baseSession)
    const user = userEvent.setup()
    renderLobby()
    await screen.findByTestId('game-pin')

    await user.click(screen.getByRole('button', { name: 'Exit' }))
    let dialog = await screen.findByRole('alertdialog', { name: 'Exit this lobby?' })
    expect(dialog).toHaveTextContent('Come back within 7 minutes, or the game will end.')
    expect(dialog).toHaveTextContent('PIN 042 719 still works')
    expect(dialog).toHaveTextContent("Round 1 won't start until you come back")
    expect(dialog).toHaveTextContent("browser's Back button")

    await user.click(within(dialog).getByRole('button', { name: 'Stay here' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    expect(screen.getByTestId('game-pin')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Exit' })).toHaveFocus()

    await user.click(screen.getByRole('button', { name: 'Exit' }))
    dialog = await screen.findByRole('alertdialog')
    await user.click(within(dialog).getByRole('button', { name: 'Exit to My games' }))
    expect(await screen.findByRole('heading', { name: 'My games' })).toBeInTheDocument()
  })

  it('warns that a running round keeps going without the host', async () => {
    serveSession(activeSession)
    const user = userEvent.setup()
    renderLobby()
    await screen.findByRole('heading', { name: 'Round 1' })

    await user.click(screen.getByRole('button', { name: 'Exit' }))
    const dialog = await screen.findByRole('alertdialog', { name: 'Exit while round 1 is running?' })
    expect(dialog).toHaveTextContent('Come back within 7 minutes, or the game will end after round 1.')
    expect(dialog).toHaveTextContent('Round 1 keeps running')
    expect(dialog).toHaveTextContent("Round 2 won't start until you come back")
  })

  const endedByHost = (session: GameSessionResponse): GameSessionResponse => ({
    ...session,
    state: 'FINISHED',
    endReason: 'ENDED_BY_HOST',
    rounds: session.rounds.map(round => round.state === 'ACTIVE' ? { ...round, state: 'ENDED', endReason: 'HOST' } : round),
  })

  /** Presses `button` in the top bar; the server ends the game with `end`. */
  async function ask(button: 'Exit' | 'End game', session: GameSessionResponse, end: () => Response | Promise<Response> = () => HttpResponse.json({})) {
    const live = createMockLive()
    const user = userEvent.setup()
    serveSession(session)
    server.use(http.post(`${testOrigin}/api/sessions/10/end`, end))
    renderLobby('/host/sessions/10', live.connectLive)
    await user.click(await screen.findByRole('button', { name: button }))
    return { live, user, dialog: await screen.findByRole('alertdialog') }
  }

  it.each([
    ['in the lobby', () => baseSession, "The game closes now. This can't be undone."],
    ['between rounds', betweenRounds, "The game closes now. This can't be undone."],
    ['during a round', inRound, "Round 1 ends now too, and players still solving get 0 points for it. This can't be undone."],
  ])('asks before ending the game %s, and leaves it alone on Cancel', async (_, session, text) => {
    let calls = 0
    const { user, dialog } = await ask('End game', session(), () => {
      calls += 1
      return HttpResponse.json({})
    })
    expect(dialog).toHaveAccessibleName('End this game for everyone?')
    expect(dialog).toHaveTextContent(text)

    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    expect(screen.getByRole('button', { name: 'End game' })).toHaveFocus()
    expect(calls).toBe(0)
  })

  it.each([
    ['the lobby', () => baseSession, 'You ended Graph basics.'],
    ['a running round', inRound, 'You ended Graph basics. Finished rounds are kept.'],
  ])('ends the game for everyone from %s and says so on the same page', async (_, session, text) => {
    const { user, dialog } = await ask('End game', session(), () => HttpResponse.json(endedByHost(session())))

    await user.click(within(dialog).getByRole('button', { name: 'End game' }))

    const heading = await screen.findByRole('heading', { name: 'This game has ended' })
    expect(screen.getByText(text)).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    // The button that opened the question is gone, so the keyboard continues at the news.
    expect(heading).toHaveFocus()
    expect(screen.queryByRole('button', { name: 'End game' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Exit' })).toHaveAttribute('href', '/host/games')
  })

  it('waits for the server before the question can be closed, and asks it only once', async () => {
    let answer = () => {}
    let calls = 0
    const { user, dialog } = await ask('End game', baseSession, () => {
      calls += 1
      return new Promise(resolve => { answer = () => resolve(HttpResponse.json(endedByHost(baseSession))) })
    })

    await user.click(within(dialog).getByRole('button', { name: 'End game' }))
    expect(await within(dialog).findByRole('button', { name: 'Ending…' })).toBeDisabled()
    expect(within(dialog).getByRole('button', { name: 'Cancel' })).toBeDisabled()
    await user.keyboard('{Escape}')
    expect(dialog).toBeInTheDocument()

    await waitFor(() => expect(calls).toBe(1))
    answer()
    expect(await screen.findByRole('heading', { name: 'This game has ended' })).toBeInTheDocument()
    expect(calls).toBe(1)
  })

  it('keeps the question open when the game could not be ended, and ends it on another try', async () => {
    let works = false
    const { user, dialog } = await ask('End game', baseSession, () => works
      ? HttpResponse.json(endedByHost(baseSession))
      : HttpResponse.json({ message: 'Unexpected server error' }, { status: 500 }))

    await user.click(within(dialog).getByRole('button', { name: 'End game' }))
    expect(await within(dialog).findByRole('alert')).toHaveTextContent("The game couldn't be ended. Try again.")
    expect(within(dialog).getByRole('button', { name: 'Cancel' })).toBeEnabled()

    works = true
    await user.click(within(dialog).getByRole('button', { name: 'End game' }))
    expect(await screen.findByText('You ended Graph basics.')).toBeInTheDocument()
  })

  it.each(['Exit', 'End game'] as const)('closes the %s question when the game ends meanwhile', async button => {
    const { live } = await ask(button, baseSession)
    serveSession({ ...baseSession, state: 'FINISHED', endReason: 'OPEN_TOO_LONG' })
    act(() => live.emitEvent({
      type: 'GAME_CLOSED', gameId: 10, serverTime: '2026-12-22T17:00:00Z',
      data: { sessionId: 10, title: 'Graph basics', state: 'FINISHED', endedRounds: [], standings: [] },
    }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    expect(screen.getByRole('heading', { name: 'This game has ended' })).toBeInTheDocument()
  })

  it('asks only about leaving when the host presses Exit', async () => {
    const { dialog } = await ask('Exit', baseSession)
    expect(within(dialog).getAllByRole('button').map(button => button.textContent)).toEqual(['Stay here', 'Exit to My games'])
    expect(dialog).not.toHaveTextContent('End game')
  })

  it.each([
    ['OPEN_TOO_LONG', 'PENDING', 'No round started for 8 hours, so Graph basics closed.'],
    ['OPEN_TOO_LONG', 'ENDED', 'No round started for 8 hours, so Graph basics closed. Finished rounds are kept.'],
    ['ENDED_BY_HOST', 'PENDING', 'You ended Graph basics.'],
    ['COMPLETED', 'ENDED', 'Graph basics is over, and its PIN no longer works.'],
  ] as const)('says why a game ended as %s with round 1 %s', async (endReason, state, text) => {
    serveSession({ ...baseSession, state: 'FINISHED', endReason, rounds: [{ ...baseSession.rounds[0], state }] })
    renderLobby()
    expect(await screen.findByText(text)).toBeInTheDocument()
  })

  it('exits a finished game without asking', async () => {
    serveSession({ ...baseSession, state: 'FINISHED', rounds: baseSession.rounds.map(round => ({ ...round, state: 'ENDED' })) })
    renderLobby()
    await screen.findByRole('heading', { name: 'This game has ended' })

    expect(screen.getByRole('link', { name: 'Exit' })).toHaveAttribute('href', '/host/games')
  })

  it('collects the projector controls in a menu for narrow screens', async () => {
    serveSession(baseSession)
    const user = userEvent.setup()
    renderLobby()
    await screen.findByTestId('game-pin')

    const menuButton = screen.getByRole('button', { name: 'Open game menu' })
    expect(menuButton).toHaveAttribute('aria-expanded', 'false')
    await user.click(menuButton)
    const menu = screen.getByTestId('projector-menu')
    expect(within(menu).getByRole('switch', { name: 'Music' })).toBeInTheDocument()
    expect(within(menu).getByRole('switch', { name: 'Sound effects' })).toBeInTheDocument()
    expect(within(menu).getByRole('button', { name: 'Switch to dark mode' })).toBeInTheDocument()

    await user.keyboard('{Escape}')
    expect(screen.queryByTestId('projector-menu')).not.toBeInTheDocument()
    expect(menuButton).toHaveFocus()

    await user.click(menuButton)
    await user.click(screen.getByTestId('header-menu-scrim'))
    expect(screen.queryByTestId('projector-menu')).not.toBeInTheDocument()

    for (const [button, question, no] of [['End game', 'End this game for everyone?', 'Cancel'], ['Exit', 'Exit this lobby?', 'Stay here']]) {
      await user.click(menuButton)
      await user.click(within(screen.getByTestId('projector-menu')).getByRole('button', { name: button }))
      const dialog = await screen.findByRole('alertdialog', { name: question })
      expect(screen.queryByTestId('projector-menu')).not.toBeInTheDocument()
      await user.click(within(dialog).getByRole('button', { name: no }))
      await waitFor(() => expect(menuButton).toHaveFocus())
    }
  })

  it('moves from the countdown to the running timer by itself', async () => {
    const now = Date.now()
    serveSession({
      ...baseSession,
      state: 'IN_ROUND',
      serverTime: new Date(now).toISOString(),
      rounds: [{
        roundNumber: 1, timeLimitMinutes: 8, problemId: 1, state: 'COUNTDOWN',
        startedAt: new Date(now + 900).toISOString(), deadlineAt: new Date(now + 480_900).toISOString(),
      }],
    })
    renderLobby()
    expect(await screen.findByText('Round 1 starts in')).toBeInTheDocument()
    expect(await screen.findByRole('heading', { name: 'Round 1' }, { timeout: 3000 })).toBeInTheDocument()
  })

  it('says the game has ended when the server closes it for an absent host', async () => {
    const live = createMockLive()
    let session: GameSessionResponse = baseSession
    server.use(
      http.get(`${testOrigin}/api/sessions/10`, () => HttpResponse.json(session)),
      http.get(`${testOrigin}/api/sessions/10/players`, () => HttpResponse.json(samplePlayers)),
    )
    renderLobby('/host/sessions/10', live.connectLive)
    await screen.findByTestId('game-pin')

    session = { ...baseSession, state: 'FINISHED', endReason: 'HOST_LEFT' }
    act(() => live.emitEvent({
      type: 'GAME_CLOSED', gameId: 10, serverTime: '2026-12-22T09:07:00Z',
      data: { sessionId: 10, title: 'Graph basics', state: 'FINISHED', endedRounds: [], standings: [] },
    }))
    expect(await screen.findByRole('heading', { name: 'This game has ended' })).toBeInTheDocument()
    expect(screen.getByText('You were away for 7 minutes, so Graph basics closed.')).toBeInTheDocument()
  })

  it('says finished rounds are kept when a game with one closed for an absent host', async () => {
    serveSession({
      ...baseSession,
      state: 'FINISHED',
      endReason: 'HOST_LEFT',
      rounds: [{ roundNumber: 1, timeLimitMinutes: 8, problemId: 1, state: 'ENDED' }],
    })
    renderLobby()
    expect(await screen.findByText('You were away for 7 minutes, so Graph basics closed. Finished rounds are kept.')).toBeInTheDocument()
  })
})
