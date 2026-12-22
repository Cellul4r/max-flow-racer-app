import { useEffect, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { getGetMyLobbyQueryKey, useGetMyLobby } from '@/api/generated/live-sessions/live-sessions'
import type { PlayerLobbyResponse } from '@/api/generated/models'
import { ApiError } from '@/api/http'
import {
  createPlayerLiveClient,
  type CreatePlayerLiveClientOptions,
  type GameLiveEvent,
  type LiveClientHandle,
  type LiveConnectionState,
} from '@/api/live'
import { computeClockOffsetMs } from '@/lib/serverClock'

export type PlayerLiveClientFactory = (options: CreatePlayerLiveClientOptions) => LiveClientHandle

/**
 * The player's own view of their game, kept live over STOMP. The first read finds the game to
 * listen to; after subscribing, and after every reconnect, it is read again so no event is missed
 * in between (docs/api/live-events.md).
 */
export function usePlayerLobbyLive(connectLive: PlayerLiveClientFactory = createPlayerLiveClient) {
  const queryClient = useQueryClient()
  const [liveStatus, setLiveStatus] = useState<LiveConnectionState>('connecting')
  const [removed, setRemoved] = useState(false)

  const lobbyQuery = useGetMyLobby({ query: { enabled: !removed, retry: false, refetchOnWindowFocus: false } })
  const lobby = lobbyQuery.data
  const seatLost = lobbyQuery.error instanceof ApiError && lobbyQuery.error.status === 401
  // Losing a seat in a game that isn't over means the host removed the player. After the game, a seat
  // just expires, and the page keeps showing how the game ended.
  const wasRemoved = removed || (seatLost && lobby !== undefined && lobby.state !== 'FINISHED')

  const sessionId = lobby?.sessionId
  const listening = sessionId !== undefined && !wasRemoved && lobby?.state !== 'FINISHED'

  useEffect(() => {
    if (!listening) return
    const key = getGetMyLobbyQueryKey()
    const update = (change: (lobby: PlayerLobbyResponse) => PlayerLobbyResponse) =>
      queryClient.setQueryData<PlayerLobbyResponse>(key, previous => previous && change(previous))
    const readAgain = () => void queryClient.invalidateQueries({ queryKey: key })

    const handleEvent = (event: GameLiveEvent) => {
      switch (event.type) {
        case 'PLAYER_JOINED':
          update(previous => previous.players.some(player => player.playerId === event.data.playerId)
            ? previous
            : { ...previous, players: [...previous.players, event.data] })
          break
        case 'AVATAR_CHANGED':
          update(previous => withAvatar(previous, event.data.playerId, event.data.avatar))
          break
        case 'PLAYER_REMOVED':
          if (event.data.playerId === queryClient.getQueryData<PlayerLobbyResponse>(key)?.me.playerId) setRemoved(true)
          else update(previous => ({
            ...previous,
            players: previous.players.filter(player => player.playerId !== event.data.playerId),
          }))
          break
        case 'COUNTDOWN_STARTED':
          // Shown from the event itself: the countdown is only 5 seconds long.
          update(previous => ({
            ...previous,
            state: 'IN_ROUND',
            serverTime: event.serverTime,
            rounds: previous.rounds.map(round => round.roundNumber === event.data.roundNumber ? event.data : round),
          }))
          readAgain()
          break
        case 'ROUND_ENDED':
        case 'GAME_FINISHED':
        case 'GAME_CLOSED':
          readAgain()
          break
        case 'HOST_AWAY':
          update(previous => ({ ...previous, ...event.data }))
          readAgain()
          break
        case 'HOST_BACK':
          update(previous => ({ ...previous, hostAwaySince: undefined, closesAt: undefined }))
          readAgain()
          break
      }
    }

    const handle = connectLive({
      sessionId,
      onConnectionStateChange: setLiveStatus,
      onConnected: readAgain,
      onEvent: handleEvent,
      onRefused: () => setRemoved(true),
    })
    return () => {
      void handle.deactivate()
    }
  }, [connectLive, listening, queryClient, sessionId])

  return {
    lobbyQuery,
    liveStatus,
    status: wasRemoved ? 'removed' as const : seatLost && !lobby ? 'noSeat' as const : 'seated' as const,
    clockOffsetMs: lobby ? computeClockOffsetMs(lobby.serverTime, lobbyQuery.dataUpdatedAt) : 0,
  }
}

/** The lobby with one player's avatar changed, in my own seat too when it is mine. */
export function withAvatar(
  lobby: PlayerLobbyResponse,
  playerId: number,
  avatar: PlayerLobbyResponse['me']['avatar'],
): PlayerLobbyResponse {
  return {
    ...lobby,
    me: lobby.me.playerId === playerId ? { ...lobby.me, avatar } : lobby.me,
    players: lobby.players.map(player => player.playerId === playerId ? { ...player, avatar } : player),
  }
}
