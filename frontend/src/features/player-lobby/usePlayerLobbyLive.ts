import { useCallback, useEffect, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { getGetMyLobbyQueryKey, useGetMyLobby } from '@/api/generated/live-sessions/live-sessions'
import type { PlayerLobbyResponse } from '@/api/generated/models'
import { ApiError } from '@/api/http'
import {
  createPlayerLiveClient,
  LEFT_GAME_MESSAGE,
  type CreatePlayerLiveClientOptions,
  type GameLiveEvent,
  type LiveClientHandle,
  type LiveConnection,
} from '@/api/live'
import { computeClockOffsetMs } from '@/lib/serverClock'
import { myGameResultsQueryKey, myRoundResultsQueryKey } from './resultsQuery'

export type PlayerLiveClientFactory = (options: CreatePlayerLiveClientOptions) => LiveClientHandle

/**
 * How long to wait before asking why a seat is gone. When the player joins another game in another
 * tab, the server tells this tab first, before the browser has the new seat cookie.
 */
const SEAT_CHECK_DELAY_MS = 1_000

/**
 * The player's own view of their game, kept live over STOMP. The first read finds the game to
 * listen to; after subscribing, and after every reconnect, it is read again so no event is missed
 * in between (docs/api/live-events.md).
 */
export function usePlayerLobbyLive(connectLive: PlayerLiveClientFactory = createPlayerLiveClient) {
  const queryClient = useQueryClient()
  const [connection, setConnection] = useState<LiveConnection>({ state: 'connecting' })
  /** The game this tab shows. The browser has one seat, so another tab can move it to another game. */
  const [openedGame, setOpenedGame] = useState<number | null>(null)
  const [toldRemoved, setToldRemoved] = useState(false)
  const [removed, setRemoved] = useState(false)
  /** The title of the game this player left, by their own choice. */
  const [leftGame, setLeftGame] = useState<string | null>(null)

  const lobbyQuery = useGetMyLobby({ query: { enabled: !toldRemoved && leftGame === null, retry: false, refetchOnWindowFocus: false } })
  const { data: lobby, refetch } = lobbyQuery
  if (openedGame === null && lobby) setOpenedGame(lobby.sessionId)
  const joinedAnother = openedGame !== null && lobby !== undefined && lobby.sessionId !== openedGame
  const seatLost = lobbyQuery.error instanceof ApiError && lobbyQuery.error.status === 401
  // After a game, a seat just expires, and the page keeps showing how the game ended.
  const seatGone = leftGame === null && !joinedAnother && (toldRemoved || (seatLost && lobby !== undefined && lobby.state !== 'FINISHED'))

  useEffect(() => {
    if (!seatGone || removed) return
    const timer = window.setTimeout(() => {
      void refetch().then(({ data, isSuccess }) => {
        const stillSeated = isSuccess && !toldRemoved
        const seatedElsewhere = isSuccess && data.sessionId !== openedGame
        if (!stillSeated && !seatedElsewhere) setRemoved(true)
      })
    }, SEAT_CHECK_DELAY_MS)
    return () => window.clearTimeout(timer)
  }, [openedGame, refetch, removed, seatGone, toldRemoved])

  /** Told by the server's answer and by the live connection, in either order; the second changes nothing. */
  const showLeft = useCallback(() => {
    const queryKey = getGetMyLobbyQueryKey()
    const left = queryClient.getQueryData<PlayerLobbyResponse>(queryKey)
    if (!left) return
    setLeftGame(left.title)
    queryClient.removeQueries({ queryKey })
  }, [queryClient])

  const sessionId = lobby?.sessionId
  const listening = sessionId !== undefined && leftGame === null && !seatGone && !removed && !joinedAnother && lobby?.state !== 'FINISHED'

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
          if (event.data.playerId === queryClient.getQueryData<PlayerLobbyResponse>(key)?.me.playerId) setToldRemoved(true)
          else update(previous => ({
            ...previous,
            players: previous.players.filter(player => player.playerId !== event.data.playerId),
          }))
          break
        case 'COUNTDOWN_STARTED':
        case 'COUNTDOWN_SKIPPED':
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
          if (event.data.sessionId === sessionId && Array.isArray(event.data.rows)) {
            queryClient.setQueryData(myRoundResultsQueryKey(event.data.roundNumber, sessionId), event.data)
          }
          void queryClient.invalidateQueries({ queryKey: myGameResultsQueryKey(sessionId) })
          readAgain()
          break
        case 'GAME_FINISHED':
        case 'GAME_CLOSED':
          if (event.data.sessionId === sessionId && Array.isArray(event.data.standings)) {
            queryClient.setQueryData(myGameResultsQueryKey(sessionId), event.data)
          }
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
      onConnectionStateChange: setConnection,
      onConnected: readAgain,
      onEvent: handleEvent,
      onRefused: message => message === LEFT_GAME_MESSAGE ? showLeft() : setToldRemoved(true),
    })
    return () => {
      void handle.deactivate()
    }
  }, [connectLive, listening, queryClient, sessionId, showLeft])

  return {
    lobbyQuery,
    connection,
    status: leftGame !== null ? 'left' as const
      : joinedAnother ? 'joinedAnother' as const
        : removed ? 'removed' as const
          : seatLost && !lobby ? 'noSeat' as const : 'seated' as const,
    leftGame,
    showLeft,
    openOtherGame: () => {
      setOpenedGame(null)
      setToldRemoved(false)
      setRemoved(false)
    },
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
