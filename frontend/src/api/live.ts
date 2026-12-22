import { Client, type IMessage, type StompSubscription } from '@stomp/stompjs'
import type {
  GameResultsResponse,
  LobbyPlayerResponse,
  RoundProgressResponse,
  RoundResultsResponse,
  ScoreboardResponse,
} from '@/api/generated/models'
import { getDevOwnerId } from './http'

export type LiveConnectionState = 'connecting' | 'connected' | 'reconnecting'

export type LiveEventType =
  | 'PLAYER_JOINED'
  | 'AVATAR_CHANGED'
  | 'PLAYER_REMOVED'
  | 'COUNTDOWN_STARTED'
  | 'ROUND_ENDED'
  | 'GAME_FINISHED'
  | 'SCOREBOARD_CHANGED'
  | 'PLAYER_CONNECTION'

export type LiveEvent<T = unknown> = {
  type: LiveEventType
  gameId: number
  serverTime: string
  data: T
}

export type HostLiveEvent =
  | LiveEvent<LobbyPlayerResponse> & { type: 'PLAYER_JOINED' | 'AVATAR_CHANGED' }
  | LiveEvent<{ playerId: number }> & { type: 'PLAYER_REMOVED' }
  | LiveEvent<RoundProgressResponse> & { type: 'COUNTDOWN_STARTED' }
  | LiveEvent<RoundResultsResponse> & { type: 'ROUND_ENDED' }
  | LiveEvent<GameResultsResponse> & { type: 'GAME_FINISHED' }
  | LiveEvent<ScoreboardResponse> & { type: 'SCOREBOARD_CHANGED' }
  | LiveEvent<{ playerId: number; connected: boolean }> & { type: 'PLAYER_CONNECTION' }

export type StompClientConfig = {
  brokerURL: string
  connectHeaders: Record<string, string>
  heartbeatIncoming: number
  heartbeatOutgoing: number
  reconnectDelay: number
  onConnect: () => void
  onWebSocketClose: () => void
}

export type StompClientLike = {
  activate: () => void
  deactivate: () => Promise<void>
  subscribe: (destination: string, callback: (message: IMessage) => void) => StompSubscription
}

export type HostLiveClientHandle = {
  deactivate: () => Promise<void>
}

export type CreateHostLiveClientOptions = {
  sessionId: number
  ownerId?: string
  onConnected: () => void
  onEvent: (event: HostLiveEvent) => void
  onConnectionStateChange?: (state: LiveConnectionState) => void
  createClient?: (config: StompClientConfig) => StompClientLike
}

/** Builds the WebSocket URL for `/api/live` from either the page origin or `VITE_API_BASE_URL`. */
export function buildLiveBrokerUrl(
  location: Pick<Location, 'protocol' | 'host'> = window.location,
  apiBaseUrl: string = import.meta.env.VITE_API_BASE_URL ?? '',
): string {
  const trimmed = apiBaseUrl.trim().replace(/\/$/, '')
  if (trimmed) {
    const parsed = new URL(trimmed)
    const wsProtocol = parsed.protocol === 'https:' ? 'wss:' : 'ws:'
    return `${wsProtocol}//${parsed.host}${parsed.pathname.replace(/\/$/, '')}/api/live`
  }
  const wsProtocol = location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${wsProtocol}//${location.host}/api/live`
}

/** Parses an incoming STOMP frame JSON body into a live event envelope, or `null` when malformed. */
export function parseLiveEvent(body: string): HostLiveEvent | null {
  try {
    const parsed = JSON.parse(body) as Partial<LiveEvent<unknown>> | null
    if (
      !parsed
      || typeof parsed.type !== 'string'
      || typeof parsed.gameId !== 'number'
      || typeof parsed.serverTime !== 'string'
      || parsed.data === null
      || parsed.data === undefined
    ) {
      return null
    }
    return parsed as HostLiveEvent
  } catch {
    return null
  }
}

/**
 * Opens a STOMP-over-WebSocket connection for a host page (`docs/api/live-events.md`).
 * Subscribes to both `/topic/games/{id}` and `/topic/games/{id}/host` before calling
 * `onConnected()` so the caller's HTTP fetch never misses events in the gap.
 */
export function createHostLiveClient({
  sessionId,
  ownerId = getDevOwnerId(),
  onConnected,
  onEvent,
  onConnectionStateChange,
  createClient = config => new Client(config),
}: CreateHostLiveClientOptions): HostLiveClientHandle {
  const subscriptions: StompSubscription[] = []
  onConnectionStateChange?.('connecting')

  const handleMessage = (message: IMessage) => {
    const event = parseLiveEvent(message.body)
    if (event) onEvent(event)
  }

  const client = createClient({
    brokerURL: buildLiveBrokerUrl(),
    connectHeaders: { 'X-Owner-Id': ownerId },
    heartbeatIncoming: 10_000,
    heartbeatOutgoing: 10_000,
    reconnectDelay: 2_000,
    onConnect: () => {
      subscriptions.splice(0, subscriptions.length)
      subscriptions.push(
        client.subscribe(`/topic/games/${sessionId}`, handleMessage),
        client.subscribe(`/topic/games/${sessionId}/host`, handleMessage),
      )
      onConnectionStateChange?.('connected')
      onConnected()
    },
    onWebSocketClose: () => {
      onConnectionStateChange?.('reconnecting')
    },
  })

  client.activate()

  return {
    deactivate: () => {
      for (const subscription of subscriptions) subscription.unsubscribe()
      subscriptions.splice(0, subscriptions.length)
      return client.deactivate()
    },
  }
}
