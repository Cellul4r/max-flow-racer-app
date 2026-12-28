import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { TickerStrategy, type IMessage, type StompSubscription } from '@stomp/stompjs'
import {
  HOST_LOGIN_LOST_MESSAGE,
  buildLiveBrokerUrl,
  createHostLiveClient,
  createPlayerLiveClient,
  parseLiveEvent,
  type LiveConnection,
  type StompClientConfig,
  type StompClientLike,
} from './live'

function fakeClientFactory() {
  const subscriptions = new Map<string, (message: IMessage) => void>()
  let configRef: StompClientConfig | null = null
  const activate = vi.fn()
  const deactivate = vi.fn().mockResolvedValue(undefined)

  const factory = (config: StompClientConfig): StompClientLike => {
    configRef = config
    return {
      activate,
      deactivate,
      subscribe(destination, callback): StompSubscription {
        subscriptions.set(destination, callback)
        return {
          id: destination,
          // Sending on a closed connection can throw, and unsubscribing sends a frame.
          unsubscribe: () => { throw new Error('WebSocket is already in CLOSING or CLOSED state.') },
        }
      },
    }
  }

  return {
    factory,
    activate,
    deactivate,
    getConfig: () => configRef!,
    triggerConnect: () => configRef!.onConnect(),
    triggerClose: () => configRef!.onWebSocketClose(),
    triggerError: (message: string) => configRef!.onStompError({ headers: { message } }),
    deliver: (destination: string, body: string) => {
      const handler = subscriptions.get(destination)
      if (!handler) throw new Error(`No subscription for ${destination}`)
      handler({ body } as IMessage)
    },
    topics: () => [...subscriptions.keys()],
  }
}

describe('buildLiveBrokerUrl', () => {
  it('uses ws:// for http: and wss:// for https: on same origin', () => {
    expect(buildLiveBrokerUrl({ protocol: 'http:', host: 'localhost:5173' }, '')).toBe('ws://localhost:5173/api/live')
    expect(buildLiveBrokerUrl({ protocol: 'https:', host: 'race.example.com' }, '')).toBe('wss://race.example.com/api/live')
  })

  it('respects an explicit VITE_API_BASE_URL', () => {
    expect(buildLiveBrokerUrl({ protocol: 'http:', host: 'localhost:5173' }, 'https://api.example.com/')).toBe('wss://api.example.com/api/live')
    expect(buildLiveBrokerUrl({ protocol: 'https:', host: 'race.example.com' }, 'http://localhost:8080')).toBe('ws://localhost:8080/api/live')
  })
})

describe('parseLiveEvent', () => {
  it('parses a valid live event envelope', () => {
    const raw = JSON.stringify({
      type: 'PLAYER_JOINED',
      gameId: 42,
      serverTime: '2026-12-22T09:15:30.123Z',
      data: { playerId: 7, nickname: 'Mai', avatar: 'CIRCLE' },
    })
    expect(parseLiveEvent(raw)).toEqual({
      type: 'PLAYER_JOINED',
      gameId: 42,
      serverTime: '2026-12-22T09:15:30.123Z',
      data: { playerId: 7, nickname: 'Mai', avatar: 'CIRCLE' },
    })
  })

  it('returns null for malformed JSON or missing required envelope fields', () => {
    expect(parseLiveEvent('{not json')).toBeNull()
    expect(parseLiveEvent(JSON.stringify({ type: 'PLAYER_JOINED' }))).toBeNull()
    expect(parseLiveEvent(JSON.stringify({ type: 'PLAYER_JOINED', gameId: 1, serverTime: 'now', data: null }))).toBeNull()
  })
})

describe('createHostLiveClient', () => {
  it('subscribes to both host topics before calling onConnected, forwards events, and reports connection state', async () => {
    const fake = fakeClientFactory()
    const onConnected = vi.fn(() => {
      // Subscribe-then-fetch contract: both topics must already be subscribed.
      expect(fake.topics()).toEqual(['/topic/games/10', '/topic/games/10/host'])
    })
    const onEvent = vi.fn()
    const onState = vi.fn()

    const handle = createHostLiveClient({
      sessionId: 10,
      onConnected,
      onEvent,
      onConnectionStateChange: onState,
      createClient: fake.factory,
    })

    expect(fake.activate).toHaveBeenCalledTimes(1)
    expect(fake.getConfig().connectHeaders).toEqual({ as: 'host' })
    expect(fake.getConfig().heartbeatIncoming).toBe(10_000)
    expect(fake.getConfig().heartbeatOutgoing).toBe(10_000)
    // Chrome slows a hidden tab's own timers to one tick a minute, too rare for the server.
    expect(fake.getConfig().heartbeatStrategy).toBe(TickerStrategy.Worker)

    fake.triggerConnect()
    expect(onConnected).toHaveBeenCalledTimes(1)
    expect(onState).toHaveBeenLastCalledWith({ state: 'connected' })

    fake.deliver('/topic/games/10', JSON.stringify({
      type: 'PLAYER_JOINED',
      gameId: 10,
      serverTime: '2026-12-22T09:15:30.123Z',
      data: { playerId: 1, nickname: 'Mai', avatar: 'STAR' },
    }))
    fake.deliver('/topic/games/10/host', JSON.stringify({
      type: 'PLAYER_CONNECTION',
      gameId: 10,
      serverTime: '2026-12-22T09:15:31.000Z',
      data: { playerId: 1, connected: false },
    }))

    expect(onEvent).toHaveBeenCalledTimes(2)
    expect(onEvent).toHaveBeenNthCalledWith(1, expect.objectContaining({ type: 'PLAYER_JOINED' }))
    expect(onEvent).toHaveBeenNthCalledWith(2, expect.objectContaining({ type: 'PLAYER_CONNECTION' }))

    fake.triggerClose()
    expect(onState).toHaveBeenLastCalledWith(expect.objectContaining({ state: 'reconnecting' }))

    await handle.deactivate()
    expect(fake.deactivate).toHaveBeenCalledTimes(1)
  })

  it('stops reconnecting and notifies onAuthLost when STOMP rejects host login', () => {
    const fake = fakeClientFactory()
    const onAuthLost = vi.fn()

    createHostLiveClient({
      sessionId: 10,
      onConnected: vi.fn(),
      onEvent: vi.fn(),
      onConnectionStateChange: vi.fn(),
      onAuthLost,
      createClient: fake.factory,
    })

    fake.triggerError(HOST_LOGIN_LOST_MESSAGE)
    expect(onAuthLost).toHaveBeenCalledTimes(1)
    expect(fake.deactivate).toHaveBeenCalledTimes(1)
  })
})

describe('createPlayerLiveClient', () => {
  function connect() {
    const fake = fakeClientFactory()
    const callbacks = { onConnected: vi.fn(), onEvent: vi.fn(), onRefused: vi.fn(), onConnectionStateChange: vi.fn() }
    createPlayerLiveClient({ sessionId: 10, ...callbacks, createClient: fake.factory })
    return { fake, ...callbacks }
  }

  it("listens only to the game's topic and never claims to be a host", () => {
    const { fake, onConnected } = connect()
    fake.triggerConnect()
    expect(fake.topics()).toEqual(['/topic/games/10'])
    // A host who also plays sends both cookies, so the page says which one counts.
    expect(fake.getConfig().connectHeaders).toEqual({ as: 'player' })
    expect(onConnected).toHaveBeenCalledTimes(1)
  })

  it.each(['You were removed from this game.', 'You left this game.', "You're not in this game. Enter the game PIN to join."])(
    'stops instead of reconnecting forever after "%s"', message => {
      const { fake, onRefused } = connect()
      fake.triggerError(message)
      expect(onRefused).toHaveBeenCalledWith(message)
      expect(fake.deactivate).toHaveBeenCalledTimes(1)
    },
  )

  it('keeps trying after a passing failure', () => {
    const { fake, onRefused } = connect()
    fake.triggerError('Live updates stopped. Reload the page to reconnect.')
    expect(onRefused).not.toHaveBeenCalled()
    expect(fake.deactivate).not.toHaveBeenCalled()
  })

  it('can be cleaned up after the connection is gone, and passes on nothing afterwards', async () => {
    const fake = fakeClientFactory()
    const onEvent = vi.fn()
    const handle = createPlayerLiveClient({
      sessionId: 10, onConnected: vi.fn(), onEvent, onRefused: vi.fn(), createClient: fake.factory,
    })
    fake.triggerConnect()
    fake.triggerError('You were removed from this game.')
    await handle.deactivate()
    fake.deliver('/topic/games/10', JSON.stringify({ type: 'HOST_BACK', gameId: 10, serverTime: '2026-12-22T09:00:00Z', data: {} }))
    expect(onEvent).not.toHaveBeenCalled()
  })
})

/** Stands in for the browser's WebSocket, so the real STOMP client runs against it. */
class FakeSocket {
  static all: FakeSocket[] = []
  readonly openedAt = Date.now()
  private silent = false
  readyState = 0
  binaryType = ''
  onopen: (() => void) | null = null
  onclose: ((event: object) => void) | null = null
  onmessage: ((event: { data: string }) => void) | null = null

  constructor() {
    FakeSocket.all.push(this)
  }

  static get last() {
    return FakeSocket.all.at(-1)!
  }

  send() {}

  accept(heartbeat = '0,0') {
    this.readyState = 1
    this.onopen?.()
    this.onmessage?.({ data: `CONNECTED\nversion:1.2\nheart-beat:${heartbeat}\n\n\0` })
  }

  /** The network is gone: nothing arrives, and closing waits for a goodbye that never comes. */
  goSilent() {
    this.silent = true
  }

  close() {
    if (this.readyState === 3 || this.silent) return
    this.readyState = 3
    this.onclose?.({ code: 1006 })
  }
}

describe('a lost live connection', () => {
  const start = Date.parse('2026-12-22T09:00:00Z')
  /** Seconds since the page opened. */
  const seconds = (ms: number) => (ms - start) / 1000
  const wait = (ms: number) => vi.advanceTimersByTimeAsync(ms)

  beforeEach(() => {
    vi.useFakeTimers({ now: start })
    FakeSocket.all = []
    vi.stubGlobal('WebSocket', FakeSocket)
  })
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.useRealTimers()
  })

  async function open() {
    const reports: LiveConnection[] = []
    const onRefused = vi.fn()
    const handle = createPlayerLiveClient({
      sessionId: 10, onConnected: vi.fn(), onEvent: vi.fn(), onRefused,
      onConnectionStateChange: connection => reports.push(connection),
    })
    await wait(0)
    return { handle, reports, onRefused, last: () => reports.at(-1)! }
  }

  it('is tried again after 1, 2, 4 and 8 seconds, then every 10, and each try comes when it was announced', async () => {
    const { last } = await open()
    const announced: number[] = []
    for (let tries = 0; tries < 6; tries += 1) {
      FakeSocket.last.close()
      const connection = last()
      if (connection.state !== 'reconnecting' || connection.nextTryAt === null) throw new Error('No next try announced')
      announced.push(seconds(connection.nextTryAt))
      await wait(connection.nextTryAt - Date.now())
    }
    expect(FakeSocket.all.map(socket => seconds(socket.openedAt))).toEqual([0, 1, 3, 7, 15, 25, 35])
    expect(announced).toEqual([1, 3, 7, 15, 25, 35])
  })

  it('starts again at 1 second once a connection has worked', async () => {
    const { last } = await open()
    FakeSocket.last.close()
    await wait(1_000)
    FakeSocket.last.close()
    await wait(2_000)
    FakeSocket.last.accept()
    expect(last()).toEqual({ state: 'connected' })
    FakeSocket.last.close()
    expect(last()).toMatchObject({ state: 'reconnecting', nextTryAt: start + 4_000 })
    await wait(1_000)
    expect(seconds(FakeSocket.last.openedAt)).toBe(4)
  })

  it('has no next try while one is running', async () => {
    const { last } = await open()
    FakeSocket.last.close()
    await wait(1_000)
    expect(last()).toMatchObject({ state: 'reconnecting', nextTryAt: null })
  })

  it('remembers when the working connection dropped, not when the latest try failed', async () => {
    const { last } = await open()
    FakeSocket.last.close()
    expect(last()).toMatchObject({ lostAt: null })
    await wait(1_000)
    FakeSocket.last.accept()
    await wait(60_000)
    FakeSocket.last.close()
    await wait(1_000)
    FakeSocket.last.close()
    expect(last()).toMatchObject({ lostAt: start + 61_000, nextTryAt: start + 64_000 })
  })

  it('is noticed within 30 seconds when the network goes silent, and tried again', async () => {
    const { last } = await open()
    FakeSocket.last.accept('10000,10000')
    FakeSocket.last.goSilent()
    await wait(30_000)
    expect(last()).toEqual({ state: 'reconnecting', lostAt: start + 30_000, nextTryAt: start + 31_000 })
    await wait(1_000)
    expect(FakeSocket.all).toHaveLength(2)
  })

  it('gives up a try that gets no answer for 10 seconds', async () => {
    const { last } = await open()
    await wait(10_000)
    expect(last()).toMatchObject({ state: 'reconnecting', nextTryAt: start + 11_000 })
  })

  it('is not reported when the page closed it', async () => {
    const { handle, last } = await open()
    FakeSocket.last.accept()
    void handle.deactivate()
    FakeSocket.last.close()
    await wait(20_000)
    expect(last()).toEqual({ state: 'connected' })
    expect(FakeSocket.all).toHaveLength(1)
  })

  it('is not reported when the player has no seat any more', async () => {
    const { last, onRefused } = await open()
    FakeSocket.last.accept()
    FakeSocket.last.onmessage?.({ data: 'ERROR\nmessage:You were removed from this game.\n\n\0' })
    FakeSocket.last.close()
    await wait(20_000)
    expect(onRefused).toHaveBeenCalledTimes(1)
    expect(last()).toEqual({ state: 'connected' })
    expect(FakeSocket.all).toHaveLength(1)
  })
})
