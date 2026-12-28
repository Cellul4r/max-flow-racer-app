import { useEffect, useRef, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import {
  getGetGameSessionQueryKey,
  getGetScoreboardQueryKey,
  getListLobbyPlayersQueryKey,
  useGetGameSession,
  useListLobbyPlayers,
} from '@/api/generated/live-sessions/live-sessions'
import type { GameSessionResponse, HostLobbyPlayerResponse } from '@/api/generated/models'
import {
  createHostLiveClient,
  type CreateHostLiveClientOptions,
  type LiveClientHandle,
  type HostLiveEvent,
  type LiveConnection,
} from '@/api/live'
import { computeClockOffsetMs } from '@/lib/serverClock'

export type LiveClientFactory = (options: CreateHostLiveClientOptions) => LiveClientHandle

/**
 * Loads the host's session and lobby players over HTTP and keeps them live over STOMP `/api/live`.
 * Follows the subscribe-before-fetch contract in `docs/api/live-events.md`: subscribes first,
 * then refetches on every connect/reconnect so no events are missed in the gap.
 */
export type UseHostSessionLiveOptions = {
  onAuthLost?: () => void
  reconnectKey?: number
}

export function useHostSessionLive(
  sessionId: number,
  enabled: boolean,
  connectLive: LiveClientFactory = createHostLiveClient,
  options?: UseHostSessionLiveOptions,
) {
  const optionsRef = useRef(options)

  useEffect(() => {
    optionsRef.current = options
  }, [options])

  const queryClient = useQueryClient()
  const [connection, setConnection] = useState<LiveConnection>({ state: 'connecting' })
  const [liveClock, setLiveClock] = useState<{ offsetMs: number; atMs: number } | null>(null)

  const sessionQuery = useGetGameSession(sessionId, {
    query: { enabled, refetchOnWindowFocus: false, retry: false },
  })
  const playersQuery = useListLobbyPlayers(sessionId, {
    query: { enabled, refetchOnWindowFocus: false, retry: false },
  })

  const httpOffsetMs = sessionQuery.data?.serverTime
    ? computeClockOffsetMs(sessionQuery.data.serverTime, sessionQuery.dataUpdatedAt)
    : 0
  const clockOffsetMs = liveClock && liveClock.atMs >= sessionQuery.dataUpdatedAt
    ? liveClock.offsetMs
    : httpOffsetMs

  useEffect(() => {
    if (!enabled) return

    const handleEvent = (event: HostLiveEvent) => {
      const receivedAt = Date.now()
      setLiveClock({ offsetMs: computeClockOffsetMs(event.serverTime, receivedAt), atMs: receivedAt })
      const playersKey = getListLobbyPlayersQueryKey(sessionId)

      switch (event.type) {
        case 'PLAYER_JOINED':
          queryClient.setQueryData<HostLobbyPlayerResponse[]>(playersKey, previous => {
            const list = previous ?? []
            if (list.some(player => player.playerId === event.data.playerId)) return list
            return [...list, { ...event.data, connected: true }]
          })
          break
        case 'AVATAR_CHANGED':
          queryClient.setQueryData<HostLobbyPlayerResponse[]>(playersKey, previous =>
            (previous ?? []).map(player =>
              player.playerId === event.data.playerId ? { ...player, avatar: event.data.avatar } : player,
            ),
          )
          break
        case 'PLAYER_REMOVED':
          queryClient.setQueryData<HostLobbyPlayerResponse[]>(playersKey, previous =>
            (previous ?? []).filter(player => player.playerId !== event.data.playerId),
          )
          break
        case 'PLAYER_CONNECTION':
          // Ignore players not in the current list (e.g. closing tabs of a removed player).
          queryClient.setQueryData<HostLobbyPlayerResponse[]>(playersKey, previous =>
            (previous ?? []).map(player =>
              player.playerId === event.data.playerId ? { ...player, connected: event.data.connected } : player,
            ),
          )
          break
        case 'COUNTDOWN_STARTED':
        case 'COUNTDOWN_SKIPPED':
        case 'ROUND_ENDED':
        case 'GAME_FINISHED':
        case 'GAME_CLOSED':
          void queryClient.invalidateQueries({ queryKey: getGetGameSessionQueryKey(sessionId) })
          break
        case 'SCOREBOARD_CHANGED': {
          const boardKey = getGetScoreboardQueryKey(sessionId, event.data.roundNumber)
          // A read still on its way would bring an older board, so it is stopped first.
          void queryClient.cancelQueries({ queryKey: boardKey })
            .then(() => queryClient.setQueryData(boardKey, event.data))
          break
        }
        case 'HOST_AWAY':
        case 'HOST_BACK':
          break
      }
    }

    const handle = connectLive({
      sessionId,
      onAuthLost: () => optionsRef.current?.onAuthLost?.(),
      onConnectionStateChange: setConnection,
      onConnected: () => {
        void queryClient.invalidateQueries({ queryKey: getGetGameSessionQueryKey(sessionId) })
        void queryClient.invalidateQueries({ queryKey: getListLobbyPlayersQueryKey(sessionId) })
        const session = queryClient.getQueryData<GameSessionResponse>(getGetGameSessionQueryKey(sessionId))
        for (const { roundNumber } of session?.rounds ?? []) {
          void queryClient.invalidateQueries({ queryKey: getGetScoreboardQueryKey(sessionId, roundNumber) })
        }
      },
      onEvent: handleEvent,
    })

    return () => {
      void handle.deactivate()
    }
  }, [connectLive, enabled, options?.reconnectKey, queryClient, sessionId])

  return {
    sessionQuery,
    playersQuery,
    connection,
    clockOffsetMs,
  }
}
