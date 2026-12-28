import { Client, ReconnectionTimeMode, TickerStrategy, type IFrame, type IMessage, type StompSubscription } from '@stomp/stompjs'
import type {
  GameResultsResponse,
  LobbyPlayerResponse,
  RoundProgressResponse,
  RoundResultsResponse,
  ScoreboardResponse,
} from '@/api/generated/models'

export type LiveConnection =
  | { state: 'connecting' | 'connected' }
  | {
    state: 'reconnecting'
    /** When the last working connection dropped (`Date.now()`), or null when none has worked yet. */
    lostAt: number | null
    /** When the next try starts (`Date.now()`), or null while a try is running. */
    nextTryAt: number | null
  }

/** A lost connection is tried again after 1, 2, 4 and 8 seconds, then every 10. */
const FIRST_RETRY_MS = 1_000
const LONGEST_RETRY_MS = 10_000

export type LiveEventType =
  | 'PLAYER_JOINED'
  | 'AVATAR_CHANGED'
  | 'PLAYER_REMOVED'
  | 'COUNTDOWN_STARTED'
  | 'COUNTDOWN_SKIPPED'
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
  | LiveEvent<RoundProgressResponse> & { type: 'COUNTDOWN_STARTED' | 'COUNTDOWN_SKIPPED' }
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
  heartbeatStrategy: TickerStrategy
  reconnectTimeMode: ReconnectionTimeMode
  reconnectDelay: number
  maxReconnectDelay: number
  connectionTimeout: number
  discardWebsocketOnCommFailure: boolean
  beforeConnect: () => void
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
  onConnectionStateChange?: (connection: LiveConnection) => void
  createClient?: (config: StompClientConfig) => StompClientLike
}

export const HOST_LOGIN_LOST_MESSAGE = 'Please log in first.'

export type CreateHostLiveClientOptions = LiveClientOptions<HostLiveEvent> & {
  onAuthLost?: () => void
}

export type CreatePlayerLiveClientOptions = LiveClientOptions<GameLiveEvent> & {
  /** The player has no seat any more. The client has stopped and won't reconnect. */
  onRefused: (message: string) => void
}

/** The player left the lobby themselves, in this tab or another one (FR-113). */
export const LEFT_GAME_MESSAGE = 'You left this game.'

/** ERROR frames after which reconnecting can never work (docs/api/live-events.md). */
const SEAT_LOST_MESSAGES = [
  'You were removed from this game.',
  LEFT_GAME_MESSAGE,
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
 * host-only one. A host can also be a player in the same browser, and then both cookies are sent,
 * so each page says whose it is.
 */
export function createHostLiveClient({ onAuthLost, ...options }: CreateHostLiveClientOptions): LiveClientHandle {
  const game = `/topic/games/${options.sessionId}`
  return openLiveClient(options, [game, `${game}/host`], { as: 'host' }, onAuthLost ? () => onAuthLost() : undefined)
}

/** Opens a player page's live connection. The seat cookie identifies the player. */
export function createPlayerLiveClient({ onRefused, ...options }: CreatePlayerLiveClientOptions): LiveClientHandle {
  return openLiveClient(options, [`/topic/games/${options.sessionId}`], { as: 'player' }, onRefused)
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
  let connected = false
  let lostAt: number | null = null
  // The client keeps its own delay private, so this follows the same steps to announce the next try.
  let retryMs = FIRST_RETRY_MS
  let retrying = false
  const report = (connection: LiveConnection) => {
    if (!stopped) onConnectionStateChange?.(connection)
  }
  report({ state: 'connecting' })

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
    // Chrome slows a hidden tab's own timers to one tick a minute, and the server gives up after 30
    // seconds without a heartbeat. A worker's timer keeps its pace (measured 2026-12-23, WEB-9c).
    heartbeatStrategy: TickerStrategy.Worker,
    reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL,
    reconnectDelay: FIRST_RETRY_MS,
    maxReconnectDelay: LONGEST_RETRY_MS,
    connectionTimeout: 10_000,
    // Without a network, a browser can take over a minute to finish closing a dead connection.
    discardWebsocketOnCommFailure: true,
    beforeConnect: () => {
      if (retrying) report({ state: 'reconnecting', lostAt, nextTryAt: null })
    },
    onConnect: () => {
      for (const topic of topics) client.subscribe(topic, handleMessage)
      connected = true
      retrying = false
      retryMs = FIRST_RETRY_MS
      report({ state: 'connected' })
      onConnected()
    },
    onWebSocketClose: () => {
      const now = Date.now()
      if (connected) lostAt = now
      connected = false
      retrying = true
      report({ state: 'reconnecting', lostAt, nextTryAt: now + retryMs })
      retryMs = Math.min(retryMs * 2, LONGEST_RETRY_MS)
    },
    onStompError: frame => {
      const message = frame.headers.message
      const isAuthLost = message === HOST_LOGIN_LOST_MESSAGE
      const isSeatLost = SEAT_LOST_MESSAGES.includes(message)
      if (!isAuthLost && !isSeatLost) return
      if (isSeatLost && !onRefused) return
      stopped = true
      void client.deactivate()
      onRefused?.(message)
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
