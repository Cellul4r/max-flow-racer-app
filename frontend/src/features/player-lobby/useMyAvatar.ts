import { useRef, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { getGetMyLobbyQueryKey, useChangeMyAvatar } from '@/api/generated/live-sessions/live-sessions'
import type { ApiErrorResponse, PlayerLobbyResponse, SeatResponse } from '@/api/generated/models'
import { ApiError } from '@/api/http'
import { withAvatar } from './usePlayerLobbyLive'

type Avatar = SeatResponse['avatar']

/** My avatar as I last chose it, saved at once. A failed save goes back to the last saved one. */
export function useMyAvatar(me: SeatResponse) {
  const queryClient = useQueryClient()
  // One save at a time, in order, so the last of several quick taps is also the server's last.
  const change = useChangeMyAvatar({ mutation: { scope: { id: 'my-avatar' } } })
  const [chosen, setChosen] = useState<Avatar | null>(null)
  const [error, setError] = useState<string | null>(null)
  const latestChoice = useRef(0)

  const choose = async (avatar: Avatar) => {
    const choice = ++latestChoice.current
    setChosen(avatar)
    setError(null)
    let failure: string | null = null
    try {
      const seat = await change.mutateAsync({ data: { avatar } })
      queryClient.setQueryData<PlayerLobbyResponse>(getGetMyLobbyQueryKey(), lobby =>
        lobby && withAvatar(lobby, seat.playerId, seat.avatar))
    } catch (caught) {
      const refused = caught instanceof ApiError && caught.status === 409
      failure = (refused && (caught.body as ApiErrorResponse | undefined)?.message) || "Your avatar couldn't be saved. Try again."
    }
    if (choice !== latestChoice.current) return
    setChosen(null)
    setError(failure)
  }

  return { avatar: chosen ?? me.avatar, choose, error }
}
