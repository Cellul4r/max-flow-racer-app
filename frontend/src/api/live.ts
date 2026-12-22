import { Client, type IFrame, type IMessage, type StompSubscription } from '@stomp/stompjs'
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
  | 'HOST_AWAY'
  | 'HOST_BACK'
  | 'GAME_CLOSED'

export type LiveEvent<T = unknown> = {
  type: LiveEventType
  gameId: number
  serverTime: string
  data: T
}

/** What everyone in the game hears. */
export type GameLiveEvent =
  | LiveEvent<LobbyPlayerResponse> & { type: 'PLAYER_JOINED' | 'AVATAR_CHANGED' }
  | LiveEvent<{ playerId: number }> & { type: 'PLAYER_REMOVED' }
  | LiveEvent<RoundProgressResponse> & { type: 'COUNTDOWN_STARTED' }
  | LiveEvent<RoundResultsResponse> & { type: 'ROUND_ENDED' }
  | LiveEvent<GameResultsResponse> & { type: 'GAME_FINISHED' | 'GAME_CLOSED' }
  | LiveEvent<{ hostAwaySince: string; closesAt: string }> & { type: 'HOST_AWAY' }
  | LiveEvent<Record<string, never>> & { type: 'HOST_BACK' }

/** The host also hears the live scoreboard and who is connected. */
export type HostLiveEvent =
  | GameLiveEvent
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
  onStompError: (frame: Pick<IFrame, 'headers'>) => void
}

export type StompClientLike = {
  activate: () => void
  deactivate: () => Promise<void>
  subscribe: (destination: string, callback: (message: IMessage) => void) => StompSubscription
}

export type LiveClientHandle = {
  deactivate: () => Promise<void>
}

type LiveClientOptions<E> = {
  sessionId: number
  onConnected: () => void
  onEvent: (event: E) => void
  onConnectionStateChange?: (state: LiveConnectionState) => void
  createClient?: (config: StompClientConfig) => StompClientLike
}

export type CreateHostLiveClientOptions = LiveClientOptions<HostLiveEvent> & { ownerId?: string }

export type CreatePlayerLiveClientOptions = LiveClientOptions<GameLiveEvent> & {
  /** The player has no seat any more. The client has stopped and won't reconnect. */
  onRefused: (message: string) => void
}

/** ERROR frames after which reconnecting can never work (docs/api/live-events.md). */
const SEAT_LOST_MESSAGES = [
  'You were removed from this game.',
  "You're not in this game. Enter the game PIN to join.",
]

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
 * Opens a host page's live connection (`docs/api/live-events.md`): the game's topic and the
 * host-only one.
 */
export function createHostLiveClient({ ownerId = getDevOwnerId(), ...options }: CreateHostLiveClientOptions): LiveClientHandle {
  const game = `/topic/games/${options.sessionId}`
  return openLiveClient(options, [game, `${game}/host`], { 'X-Owner-Id': ownerId })
}

/**
 * Opens a player page's live connection. The seat cookie identifies the player; X-Owner-Id must
 * stay out, because the server treats any connection that has it as a host.
 */
export function createPlayerLiveClient({ onRefused, ...options }: CreatePlayerLiveClientOptions): LiveClientHandle {
  return openLiveClient(options, [`/topic/games/${options.sessionId}`], {}, onRefused)
}

/**
 * Subscribes to every topic before calling `onConnected()`, so the caller's HTTP fetch never misses
 * events in the gap.
 */
function openLiveClient<E extends HostLiveEvent>(
  { onConnected, onEvent, onConnectionStateChange, createClient = config => new Client(config) }: LiveClientOptions<E>,
  topics: string[],
  connectHeaders: Record<string, string>,
  onRefused?: (message: string) => void,
): LiveClientHandle {
  let stopped = false
  onConnectionStateChange?.('connecting')

  const handleMessage = (message: IMessage) => {
    if (stopped) return
    const event = parseLiveEvent(message.body)
    if (event) onEvent(event as E)
  }

  const client = createClient({
    brokerURL: buildLiveBrokerUrl(),
    connectHeaders,
    heartbeatIncoming: 10_000,
    heartbeatOutgoing: 10_000,
    reconnectDelay: 2_000,
    onConnect: () => {
      for (const topic of topics) client.subscribe(topic, handleMessage)
      onConnectionStateChange?.('connected')
      onConnected()
    },
    onWebSocketClose: () => {
      onConnectionStateChange?.('reconnecting')
    },
    onStompError: frame => {
      const message = frame.headers.message
      if (!onRefused || !SEAT_LOST_MESSAGES.includes(message)) return
      void client.deactivate()
      onRefused(message)
    },
  })

  client.activate()

  return {
    // Disconnecting ends the subscriptions too. Unsubscribing first would send on a connection that
    // may already be closed.
    deactivate: () => {
      stopped = true
      return client.deactivate()
    },
  }
}
