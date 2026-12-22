import { describe, expect, it, vi } from 'vitest'
import type { IMessage, StompSubscription } from '@stomp/stompjs'
import { buildLiveBrokerUrl, createHostLiveClient, parseLiveEvent, type StompClientLike } from './live'

function fakeClientFactory() {
  const subscriptions = new Map<string, (message: IMessage) => void>()
  let configRef: {
    brokerURL: string
    connectHeaders: Record<string, string>
    heartbeatIncoming: number
    heartbeatOutgoing: number
    reconnectDelay: number
    onConnect: () => void
    onWebSocketClose: () => void
  } | null = null
  const activate = vi.fn()
  const deactivate = vi.fn().mockResolvedValue(undefined)

  const factory = (config: NonNullable<typeof configRef>): StompClientLike => {
    configRef = config
    return {
      activate,
      deactivate,
      subscribe(destination, callback): StompSubscription {
        subscriptions.set(destination, callback)
        return { id: destination, unsubscribe: () => { subscriptions.delete(destination) } }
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
      ownerId: '7',
      onConnected,
      onEvent,
      onConnectionStateChange: onState,
      createClient: fake.factory,
    })

    expect(fake.activate).toHaveBeenCalledTimes(1)
    expect(fake.getConfig().connectHeaders).toEqual({ 'X-Owner-Id': '7' })
    expect(fake.getConfig().heartbeatIncoming).toBe(10_000)
    expect(fake.getConfig().heartbeatOutgoing).toBe(10_000)
    expect(fake.getConfig().reconnectDelay).toBe(2_000)

    fake.triggerConnect()
    expect(onConnected).toHaveBeenCalledTimes(1)
    expect(onState).toHaveBeenLastCalledWith('connected')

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
    expect(onState).toHaveBeenLastCalledWith('reconnecting')

    await handle.deactivate()
    expect(fake.deactivate).toHaveBeenCalledTimes(1)
  })
})
